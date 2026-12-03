package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.backup.AutoBackupManager
import com.example.data.local.CategoryEntity
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionType
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.AutoBackupFrequency
import com.example.data.preferences.SupportedCurrencies
import com.example.data.preferences.ThemePreference
import com.example.data.repository.RestoreMode
import com.example.domain.CurrencyChangeHelper
import com.example.domain.FinancialCalculator
import com.example.domain.MoneyUtils
import com.example.ui.theme.MasroofiIcons
import com.example.ui.viewmodel.MasroofiUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndCategoriesScreen(
    uiState: MasroofiUiState,
    onUpdateCurrency: (String) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdateColorTheme: (AppColorTheme) -> Unit = {},
    onUpdateRefundMode: (RefundAccountingMode) -> Unit = {},
    onSaveMonthlyBudget: (String, String?, String) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onSaveCategory: (String?, String, TransactionType, String, Long, Boolean) -> Unit,
    onToggleArchiveCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onDeleteLearnedRule: (String) -> Unit = {},
    onSaveAiSettings: (Boolean, AiProviderType, String, String, String, Boolean, Float, Boolean) -> Unit,
    onRemoveApiKey: (AiProviderType) -> Unit,
    onTestAiConnection: (AiProviderType, String, String) -> Unit,
    onCreateBackupJson: suspend () -> String,
    onManualBackupSuccess: () -> Unit = {},
    onSetAutoBackupFolder: (treeUri: String, folderName: String) -> Unit = { _, _ -> },
    onSetAutoBackupEnabled: (Boolean) -> Unit = {},
    onSetAutoBackupFrequency: (AutoBackupFrequency) -> Unit = {},
    onRunAutoBackupNow: () -> Unit = {},
    onValidateRestoreJson: (String) -> Unit,
    onDismissBackupPreview: () -> Unit,
    onConfirmRestoreBackup: (RestoreMode) -> Unit,
    onExportCsv: suspend () -> String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = uiState.preferences
    val currency = prefs.currencySymbol
    val categoriesMap = remember(uiState.categories) {
        uiState.categories.associateBy { it.id }
    }

    // AI Settings Local Form State (switches/provider persist immediately via UX-02!)
    var aiEnabled by rememberSaveable(prefs.aiEnabled) { mutableStateOf(prefs.aiEnabled) }
    var selectedProvider by rememberSaveable(prefs.selectedProvider) { mutableStateOf(prefs.selectedProvider) }
    var geminiModel by rememberSaveable(prefs.geminiModelId) { mutableStateOf(prefs.geminiModelId) }
    var openRouterModel by rememberSaveable(prefs.openRouterModelId) { mutableStateOf(prefs.openRouterModelId) }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var showApiKeyPlain by rememberSaveable { mutableStateOf(false) }
    var autoSaveEnabled by rememberSaveable(prefs.autoSaveEnabled) { mutableStateOf(prefs.autoSaveEnabled) }
    var autoSaveConfidence by rememberSaveable(prefs.autoSaveConfidenceThreshold) {
        mutableFloatStateOf(prefs.autoSaveConfidenceThreshold)
    }
    var aiSummaryEnabled by rememberSaveable(prefs.aiSummaryEnabled) { mutableStateOf(prefs.aiSummaryEnabled) }

    val persistAiConfigNow = {
        nextAiEnabled: Boolean,
        nextProvider: AiProviderType,
        nextAutoSave: Boolean,
        nextConfidence: Float,
        nextSummary: Boolean ->
        onSaveAiSettings(
            nextAiEnabled,
            nextProvider,
            geminiModel,
            openRouterModel,
            "",
            nextAutoSave,
            nextConfidence,
            nextSummary
        )
    }

    // Segmented Category Tab & Expand State
    var selectedCategoryTab by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var showAllCategoriesInTab by rememberSaveable { mutableStateOf(false) }

    // Category Modal State
    var editingCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCategoryModal by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteCategoryId by rememberSaveable { mutableStateOf<String?>(null) }

    val editingCategory = remember(uiState.categories, editingCategoryId) {
        editingCategoryId?.let { id -> uiState.categories.firstOrNull { it.id == id } }
    }
    val categoryToDelete = remember(uiState.categories, pendingDeleteCategoryId) {
        pendingDeleteCategoryId?.let { id -> uiState.categories.firstOrNull { it.id == id } }
    }

    var showCategoryBudgetModal by rememberSaveable { mutableStateOf(false) }
    var pendingCurrencyCode by rememberSaveable { mutableStateOf<String?>(null) }

    val categoryTotalsMap = remember(uiState.allTransactions, categoriesMap) {
        FinancialCalculator.calculateNetCategoryTotals(uiState.allTransactions, categoriesMap)
    }

    val expenseCategories = remember(uiState.categories) {
        uiState.categories.filter { it.type == TransactionType.EXPENSE }
    }
    val incomeCategories = remember(uiState.categories) {
        uiState.categories.filter { it.type == TransactionType.INCOME }
    }
    val currentTabCategories = if (selectedCategoryTab == TransactionType.EXPENSE) {
        expenseCategories
    } else {
        incomeCategories
    }
    val displayedCategories = if (showAllCategoriesInTab) {
        currentTabCategories
    } else {
        currentTabCategories.take(5)
    }

    val activeMonthCategoryBudgets = remember(uiState.allBudgets, uiState.selectedHomeYearMonth) {
        uiState.allBudgets.filter {
            it.yearMonth == uiState.selectedHomeYearMonth && it.categoryId != null
        }
    }

    // SAF Launchers for Backup & CSV Export
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = onCreateBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(StandardCharsets.UTF_8))
                        }
                    }
                    onManualBackupSuccess()
                    onShowMessage("تم حفظ النسخة الاحتياطية (JSON) بنجاح بدون أي مفاتيح API.")
                } catch (e: Exception) {
                    onShowMessage("فشل تصدير النسخة الاحتياطية: ${e.message}")
                }
            }
        }
    }

    val pickAutoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            }.onSuccess {
                val folderName = AutoBackupManager.resolveFolderDisplayName(context, uri)
                onSetAutoBackupFolder(uri.toString(), folderName)
            }.onFailure {
                onShowMessage("تعذر حفظ صلاحية الوصول للمجلد المختار. يرجى المحاولة مرة أخرى.")
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.use {
                            it.readText()
                        }.orEmpty()
                    }
                    onValidateRestoreJson(content)
                } catch (_: Exception) {
                    onShowMessage("تعذر قراءة ملف النسخة الاحتياطية.")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val csv = onExportCsv()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(StandardCharsets.UTF_8))
                        }
                    }
                    onShowMessage("تم تصدير المعاملات إلى ملف CSV بنجاح.")
                } catch (e: Exception) {
                    onShowMessage("فشل تصدير ملف CSV: ${e.message}")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "الإعدادات وإدارة البيانات",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "السمات اللونية الخمس، التصنيفات، الذكاء الاصطناعي، والنسخ الاحتياطي",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Visible 5-Theme Grid & Visual Appearance Section
        item {
            ThemesAndAppearanceSectionCard(
                prefs = prefs,
                onUpdateColorTheme = onUpdateColorTheme,
                onUpdateTheme = onUpdateTheme,
                onUpdateCurrency = { targetCode ->
                    if (!targetCode.equals(prefs.currencyCode, ignoreCase = true)) {
                        val affected = CurrencyChangeHelper.countAffectedEntriesForCurrency(
                            currentCurrencyCode = prefs.currencyCode,
                            targetCurrencyCode = targetCode,
                            transactions = uiState.allTransactions,
                            debtEntries = uiState.debtEntries
                        )
                        if (affected > 0) {
                            pendingCurrencyCode = targetCode
                        } else {
                            onUpdateCurrency(targetCode)
                        }
                    }
                },
                onUpdateRefundMode = onUpdateRefundMode
            )
        }

        // 2. Segmented Categories & Per-Category Budgets Section
        item {
            CategoriesManagementSectionCard(
                allCategoriesCount = uiState.categories.size,
                expenseCategoriesCount = expenseCategories.size,
                incomeCategoriesCount = incomeCategories.size,
                selectedCategoryTab = selectedCategoryTab,
                onSelectCategoryTab = { selectedCategoryTab = it },
                displayedCategories = displayedCategories,
                currentTabTotalCount = currentTabCategories.size,
                showAllCategoriesInTab = showAllCategoriesInTab,
                onToggleShowAll = { showAllCategoriesInTab = !showAllCategoriesInTab },
                categoryTotalsMap = categoryTotalsMap,
                categoriesMap = categoriesMap,
                currencySymbol = currency,
                hideBalances = prefs.hideBalances,
                selectedHomeYearMonth = uiState.selectedHomeYearMonth,
                activeMonthCategoryBudgets = activeMonthCategoryBudgets,
                categoryRules = uiState.categoryRules,
                onAddNewCategory = {
                    editingCategoryId = null
                    showCategoryModal = true
                },
                onEditCategory = { cat ->
                    editingCategoryId = cat.id
                    showCategoryModal = true
                },
                onToggleArchiveCategory = onToggleArchiveCategory,
                onRequestDeleteCategory = { cat -> pendingDeleteCategoryId = cat.id },
                onOpenCategoryBudgetModal = { showCategoryBudgetModal = true },
                onDeleteBudget = onDeleteBudget,
                onDeleteLearnedRule = onDeleteLearnedRule
            )
        }

        // 3. AI Provider Configuration Section
        item {
            AiProviderSettingsSectionCard(
                aiEnabled = aiEnabled,
                onAiEnabledChange = { next ->
                    aiEnabled = next
                    persistAiConfigNow(next, selectedProvider, autoSaveEnabled, autoSaveConfidence, aiSummaryEnabled)
                },
                selectedProvider = selectedProvider,
                onSelectedProviderChange = { next ->
                    selectedProvider = next
                    persistAiConfigNow(aiEnabled, next, autoSaveEnabled, autoSaveConfidence, aiSummaryEnabled)
                },
                geminiModel = geminiModel,
                onGeminiModelChange = { geminiModel = it },
                openRouterModel = openRouterModel,
                onOpenRouterModelChange = { openRouterModel = it },
                apiKeyInput = apiKeyInput,
                onApiKeyInputChange = { apiKeyInput = it },
                showApiKeyPlain = showApiKeyPlain,
                onToggleShowApiKeyPlain = { showApiKeyPlain = !showApiKeyPlain },
                autoSaveEnabled = autoSaveEnabled,
                onAutoSaveEnabledChange = { next ->
                    autoSaveEnabled = next
                    persistAiConfigNow(aiEnabled, selectedProvider, next, autoSaveConfidence, aiSummaryEnabled)
                },
                autoSaveConfidence = autoSaveConfidence,
                onAutoSaveConfidenceChange = { autoSaveConfidence = it },
                onAutoSaveConfidenceCommit = {
                    persistAiConfigNow(aiEnabled, selectedProvider, autoSaveEnabled, autoSaveConfidence, aiSummaryEnabled)
                },
                aiSummaryEnabled = aiSummaryEnabled,
                onAiSummaryEnabledChange = { next ->
                    aiSummaryEnabled = next
                    persistAiConfigNow(aiEnabled, selectedProvider, autoSaveEnabled, autoSaveConfidence, next)
                },
                maskedGeminiKey = uiState.maskedGeminiKey,
                maskedOpenRouterKey = uiState.maskedOpenRouterKey,
                hasGeminiKey = uiState.hasGeminiKey,
                hasOpenRouterKey = uiState.hasOpenRouterKey,
                isTestingConnection = uiState.isTestingConnection,
                connectionTestMessage = uiState.connectionTestMessage,
                connectionTestSuccess = uiState.connectionTestSuccess,
                onRemoveApiKey = onRemoveApiKey,
                onTestConnection = {
                    val model = if (selectedProvider == AiProviderType.GEMINI) geminiModel else openRouterModel
                    onTestAiConnection(selectedProvider, apiKeyInput, model)
                },
                onSaveSettingsAndKey = {
                    onSaveAiSettings(
                        aiEnabled,
                        selectedProvider,
                        geminiModel,
                        openRouterModel,
                        apiKeyInput,
                        autoSaveEnabled,
                        autoSaveConfidence,
                        aiSummaryEnabled
                    )
                    apiKeyInput = ""
                }
            )
        }

        // 4. Auto Backup Section
        item {
            AutoBackupSectionCard(
                prefs = prefs,
                isRunningAutoBackup = uiState.isRunningAutoBackup,
                onPickFolder = { pickAutoBackupFolderLauncher.launch(null) },
                onToggleEnabled = onSetAutoBackupEnabled,
                onSelectFrequency = onSetAutoBackupFrequency,
                onRunBackupNow = onRunAutoBackupNow
            )
        }

        // 5. Backup, Restore & CSV Export Section
        item {
            BackupAndExportSectionCard(
                onExportJsonBackup = {
                    createBackupLauncher.launch("masroofi_backup_${MoneyUtils.todayIsoDate()}.json")
                },
                onImportJsonBackup = {
                    openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onExportCsv = {
                    exportCsvLauncher.launch("masroofi_transactions_${MoneyUtils.todayIsoDate()}.csv")
                }
            )
        }
    }

    if (pendingCurrencyCode != null) {
        val targetCode = pendingCurrencyCode!!
        val targetCurrency = SupportedCurrencies.fromCode(targetCode)
        val currentCurrency = SupportedCurrencies.fromCode(prefs.currencyCode)
        val affectedCount = CurrencyChangeHelper.countAffectedEntriesForCurrency(
            currentCurrencyCode = prefs.currencyCode,
            targetCurrencyCode = targetCode,
            transactions = uiState.allTransactions,
            debtEntries = uiState.debtEntries
        )
        AlertDialog(
            onDismissRequest = { pendingCurrencyCode = null },
            title = { Text("تغيير العملة الافتراضية") },
            text = {
                Text(
                    "تغيير العملة لـ ${targetCurrency.arabicName} هيخفي $affectedCount معاملة مسجلة بـ ${currentCurrency.arabicName} من الرصيد والتقارير (مش هتتمسح، وهترجع لو رجعت للعملة دي). متأكد؟"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCurrency(targetCode)
                        pendingCurrencyCode = null
                    },
                    modifier = Modifier.testTag("confirm_currency_change_btn")
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCurrencyCode = null },
                    modifier = Modifier.testTag("cancel_currency_change_btn")
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showCategoryModal) {
        CategoryEditDialog(
            existingCategory = editingCategory,
            initialType = selectedCategoryTab,
            onDismiss = {
                showCategoryModal = false
                editingCategoryId = null
            },
            onSave = { id, name, type, icon, color, archived ->
                onSaveCategory(id, name, type, icon, color, archived)
                showCategoryModal = false
                editingCategoryId = null
            }
        )
    }

    if (categoryToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteCategoryId = null },
            title = { Text("تأكيد حذف التصنيف (${categoryToDelete.name})") },
            text = {
                Text(
                    "لن يتم حذف أي معاملة مالية سابقة؛ سيتم تحويل المعاملات المرتبطة به إلى (غير مصنف) للحفاظ على دقة سجلاتك."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(categoryToDelete.id)
                        pendingDeleteCategoryId = null
                    }
                ) {
                    Text("حذف بأمان")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCategoryId = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showCategoryBudgetModal) {
        val expenseCats = remember(uiState.categories) {
            uiState.categories.filter { !it.isArchived && it.type == TransactionType.EXPENSE }
        }
        var selectedCatId by rememberSaveable {
            mutableStateOf(expenseCats.firstOrNull()?.id)
        }
        var amountInput by rememberSaveable { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCategoryBudgetModal = false },
            title = { Text("تخصيص ميزانية لتصنيف (${uiState.selectedHomeYearMonth})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختر التصنيف:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        expenseCats.forEach { c ->
                            FilterChip(
                                selected = selectedCatId == c.id,
                                onClick = { selectedCatId = c.id },
                                label = { Text(c.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("حد الميزانية الشهرية ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (selectedCatId != null) {
                            onSaveMonthlyBudget(uiState.selectedHomeYearMonth, selectedCatId, amountInput)
                            showCategoryBudgetModal = false
                        }
                    }
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryBudgetModal = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    val backupPreview = uiState.pendingBackupPreview
    if (backupPreview != null && backupPreview.isValid) {
        AlertDialog(
            onDismissRequest = onDismissBackupPreview,
            title = { Text("معاينة استعادة النسخة الاحتياطية") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "تم التحقق من سلامة ملف النسخة الاحتياطية بنجاح:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("• عدد التصنيفات: ${backupPreview.categoriesCount}")
                    Text("• عدد المعاملات: ${backupPreview.transactionsCount}")
                    Text("• عدد الميزانيات: ${backupPreview.budgetsCount}")
                    Text("• العملة: ${backupPreview.currencyCode}")
                    HorizontalDivider()
                    Text(
                        text = "- (دمج): يضيف السجلات ويحدّث المتطابق منها دون مسح معاملاتك الأخرى.\n- (استبدال الكل): يستبدل السجلات الحالية بالكامل ببيانات النسخة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { onConfirmRestoreBackup(RestoreMode.REPLACE_ALL) },
                        modifier = Modifier.testTag("restore_replace_all_btn")
                    ) {
                        Text("استبدال الكل")
                    }
                    Button(
                        onClick = { onConfirmRestoreBackup(RestoreMode.MERGE_BY_ID) },
                        modifier = Modifier.testTag("restore_merge_btn")
                    ) {
                        Icon(imageVector = MasroofiIcons.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("دمج آمن")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissBackupPreview) {
                    Text("إلغاء")
                }
            }
        )
    }
}
