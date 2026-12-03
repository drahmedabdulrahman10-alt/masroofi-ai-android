package com.example.data.repository

import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupPayload
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultCategories
import com.example.data.local.DefaultWallets
import com.example.data.local.MasroofiDao
import com.example.data.local.PersonEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.SecureKeyStorage
import com.example.domain.FinancialCalculator
import com.example.domain.MoneyUtils
import com.example.domain.ai.AiParseResult
import com.example.domain.ai.AiProviderClient
import com.example.domain.ai.EgyptianArabicLocalParser
import com.example.domain.ai.ProposedTransactionDraft
import com.example.domain.ai.RemoteAiProviderClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID

enum class RestoreMode {
    REPLACE_ALL,
    MERGE_BY_ID
}

/**
 * Central repository coordinating local Room database persistence, user-controlled categories,
 * learned category rules, AI provider orchestration, and atomic batch saves.
 */
class FinanceRepository(
    private val dao: MasroofiDao,
    val preferencesRepository: AppPreferencesRepository,
    private val customAiClientOverride: AiProviderClient? = null
) {

    val allCategoriesFlow: Flow<List<CategoryEntity>> = dao.observeAllCategories()
    val allTransactionsFlow: Flow<List<TransactionEntity>> = dao.observeAllTransactions()
    val allBudgetsFlow: Flow<List<BudgetEntity>> = dao.observeAllBudgets()
    val categoryRulesFlow: Flow<List<CategoryRuleEntity>> = dao.observeCategoryRules()
    val allPeopleFlow: Flow<List<PersonEntity>> = dao.observeAllPeople()
    val allDebtEntriesFlow: Flow<List<DebtEntryEntity>> = dao.observeAllDebtEntries()

    fun observeDebtEntriesForPerson(personId: String): Flow<List<DebtEntryEntity>> =
        dao.observeDebtEntriesForPerson(personId)

    private val manualSaveMutex = Mutex()
    private var lastManualSaveSignature: String? = null
    private var lastManualSaveTimestamp: Long = 0L

    /**
     * Seeds default Egyptian Arabic expense and income categories on first launch only.
     * Users remain free to rename, archive, or remove defaults afterward.
     */
    suspend fun ensureDefaultCategoriesSeeded() {
        val prefs = preferencesRepository.getSnapshot()
        val existing = dao.getAllCategories()
        if (existing.isEmpty() && (!prefs.categoriesSeeded || dao.getAllTransactions().isEmpty())) {
            dao.insertCategoriesIgnore(DefaultCategories.all())
            preferencesRepository.markCategoriesSeeded()
        } else if (!prefs.categoriesSeeded) {
            preferencesRepository.markCategoriesSeeded()
        }
    }

    // --- Manual Transaction Operations ---

    /**
     * Validates and saves a manual transaction with thread-safe duplicate-submission protection.
     */
    suspend fun saveManualTransaction(
        existingId: String? = null,
        description: String,
        amountMinorUnits: Long,
        currencyCode: String,
        type: TransactionType,
        categoryId: String?,
        transactionDate: Long,
        notes: String,
        isRefundOffset: Boolean = false,
        walletId: String = DefaultWallets.CASH,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<TransactionEntity> = manualSaveMutex.withLock {
        val cleanDesc = description.trim()
        if (cleanDesc.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال وصف المعاملة"))
        }
        if (amountMinorUnits <= 0L) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من الصفر"))
        }

        val normalizedWalletId = DefaultWallets.fromId(walletId).id

        // Prevent accidental rapid double-tap duplicate submission for new entries
        if (existingId == null) {
            val signature = "$cleanDesc|$amountMinorUnits|$type|$categoryId|$transactionDate|$normalizedWalletId"
            if (signature == lastManualSaveSignature && (nowMillis - lastManualSaveTimestamp) < 1500L) {
                return Result.failure(IllegalArgumentException("تم حفظ هذه المعاملة بالفعل"))
            }
            lastManualSaveSignature = signature
            lastManualSaveTimestamp = nowMillis
        }

        val verifiedCategoryId = if (categoryId != null) {
            dao.getCategoryById(categoryId)?.id
        } else {
            null
        }

        val entity = if (existingId != null) {
            val prev = dao.getTransactionById(existingId)
            TransactionEntity(
                id = existingId,
                description = cleanDesc,
                amountMinorUnits = amountMinorUnits,
                currencyCode = currencyCode,
                type = type,
                categoryId = verifiedCategoryId,
                transactionDate = transactionDate,
                createdAt = prev?.createdAt ?: nowMillis,
                updatedAt = nowMillis,
                notes = notes.trim(),
                source = prev?.source ?: TransactionSource.MANUAL,
                batchOperationId = prev?.batchOperationId,
                isRefundOffset = isRefundOffset,
                walletId = normalizedWalletId
            )
        } else {
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                description = cleanDesc,
                amountMinorUnits = amountMinorUnits,
                currencyCode = currencyCode,
                type = type,
                categoryId = verifiedCategoryId,
                transactionDate = transactionDate,
                createdAt = nowMillis,
                updatedAt = nowMillis,
                notes = notes.trim(),
                source = TransactionSource.MANUAL,
                batchOperationId = null,
                isRefundOffset = isRefundOffset,
                walletId = normalizedWalletId
            )
        }

        dao.upsertTransaction(entity)
        if (verifiedCategoryId != null && cleanDesc.length >= 3) {
            val targetRuleType = if (isRefundOffset) TransactionType.EXPENSE else type
            rememberCategoryCorrection(
                description = cleanDesc,
                categoryId = verifiedCategoryId,
                transactionType = targetRuleType
            )
        }
        return Result.success(entity)
    }

    suspend fun restoreTransactionEntity(entity: TransactionEntity) {
        dao.upsertTransaction(entity)
    }

    suspend fun deleteTransaction(transactionId: String): TransactionEntity? {
        val existing = dao.getTransactionById(transactionId)
        dao.deleteTransactionById(transactionId)
        return existing
    }

    // --- Batch AI Transaction Saving ---

    /**
     * Atomically saves a list of reviewed AI transaction drafts using a batchOperationId
     * so retries never duplicate saved records. Also records any user category selections
     * as local CategoryRuleEntity preferences.
     */
    suspend fun saveReviewedBatchTransactions(
        batchOperationId: String,
        drafts: List<ProposedTransactionDraft>,
        rememberCategoryRules: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Int> {
        if (drafts.isEmpty()) {
            return Result.failure(IllegalArgumentException("لا توجد معاملات لحفظها"))
        }

        val allCategoriesMap = dao.getAllCategories().associateBy { it.id }
        val entities = mutableListOf<TransactionEntity>()
        val rulesByKeyword = linkedMapOf<String, CategoryRuleEntity>()

        for (draft in drafts) {
            val cleanDesc = draft.description.trim()
            val minor = draft.amountMinorUnits
            if (cleanDesc.isEmpty() || minor == null || minor <= 0L) {
                return Result.failure(
                    IllegalArgumentException("توجد معاملة بدون وصف أو بمبلغ غير صالح (${draft.description}).")
                )
            }
            val dateMillis = MoneyUtils.isoDateToEpochMillis(draft.isoDate) ?: nowMillis
            val verifiedCat = draft.categoryId?.let { allCategoriesMap[it] }

            entities.add(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    description = cleanDesc,
                    amountMinorUnits = minor,
                    currencyCode = draft.currencyCode,
                    type = draft.type,
                    categoryId = verifiedCat?.id,
                    transactionDate = dateMillis,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    notes = draft.notes.trim(),
                    source = TransactionSource.AI_BATCH,
                    batchOperationId = batchOperationId,
                    isRefundOffset = draft.isRefundOffset,
                    walletId = DefaultWallets.fromId(draft.walletId).id
                )
            )

            if (rememberCategoryRules && verifiedCat != null && cleanDesc.length >= 3) {
                val targetRuleType = if (draft.isRefundOffset) TransactionType.EXPENSE else draft.type
                buildCategoryRuleEntity(cleanDesc, verifiedCat.id, targetRuleType, nowMillis)?.let { rule ->
                    rulesByKeyword[rule.keyword] = rule
                }
            }
        }

        val committed = dao.insertBatchWithIdempotency(
            batchOperationId = batchOperationId,
            transactions = entities,
            rulesToUpsert = rulesByKeyword.values.toList()
        )
        return if (committed) {
            Result.success(entities.size)
        } else {
            Result.failure(IllegalStateException("تم حفظ هذه الدفعة مسبقاً ولن يتم تكرارها."))
        }
    }

    suspend fun rememberCategoryCorrection(
        description: String,
        categoryId: String,
        transactionType: TransactionType
    ) {
        val rule = buildCategoryRuleEntity(description, categoryId, transactionType) ?: return
        dao.upsertCategoryRule(rule)
    }

    private fun buildCategoryRuleEntity(
        description: String,
        categoryId: String,
        transactionType: TransactionType,
        nowMillis: Long = System.currentTimeMillis()
    ): CategoryRuleEntity? {
        val cleanKeyword = description
            .lowercase(Locale.ROOT)
            .replace(digitsRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        if (cleanKeyword.length < 3 || cleanKeyword.length > 60) return null
        return CategoryRuleEntity(
            keyword = cleanKeyword,
            categoryId = categoryId,
            transactionType = transactionType,
            updatedAt = nowMillis
        )
    }

    companion object {
        private val digitsRegex = Regex("""\d+""")
        private val whitespaceRegex = Regex("""\s+""")
    }

    suspend fun deleteCategoryRule(keyword: String) {
        dao.deleteCategoryRule(keyword)
    }

    // --- User-Controlled Category Management ---

    suspend fun saveCategory(
        existingId: String? = null,
        name: String,
        type: TransactionType,
        iconName: String,
        colorHex: Long,
        isArchived: Boolean = false
    ): Result<CategoryEntity> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم التصنيف"))
        }
        val existing = existingId?.let { dao.getCategoryById(it) }
        val entity = CategoryEntity(
            id = existingId ?: "cat_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            type = type,
            iconName = iconName.ifBlank { "category" },
            colorHex = colorHex,
            isArchived = isArchived,
            isDefault = existing?.isDefault ?: false,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        dao.upsertCategory(entity)
        return Result.success(entity)
    }

    suspend fun setCategoryArchived(categoryId: String, archived: Boolean) {
        val existing = dao.getCategoryById(categoryId) ?: return
        dao.upsertCategory(existing.copy(isArchived = archived))
    }

    /**
     * Safely deletes a category while removing orphaned category budgets and learned rules.
     * ForeignKey.SET_NULL preserves all transaction history cleanly by setting their
     * categoryId to null (Uncategorized), never destroying financial records.
     */
    suspend fun deleteCategorySafely(categoryId: String): Int {
        return dao.deleteCategoryAndCleanupOrphans(categoryId)
    }

    // --- Budgets ---

    suspend fun saveBudget(
        yearMonth: String,
        categoryId: String?,
        limitMinorUnits: Long
    ): Result<BudgetEntity> {
        if (limitMinorUnits <= 0L) {
            return Result.failure(IllegalArgumentException("يرجى إدخال قيمة ميزانية أكبر من الصفر"))
        }
        val id = if (categoryId == null) {
            "${yearMonth}_OVERALL"
        } else {
            "${yearMonth}_$categoryId"
        }
        val budget = BudgetEntity(
            id = id,
            yearMonth = yearMonth,
            categoryId = categoryId,
            limitMinorUnits = limitMinorUnits,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertBudget(budget)
        return Result.success(budget)
    }

    suspend fun deleteBudget(budgetId: String) {
        dao.deleteBudgetById(budgetId)
    }

    // --- People & Debts (ليا وعليا) ---

    suspend fun savePerson(
        existingId: String? = null,
        name: String,
        phone: String = "",
        notes: String = "",
        isArchived: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonEntity> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم الشخص"))
        }
        val existing = existingId?.let { dao.getPersonById(it) }
        val entity = PersonEntity(
            id = existingId ?: UUID.randomUUID().toString(),
            name = cleanName,
            phone = phone.trim(),
            notes = notes.trim(),
            isArchived = isArchived,
            createdAt = existing?.createdAt ?: nowMillis,
            updatedAt = nowMillis
        )
        dao.upsertPerson(entity)
        return Result.success(entity)
    }

    suspend fun archivePerson(
        personId: String,
        archived: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<PersonEntity> {
        val existing = dao.getPersonById(personId)
            ?: return Result.failure(IllegalArgumentException("الشخص غير موجود"))
        val updated = existing.copy(isArchived = archived, updatedAt = nowMillis)
        dao.upsertPerson(updated)
        return Result.success(updated)
    }

    /**
     * Deletes a person and cascades deletion to all associated debt_entries via ForeignKey.CASCADE.
     */
    suspend fun deletePerson(personId: String): PersonEntity? {
        val existing = dao.getPersonById(personId)
        dao.deletePersonById(personId)
        return existing
    }

    suspend fun addDebtEntry(
        personId: String,
        kind: DebtKind,
        amountMinorUnits: Long,
        currencyCode: String? = null,
        entryDate: Long = System.currentTimeMillis(),
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueDate: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<DebtEntryEntity> {
        if (amountMinorUnits <= 0L) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من الصفر"))
        }
        val person = dao.getPersonById(personId)
            ?: return Result.failure(IllegalArgumentException("الشخص غير موجود"))
        val effectiveCurrency = currencyCode?.trim()?.takeIf { it.isNotEmpty() }
            ?: preferencesRepository.getSnapshot().currencyCode
        val normalizedWalletId = DefaultWallets.fromId(walletId).id

        val entry = DebtEntryEntity(
            id = UUID.randomUUID().toString(),
            personId = person.id,
            kind = kind,
            amountMinorUnits = amountMinorUnits,
            currencyCode = effectiveCurrency,
            entryDate = entryDate,
            walletId = normalizedWalletId,
            note = note.trim(),
            affectsBalance = affectsBalance,
            dueDate = dueDate,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
        dao.upsertDebtEntry(entry)
        return Result.success(entry)
    }

    suspend fun updateDebtEntry(
        entry: DebtEntryEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<DebtEntryEntity> {
        if (entry.amountMinorUnits <= 0L) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من الصفر"))
        }
        val existing = dao.getDebtEntryById(entry.id)
            ?: return Result.failure(IllegalArgumentException("سجل المديونية غير موجود"))
        dao.getPersonById(entry.personId)
            ?: return Result.failure(IllegalArgumentException("الشخص غير موجود"))

        val updated = entry.copy(
            currencyCode = entry.currencyCode.trim().ifEmpty { existing.currencyCode },
            walletId = DefaultWallets.fromId(entry.walletId).id,
            note = entry.note.trim(),
            createdAt = existing.createdAt,
            updatedAt = nowMillis
        )
        dao.upsertDebtEntry(updated)
        return Result.success(updated)
    }

    suspend fun updateDebtEntry(
        entryId: String,
        kind: DebtKind,
        amountMinorUnits: Long,
        currencyCode: String? = null,
        entryDate: Long,
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueDate: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<DebtEntryEntity> {
        if (amountMinorUnits <= 0L) {
            return Result.failure(IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من الصفر"))
        }
        val existing = dao.getDebtEntryById(entryId)
            ?: return Result.failure(IllegalArgumentException("سجل المديونية غير موجود"))
        dao.getPersonById(existing.personId)
            ?: return Result.failure(IllegalArgumentException("الشخص غير موجود"))

        val updated = existing.copy(
            kind = kind,
            amountMinorUnits = amountMinorUnits,
            currencyCode = currencyCode?.trim()?.takeIf { it.isNotEmpty() } ?: existing.currencyCode,
            entryDate = entryDate,
            walletId = DefaultWallets.fromId(walletId).id,
            note = note.trim(),
            affectsBalance = affectsBalance,
            dueDate = dueDate,
            updatedAt = nowMillis
        )
        dao.upsertDebtEntry(updated)
        return Result.success(updated)
    }

    suspend fun deleteDebtEntry(entryId: String): DebtEntryEntity? {
        val existing = dao.getDebtEntryById(entryId)
        dao.deleteDebtEntryById(entryId)
        return existing
    }

    /**
     * Inserts one balancing entry for the active/requested currency so the person's net balance
     * becomes 0: REPAID_TO_ME when net > 0 (they owed me), or I_REPAID when net < 0 (I owed them),
     * with note "تسوية".
     */
    suspend fun settlePerson(
        personId: String,
        currencyCode: String? = null,
        walletId: String = DefaultWallets.CASH,
        affectsBalance: Boolean = true,
        entryDate: Long = System.currentTimeMillis(),
        nowMillis: Long = System.currentTimeMillis()
    ): Result<DebtEntryEntity> {
        val person = dao.getPersonById(personId)
            ?: return Result.failure(IllegalArgumentException("الشخص غير موجود"))
        val targetCurrency = currencyCode?.trim()?.takeIf { it.isNotEmpty() }
            ?: preferencesRepository.getSnapshot().currencyCode
        val entries = dao.getDebtEntriesForPerson(person.id)
        val personBalance = FinancialCalculator.calculatePersonDebtBalance(
            person = person,
            entries = entries,
            activeCurrencyCode = targetCurrency
        )
        val net = personBalance.netMinorUnits
        if (net == 0L) {
            return Result.failure(IllegalStateException("الحساب مسوّى بالفعل ولا يوجد رصيد متبقٍ"))
        }

        val balancingKind = if (net > 0L) DebtKind.REPAID_TO_ME else DebtKind.I_REPAID
        val balancingAmount = kotlin.math.abs(net)

        val balancingEntry = DebtEntryEntity(
            id = UUID.randomUUID().toString(),
            personId = person.id,
            kind = balancingKind,
            amountMinorUnits = balancingAmount,
            currencyCode = targetCurrency,
            entryDate = entryDate,
            walletId = DefaultWallets.fromId(walletId).id,
            note = "تسوية",
            affectsBalance = affectsBalance,
            dueDate = null,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
        dao.upsertDebtEntry(balancingEntry)
        return Result.success(balancingEntry)
    }

    // --- AI Parsing & Provider Orchestration ---

    suspend fun parseMultiTransactionsWithAi(
        userText: String,
        todayIsoDate: String,
        useLocalParserOnly: Boolean = false
    ): Result<AiParseResult> {
        val prefs = preferencesRepository.getSnapshot()
        val activeCategories = dao.getActiveCategories()
        val learnedRules = dao.getAllCategoryRules()

        if (!prefs.aiEnabled) {
            return Result.failure(
                IllegalStateException("ميزة الذكاء الاصطناعي متوقفة حالياً من الإعدادات. يمكنك تفعيلها في أي وقت.")
            )
        }

        if (useLocalParserOnly) {
            val localRes = EgyptianArabicLocalParser.parseNaturalText(
                rawText = userText,
                todayIsoDate = todayIsoDate,
                defaultCurrency = prefs.currencyCode,
                eligibleCategories = activeCategories,
                learnedRules = learnedRules,
                refundAccountingMode = prefs.refundAccountingMode
            )
            return Result.success(localRes)
        }

        val keyId = when (prefs.selectedProvider) {
            AiProviderType.GEMINI -> SecureKeyStorage.KEY_GEMINI_API
            AiProviderType.OPENROUTER -> SecureKeyStorage.KEY_OPENROUTER_API
        }
        val configuredApiKey = preferencesRepository.secureKeyStorage.getApiKey(keyId).trim()
        val modelId = when (prefs.selectedProvider) {
            AiProviderType.GEMINI -> prefs.geminiModelId
            AiProviderType.OPENROUTER -> prefs.openRouterModelId
        }

        // If a custom test client override is injected, or if the user configured an API key, call the remote provider
        if (customAiClientOverride != null || configuredApiKey.isNotEmpty()) {
            val client = customAiClientOverride ?: RemoteAiProviderClient(
                providerType = prefs.selectedProvider,
                apiKeyProvider = { configuredApiKey },
                modelIdProvider = { modelId }
            )
            val providerLabel = when (prefs.selectedProvider) {
                AiProviderType.GEMINI -> "Google Gemini ($modelId)"
                AiProviderType.OPENROUTER -> "OpenRouter ($modelId)"
            }
            val rawJsonResult = client.requestStructuredTransactionsJson(
                userText = userText,
                todayIsoDate = todayIsoDate,
                defaultCurrency = prefs.currencyCode,
                eligibleCategories = activeCategories
            )
            return rawJsonResult.fold(
                onSuccess = { rawJson ->
                    EgyptianArabicLocalParser.validateAndMapAiJsonResponse(
                        rawJsonResponse = rawJson,
                        todayIsoDate = todayIsoDate,
                        defaultCurrency = prefs.currencyCode,
                        eligibleCategories = activeCategories,
                        learnedRules = learnedRules,
                        providerLabel = providerLabel,
                        refundAccountingMode = prefs.refundAccountingMode,
                        originalUserText = userText
                    )
                },
                onFailure = { err ->
                    Result.failure(err)
                }
            )
        }

        // When no remote API key is configured yet, use the deterministic local Egyptian Arabic parser
        val localResult = EgyptianArabicLocalParser.parseNaturalText(
            rawText = userText,
            todayIsoDate = todayIsoDate,
            defaultCurrency = prefs.currencyCode,
            eligibleCategories = activeCategories,
            learnedRules = learnedRules,
            refundAccountingMode = prefs.refundAccountingMode
        )
        return Result.success(localResult)
    }

    suspend fun generateSmartSummary(aggregatedFactsArabic: String): Result<String> {
        val prefs = preferencesRepository.getSnapshot()
        if (!prefs.aiEnabled || !prefs.aiSummaryEnabled) {
            return Result.failure(IllegalStateException("ميزة الملخص الذكي غير مفعلة في الإعدادات."))
        }
        val keyId = when (prefs.selectedProvider) {
            AiProviderType.GEMINI -> SecureKeyStorage.KEY_GEMINI_API
            AiProviderType.OPENROUTER -> SecureKeyStorage.KEY_OPENROUTER_API
        }
        val apiKey = preferencesRepository.secureKeyStorage.getApiKey(keyId).trim()
        val modelId = when (prefs.selectedProvider) {
            AiProviderType.GEMINI -> prefs.geminiModelId
            AiProviderType.OPENROUTER -> prefs.openRouterModelId
        }

        if (customAiClientOverride != null || apiKey.isNotEmpty()) {
            val client = customAiClientOverride ?: RemoteAiProviderClient(
                providerType = prefs.selectedProvider,
                apiKeyProvider = { apiKey },
                modelIdProvider = { modelId }
            )
            return client.requestSmartSummaryText(aggregatedFactsArabic)
        }

        return Result.success(
            "ملخص محلي محسوب من سجلاتك:\n$aggregatedFactsArabic\n(أضف مفتاح API في الإعدادات للحصول على صياغة تحليلية إضافية عبر الذكاء الاصطناعي)."
        )
    }

    suspend fun testProviderConnection(
        provider: AiProviderType,
        apiKey: String,
        modelId: String
    ): Result<String> {
        val client = customAiClientOverride ?: RemoteAiProviderClient(
            providerType = provider,
            apiKeyProvider = { apiKey.trim() },
            modelIdProvider = { modelId.trim() }
        )
        return client.testConnection()
    }

    // --- Backup & Restore ---

    suspend fun createBackupJson(): String {
        val prefs = preferencesRepository.getSnapshot()
        val categories = dao.getAllCategories()
        val transactions = dao.getAllTransactions()
        val budgets = dao.getAllBudgets()
        val rules = dao.getAllCategoryRules()
        val people = dao.getAllPeople()
        val debtEntries = dao.getAllDebtEntries()

        return BackupExportManager.createBackupJsonString(
            currencyCode = prefs.currencyCode,
            openingBalanceMinorUnits = prefs.openingBalanceMinorUnits,
            openingBalanceConfigured = prefs.openingBalanceConfigured,
            refundMode = prefs.refundAccountingMode,
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            categoryRules = rules,
            people = people,
            debtEntries = debtEntries
        )
    }

    suspend fun applyValidatedBackup(
        payload: BackupPayload,
        mode: RestoreMode
    ): Result<Unit> {
        return try {
            when (mode) {
                RestoreMode.REPLACE_ALL -> {
                    dao.replaceAllDataTransaction(
                        categories = payload.categories,
                        transactions = payload.transactions,
                        budgets = payload.budgets,
                        rules = payload.categoryRules,
                        people = payload.people,
                        debtEntries = payload.debtEntries
                    )
                    preferencesRepository.restoreBackupSettings(
                        currencyCode = payload.currencyCode,
                        openingBalanceMinorUnits = payload.openingBalanceMinorUnits,
                        openingBalanceConfigured = payload.openingBalanceConfigured,
                        refundMode = payload.refundAccountingMode
                    )
                }
                RestoreMode.MERGE_BY_ID -> {
                    val currentPrefs = preferencesRepository.getSnapshot()
                    dao.mergeBackupDataTransaction(
                        categories = payload.categories,
                        transactions = payload.transactions,
                        budgets = payload.budgets,
                        rules = payload.categoryRules,
                        people = payload.people,
                        debtEntries = payload.debtEntries
                    )
                    if (!currentPrefs.openingBalanceConfigured && payload.openingBalanceConfigured) {
                        preferencesRepository.setOpeningBalance(payload.openingBalanceMinorUnits)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("فشل استعادة النسخة الاحتياطية بأمان: ${e.message}"))
        }
    }

    suspend fun exportCsvString(): String {
        val categoriesMap = dao.getAllCategories().associateBy { it.id }
        val transactions = dao.getAllTransactions()
        return BackupExportManager.exportTransactionsToCsv(transactions, categoriesMap)
    }
}
