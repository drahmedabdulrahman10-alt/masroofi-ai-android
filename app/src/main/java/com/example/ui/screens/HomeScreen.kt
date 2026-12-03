package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DefaultWallets
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CurrencyChangeHelper
import com.example.domain.MoneyUtils
import com.example.domain.SpendingPlanCalculator
import com.example.domain.SpendingPlanHealthStatus
import com.example.ui.components.CategoryDonutAndBarsChart
import com.example.ui.components.IsoDateSelectorField
import com.example.ui.components.TransactionItemCard
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import com.example.ui.viewmodel.MasroofiUiState
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun HomeScreen(
    uiState: MasroofiUiState,
    onOpenManualEntry: (TransactionType) -> Unit,
    onOpenAiEntry: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onSaveOpeningBalance: (String) -> Unit,
    onSaveSpendingPlan: (amountText: String, startIsoDate: String, endIsoDate: String, autoRenew: Boolean, onSuccess: () -> Unit) -> Unit,
    onClearSpendingPlan: () -> Unit,
    onChangeMonth: (String) -> Unit,
    onSelectWalletFilter: (String) -> Unit = {},
    onToggleHideBalances: () -> Unit = {},
    onOpenDebts: (openAddPerson: Boolean) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDismissBackupBanner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val financeColors = MasroofiFinanceTheme.colors
    val summary = uiState.homeSummary
    val currency = uiState.preferences.currencySymbol
    val hideBalances = uiState.preferences.hideBalances
    val activeWallet = uiState.selectedHomeWalletFilter
    val categoriesMap = remember(uiState.categories) {
        uiState.categories.associateBy { it.id }
    }

    val displayedRecentTransactions = remember(uiState.allTransactions, activeWallet) {
        val base = if (activeWallet == DefaultWallets.ALL) {
            uiState.allTransactions
        } else {
            uiState.allTransactions.filter { it.walletId.equals(activeWallet, ignoreCase = true) }
        }
        base.take(8)
    }

    val showBackupReminderBanner = remember(uiState.allTransactions.size, uiState.preferences) {
        CurrencyChangeHelper.shouldShowBackupReminderBanner(
            transactionCount = uiState.allTransactions.size,
            prefs = uiState.preferences
        )
    }

    var showOpeningBalanceDialog by rememberSaveable { mutableStateOf(false) }
    var showPlanDialog by rememberSaveable { mutableStateOf(false) }
    var showCalculatorDialog by rememberSaveable { mutableStateOf(false) }
    var planPrefillAmount by rememberSaveable { mutableStateOf("") }
    var planPrefillStartIso by rememberSaveable { mutableStateOf(MoneyUtils.todayIsoDate()) }
    var planPrefillEndIso by rememberSaveable {
        val today = LocalDate.now()
        mutableStateOf(today.plusMonths(1).minusDays(1).toString())
    }
    var planPrefillAutoRenew by rememberSaveable { mutableStateOf(false) }
    var planDialogSessionKey by rememberSaveable { mutableStateOf(0) }

    fun openSpendingPlanDialog(
        amount: String = "",
        startIso: String = MoneyUtils.todayIsoDate(),
        endIso: String = run {
            val base = SpendingPlanCalculator.parseIsoDateOrNull(startIso) ?: LocalDate.now()
            base.plusMonths(1).minusDays(1).toString()
        },
        autoRenew: Boolean = false
    ) {
        planPrefillAmount = amount
        planPrefillStartIso = startIso
        planPrefillEndIso = endIso
        planPrefillAutoRenew = autoRenew
        planDialogSessionKey++
        showPlanDialog = true
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header + Compact Month Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مصروفي الذكي",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "دفترك المالي الشخصي والمحلي",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                onChangeMonth(MoneyUtils.previousYearMonth(uiState.selectedHomeYearMonth))
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "الشهر السابق"
                            )
                        }
                        Text(
                            text = uiState.selectedHomeYearMonth,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        IconButton(
                            onClick = {
                                onChangeMonth(MoneyUtils.nextYearMonth(uiState.selectedHomeYearMonth))
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "الشهر التالي"
                            )
                        }
                    }
                }
            }
        }

        // 2. Multi-Wallet Filter Pills Strip
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = activeWallet == DefaultWallets.ALL,
                        onClick = { onSelectWalletFilter(DefaultWallets.ALL) },
                        label = { Text("كل المحافظ") }
                    )
                }
                items(DefaultWallets.all, key = { it.id }) { wallet ->
                    FilterChip(
                        selected = activeWallet == wallet.id,
                        onClick = { onSelectWalletFilter(wallet.id) },
                        label = { Text(wallet.arabicName) }
                    )
                }
            }
        }

        // 2.5 Backup Reminder Banner (when >= 1 tx, no recent backup, auto-backup not healthy)
        if (showBackupReminderBanner) {
            item {
                val days = CurrencyChangeHelper.daysSinceLastBackup(uiState.preferences.lastBackupAt)
                val bannerText = if (days != null) {
                    "آخر نسخة احتياطية: من $days يوم — فعّل النسخ التلقائي عشان ما تخسرش بياناتك"
                } else {
                    "لسه مفيش نسخة احتياطية — فعّل النسخ التلقائي عشان ما تخسرش بياناتك"
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_backup_reminder_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_backup_reminder_settings_btn")
                        ) {
                            Text("تفعيل", fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismissBackupBanner,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("home_backup_reminder_dismiss_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إخفاء التذكير",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 3. Unified Bento Hero Balance Card (with Privacy Eye Toggle & Embedded Income/Expense Split)
        item {
            val walletSubtitle = if (activeWallet == DefaultWallets.ALL) {
                "كل المحافظ"
            } else {
                DefaultWallets.fromId(activeWallet).arabicName
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("current_balance_card"),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(financeColors.heroStart, financeColors.heroEnd)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "الرصيد الصافي ($walletSubtitle)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onToggleHideBalances() }
                                        .testTag("toggle_hide_balance_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (hideBalances) MasroofiIcons.Visibility else MasroofiIcons.VisibilityOff,
                                            contentDescription = if (hideBalances) "إظهار الرصيد" else "إخفاء الرصيد",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (hideBalances) "إظهار" else "إخفاء",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            if (activeWallet == DefaultWallets.ALL) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { showOpeningBalanceDialog = true }
                                        .testTag("edit_opening_balance_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (summary.openingBalanceConfigured) {
                                                "افتتاحي: ${MoneyUtils.formatMinorUnits(summary.openingBalanceMinorUnits, currency, masked = hideBalances)}"
                                            } else {
                                                "الرصيد الافتتاحي"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.92f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = MoneyUtils.formatMinorUnits(
                                minorUnits = summary.currentBalanceMinor,
                                currencySymbol = currency,
                                showPlusSign = false,
                                masked = hideBalances
                            ),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.currentBalanceMinor >= 0 || hideBalances) Color.White else Color(0xFFFCA5A5),
                            modifier = Modifier.testTag("current_balance_value")
                        )

                        if (activeWallet != DefaultWallets.ALL) {
                            Text(
                                text = "يعرض صافي معاملات محفظة ($walletSubtitle) المسجلة فقط • اختر (كل المحافظ) لعرض الرصيد الافتتاحي وخطة الصرف.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        // Equal-Height Split Row Inside Hero Card (Income vs Expenses)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("monthly_income_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = MasroofiIcons.TrendingUp,
                                            contentDescription = null,
                                            tint = Color(0xFF86EFAC),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "دخل الشهر",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = MoneyUtils.formatMinorUnits(
                                            summary.periodIncomeMinor,
                                            currency,
                                            showPlusSign = true,
                                            masked = hideBalances
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF86EFAC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("monthly_income_value")
                                    )
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("monthly_expenses_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = MasroofiIcons.TrendingDown,
                                            contentDescription = null,
                                            tint = Color(0xFFFDBA74),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "مصروف الشهر",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = MoneyUtils.formatMinorUnits(
                                            summary.periodExpenseMinor,
                                            currency,
                                            masked = hideBalances
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFDBA74),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("monthly_expenses_value")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Spacious Non-Clipping Quick Entry Actions (Flexible minHeight — Zero Clipping on Samsung One UI!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { onOpenManualEntry(TransactionType.EXPENSE) },
                        color = financeColors.expenseContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("quick_action_add_expense")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = MasroofiIcons.Remove,
                                contentDescription = null,
                                tint = financeColors.expense,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إضافة مصروف",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = financeColors.expense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = { onOpenManualEntry(TransactionType.INCOME) },
                        color = financeColors.incomeContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("quick_action_add_income")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = financeColors.income,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "إضافة دخل",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = financeColors.income,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Sleek Adaptive-Height Voice & AI Entry Strip
                Surface(
                    onClick = onOpenAiEntry,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("quick_action_ai_entry")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = MasroofiIcons.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تسجيل عدة معاملات بالصوت أو النص الذكي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Icon(
                            imageVector = MasroofiIcons.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 4.5. "ليا وعليا" Debts Overview Card
        item {
            val debtSummary = uiState.debtSummary
            val topDebtPeople = remember(debtSummary.personBalances) {
                debtSummary.personBalances
                    .filter { !it.person.isArchived && it.netMinorUnits != 0L }
                    .sortedByDescending { abs(it.netMinorUnits) }
                    .take(3)
            }

            Card(
                onClick = { onOpenDebts(false) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_debts_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ليا وعليا",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = { onOpenDebts(false) },
                            modifier = Modifier.testTag("home_debts_open_btn")
                        ) {
                            Text("التفاصيل")
                        }
                    }

                    if (uiState.people.isEmpty()) {
                        Text(
                            text = "سجّل الفلوس اللي ليك عند الناس واللي عليك ليهم بسهولة، وتابع رصيد كل شخص أول بأول.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onOpenDebts(true) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("home_debts_add_first_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("أضف أول شخص")
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = financeColors.incomeContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ليا عند الناس",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = MoneyUtils.formatMinorUnits(
                                            debtSummary.totalOwedToMeMinorUnits,
                                            currency,
                                            masked = hideBalances
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = financeColors.income,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("home_debts_owed_to_me_value")
                                    )
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "عليا للناس",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = MoneyUtils.formatMinorUnits(
                                            debtSummary.totalIOweMinorUnits,
                                            currency,
                                            masked = hideBalances
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = financeColors.danger,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("home_debts_i_owe_value")
                                    )
                                }
                            }
                        }

                        if (topDebtPeople.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                topDebtPeople.forEach { bal ->
                                    val isOwedToMe = bal.netMinorUnits > 0L
                                    val rowColor = if (isOwedToMe) financeColors.income else financeColors.danger
                                    val rowPrefix = if (isOwedToMe) "ليك عنده" else "عليك له"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = bal.person.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "$rowPrefix • ${MoneyUtils.formatMinorUnits(abs(bal.netMinorUnits), currency, masked = hideBalances)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = rowColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "كل الحسابات المسجلة مسددة حالياً • اضغط للإدارة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 5. Spending Plan Card ("خطة الصرف") + Daily Allowance Calculator
        if (activeWallet == DefaultWallets.ALL) {
            item {
                val planStatus = uiState.spendingPlanStatus
                val legacyBudgetMinor = uiState.legacyOverallMonthBudgetMinorUnits
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_spending_plan_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = MasroofiIcons.Savings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "خطة الصرف",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (planStatus != null && planStatus.effectivePlan.autoRenew) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "تجديد تلقائي",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (planStatus == null) {
                            Text(
                                text = "حدد المبلغ اللي معاك والفترة (مثلاً من يوم القبض لحد القبض الجاي) وهنقولك تصرف كام في اليوم بأمان",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (legacyBudgetMinor != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("legacy_budget_migration_hint")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "كان عندك ميزانية شهرية قديمة ${MoneyUtils.formatMinorUnits(legacyBudgetMinor, currency, masked = hideBalances)} — تقدر تبدأ خطة بنفس المبلغ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        TextButton(
                                            onClick = {
                                                openSpendingPlanDialog(
                                                    amount = MoneyUtils.formatPlainMajorAmount(legacyBudgetMinor)
                                                )
                                            },
                                            modifier = Modifier.testTag("legacy_budget_prefill_button")
                                        ) {
                                            Text("ابدأ بيها", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { openSpendingPlanDialog() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("start_spending_plan_button")
                                ) {
                                    Text("ابدأ خطة")
                                }
                                OutlinedButton(
                                    onClick = { showCalculatorDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("open_daily_calculator_button")
                                ) {
                                    Text("حاسبة سريعة")
                                }
                            }
                        } else {
                            val plan = planStatus.effectivePlan
                            val barColor = when (planStatus.status) {
                                SpendingPlanHealthStatus.OVER -> financeColors.danger
                                SpendingPlanHealthStatus.WATCH -> financeColors.warning
                                else -> MaterialTheme.colorScheme.primary
                            }
                            val startDateArabic = MoneyUtils.isoDateToEpochMillis(plan.startIsoDate)
                                ?.let { MoneyUtils.formatShortArabicDate(it) }
                                ?: plan.startIsoDate
                            val endDateArabic = MoneyUtils.isoDateToEpochMillis(plan.endIsoDate)
                                ?.let { MoneyUtils.formatShortArabicDate(it) }
                                ?: plan.endIsoDate

                            when (planStatus.status) {
                                SpendingPlanHealthStatus.NOT_STARTED -> {
                                    Text(
                                        text = "الخطة هتبدأ يوم $startDateArabic",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "المسموح اليومي المخطط: ${MoneyUtils.formatMinorUnits(planStatus.idealDailyMinorUnits, currency, masked = hideBalances)} (${planStatus.daysTotal} يوم)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                SpendingPlanHealthStatus.ENDED -> {
                                    Text(
                                        text = "انتهت فترة الخطة ($endDateArabic)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                else -> {
                                    Text(
                                        text = "مسموح لك النهارده: ${MoneyUtils.formatMinorUnits(planStatus.dailyAllowanceTodayMinorUnits, currency, masked = hideBalances)}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (planStatus.status == SpendingPlanHealthStatus.OVER) {
                                            financeColors.danger
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.testTag("spending_plan_daily_allowance")
                                    )
                                    Text(
                                        text = "فاضل من النهارده: ${MoneyUtils.formatMinorUnits(planStatus.leftForTodayMinorUnits, currency, masked = hideBalances)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (planStatus.leftForTodayMinorUnits < 0L && !hideBalances) {
                                            financeColors.danger
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.testTag("spending_plan_left_today")
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { (planStatus.percentageUsed.toFloat() / 100f).coerceIn(0f, 1f) },
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                            )

                            Text(
                                text = "المبلغ ${MoneyUtils.formatMinorUnits(plan.amountMinorUnits, currency, masked = hideBalances)} • صرفت ${MoneyUtils.formatMinorUnits(planStatus.spentSinceStartMinorUnits, currency, masked = hideBalances)} • باقي ${MoneyUtils.formatMinorUnits(planStatus.remainingMinorUnits, currency, masked = hideBalances)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (planStatus.remainingMinorUnits < 0L && !hideBalances) {
                                    financeColors.danger
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.testTag("spending_plan_totals_row")
                            )

                            if (planStatus.status != SpendingPlanHealthStatus.NOT_STARTED &&
                                planStatus.status != SpendingPlanHealthStatus.ENDED
                            ) {
                                Text(
                                    text = "باقي ${planStatus.daysLeftIncludingToday} يوم (لحد $endDateArabic)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (planStatus.status == SpendingPlanHealthStatus.NOT_STARTED) {
                                Text(
                                    text = "من $startDateArabic لحد $endDateArabic (${planStatus.daysTotal} يوم)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (planStatus.status == SpendingPlanHealthStatus.WATCH) {
                                Surface(
                                    color = financeColors.warningContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("spending_plan_watch_warning")
                                ) {
                                    Text(
                                        text = "بالمعدل ده هتصرف ${MoneyUtils.formatMinorUnits(planStatus.projectedEndMinorUnits, currency, masked = hideBalances)} قبل نهاية الفترة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = financeColors.warning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        openSpendingPlanDialog(
                                            amount = MoneyUtils.formatPlainMajorAmount(plan.amountMinorUnits),
                                            startIso = plan.startIsoDate,
                                            endIso = plan.endIsoDate,
                                            autoRenew = plan.autoRenew
                                        )
                                    },
                                    modifier = Modifier.testTag("edit_spending_plan_button")
                                ) {
                                    Text("تعديل")
                                }
                                TextButton(
                                    onClick = { showCalculatorDialog = true },
                                    modifier = Modifier.testTag("open_daily_calculator_button")
                                ) {
                                    Text("حاسبة")
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = onClearSpendingPlan,
                                    modifier = Modifier.testTag("end_spending_plan_button")
                                ) {
                                    Text(
                                        text = "إنهاء الخطة",
                                        color = financeColors.danger
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Spending by Category
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_category_spending_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(15.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الإنفاق حسب التصنيف",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(
                            onClick = onOpenReports,
                            modifier = Modifier.testTag("quick_action_reports")
                        ) {
                            Text("التقارير الكاملة")
                        }
                    }
                    CategoryDonutAndBarsChart(
                        items = summary.expenseByCategory,
                        currencySymbol = currency,
                        hideAmounts = hideBalances
                    )
                }
            }
        }

        // 7. Recent Transactions Header & List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أحدث المعاملات",
                    style = MaterialTheme.typography.titleMedium
                )
                if (uiState.allTransactions.isNotEmpty()) {
                    TextButton(onClick = onOpenAllTransactions) {
                        Text("عرض الكل (${uiState.allTransactions.size})")
                    }
                }
            }
        }

        if (displayedRecentTransactions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_transactions_placeholder"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "لا توجد معاملات مسجلة بعد",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "اضغط على زر (ذكي ✨) بالأسفل لوصف معاملاتك صوتياً أو نصياً بالعامية المصرية!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = displayedRecentTransactions,
                key = { it.id }
            ) { tx ->
                TransactionItemCard(
                    transaction = tx,
                    category = tx.categoryId?.let { categoriesMap[it] },
                    currencySymbol = currency,
                    hideAmounts = hideBalances,
                    onEdit = onEditTransaction,
                    onDelete = onDeleteTransaction
                )
            }
        }
    }

    if (showOpeningBalanceDialog) {
        var input by rememberSaveable {
            mutableStateOf(
                MoneyUtils.formatPlainMajorAmount(summary.openingBalanceMinorUnits)
            )
        }
        AlertDialog(
            onDismissRequest = { showOpeningBalanceDialog = false },
            title = { Text("ضبط الرصيد الافتتاحي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "يُضاف الرصيد الافتتاحي إلى صافي الدخل والمصروفات لحساب رصيدك الكلي.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("الرصيد الافتتاحي ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("opening_balance_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveOpeningBalance(input)
                        showOpeningBalanceDialog = false
                    },
                    modifier = Modifier.testTag("save_opening_balance_btn")
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOpeningBalanceDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showPlanDialog) {
        SpendingPlanDialog(
            sessionKey = planDialogSessionKey,
            currencySymbol = currency,
            initialAmount = planPrefillAmount,
            initialStartIso = planPrefillStartIso,
            initialEndIso = planPrefillEndIso,
            initialAutoRenew = planPrefillAutoRenew,
            onDismiss = { showPlanDialog = false },
            onSave = { amountText, startIso, endIso, autoRenew ->
                onSaveSpendingPlan(amountText, startIso, endIso, autoRenew) {
                    showPlanDialog = false
                }
            }
        )
    }

    if (showCalculatorDialog) {
        DailyAllowanceCalculatorDialog(
            currencySymbol = currency,
            onDismiss = { showCalculatorDialog = false },
            onConvertToPlan = { amountText, endIso ->
                showCalculatorDialog = false
                openSpendingPlanDialog(
                    amount = amountText,
                    startIso = MoneyUtils.todayIsoDate(),
                    endIso = endIso,
                    autoRenew = false
                )
            }
        )
    }
}

@Composable
private fun SpendingPlanDialog(
    sessionKey: Int,
    currencySymbol: String,
    initialAmount: String,
    initialStartIso: String,
    initialEndIso: String,
    initialAutoRenew: Boolean,
    onDismiss: () -> Unit,
    onSave: (amountText: String, startIso: String, endIso: String, autoRenew: Boolean) -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors
    var amountInput by rememberSaveable(sessionKey) { mutableStateOf(initialAmount) }
    var startIso by rememberSaveable(sessionKey) { mutableStateOf(initialStartIso) }
    var endIso by rememberSaveable(sessionKey) { mutableStateOf(initialEndIso) }
    var autoRenew by rememberSaveable(sessionKey) { mutableStateOf(initialAutoRenew) }
    var validationError by rememberSaveable(sessionKey) { mutableStateOf<String?>(null) }

    val baseStartForChips = SpendingPlanCalculator.parseIsoDateOrNull(startIso) ?: LocalDate.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp),
        title = { Text("خطة الصرف") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "المصروفات اللي هتتحسب هي اللي من تاريخ البداية بس",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it
                        validationError = null
                    },
                    label = { Text("المبلغ ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spending_plan_amount_input")
                )
                IsoDateSelectorField(
                    isoDate = startIso,
                    onIsoDateChange = {
                        startIso = it
                        validationError = null
                    },
                    label = "تاريخ البداية",
                    textFieldTestTag = "spending_plan_start_date_input"
                )
                IsoDateSelectorField(
                    isoDate = endIso,
                    onIsoDateChange = {
                        endIso = it
                        validationError = null
                    },
                    label = "تاريخ النهاية",
                    textFieldTestTag = "spending_plan_end_date_input"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = {
                            endIso = YearMonth.from(baseStartForChips).atEndOfMonth().toString()
                            validationError = null
                        },
                        label = { Text("آخر الشهر", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("plan_chip_end_of_month")
                    )
                    AssistChip(
                        onClick = {
                            endIso = baseStartForChips.plusDays(6).toString()
                            validationError = null
                        },
                        label = { Text("بعد أسبوع", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("plan_chip_one_week")
                    )
                    AssistChip(
                        onClick = {
                            endIso = baseStartForChips.plusMonths(1).minusDays(1).toString()
                            validationError = null
                        },
                        label = { Text("بعد شهر", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("plan_chip_one_month")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoRenew = !autoRenew }
                ) {
                    Checkbox(
                        checked = autoRenew,
                        onCheckedChange = { autoRenew = it },
                        modifier = Modifier.testTag("spending_plan_auto_renew_checkbox")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "جدّد تلقائياً بنفس المدة",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = financeColors.danger,
                        modifier = Modifier.testTag("spending_plan_validation_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minor = MoneyUtils.parseAmountToMinorUnits(amountInput)
                    val parsedStart = SpendingPlanCalculator.parseIsoDateOrNull(startIso)
                    val parsedEnd = SpendingPlanCalculator.parseIsoDateOrNull(endIso)
                    when {
                        minor == null || minor <= 0L -> {
                            validationError = "يرجى إدخال مبلغ صحيح أكبر من الصفر"
                        }
                        parsedStart == null || parsedEnd == null -> {
                            validationError = "تاريخ غير صالح، يرجى استخدام الصيغة YYYY-MM-DD"
                        }
                        parsedEnd.isBefore(parsedStart) -> {
                            validationError = "تاريخ النهاية لازم يكون نفس تاريخ البداية أو بعده"
                        }
                        else -> {
                            validationError = null
                            onSave(amountInput, parsedStart.toString(), parsedEnd.toString(), autoRenew)
                        }
                    }
                },
                modifier = Modifier.testTag("save_spending_plan_btn")
            ) {
                Text("حفظ الخطة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun DailyAllowanceCalculatorDialog(
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConvertToPlan: (amountText: String, endIso: String) -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors
    val today = remember { LocalDate.now() }
    var amountInput by rememberSaveable { mutableStateOf("") }
    var endIso by rememberSaveable { mutableStateOf(today.plusMonths(1).minusDays(1).toString()) }
    var spentTodayInput by rememberSaveable { mutableStateOf("") }

    val amountMinor = MoneyUtils.parseAmountToMinorUnits(amountInput)
    val parsedEnd = SpendingPlanCalculator.parseIsoDateOrNull(endIso)
    val spentTodayMinor = if (spentTodayInput.isBlank()) {
        0L
    } else {
        MoneyUtils.parseSignedAmountToMinorUnits(spentTodayInput)?.takeIf { it >= 0L }
    }
    val calcResult = if (amountMinor != null && parsedEnd != null && spentTodayMinor != null) {
        SpendingPlanCalculator.calculateQuickAllowance(
            amountMinorUnits = amountMinor,
            endDate = parsedEnd,
            today = today,
            spentTodayMinorUnits = spentTodayMinor
        )
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp),
        title = { Text("حاسبة المصروف اليومي") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("المبلغ اللي معاك ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_amount_input")
                )
                IsoDateSelectorField(
                    isoDate = endIso,
                    onIsoDateChange = { endIso = it },
                    label = "لحد تاريخ إيه؟",
                    textFieldTestTag = "calc_end_date_input"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { endIso = YearMonth.from(today).atEndOfMonth().toString() },
                        label = { Text("آخر الشهر", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { endIso = today.plusDays(6).toString() },
                        label = { Text("بعد أسبوع", style = MaterialTheme.typography.labelSmall) }
                    )
                    AssistChip(
                        onClick = { endIso = today.plusMonths(1).minusDays(1).toString() },
                        label = { Text("بعد شهر", style = MaterialTheme.typography.labelSmall) }
                    )
                }
                OutlinedTextField(
                    value = spentTodayInput,
                    onValueChange = { spentTodayInput = it },
                    label = { Text("صرفت النهارده ($currencySymbol) - اختياري") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_spent_today_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when {
                            parsedEnd != null && parsedEnd.isBefore(today) -> {
                                Text(
                                    text = "تاريخ النهاية لازم يكون النهارده أو بعده",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = financeColors.danger
                                )
                            }
                            calcResult != null -> {
                                Text(
                                    text = "الأيام المتبقية (شامل النهارده): ${calcResult.daysLeftIncludingToday} يوم",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "المسموح في اليوم: ${MoneyUtils.formatMinorUnits(calcResult.dailyAllowanceMinorUnits, currencySymbol)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (calcResult.spentTodayMinorUnits > 0L) {
                                    Text(
                                        text = "فاضل من النهارده: ${MoneyUtils.formatMinorUnits(calcResult.leftForTodayMinorUnits, currencySymbol)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (calcResult.leftForTodayMinorUnits < 0L) {
                                            financeColors.danger
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                                Text(
                                    text = "المسموح في الأسبوع: ${MoneyUtils.formatMinorUnits(calcResult.weeklyAllowanceMinorUnits, currencySymbol)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            else -> {
                                Text(
                                    text = "اكتب المبلغ والتاريخ عشان نحسب لك تصرف كام في اليوم.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (calcResult != null && parsedEnd != null) {
                        onConvertToPlan(amountInput, parsedEnd.toString())
                    }
                },
                enabled = calcResult != null,
                modifier = Modifier.testTag("calc_convert_to_plan_btn")
            ) {
                Text("حوّلها لخطة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}
