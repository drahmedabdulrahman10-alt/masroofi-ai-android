package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.AutoBackupManager
import com.example.data.backup.AutoBackupResult
import com.example.data.backup.BackupExportManager
import com.example.data.backup.BackupValidationPreview
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultWallets
import com.example.data.local.MasroofiDatabase
import com.example.data.local.PersonEntity
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppPreferencesState
import com.example.data.preferences.AutoBackupFrequency
import com.example.data.preferences.SecureKeyStorage
import com.example.data.preferences.ThemeCache
import com.example.data.preferences.ThemePreference
import com.example.data.repository.FinanceRepository
import com.example.data.repository.RestoreMode
import com.example.domain.CurrencyChangeHelper
import com.example.domain.DebtSummary
import com.example.domain.FinancialCalculator
import com.example.domain.FinancialSummary
import com.example.domain.MoneyUtils
import com.example.domain.SpendingPlan
import com.example.domain.SpendingPlanCalculator
import com.example.domain.SpendingPlanStatus
import com.example.domain.report.PeriodReport
import com.example.domain.report.PeriodReportBuilder
import com.example.domain.ai.AiParseResult
import com.example.domain.ai.AiServiceException
import com.example.domain.ai.ProposedTransactionDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class ReportPeriodFilter(val arabicLabel: String) {
    TODAY("اليوم"),
    CURRENT_WEEK("هذا الأسبوع"),
    CURRENT_MONTH("هذا الشهر"),
    PREVIOUS_MONTH("الشهر السابق"),
    CURRENT_YEAR("هذه السنة"),
    CUSTOM("فترة مخصصة")
}

data class TransactionHistoryFilter(
    val searchQuery: String = "",
    val selectedType: TransactionType? = null,
    val selectedCategoryId: String? = null,
    val selectedWalletId: String? = null,
    val minAmountText: String = "",
    val maxAmountText: String = "",
    val startIsoDate: String = "",
    val endIsoDate: String = ""
)

data class QuickTransactionTemplate(
    val description: String,
    val lastAmountMinorUnits: Long,
    val type: TransactionType,
    val categoryId: String?,
    val usageCount: Int
)

data class ThemeUiState(
    val themePreference: ThemePreference,
    val colorTheme: AppColorTheme
)

data class MasroofiUiState(
    val isLoaded: Boolean = false,
    val preferences: AppPreferencesState = AppPreferencesState(),
    val categories: List<CategoryEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val allBudgets: List<BudgetEntity> = emptyList(),
    val categoryRules: List<CategoryRuleEntity> = emptyList(),
    val people: List<PersonEntity> = emptyList(),
    val debtEntries: List<DebtEntryEntity> = emptyList(),
    val debtSummary: DebtSummary = DebtSummary(),
    val quickTemplates: List<QuickTransactionTemplate> = emptyList(),
    val selectedHomeYearMonth: String = MoneyUtils.currentYearMonth(),
    val selectedHomeWalletFilter: String = DefaultWallets.ALL,
    val spendingPlanStatus: SpendingPlanStatus? = null,
    val legacyOverallMonthBudgetMinorUnits: Long? = null,
    val homeSummary: FinancialSummary = FinancialCalculator.buildSummary(
        openingBalanceMinorUnits = 0L,
        openingBalanceConfigured = false,
        allTransactions = emptyList(),
        periodTransactions = emptyList(),
        previousPeriodTransactions = emptyList(),
        categories = emptyList(),
        monthBudgets = emptyList()
    ),
    val reportPeriodFilter: ReportPeriodFilter = ReportPeriodFilter.CURRENT_MONTH,
    val customReportStartIso: String = MoneyUtils.todayIsoDate(),
    val customReportEndIso: String = MoneyUtils.todayIsoDate(),
    val reportSummary: FinancialSummary = FinancialCalculator.buildSummary(
        openingBalanceMinorUnits = 0L,
        openingBalanceConfigured = false,
        allTransactions = emptyList(),
        periodTransactions = emptyList(),
        previousPeriodTransactions = emptyList(),
        categories = emptyList(),
        monthBudgets = emptyList()
    ),
    val selectedReportDrilldownCategoryId: String? = null,
    val reportPeriodTransactions: List<TransactionEntity> = emptyList(),
    val historyFilter: TransactionHistoryFilter = TransactionHistoryFilter(),
    val filteredHistoryTransactions: List<TransactionEntity> = emptyList(),
    // AI Entry State
    val aiInputText: String = "",
    val isAiParsing: Boolean = false,
    val aiParseResult: AiParseResult? = null,
    val aiErrorMessage: String? = null,
    val canFallbackToLocalParser: Boolean = false,
    // Smart Summary State
    val isGeneratingSmartSummary: Boolean = false,
    val smartSummaryResultText: String? = null,
    val smartSummaryError: String? = null,
    // Settings / API Keys
    val maskedGeminiKey: String = "غير مُعد",
    val maskedOpenRouterKey: String = "غير مُعد",
    val hasGeminiKey: Boolean = false,
    val hasOpenRouterKey: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    // Backup Preview
    val pendingBackupPreview: BackupValidationPreview? = null,
    val isRunningAutoBackup: Boolean = false,
    // Feedback Snackbar & Undo
    val snackbarMessage: String? = null,
    val canUndoLastDelete: Boolean = false
)

private data class AnalyticsFilterState(
    val selectedHomeYearMonth: String = MoneyUtils.currentYearMonth(),
    val selectedHomeWalletFilter: String = DefaultWallets.ALL,
    val spendingPlanStatus: SpendingPlanStatus? = null,
    val legacyOverallMonthBudgetMinorUnits: Long? = null,
    val reportPeriodFilter: ReportPeriodFilter = ReportPeriodFilter.CURRENT_MONTH,
    val customReportStartIso: String = MoneyUtils.todayIsoDate(),
    val customReportEndIso: String = MoneyUtils.todayIsoDate(),
    val historyFilter: TransactionHistoryFilter = TransactionHistoryFilter()
)

private data class TransientInteractiveState(
    val selectedReportDrilldownCategoryId: String? = null,
    val aiInputText: String = "",
    val isAiParsing: Boolean = false,
    val aiParseResult: AiParseResult? = null,
    val aiErrorMessage: String? = null,
    val canFallbackToLocalParser: Boolean = false,
    val isGeneratingSmartSummary: Boolean = false,
    val smartSummaryResultText: String? = null,
    val smartSummaryError: String? = null,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    val pendingBackupPreview: BackupValidationPreview? = null,
    val isRunningAutoBackup: Boolean = false,
    val snackbarMessage: String? = null,
    val canUndoLastDelete: Boolean = false
)

private data class KeyMetadataState(
    val maskedGeminiKey: String = "غير مُعد",
    val maskedOpenRouterKey: String = "غير مُعد",
    val hasGeminiKey: Boolean = false,
    val hasOpenRouterKey: Boolean = false
)

private data class RawLedgerInputs(
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val people: List<PersonEntity>,
    val debtEntries: List<DebtEntryEntity>
)

private data class ComputedLedgerBundle(
    val preferences: AppPreferencesState,
    val categories: List<CategoryEntity>,
    val allTransactions: List<TransactionEntity>,
    val allBudgets: List<BudgetEntity>,
    val people: List<PersonEntity>,
    val debtEntries: List<DebtEntryEntity>,
    val debtSummary: DebtSummary,
    val filterState: AnalyticsFilterState,
    val homeSummary: FinancialSummary,
    val spendingPlanStatus: SpendingPlanStatus?,
    val legacyOverallMonthBudgetMinorUnits: Long?,
    val reportSummary: FinancialSummary,
    val reportPeriodTransactions: List<TransactionEntity>,
    val filteredHistoryTransactions: List<TransactionEntity>,
    val quickTemplates: List<QuickTransactionTemplate>
)

class MasroofiViewModel(
    private val repository: FinanceRepository,
    private val themeCache: ThemeCache? = null,
    private val autoBackupManager: AutoBackupManager? = null
) : ViewModel() {

    companion object {
        const val DRILLDOWN_UNCATEGORIZED = "__UNCATEGORIZED__"
    }

    private val analyticsFilterState = MutableStateFlow(AnalyticsFilterState())
    private val transientState = MutableStateFlow(TransientInteractiveState())
    private val keyMetadataState = MutableStateFlow(KeyMetadataState())
    private val smartSummaryCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var lastDeletedTransaction: TransactionEntity? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaultCategoriesSeeded()
            smartSummaryCache.clear()
            refreshKeyMetadataAsync()
            autoBackupManager?.runIfDue(force = false)
        }
    }

    private suspend fun refreshKeyMetadataAsync() = withContext(Dispatchers.IO) {
        val secureStorage = repository.preferencesRepository.secureKeyStorage
        val geminiKey = secureStorage.getApiKey(SecureKeyStorage.KEY_GEMINI_API)
        val openRouterKey = secureStorage.getApiKey(SecureKeyStorage.KEY_OPENROUTER_API)
        keyMetadataState.value = KeyMetadataState(
            maskedGeminiKey = secureStorage.maskApiKey(geminiKey),
            maskedOpenRouterKey = secureStorage.maskApiKey(openRouterKey),
            hasGeminiKey = geminiKey.isNotBlank(),
            hasOpenRouterKey = openRouterKey.isNotBlank()
        )
    }

    // Seeded synchronously from ThemeCache so the first frame already uses the saved theme;
    // DataStore stays the source of truth and refreshes the cache whenever it changes.
    val themeState: StateFlow<ThemeUiState?> = repository.preferencesRepository.preferencesFlow
        .map { ThemeUiState(themePreference = it.themePreference, colorTheme = it.colorTheme) }
        .distinctUntilChanged()
        .onEach { themeCache?.write(it.themePreference, it.colorTheme) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = themeCache?.read()?.let { (pref, color) -> ThemeUiState(pref, color) }
        )

    private val coreLedgerInputsFlow = combine(
        repository.allCategoriesFlow,
        repository.allTransactionsFlow,
        repository.allBudgetsFlow,
        repository.allPeopleFlow,
        repository.allDebtEntriesFlow
    ) { categories, transactions, budgets, people, debtEntries ->
        RawLedgerInputs(
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            people = people,
            debtEntries = debtEntries
        )
    }

    /**
     * Heavy financial summaries, date range slices, history filters, debt summaries, and autocomplete
     * templates are computed off the Main Thread (Dispatchers.Default) and ONLY when ledger records or
     * analytics filters change — never on AI text keystrokes or transient UI interactions!
     */
    private val computedLedgerFlow = combine(
        repository.preferencesRepository.preferencesFlow,
        coreLedgerInputsFlow,
        analyticsFilterState
    ) { prefs, raw, filters ->
        val categories = raw.categories
        val transactions = raw.transactions
        val budgets = raw.budgets
        val people = raw.people
        val debtEntries = raw.debtEntries

        val homeYearMonth = filters.selectedHomeYearMonth
        val walletFilter = filters.selectedHomeWalletFilter
        val walletScopedTransactions = if (walletFilter == DefaultWallets.ALL) {
            transactions
        } else {
            transactions.filter { it.walletId.equals(walletFilter, ignoreCase = true) }
        }
        val walletScopedDebtEntries = if (walletFilter == DefaultWallets.ALL) {
            debtEntries
        } else {
            debtEntries.filter { it.walletId.equals(walletFilter, ignoreCase = true) }
        }
        val effectiveOpeningMinor = if (walletFilter == DefaultWallets.ALL) {
            prefs.openingBalanceMinorUnits
        } else {
            0L
        }

        val (homeStart, homeEnd) = MoneyUtils.monthDateRange(homeYearMonth)
        val prevHomeYearMonth = MoneyUtils.previousYearMonth(homeYearMonth)
        val (prevHomeStart, prevHomeEnd) = MoneyUtils.monthDateRange(prevHomeYearMonth)

        val homePeriodTxs = FinancialCalculator.filterByDateRange(walletScopedTransactions, homeStart, homeEnd)
        val prevHomePeriodTxs = FinancialCalculator.filterByDateRange(walletScopedTransactions, prevHomeStart, prevHomeEnd)
        val homeBudgets = budgets.filter { it.yearMonth == homeYearMonth }

        val homeSummary = FinancialCalculator.buildSummary(
            openingBalanceMinorUnits = effectiveOpeningMinor,
            openingBalanceConfigured = prefs.openingBalanceConfigured,
            allTransactions = walletScopedTransactions,
            periodTransactions = homePeriodTxs,
            previousPeriodTransactions = prevHomePeriodTxs,
            categories = categories,
            monthBudgets = homeBudgets,
            activeCurrencyCode = prefs.currencyCode,
            budgetTargetYearMonth = homeYearMonth,
            includeBudgets = walletFilter == DefaultWallets.ALL,
            debtEntries = walletScopedDebtEntries
        )

        val (reportStart, reportEnd, prevReportRange) = resolveReportPeriodBounds(
            filter = filters.reportPeriodFilter,
            customStartIso = filters.customReportStartIso,
            customEndIso = filters.customReportEndIso
        )
        val reportTxs = FinancialCalculator.filterByDateRange(transactions, reportStart, reportEnd)
        val prevReportTxs = if (prevReportRange != null) {
            FinancialCalculator.filterByDateRange(transactions, prevReportRange.first, prevReportRange.second)
        } else {
            emptyList()
        }

        // Only attach single-month budgets when the report period is a single month!
        val isSingleMonthReport = filters.reportPeriodFilter == ReportPeriodFilter.CURRENT_MONTH ||
            filters.reportPeriodFilter == ReportPeriodFilter.PREVIOUS_MONTH
        val reportYearMonth = MoneyUtils.yearMonthFromMillis(reportStart)
        val reportBudgets = if (isSingleMonthReport) {
            budgets.filter { it.yearMonth == reportYearMonth }
        } else {
            emptyList()
        }

        val reportSummary = FinancialCalculator.buildSummary(
            openingBalanceMinorUnits = prefs.openingBalanceMinorUnits,
            openingBalanceConfigured = prefs.openingBalanceConfigured,
            allTransactions = transactions,
            periodTransactions = reportTxs,
            previousPeriodTransactions = prevReportTxs,
            categories = categories,
            monthBudgets = reportBudgets,
            activeCurrencyCode = prefs.currencyCode,
            budgetTargetYearMonth = if (isSingleMonthReport) reportYearMonth else null,
            includeBudgets = isSingleMonthReport,
            debtEntries = debtEntries
        )

        val debtSummary = FinancialCalculator.buildDebtSummary(
            people = people,
            debtEntries = debtEntries,
            activeCurrencyCode = prefs.currencyCode
        )

        val today = LocalDate.now()
        val spendingPlanStatus = SpendingPlanCalculator.evaluate(
            plan = prefs.spendingPlan,
            transactions = transactions,
            activeCurrencyCode = prefs.currencyCode,
            today = today
        )
        val currentYm = MoneyUtils.currentYearMonth()
        val legacyOverallMonthBudgetMinorUnits = if (prefs.spendingPlan == null) {
            budgets.firstOrNull {
                it.yearMonth == currentYm && it.categoryId == null && it.limitMinorUnits > 0L
            }?.limitMinorUnits
        } else {
            null
        }

        val filteredHistory = applyHistoryFilters(transactions, filters.historyFilter)
        val templates = buildQuickTemplates(transactions, categories)

        ComputedLedgerBundle(
            preferences = prefs,
            categories = categories,
            allTransactions = transactions,
            allBudgets = budgets,
            people = people,
            debtEntries = debtEntries,
            debtSummary = debtSummary,
            filterState = filters,
            homeSummary = homeSummary,
            spendingPlanStatus = spendingPlanStatus,
            legacyOverallMonthBudgetMinorUnits = legacyOverallMonthBudgetMinorUnits,
            reportSummary = reportSummary,
            reportPeriodTransactions = reportTxs,
            filteredHistoryTransactions = filteredHistory,
            quickTemplates = templates
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<MasroofiUiState> = combine(
        computedLedgerFlow,
        repository.categoryRulesFlow,
        keyMetadataState,
        transientState
    ) { bundle, rules, keys, transient ->
        MasroofiUiState(
            isLoaded = true,
            preferences = bundle.preferences,
            categories = bundle.categories,
            allTransactions = bundle.allTransactions,
            allBudgets = bundle.allBudgets,
            categoryRules = rules,
            people = bundle.people,
            debtEntries = bundle.debtEntries,
            debtSummary = bundle.debtSummary,
            quickTemplates = bundle.quickTemplates,
            selectedHomeYearMonth = bundle.filterState.selectedHomeYearMonth,
            selectedHomeWalletFilter = bundle.filterState.selectedHomeWalletFilter,
            spendingPlanStatus = bundle.spendingPlanStatus,
            legacyOverallMonthBudgetMinorUnits = bundle.legacyOverallMonthBudgetMinorUnits,
            homeSummary = bundle.homeSummary,
            reportPeriodFilter = bundle.filterState.reportPeriodFilter,
            customReportStartIso = bundle.filterState.customReportStartIso,
            customReportEndIso = bundle.filterState.customReportEndIso,
            reportSummary = bundle.reportSummary,
            selectedReportDrilldownCategoryId = transient.selectedReportDrilldownCategoryId,
            reportPeriodTransactions = bundle.reportPeriodTransactions,
            historyFilter = bundle.filterState.historyFilter,
            filteredHistoryTransactions = bundle.filteredHistoryTransactions,
            aiInputText = transient.aiInputText,
            isAiParsing = transient.isAiParsing,
            aiParseResult = transient.aiParseResult,
            aiErrorMessage = transient.aiErrorMessage,
            canFallbackToLocalParser = transient.canFallbackToLocalParser,
            isGeneratingSmartSummary = transient.isGeneratingSmartSummary,
            smartSummaryResultText = transient.smartSummaryResultText,
            smartSummaryError = transient.smartSummaryError,
            maskedGeminiKey = keys.maskedGeminiKey,
            maskedOpenRouterKey = keys.maskedOpenRouterKey,
            hasGeminiKey = keys.hasGeminiKey,
            hasOpenRouterKey = keys.hasOpenRouterKey,
            isTestingConnection = transient.isTestingConnection,
            connectionTestMessage = transient.connectionTestMessage,
            connectionTestSuccess = transient.connectionTestSuccess,
            pendingBackupPreview = transient.pendingBackupPreview,
            isRunningAutoBackup = transient.isRunningAutoBackup,
            snackbarMessage = transient.snackbarMessage,
            canUndoLastDelete = transient.canUndoLastDelete
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MasroofiUiState()
    )

    init {
        viewModelScope.launch {
            computedLedgerFlow
                .map { it.spendingPlanStatus }
                .distinctUntilChanged()
                .collect { planStatus ->
                    if (planStatus != null && planStatus.wasRolledOver) {
                        repository.preferencesRepository.setSpendingPlan(planStatus.effectivePlan)
                    }
                }
        }
    }

    // --- Snackbar, Undo & UI Feedback ---

    fun clearSnackbar() {
        transientState.update { it.copy(snackbarMessage = null, canUndoLastDelete = false) }
    }

    fun showMessage(msg: String) {
        if (msg.isNotBlank()) {
            transientState.update { it.copy(snackbarMessage = msg, canUndoLastDelete = false) }
        }
    }

    private fun showSnackbar(msg: String, allowUndo: Boolean = false) {
        transientState.update { it.copy(snackbarMessage = msg, canUndoLastDelete = allowUndo) }
    }

    // --- Manual Transaction Entry, Edit, Delete & Undo ---

    fun saveManualTransaction(
        existingId: String? = null,
        description: String,
        amountText: String,
        type: TransactionType,
        categoryId: String?,
        isoDate: String,
        notes: String,
        isRefundOffset: Boolean = false,
        walletId: String = DefaultWallets.CASH,
        onSuccess: () -> Unit = {}
    ) {
        val minorUnits = MoneyUtils.parseAmountToMinorUnits(amountText)
        if (minorUnits == null || minorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        val dateMillis = MoneyUtils.isoDateToEpochMillis(isoDate)
        if (dateMillis == null) {
            showSnackbar("تاريخ غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
            return
        }
        if (description.isBlank()) {
            showSnackbar("يرجى إدخال وصف المعاملة")
            return
        }

        viewModelScope.launch {
            val currencyCode = uiState.value.preferences.currencyCode
            val result = repository.saveManualTransaction(
                existingId = existingId,
                description = description,
                amountMinorUnits = minorUnits,
                currencyCode = currencyCode,
                type = type,
                categoryId = categoryId,
                transactionDate = dateMillis,
                notes = notes,
                isRefundOffset = isRefundOffset,
                walletId = walletId
            )
            result.fold(
                onSuccess = {
                    showSnackbar(if (existingId != null) "تم تحديث المعاملة بنجاح" else "تم حفظ المعاملة بنجاح")
                    onSuccess()
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر حفظ المعاملة")
                }
            )
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val deleted = repository.deleteTransaction(transactionId)
            lastDeletedTransaction = deleted
            showSnackbar("تم حذف المعاملة", allowUndo = deleted != null)
        }
    }

    fun undoLastDelete() {
        val toRestore = lastDeletedTransaction ?: return
        lastDeletedTransaction = null
        viewModelScope.launch {
            repository.restoreTransactionEntity(toRestore)
            showSnackbar("تم استرجاع المعاملة (${toRestore.description})")
        }
    }

    // --- AI Multi-Transaction Entry & Speech-to-Text ---

    fun updateAiInputText(text: String) {
        transientState.update {
            it.copy(aiInputText = text, aiErrorMessage = null, canFallbackToLocalParser = false)
        }
    }

    fun appendRecognizedSpeech(spokenText: String) {
        if (spokenText.isBlank()) return
        transientState.update { state ->
            val combined = if (state.aiInputText.isBlank()) {
                spokenText.trim()
            } else {
                "${state.aiInputText.trim()} ${spokenText.trim()}"
            }
            state.copy(aiInputText = combined, aiErrorMessage = null, canFallbackToLocalParser = false)
        }
    }

    fun analyzeAiInput(useLocalParserOnly: Boolean = false) {
        val currentText = transientState.value.aiInputText.trim()
        if (currentText.isEmpty()) {
            transientState.update {
                it.copy(
                    aiErrorMessage = "يرجى كتابة أو إملاء معاملة واحدة على الأقل قبل التحليل.",
                    canFallbackToLocalParser = false
                )
            }
            return
        }

        transientState.update {
            it.copy(
                isAiParsing = true,
                aiErrorMessage = null,
                aiParseResult = null,
                canFallbackToLocalParser = false
            )
        }

        viewModelScope.launch {
            val todayIso = MoneyUtils.todayIsoDate()
            val parseRes = repository.parseMultiTransactionsWithAi(
                userText = currentText,
                todayIsoDate = todayIso,
                useLocalParserOnly = useLocalParserOnly
            )

            parseRes.fold(
                onSuccess = { result ->
                    val prefs = uiState.value.preferences
                    val canAutoSave = prefs.autoSaveEnabled &&
                        result.proposals.isNotEmpty() &&
                        !result.needsClarification &&
                        result.proposals.all { draft ->
                            draft.isValidToSave &&
                                !draft.isAmbiguous &&
                                draft.categoryId != null &&
                                draft.confidence >= prefs.autoSaveConfidenceThreshold
                        }

                    if (canAutoSave) {
                        val batchRes = repository.saveReviewedBatchTransactions(
                            batchOperationId = result.batchOperationId,
                            drafts = result.proposals
                        )
                        batchRes.fold(
                            onSuccess = { count ->
                                transientState.update {
                                    it.copy(
                                        isAiParsing = false,
                                        aiInputText = "",
                                        aiParseResult = null,
                                        aiErrorMessage = null,
                                        canFallbackToLocalParser = false,
                                        snackbarMessage = "تم الحفظ التلقائي لـ $count معاملات بنجاح"
                                    )
                                }
                            },
                            onFailure = { err ->
                                transientState.update {
                                    it.copy(
                                        isAiParsing = false,
                                        aiParseResult = result,
                                        aiErrorMessage = err.message,
                                        canFallbackToLocalParser = false
                                    )
                                }
                            }
                        )
                    } else {
                        transientState.update {
                            it.copy(
                                isAiParsing = false,
                                aiParseResult = result,
                                aiErrorMessage = result.errorMessage,
                                canFallbackToLocalParser = false
                            )
                        }
                    }
                },
                onFailure = { err ->
                    val msg = (err as? AiServiceException)?.arabicMessage
                        ?: err.message
                        ?: "حدث خطأ أثناء تحليل المعاملات."
                    val offerLocalFallback = !useLocalParserOnly && (
                        err is AiServiceException.NetworkFailure ||
                            err is AiServiceException.RateLimited ||
                            err is AiServiceException.ServerFailure
                        )
                    transientState.update {
                        it.copy(
                            isAiParsing = false,
                            aiErrorMessage = msg,
                            canFallbackToLocalParser = offerLocalFallback
                        )
                    }
                }
            )
        }
    }

    fun updateProposedDraft(updatedDraft: ProposedTransactionDraft) {
        val currentResult = transientState.value.aiParseResult ?: return
        val recalculatedMinor = MoneyUtils.parseAmountToMinorUnits(updatedDraft.amountText)
        val hasValidDate = MoneyUtils.isoDateToEpochMillis(updatedDraft.isoDate) != null
        val isNowAmbiguous = recalculatedMinor == null ||
            recalculatedMinor <= 0L ||
            updatedDraft.description.isBlank() ||
            updatedDraft.categoryId == null ||
            !hasValidDate

        val ambiguityReason = when {
            updatedDraft.description.isBlank() -> "الوصف مطلوب"
            recalculatedMinor == null || recalculatedMinor <= 0L -> "يرجى إدخال مبلغ صحيح أكبر من الصفر"
            !hasValidDate -> "التاريخ غير صالح (YYYY-MM-DD)"
            updatedDraft.categoryId == null -> "يرجى اختيار تصنيف للمعاملة"
            else -> null
        }

        val normalizedDraft = updatedDraft.copy(
            amountMinorUnits = recalculatedMinor,
            isAmbiguous = isNowAmbiguous,
            ambiguityReason = ambiguityReason
        )

        val updatedList = currentResult.proposals.map {
            if (it.draftId == normalizedDraft.draftId) normalizedDraft else it
        }
        transientState.update {
            it.copy(
                aiParseResult = currentResult.copy(
                    proposals = updatedList,
                    needsClarification = updatedList.any { d -> d.isAmbiguous }
                )
            )
        }
    }

    fun removeProposedDraft(draftId: String) {
        val currentResult = transientState.value.aiParseResult ?: return
        val remaining = currentResult.proposals.filterNot { it.draftId == draftId }
        transientState.update {
            it.copy(
                aiParseResult = if (remaining.isEmpty()) {
                    null
                } else {
                    currentResult.copy(
                        proposals = remaining,
                        needsClarification = remaining.any { d -> d.isAmbiguous }
                    )
                }
            )
        }
    }

    fun cancelAiReview() {
        transientState.update {
            it.copy(aiParseResult = null, aiErrorMessage = null, canFallbackToLocalParser = false)
        }
    }

    fun saveAllReviewedProposals(onSavedSuccess: () -> Unit = {}) {
        val currentResult = transientState.value.aiParseResult ?: return
        val invalidDraft = currentResult.proposals.firstOrNull { !it.isValidToSave }
        if (invalidDraft != null) {
            showSnackbar("يرجى استكمال المبلغ والوصف والتاريخ لجميع المعاملات المقترحة قبل الحفظ.")
            return
        }

        viewModelScope.launch {
            val saveRes = repository.saveReviewedBatchTransactions(
                batchOperationId = currentResult.batchOperationId,
                drafts = currentResult.proposals
            )
            saveRes.fold(
                onSuccess = { count ->
                    transientState.update {
                        it.copy(
                            aiInputText = "",
                            aiParseResult = null,
                            aiErrorMessage = null,
                            canFallbackToLocalParser = false,
                            snackbarMessage = "تم حفظ $count معاملات بنجاح",
                            canUndoLastDelete = false
                        )
                    }
                    onSavedSuccess()
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر حفظ الدفعة")
                }
            )
        }
    }

    // --- Categories & Learned Rules Management ---

    fun saveCategory(
        existingId: String? = null,
        name: String,
        type: TransactionType,
        iconName: String,
        colorHex: Long,
        isArchived: Boolean = false
    ) {
        viewModelScope.launch {
            val res = repository.saveCategory(
                existingId = existingId,
                name = name,
                type = type,
                iconName = iconName,
                colorHex = colorHex,
                isArchived = isArchived
            )
            res.fold(
                onSuccess = {
                    showSnackbar(if (existingId != null) "تم تحديث التصنيف" else "تمت إضافة التصنيف")
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر حفظ التصنيف")
                }
            )
        }
    }

    fun toggleCategoryArchive(category: CategoryEntity) {
        viewModelScope.launch {
            repository.setCategoryArchived(category.id, !category.isArchived)
            showSnackbar(if (!category.isArchived) "تمت أرشفة التصنيف" else "تمت استعادة التصنيف")
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            val affected = repository.deleteCategorySafely(categoryId)
            val msg = if (affected > 0) {
                "تم حذف التصنيف وتحويل $affected معاملات مرتبطة إلى (غير مصنف) للحفاظ على سجلاتك."
            } else {
                "تم حذف التصنيف بنجاح."
            }
            showSnackbar(msg)
        }
    }

    fun deleteLearnedCategoryRule(keyword: String) {
        viewModelScope.launch {
            repository.deleteCategoryRule(keyword)
            showSnackbar("تم حذف قاعدة التصنيف التلقائية ($keyword)")
        }
    }

    // --- Budgets & Opening Balance ---

    fun saveOpeningBalance(amountText: String) {
        val minor = MoneyUtils.parseSignedAmountToMinorUnits(amountText)
        if (minor == null) {
            showSnackbar("يرجى إدخال رصيد افتتاحي صالح")
            return
        }
        viewModelScope.launch {
            repository.preferencesRepository.setOpeningBalance(minor)
            showSnackbar("تم تحديث الرصيد الافتتاحي")
        }
    }

    fun saveMonthlyBudget(
        yearMonth: String,
        categoryId: String?,
        amountText: String
    ) {
        val minor = MoneyUtils.parseAmountToMinorUnits(amountText)
        if (minor == null || minor <= 0L) {
            showSnackbar("يرجى إدخال مبلغ ميزانية صحيح أكبر من الصفر")
            return
        }
        viewModelScope.launch {
            repository.saveBudget(yearMonth, categoryId, minor)
            showSnackbar("تم حفظ الميزانية الشهرية")
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            showSnackbar("تم حذف الميزانية")
        }
    }

    // --- Spending Plan (خطة الصرف) ---

    fun saveSpendingPlan(
        amountText: String,
        startIsoDate: String,
        endIsoDate: String,
        autoRenew: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val minor = MoneyUtils.parseAmountToMinorUnits(amountText)
        if (minor == null || minor <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        val startDate = SpendingPlanCalculator.parseIsoDateOrNull(startIsoDate)
        val endDate = SpendingPlanCalculator.parseIsoDateOrNull(endIsoDate)
        if (startDate == null || endDate == null) {
            showSnackbar("تاريخ غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
            return
        }
        if (endDate.isBefore(startDate)) {
            showSnackbar("تاريخ النهاية لازم يكون نفس تاريخ البداية أو بعده")
            return
        }
        viewModelScope.launch {
            val existingCreatedAt = uiState.value.preferences.spendingPlan?.createdAt
                ?.takeIf { it > 0L } ?: System.currentTimeMillis()
            repository.preferencesRepository.setSpendingPlan(
                SpendingPlan(
                    amountMinorUnits = minor,
                    startIsoDate = startDate.toString(),
                    endIsoDate = endDate.toString(),
                    autoRenew = autoRenew,
                    createdAt = existingCreatedAt
                )
            )
            showSnackbar("تم حفظ خطة الصرف")
            onSuccess()
        }
    }

    fun clearSpendingPlan() {
        viewModelScope.launch {
            repository.preferencesRepository.clearSpendingPlan()
            showSnackbar("تم إنهاء خطة الصرف")
        }
    }

    // --- People & Debts (ليا وعليا) ---

    fun savePerson(
        existingId: String? = null,
        name: String,
        phone: String = "",
        notes: String = "",
        isArchived: Boolean = false,
        onSuccess: (PersonEntity) -> Unit = {}
    ) {
        if (name.isBlank()) {
            showSnackbar("يرجى إدخال اسم الشخص")
            return
        }
        viewModelScope.launch {
            val res = repository.savePerson(
                existingId = existingId,
                name = name,
                phone = phone,
                notes = notes,
                isArchived = isArchived
            )
            res.fold(
                onSuccess = { person ->
                    showSnackbar(if (existingId != null) "تم تحديث بيانات الشخص بنجاح" else "تمت إضافة الشخص بنجاح")
                    onSuccess(person)
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر حفظ بيانات الشخص")
                }
            )
        }
    }

    fun archivePerson(personId: String, archived: Boolean = true) {
        viewModelScope.launch {
            val res = repository.archivePerson(personId, archived)
            res.fold(
                onSuccess = {
                    showSnackbar(if (archived) "تمت أرشفة الحساب" else "تمت استعادة الحساب")
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر تحديث حالة الحساب")
                }
            )
        }
    }

    fun deletePerson(personId: String) {
        viewModelScope.launch {
            val deleted = repository.deletePerson(personId)
            if (deleted != null) {
                showSnackbar("تم حذف (${deleted.name}) وجميع السجلات المرتبطة به")
            } else {
                showSnackbar("تعذر العثور على الشخص")
            }
        }
    }

    fun addDebtEntry(
        personId: String,
        kind: DebtKind,
        amountMinorUnits: Long,
        entryDate: Long = System.currentTimeMillis(),
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueDate: Long? = null,
        currencyCode: String? = null,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        if (amountMinorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        viewModelScope.launch {
            val effectiveCurrency = currencyCode ?: uiState.value.preferences.currencyCode
            val res = repository.addDebtEntry(
                personId = personId,
                kind = kind,
                amountMinorUnits = amountMinorUnits,
                currencyCode = effectiveCurrency,
                entryDate = entryDate,
                walletId = walletId,
                note = note,
                affectsBalance = affectsBalance,
                dueDate = dueDate
            )
            res.fold(
                onSuccess = { entry ->
                    showSnackbar("تم حفظ سجل (${kind.arabicLabel}) بنجاح")
                    onSuccess(entry)
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر حفظ سجل المديونية")
                }
            )
        }
    }

    fun addDebtEntry(
        personId: String,
        kind: DebtKind,
        amountText: String,
        isoDate: String = MoneyUtils.todayIsoDate(),
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueIsoDate: String? = null,
        currencyCode: String? = null,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        val minorUnits = MoneyUtils.parseAmountToMinorUnits(amountText)
        if (minorUnits == null || minorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        val entryDateMillis = MoneyUtils.isoDateToEpochMillis(isoDate)
        if (entryDateMillis == null) {
            showSnackbar("تاريخ غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
            return
        }
        val dueDateMillis = if (!dueIsoDate.isNullOrBlank()) {
            MoneyUtils.isoDateToEpochMillis(dueIsoDate) ?: run {
                showSnackbar("تاريخ الاستحقاق غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
                return
            }
        } else {
            null
        }
        addDebtEntry(
            personId = personId,
            kind = kind,
            amountMinorUnits = minorUnits,
            entryDate = entryDateMillis,
            walletId = walletId,
            note = note,
            affectsBalance = affectsBalance,
            dueDate = dueDateMillis,
            currencyCode = currencyCode,
            onSuccess = onSuccess
        )
    }

    fun updateDebtEntry(
        entry: DebtEntryEntity,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        if (entry.amountMinorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        viewModelScope.launch {
            val res = repository.updateDebtEntry(entry)
            res.fold(
                onSuccess = { updated ->
                    showSnackbar("تم تحديث سجل المديونية بنجاح")
                    onSuccess(updated)
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر تحديث سجل المديونية")
                }
            )
        }
    }

    fun updateDebtEntry(
        entryId: String,
        kind: DebtKind,
        amountMinorUnits: Long,
        entryDate: Long,
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueDate: Long? = null,
        currencyCode: String? = null,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        if (amountMinorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        viewModelScope.launch {
            val res = repository.updateDebtEntry(
                entryId = entryId,
                kind = kind,
                amountMinorUnits = amountMinorUnits,
                currencyCode = currencyCode,
                entryDate = entryDate,
                walletId = walletId,
                note = note,
                affectsBalance = affectsBalance,
                dueDate = dueDate
            )
            res.fold(
                onSuccess = { updated ->
                    showSnackbar("تم تحديث سجل المديونية بنجاح")
                    onSuccess(updated)
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر تحديث سجل المديونية")
                }
            )
        }
    }

    fun updateDebtEntry(
        entryId: String,
        kind: DebtKind,
        amountText: String,
        isoDate: String,
        walletId: String = DefaultWallets.CASH,
        note: String = "",
        affectsBalance: Boolean = true,
        dueIsoDate: String? = null,
        currencyCode: String? = null,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        val minorUnits = MoneyUtils.parseAmountToMinorUnits(amountText)
        if (minorUnits == null || minorUnits <= 0L) {
            showSnackbar("يرجى إدخال مبلغ صحيح أكبر من الصفر")
            return
        }
        val entryDateMillis = MoneyUtils.isoDateToEpochMillis(isoDate)
        if (entryDateMillis == null) {
            showSnackbar("تاريخ غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
            return
        }
        val dueDateMillis = if (!dueIsoDate.isNullOrBlank()) {
            MoneyUtils.isoDateToEpochMillis(dueIsoDate) ?: run {
                showSnackbar("تاريخ الاستحقاق غير صالح، يرجى استخدام الصيغة YYYY-MM-DD")
                return
            }
        } else {
            null
        }
        updateDebtEntry(
            entryId = entryId,
            kind = kind,
            amountMinorUnits = minorUnits,
            entryDate = entryDateMillis,
            walletId = walletId,
            note = note,
            affectsBalance = affectsBalance,
            dueDate = dueDateMillis,
            currencyCode = currencyCode,
            onSuccess = onSuccess
        )
    }

    fun deleteDebtEntry(entryId: String) {
        viewModelScope.launch {
            val deleted = repository.deleteDebtEntry(entryId)
            if (deleted != null) {
                showSnackbar("تم حذف سجل المديونية")
            } else {
                showSnackbar("تعذر العثور على سجل المديونية")
            }
        }
    }

    fun settlePerson(
        personId: String,
        walletId: String = DefaultWallets.CASH,
        affectsBalance: Boolean = true,
        currencyCode: String? = null,
        onSuccess: (DebtEntryEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val effectiveCurrency = currencyCode ?: uiState.value.preferences.currencyCode
            val res = repository.settlePerson(
                personId = personId,
                currencyCode = effectiveCurrency,
                walletId = walletId,
                affectsBalance = affectsBalance
            )
            res.fold(
                onSuccess = { entry ->
                    showSnackbar("تمت تسوية الحساب بنجاح")
                    onSuccess(entry)
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "تعذر تسوية الحساب")
                }
            )
        }
    }

    // --- Filters & Navigation State ---

    fun setHomeYearMonth(yearMonth: String) {
        analyticsFilterState.update { it.copy(selectedHomeYearMonth = yearMonth) }
    }

    fun setHomeWalletFilter(walletId: String) {
        analyticsFilterState.update { it.copy(selectedHomeWalletFilter = walletId) }
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            val next = !uiState.value.preferences.hideBalances
            repository.preferencesRepository.setHideBalances(next)
        }
    }

    fun updateColorTheme(colorTheme: AppColorTheme) {
        viewModelScope.launch {
            repository.preferencesRepository.setColorTheme(colorTheme)
            showSnackbar("تم تفعيل سمة (${colorTheme.arabicName})")
        }
    }

    fun setReportPeriodFilter(
        filter: ReportPeriodFilter,
        customStartIso: String = analyticsFilterState.value.customReportStartIso,
        customEndIso: String = analyticsFilterState.value.customReportEndIso
    ) {
        analyticsFilterState.update {
            it.copy(
                reportPeriodFilter = filter,
                customReportStartIso = customStartIso,
                customReportEndIso = customEndIso
            )
        }
        transientState.update {
            it.copy(
                selectedReportDrilldownCategoryId = null,
                smartSummaryResultText = null,
                smartSummaryError = null
            )
        }
    }

    fun selectReportCategoryDrilldown(categoryIdOrUncategorized: String?) {
        transientState.update {
            val normalizedTarget = categoryIdOrUncategorized ?: DRILLDOWN_UNCATEGORIZED
            val next = if (it.selectedReportDrilldownCategoryId == normalizedTarget) {
                null
            } else {
                normalizedTarget
            }
            it.copy(selectedReportDrilldownCategoryId = next)
        }
    }

    fun clearReportCategoryDrilldown() {
        transientState.update { it.copy(selectedReportDrilldownCategoryId = null) }
    }

    fun updateHistoryFilter(filter: TransactionHistoryFilter) {
        analyticsFilterState.update { it.copy(historyFilter = filter) }
    }

    fun clearHistoryFilters() {
        analyticsFilterState.update { it.copy(historyFilter = TransactionHistoryFilter()) }
    }

    // --- Smart Financial Summary ---

    fun generateSmartSummaryForCurrentReport() {
        val summary = uiState.value.reportSummary
        val currency = uiState.value.preferences.currencySymbol
        val periodLabel = uiState.value.reportPeriodFilter.arabicLabel

        val topCategoriesText = if (summary.expenseByCategory.isEmpty()) {
            "لا توجد مصروفات مسجلة في هذه الفترة."
        } else {
            summary.expenseByCategory.take(3).joinToString("، ") { item ->
                "${item.categoryName}: ${MoneyUtils.formatMinorUnits(item.totalMinorUnits, currency)} (${String.format(Locale.US, "%.1f", item.percentageOfTotal)}%)"
            }
        }

        val facts = """
            الفترة: $periodLabel
            إجمالي الدخل: ${MoneyUtils.formatMinorUnits(summary.periodIncomeMinor, currency)}
            إجمالي المصروفات: ${MoneyUtils.formatMinorUnits(summary.periodExpenseMinor, currency)}
            صافي التدفق النقدي: ${MoneyUtils.formatMinorUnits(summary.periodNetCashFlowMinor, currency, showPlusSign = true)}
            أعلى تصنيفات الإنفاق: $topCategoriesText
        """.trimIndent()

        val prefs = uiState.value.preferences
        val cacheKey = "${prefs.selectedProvider.name}|${prefs.geminiModelId}|${prefs.openRouterModelId}|$facts"
        val cachedSummary = smartSummaryCache[cacheKey]
        if (cachedSummary != null) {
            transientState.update {
                it.copy(
                    isGeneratingSmartSummary = false,
                    smartSummaryError = null,
                    smartSummaryResultText = cachedSummary
                )
            }
            return
        }

        transientState.update {
            it.copy(
                isGeneratingSmartSummary = true,
                smartSummaryError = null,
                smartSummaryResultText = null
            )
        }

        viewModelScope.launch {
            val res = repository.generateSmartSummary(facts)
            res.fold(
                onSuccess = { text ->
                    smartSummaryCache[cacheKey] = text
                    transientState.update {
                        it.copy(isGeneratingSmartSummary = false, smartSummaryResultText = text)
                    }
                },
                onFailure = { err ->
                    val msg = (err as? AiServiceException)?.arabicMessage
                        ?: err.message
                        ?: "تعذر إنشاء الملخص الذكي"
                    transientState.update {
                        it.copy(isGeneratingSmartSummary = false, smartSummaryError = msg)
                    }
                }
            )
        }
    }

    // --- Settings & AI Provider Credentials ---

    fun updateCurrency(currencyCode: String) {
        viewModelScope.launch {
            repository.preferencesRepository.setCurrency(currencyCode)
            showSnackbar("تم تغيير العملة إلى $currencyCode")
        }
    }

    fun updateThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            repository.preferencesRepository.setThemePreference(theme)
        }
    }

    fun updateRefundAccountingMode(mode: RefundAccountingMode) {
        viewModelScope.launch {
            repository.preferencesRepository.setRefundAccountingMode(mode)
            showSnackbar("تم تحديث طريقة حساب الاسترداد")
        }
    }

    fun saveAiSettings(
        aiEnabled: Boolean,
        provider: AiProviderType,
        geminiModelId: String,
        openRouterModelId: String,
        newApiKeyInput: String,
        autoSaveEnabled: Boolean,
        autoSaveConfidence: Float,
        aiSummaryEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.preferencesRepository.setAiConfiguration(
                aiEnabled = aiEnabled,
                provider = provider,
                geminiModelId = geminiModelId,
                openRouterModelId = openRouterModelId,
                autoSaveEnabled = autoSaveEnabled,
                autoSaveConfidence = autoSaveConfidence,
                aiSummaryEnabled = aiSummaryEnabled
            )
            var keySaveSucceeded = true
            if (newApiKeyInput.isNotBlank()) {
                val keyId = when (provider) {
                    AiProviderType.GEMINI -> SecureKeyStorage.KEY_GEMINI_API
                    AiProviderType.OPENROUTER -> SecureKeyStorage.KEY_OPENROUTER_API
                }
                keySaveSucceeded = withContext(Dispatchers.IO) {
                    repository.preferencesRepository.secureKeyStorage.saveApiKey(keyId, newApiKeyInput.trim())
                }
            }
            smartSummaryCache.clear()
            refreshKeyMetadataAsync()
            showSnackbar(
                if (keySaveSucceeded) {
                    "تم حفظ إعدادات الذكاء الاصطناعي بنجاح"
                } else {
                    "تم حفظ الإعدادات ولكن تعذر تشفير مفتاح API في مخزن الحماية للجهاز"
                }
            )
        }
    }

    fun removeApiKey(provider: AiProviderType) {
        viewModelScope.launch {
            val keyId = when (provider) {
                AiProviderType.GEMINI -> SecureKeyStorage.KEY_GEMINI_API
                AiProviderType.OPENROUTER -> SecureKeyStorage.KEY_OPENROUTER_API
            }
            withContext(Dispatchers.IO) {
                repository.preferencesRepository.secureKeyStorage.removeApiKey(keyId)
            }
            smartSummaryCache.clear()
            refreshKeyMetadataAsync()
            transientState.update {
                it.copy(
                    connectionTestMessage = null,
                    connectionTestSuccess = null,
                    snackbarMessage = "تم حذف مفتاح API المحفوظ",
                    canUndoLastDelete = false
                )
            }
        }
    }

    fun testAiConnection(
        provider: AiProviderType,
        candidateKeyInput: String,
        modelIdInput: String
    ) {
        transientState.update {
            it.copy(
                isTestingConnection = true,
                connectionTestMessage = null,
                connectionTestSuccess = null
            )
        }

        viewModelScope.launch {
            val storedKeyId = when (provider) {
                AiProviderType.GEMINI -> SecureKeyStorage.KEY_GEMINI_API
                AiProviderType.OPENROUTER -> SecureKeyStorage.KEY_OPENROUTER_API
            }
            val effectiveKey = candidateKeyInput.trim().ifEmpty {
                withContext(Dispatchers.IO) {
                    repository.preferencesRepository.secureKeyStorage.getApiKey(storedKeyId)
                }
            }
            val res = repository.testProviderConnection(
                provider = provider,
                apiKey = effectiveKey,
                modelId = modelIdInput
            )
            res.fold(
                onSuccess = { msg ->
                    transientState.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionTestMessage = msg,
                            connectionTestSuccess = true
                        )
                    }
                },
                onFailure = { err ->
                    val msg = (err as? AiServiceException)?.arabicMessage
                        ?: err.message
                        ?: "فشل الاتصال بالمزود"
                    transientState.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionTestMessage = msg,
                            connectionTestSuccess = false
                        )
                    }
                }
            )
        }
    }

    // --- Encapsulated Backup & CSV Export ---

    suspend fun createBackupJson(): String = repository.createBackupJson()

    fun recordManualBackupSuccess() {
        viewModelScope.launch {
            repository.preferencesRepository.recordManualBackupSuccess(System.currentTimeMillis())
        }
    }

    fun setAutoBackupFolder(treeUri: String, folderName: String) {
        viewModelScope.launch {
            repository.preferencesRepository.setAutoBackupFolder(treeUri, folderName)
            showSnackbar("تم تفعيل النسخ الاحتياطي التلقائي في مجلد: $folderName")
            autoBackupManager?.runIfDue(force = false)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesRepository.setAutoBackupEnabled(enabled)
            showSnackbar(
                if (enabled) "تم تفعيل النسخ الاحتياطي التلقائي"
                else "تم إيقاف النسخ الاحتياطي التلقائي"
            )
        }
    }

    fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        viewModelScope.launch {
            repository.preferencesRepository.setAutoBackupFrequency(frequency)
            showSnackbar("تم ضبط تكرار النسخ التلقائي: ${frequency.arabicLabel}")
        }
    }

    fun runAutoBackupNow() {
        val manager = autoBackupManager ?: return
        if (transientState.value.isRunningAutoBackup) return
        transientState.update { it.copy(isRunningAutoBackup = true) }
        viewModelScope.launch {
            val result = manager.runIfDue(force = true)
            transientState.update { it.copy(isRunningAutoBackup = false) }
            when (result) {
                is AutoBackupResult.Success -> {
                    showSnackbar("تم حفظ النسخة الاحتياطية التلقائية (${result.fileName}) بنجاح")
                }
                is AutoBackupResult.Error -> {
                    showSnackbar(result.arabicMessage)
                }
                AutoBackupResult.Skipped -> {
                    showSnackbar("لم يتم تنفيذ النسخ الاحتياطي التلقائي")
                }
            }
        }
    }

    fun dismissBackupReminderBanner() {
        viewModelScope.launch {
            repository.preferencesRepository.dismissBackupBannerUntil(
                System.currentTimeMillis() + CurrencyChangeHelper.BACKUP_BANNER_DISMISS_MILLIS
            )
        }
    }

    suspend fun exportCsvString(): String = repository.exportCsvString()

    suspend fun buildCurrentPeriodReport(): PeriodReport = withContext(Dispatchers.Default) {
        val state = uiState.value
        val (reportStart, reportEnd, _) = resolveReportPeriodBounds(
            filter = state.reportPeriodFilter,
            customStartIso = state.customReportStartIso,
            customEndIso = state.customReportEndIso
        )
        PeriodReportBuilder.build(
            periodStartMillis = reportStart,
            periodEndMillis = reportEnd,
            periodLabel = state.reportPeriodFilter.arabicLabel,
            allTransactions = state.allTransactions,
            categories = state.categories,
            openingBalanceMinorUnits = state.preferences.openingBalanceMinorUnits,
            currencyCode = state.preferences.currencyCode,
            currencySymbol = state.preferences.currencySymbol,
            refundAccountingMode = state.preferences.refundAccountingMode,
            debtEntries = state.debtEntries,
            people = state.people
        )
    }

    suspend fun exportCurrentPeriodCsvString(): String = withContext(Dispatchers.Default) {
        val report = buildCurrentPeriodReport()
        val categoriesMap = uiState.value.categories.associateBy { it.id }
        BackupExportManager.exportTransactionsToCsv(report.periodTransactions, categoriesMap)
    }

    fun currentReportCsvFilename(): String {
        val state = uiState.value
        val (reportStart, reportEnd, _) = resolveReportPeriodBounds(
            filter = state.reportPeriodFilter,
            customStartIso = state.customReportStartIso,
            customEndIso = state.customReportEndIso
        )
        val startIso = MoneyUtils.epochMillisToIsoDate(reportStart)
        val endIso = MoneyUtils.epochMillisToIsoDate(reportEnd)
        return "masroofi_report_${startIso}_${endIso}.csv"
    }

    fun validateBackupFileContent(rawJson: String) {
        val preview = BackupExportManager.validateAndPreviewBackupJson(rawJson)
        if (!preview.isValid) {
            showSnackbar(preview.errorMessage ?: "ملف النسخة الاحتياطية غير صالح")
        }
        transientState.update { it.copy(pendingBackupPreview = preview) }
    }

    fun dismissBackupPreview() {
        transientState.update { it.copy(pendingBackupPreview = null) }
    }

    fun confirmRestoreBackup(mode: RestoreMode) {
        val preview = transientState.value.pendingBackupPreview
        val payload = preview?.payload
        if (preview == null || !preview.isValid || payload == null) {
            showSnackbar("لا توجد نسخة احتياطية صالحة للاستعادة")
            return
        }
        viewModelScope.launch {
            val res = repository.applyValidatedBackup(payload, mode)
            res.fold(
                onSuccess = {
                    transientState.update {
                        it.copy(
                            pendingBackupPreview = null,
                            snackbarMessage = "تمت استعادة النسخة الاحتياطية بنجاح (${payload.transactions.size} معاملة)",
                            canUndoLastDelete = false
                        )
                    }
                },
                onFailure = { err ->
                    showSnackbar(err.message ?: "فشل استعادة النسخة الاحتياطية")
                }
            )
        }
    }

    private fun buildQuickTemplates(
        allTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>
    ): List<QuickTransactionTemplate> {
        if (allTransactions.isEmpty()) return emptyList()
        val activeCatIds = categories.filter { !it.isArchived }.map { it.id }.toSet()
        return allTransactions
            .groupBy { "${it.type.name}|${it.description.trim().lowercase(Locale.ROOT)}" }
            .values
            .mapNotNull { group ->
                val latest = group.firstOrNull() ?: return@mapNotNull null
                if (latest.description.isBlank()) return@mapNotNull null
                QuickTransactionTemplate(
                    description = latest.description,
                    lastAmountMinorUnits = latest.amountMinorUnits,
                    type = latest.type,
                    categoryId = latest.categoryId?.takeIf { activeCatIds.contains(it) },
                    usageCount = group.size
                )
            }
            .sortedWith(compareByDescending<QuickTransactionTemplate> { it.usageCount }.thenBy { it.description })
            .take(8)
    }

    private fun applyHistoryFilters(
        allTransactions: List<TransactionEntity>,
        filter: TransactionHistoryFilter
    ): List<TransactionEntity> {
        val query = filter.searchQuery.trim().lowercase(Locale.ROOT)
        val minMinor = MoneyUtils.parseAmountToMinorUnits(filter.minAmountText)
        val maxMinor = MoneyUtils.parseAmountToMinorUnits(filter.maxAmountText)
        val startMillis = MoneyUtils.isoDateToEpochMillis(filter.startIsoDate)?.let {
            MoneyUtils.startOfDayMillis(it)
        }
        val endMillis = MoneyUtils.isoDateToEpochMillis(filter.endIsoDate)?.let {
            MoneyUtils.endOfDayMillis(it)
        }

        return allTransactions.filter { tx ->
            val matchesQuery = query.isEmpty() ||
                tx.description.lowercase(Locale.ROOT).contains(query) ||
                tx.notes.lowercase(Locale.ROOT).contains(query)
            val matchesType = filter.selectedType == null || tx.type == filter.selectedType
            val matchesCat = when (filter.selectedCategoryId) {
                null -> true
                "UNCATEGORIZED" -> tx.categoryId == null
                else -> tx.categoryId == filter.selectedCategoryId
            }
            val matchesWallet = filter.selectedWalletId == null ||
                tx.walletId.equals(filter.selectedWalletId, ignoreCase = true)
            val matchesMin = minMinor == null || tx.amountMinorUnits >= minMinor
            val matchesMax = maxMinor == null || tx.amountMinorUnits <= maxMinor
            val matchesStart = startMillis == null || tx.transactionDate >= startMillis
            val matchesEnd = endMillis == null || tx.transactionDate <= endMillis

            matchesQuery && matchesType && matchesCat && matchesWallet && matchesMin && matchesMax && matchesStart && matchesEnd
        }
    }

    private fun resolveReportPeriodBounds(
        filter: ReportPeriodFilter,
        customStartIso: String,
        customEndIso: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Triple<Long, Long, Pair<Long, Long>?> {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when (filter) {
            ReportPeriodFilter.TODAY -> {
                val start = MoneyUtils.startOfDayMillis(nowMillis, zone)
                val end = MoneyUtils.endOfDayMillis(nowMillis, zone)
                val yesterdayMillis = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val prevStart = MoneyUtils.startOfDayMillis(yesterdayMillis, zone)
                val prevEnd = MoneyUtils.endOfDayMillis(yesterdayMillis, zone)
                Triple(start, end, prevStart to prevEnd)
            }
            ReportPeriodFilter.CURRENT_WEEK -> {
                val end = MoneyUtils.endOfDayMillis(nowMillis, zone)
                val startDayMillis = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
                val start = MoneyUtils.startOfDayMillis(startDayMillis, zone)
                val prevStartMillis = today.minusDays(13).atStartOfDay(zone).toInstant().toEpochMilli()
                val prevEndMillis = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
                Triple(start, end, MoneyUtils.startOfDayMillis(prevStartMillis, zone) to MoneyUtils.endOfDayMillis(prevEndMillis, zone))
            }
            ReportPeriodFilter.CURRENT_MONTH -> {
                val ym = MoneyUtils.currentYearMonth(nowMillis)
                val (start, end) = MoneyUtils.monthDateRange(ym, zone)
                val prevYm = MoneyUtils.previousYearMonth(ym)
                val prevRange = MoneyUtils.monthDateRange(prevYm, zone)
                Triple(start, end, prevRange)
            }
            ReportPeriodFilter.PREVIOUS_MONTH -> {
                val currentYm = MoneyUtils.currentYearMonth(nowMillis)
                val prevYm = MoneyUtils.previousYearMonth(currentYm)
                val (start, end) = MoneyUtils.monthDateRange(prevYm, zone)
                val twoMonthsAgoYm = MoneyUtils.previousYearMonth(prevYm)
                val twoMonthsAgoRange = MoneyUtils.monthDateRange(twoMonthsAgoYm, zone)
                Triple(start, end, twoMonthsAgoRange)
            }
            ReportPeriodFilter.CURRENT_YEAR -> {
                val year = today.year
                val (start, _) = MoneyUtils.monthDateRange("$year-01", zone)
                val (_, end) = MoneyUtils.monthDateRange("$year-12", zone)
                val prevYear = year - 1
                val (prevStart, _) = MoneyUtils.monthDateRange("$prevYear-01", zone)
                val (_, prevEnd) = MoneyUtils.monthDateRange("$prevYear-12", zone)
                Triple(start, end, prevStart to prevEnd)
            }
            ReportPeriodFilter.CUSTOM -> {
                val start = MoneyUtils.isoDateToEpochMillis(customStartIso, zone)
                    ?.let { MoneyUtils.startOfDayMillis(it, zone) }
                    ?: MoneyUtils.startOfDayMillis(nowMillis, zone)
                val end = MoneyUtils.isoDateToEpochMillis(customEndIso, zone)
                    ?.let { MoneyUtils.endOfDayMillis(it, zone) }
                    ?: MoneyUtils.endOfDayMillis(nowMillis, zone)
                val safeEnd = if (end >= start) end else MoneyUtils.endOfDayMillis(start, zone)
                Triple(start, safeEnd, null)
            }
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val db = MasroofiDatabase.getInstance(context)
            val prefsRepo = AppPreferencesRepository(context.applicationContext)
            val repository = FinanceRepository(db.dao(), prefsRepo)
            val autoBackupManager = AutoBackupManager(context.applicationContext, repository, prefsRepo)
            return MasroofiViewModel(
                repository = repository,
                themeCache = ThemeCache(context.applicationContext),
                autoBackupManager = autoBackupManager
            ) as T
        }
    }
}
