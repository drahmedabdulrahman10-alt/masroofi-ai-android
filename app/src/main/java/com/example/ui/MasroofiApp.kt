package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.TransactionType
import com.example.data.preferences.ThemePreference
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ManualTransactionDialog
import com.example.ui.screens.AiEntrySheetScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsAndCategoriesScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import com.example.ui.theme.MasroofiTheme
import com.example.ui.viewmodel.MasroofiUiState
import com.example.ui.viewmodel.MasroofiViewModel

enum class MasroofiDestination(
    val route: String,
    val arabicTitle: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(
        route = "home",
        arabicTitle = "الرئيسية",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home"
    ),
    TRANSACTIONS(
        route = "transactions",
        arabicTitle = "المعاملات",
        selectedIcon = MasroofiIcons.ReceiptLong,
        unselectedIcon = MasroofiIcons.ReceiptLongOutlined,
        testTag = "nav_tab_transactions"
    ),
    REPORTS(
        route = "reports",
        arabicTitle = "التقارير",
        selectedIcon = MasroofiIcons.BarChart,
        unselectedIcon = MasroofiIcons.BarChartOutlined,
        testTag = "nav_tab_reports"
    ),
    SETTINGS(
        route = "settings",
        arabicTitle = "الإعدادات",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}

@Composable
fun MasroofiApp(
    viewModel: MasroofiViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val themeState by viewModel.themeState.collectAsStateWithLifecycle()
    val effectiveThemePreference = themeState?.themePreference ?: uiState.preferences.themePreference
    val effectiveColorTheme = themeState?.colorTheme ?: uiState.preferences.colorTheme
    val systemDark = isSystemInDarkTheme()
    val isDark = when (effectiveThemePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    MasroofiTheme(
        darkTheme = isDark,
        colorTheme = effectiveColorTheme
    ) {
        if (!uiState.isLoaded) {
            // Ledger still loading (only after the splash safety cap): show a themed
            // placeholder instead of a misleading zero balance.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            MasroofiAppContent(viewModel = viewModel, uiState = uiState)
        }
    }
}

@Composable
private fun MasroofiAppContent(
    viewModel: MasroofiViewModel,
    uiState: MasroofiUiState
) {
    run {
        val financeColors = MasroofiFinanceTheme.colors

        var currentDestination by rememberSaveable { mutableStateOf(MasroofiDestination.HOME) }
        var showAiEntryScreen by rememberSaveable { mutableStateOf(false) }
        var showDebtsScreen by rememberSaveable { mutableStateOf(false) }
        var debtsInitialOpenAddPerson by rememberSaveable { mutableStateOf(false) }

        var showManualDialog by rememberSaveable { mutableStateOf(false) }
        var manualDialogInitialType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
        var editingTransactionId by rememberSaveable { mutableStateOf<String?>(null) }
        var pendingDeleteTransactionId by rememberSaveable { mutableStateOf<String?>(null) }

        val editingTransaction = remember(uiState.allTransactions, editingTransactionId) {
            editingTransactionId?.let { id -> uiState.allTransactions.firstOrNull { it.id == id } }
        }
        val transactionPendingDelete = remember(uiState.allTransactions, pendingDeleteTransactionId) {
            pendingDeleteTransactionId?.let { id -> uiState.allTransactions.firstOrNull { it.id == id } }
        }

        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(uiState.snackbarMessage, uiState.canUndoLastDelete) {
            val msg = uiState.snackbarMessage
            if (!msg.isNullOrBlank()) {
                val res = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = if (uiState.canUndoLastDelete) "تراجع" else null,
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed && uiState.canUndoLastDelete) {
                    viewModel.undoLastDelete()
                } else {
                    viewModel.clearSnackbar()
                }
            }
        }

        if (currentDestination != MasroofiDestination.HOME && !showAiEntryScreen && !showDebtsScreen) {
            BackHandler {
                currentDestination = MasroofiDestination.HOME
            }
        }

        if (showAiEntryScreen) {
            AiEntrySheetScreen(
                uiState = uiState,
                onClose = { showAiEntryScreen = false },
                onUpdateInputText = viewModel::updateAiInputText,
                onAppendSpeechText = viewModel::appendRecognizedSpeech,
                onAnalyzeInput = viewModel::analyzeAiInput,
                onUpdateDraft = viewModel::updateProposedDraft,
                onRemoveDraft = viewModel::removeProposedDraft,
                onCancelReview = viewModel::cancelAiReview,
                onSaveAllReviewed = {
                    viewModel.saveAllReviewedProposals(
                        onSavedSuccess = { showAiEntryScreen = false }
                    )
                }
            )
        } else if (showDebtsScreen) {
            DebtsScreen(
                uiState = uiState,
                initialOpenAddPerson = debtsInitialOpenAddPerson,
                snackbarHostState = snackbarHostState,
                onClose = {
                    showDebtsScreen = false
                    debtsInitialOpenAddPerson = false
                },
                onToggleHideBalances = viewModel::toggleHideBalances,
                onSavePerson = viewModel::savePerson,
                onArchivePerson = viewModel::archivePerson,
                onDeletePerson = viewModel::deletePerson,
                onAddDebtEntry = viewModel::addDebtEntry,
                onUpdateDebtEntry = viewModel::updateDebtEntry,
                onDeleteDebtEntry = viewModel::deleteDebtEntry,
                onSettlePerson = viewModel::settlePerson,
                onShowMessage = viewModel::showMessage
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpandedScreen = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!isExpandedScreen) {
                            MasroofiBottomBarWithCenterAi(
                                currentDestination = currentDestination,
                                onSelectDestination = { currentDestination = it },
                                onOpenAiEntry = { showAiEntryScreen = true }
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isExpandedScreen) {
                            NavigationRail(
                                modifier = Modifier.testTag("side_navigation_rail"),
                                header = {
                                    FloatingActionButton(
                                        onClick = { showAiEntryScreen = true },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = MasroofiIcons.AutoAwesome,
                                            contentDescription = "إدخال ذكي"
                                        )
                                    }
                                }
                            ) {
                                MasroofiDestination.entries.forEach { dest ->
                                    val selected = currentDestination == dest
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.arabicTitle
                                            )
                                        },
                                        label = { Text(dest.arabicTitle) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentDestination) {
                                MasroofiDestination.HOME -> {
                                    HomeScreen(
                                        uiState = uiState,
                                        onOpenManualEntry = { type ->
                                            editingTransactionId = null
                                            manualDialogInitialType = type
                                            showManualDialog = true
                                        },
                                        onOpenAiEntry = { showAiEntryScreen = true },
                                        onOpenReports = { currentDestination = MasroofiDestination.REPORTS },
                                        onOpenAllTransactions = { currentDestination = MasroofiDestination.TRANSACTIONS },
                                        onEditTransaction = { tx ->
                                            editingTransactionId = tx.id
                                            manualDialogInitialType = tx.type
                                            showManualDialog = true
                                        },
                                        onDeleteTransaction = { tx ->
                                            pendingDeleteTransactionId = tx.id
                                        },
                                        onSaveOpeningBalance = viewModel::saveOpeningBalance,
                                        onSaveMonthlyBudget = { amount ->
                                            viewModel.saveMonthlyBudget(
                                                yearMonth = uiState.selectedHomeYearMonth,
                                                categoryId = null,
                                                amountText = amount
                                            )
                                        },
                                        onChangeMonth = viewModel::setHomeYearMonth,
                                        onSelectWalletFilter = viewModel::setHomeWalletFilter,
                                        onToggleHideBalances = viewModel::toggleHideBalances,
                                        onOpenDebts = { openAddPerson ->
                                            debtsInitialOpenAddPerson = openAddPerson
                                            showDebtsScreen = true
                                        },
                                        onOpenSettings = {
                                            currentDestination = MasroofiDestination.SETTINGS
                                        },
                                        onDismissBackupBanner = viewModel::dismissBackupReminderBanner
                                    )
                                }

                                MasroofiDestination.TRANSACTIONS -> {
                                    TransactionsScreen(
                                        uiState = uiState,
                                        onUpdateFilter = viewModel::updateHistoryFilter,
                                        onClearFilters = viewModel::clearHistoryFilters,
                                        onOpenManualEntry = { type ->
                                            editingTransactionId = null
                                            manualDialogInitialType = type
                                            showManualDialog = true
                                        },
                                        onOpenAiEntry = { showAiEntryScreen = true },
                                        onEditTransaction = { tx ->
                                            editingTransactionId = tx.id
                                            manualDialogInitialType = tx.type
                                            showManualDialog = true
                                        },
                                        onDeleteTransaction = { tx ->
                                            pendingDeleteTransactionId = tx.id
                                        }
                                    )
                                }

                                MasroofiDestination.REPORTS -> {
                                    ReportsScreen(
                                        uiState = uiState,
                                        onSelectPeriodFilter = viewModel::setReportPeriodFilter,
                                        onSelectCategoryDrilldown = viewModel::selectReportCategoryDrilldown,
                                        onClearCategoryDrilldown = viewModel::clearReportCategoryDrilldown,
                                        onRequestSmartSummary = viewModel::generateSmartSummaryForCurrentReport,
                                        onEditTransaction = { tx ->
                                            editingTransactionId = tx.id
                                            manualDialogInitialType = tx.type
                                            showManualDialog = true
                                        },
                                        onDeleteTransaction = { tx ->
                                            pendingDeleteTransactionId = tx.id
                                        },
                                        onBuildPeriodReport = viewModel::buildCurrentPeriodReport,
                                        onExportPeriodCsv = viewModel::exportCurrentPeriodCsvString,
                                        onGetPeriodCsvFilename = viewModel::currentReportCsvFilename,
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                MasroofiDestination.SETTINGS -> {
                                    SettingsAndCategoriesScreen(
                                        uiState = uiState,
                                        onUpdateCurrency = viewModel::updateCurrency,
                                        onUpdateTheme = viewModel::updateThemePreference,
                                        onUpdateColorTheme = viewModel::updateColorTheme,
                                        onUpdateRefundMode = viewModel::updateRefundAccountingMode,
                                        onSaveMonthlyBudget = viewModel::saveMonthlyBudget,
                                        onDeleteBudget = viewModel::deleteBudget,
                                        onSaveCategory = viewModel::saveCategory,
                                        onToggleArchiveCategory = viewModel::toggleCategoryArchive,
                                        onDeleteCategory = viewModel::deleteCategory,
                                        onDeleteLearnedRule = viewModel::deleteLearnedCategoryRule,
                                        onSaveAiSettings = viewModel::saveAiSettings,
                                        onRemoveApiKey = viewModel::removeApiKey,
                                        onTestAiConnection = viewModel::testAiConnection,
                                        onCreateBackupJson = viewModel::createBackupJson,
                                        onManualBackupSuccess = viewModel::recordManualBackupSuccess,
                                        onSetAutoBackupFolder = viewModel::setAutoBackupFolder,
                                        onSetAutoBackupEnabled = viewModel::setAutoBackupEnabled,
                                        onSetAutoBackupFrequency = viewModel::setAutoBackupFrequency,
                                        onRunAutoBackupNow = viewModel::runAutoBackupNow,
                                        onValidateRestoreJson = viewModel::validateBackupFileContent,
                                        onDismissBackupPreview = viewModel::dismissBackupPreview,
                                        onConfirmRestoreBackup = viewModel::confirmRestoreBackup,
                                        onExportCsv = viewModel::exportCsvString,
                                        onShowMessage = viewModel::showMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showManualDialog) {
            ManualTransactionDialog(
                initialType = manualDialogInitialType,
                existingTransaction = editingTransaction,
                categories = uiState.categories,
                currencySymbol = uiState.preferences.currencySymbol,
                defaultRefundMode = uiState.preferences.refundAccountingMode,
                quickTemplates = uiState.quickTemplates,
                onDismiss = {
                    showManualDialog = false
                    editingTransactionId = null
                },
                onSave = { existingId, desc, amount, type, catId, isoDate, notes, isRefundOffset, walletId ->
                    viewModel.saveManualTransaction(
                        existingId = existingId,
                        description = desc,
                        amountText = amount,
                        type = type,
                        categoryId = catId,
                        isoDate = isoDate,
                        notes = notes,
                        isRefundOffset = isRefundOffset,
                        walletId = walletId,
                        onSuccess = {
                            showManualDialog = false
                            editingTransactionId = null
                        }
                    )
                }
            )
        }

        if (transactionPendingDelete != null) {
            ConfirmDeleteDialog(
                title = "حذف المعاملة",
                message = "هل أنت متأكد من حذف معاملة (${transactionPendingDelete.description})؟ يمكنك التراجع من الإشعار فور الحذف.",
                onConfirm = {
                    viewModel.deleteTransaction(transactionPendingDelete.id)
                    pendingDeleteTransactionId = null
                },
                onDismiss = { pendingDeleteTransactionId = null }
            )
        }
    }
}

@Composable
private fun MasroofiBottomBarWithCenterAi(
    currentDestination: MasroofiDestination,
    onSelectDestination: (MasroofiDestination) -> Unit,
    onOpenAiEntry: () -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_navigation_bar")
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavTabButton(
                    dest = MasroofiDestination.HOME,
                    selected = currentDestination == MasroofiDestination.HOME,
                    onClick = { onSelectDestination(MasroofiDestination.HOME) },
                    modifier = Modifier.weight(1f)
                )

                BottomNavTabButton(
                    dest = MasroofiDestination.TRANSACTIONS,
                    selected = currentDestination == MasroofiDestination.TRANSACTIONS,
                    onClick = { onSelectDestination(MasroofiDestination.TRANSACTIONS) },
                    modifier = Modifier.weight(1f)
                )

                // Prominent Thumb-Zone Center AI & Voice Action Button
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(56.dp)
                        .shadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(financeColors.fabStart, financeColors.fabEnd)
                            )
                        )
                        .clickable(role = Role.Button, onClick = onOpenAiEntry)
                        .testTag("bottom_nav_ai_fab"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = MasroofiIcons.AutoAwesome,
                            contentDescription = "إدخال ذكي بالصوت أو النص",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "ذكي",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                BottomNavTabButton(
                    dest = MasroofiDestination.REPORTS,
                    selected = currentDestination == MasroofiDestination.REPORTS,
                    onClick = { onSelectDestination(MasroofiDestination.REPORTS) },
                    modifier = Modifier.weight(1f)
                )

                BottomNavTabButton(
                    dest = MasroofiDestination.SETTINGS,
                    selected = currentDestination == MasroofiDestination.SETTINGS,
                    onClick = { onSelectDestination(MasroofiDestination.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BottomNavTabButton(
    dest: MasroofiDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(dest.testTag)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) activeColor.copy(alpha = 0.16f) else Color.Transparent
                )
                .padding(horizontal = 12.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                contentDescription = dest.arabicTitle,
                tint = if (selected) activeColor else inactiveColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = dest.arabicTitle,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeColor else inactiveColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
