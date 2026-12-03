package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.components.IsoDateSelectorField
import com.example.ui.components.TransactionItemCard
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TransactionEntity
import com.example.domain.BudgetStatus
import com.example.domain.MoneyUtils
import com.example.domain.report.PeriodReport
import com.example.domain.report.PeriodReportHtml
import com.example.ui.components.CategoryDonutAndBarsChart
import com.example.ui.components.DailySpendingTrendChart
import com.example.ui.print.ReportPrinter
import com.example.ui.viewmodel.MasroofiUiState
import com.example.ui.viewmodel.MasroofiViewModel
import com.example.ui.viewmodel.ReportPeriodFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    uiState: MasroofiUiState,
    onSelectPeriodFilter: (ReportPeriodFilter, String, String) -> Unit,
    onSelectCategoryDrilldown: (String?) -> Unit,
    onClearCategoryDrilldown: () -> Unit = {},
    onRequestSmartSummary: () -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onBuildPeriodReport: suspend () -> PeriodReport? = { null },
    onExportPeriodCsv: suspend () -> String = { "" },
    onGetPeriodCsvFilename: () -> String = { "masroofi_report.csv" },
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val financeColors = MasroofiFinanceTheme.colors
    val summary = uiState.reportSummary
    val currency = uiState.preferences.currencySymbol
    val hideBalances = uiState.preferences.hideBalances
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasPeriodTransactions = uiState.reportPeriodTransactions.isNotEmpty()
    // The printed statement also lists "ليا وعليا" movements, so allow printing when debts exist.
    val canPrintReport = hasPeriodTransactions || uiState.debtEntries.isNotEmpty()
    val exportPeriodCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val csv = onExportPeriodCsv()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csv.toByteArray(StandardCharsets.UTF_8))
                        }
                    }
                    onShowMessage("تم تصدير تقرير الفترة إلى ملف CSV بنجاح.")
                } catch (e: Exception) {
                    onShowMessage("فشل تصدير ملف CSV: ${e.message}")
                }
            }
        }
    }
    val categoriesMap = remember(uiState.categories) {
        uiState.categories.associateBy { it.id }
    }

    var customStart by rememberSaveable(uiState.customReportStartIso) {
        mutableStateOf(uiState.customReportStartIso)
    }
    var customEnd by rememberSaveable(uiState.customReportEndIso) {
        mutableStateOf(uiState.customReportEndIso)
    }

    val drilldownTransactions = remember(
        uiState.reportPeriodTransactions,
        uiState.selectedReportDrilldownCategoryId
    ) {
        when (val selectedId = uiState.selectedReportDrilldownCategoryId) {
            null -> emptyList()
            MasroofiViewModel.DRILLDOWN_UNCATEGORIZED ->
                uiState.reportPeriodTransactions.filter { it.categoryId == null }
            else ->
                uiState.reportPeriodTransactions.filter { it.categoryId == selectedId }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("reports_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "التقارير والإحصائيات",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "تحليل دقيق مبني مباشرة على معاملاتك المحفوظة",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Period Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportPeriodFilter.entries.forEach { period ->
                        FilterChip(
                            selected = uiState.reportPeriodFilter == period,
                            onClick = {
                                onSelectPeriodFilter(period, customStart, customEnd)
                            },
                            label = { Text(period.arabicLabel) },
                            modifier = Modifier.testTag("report_period_${period.name}")
                        )
                    }
                }

                if (uiState.reportPeriodFilter == ReportPeriodFilter.CUSTOM) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IsoDateSelectorField(
                                    isoDate = customStart,
                                    onIsoDateChange = { customStart = it },
                                    label = "من تاريخ",
                                    modifier = Modifier.weight(1f)
                                )
                                IsoDateSelectorField(
                                    isoDate = customEnd,
                                    onIsoDateChange = { customEnd = it },
                                    label = "إلى تاريخ",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                onClick = {
                                    onSelectPeriodFilter(ReportPeriodFilter.CUSTOM, customStart, customEnd)
                                },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text("تطبيق الفترة")
                            }
                        }
                    }
                }
            }
        }

        // Print / Save as PDF & Period CSV Export Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                try {
                                    val report = onBuildPeriodReport()
                                    if (report == null) {
                                        onShowMessage("تعذر تجهيز التقرير للطباعة.")
                                        return@launch
                                    }
                                    val html = withContext(Dispatchers.Default) {
                                        PeriodReportHtml.render(report)
                                    }
                                    val jobName = "مصروفي - تقرير ${report.periodStartIso} إلى ${report.periodEndIso}"
                                    ReportPrinter.printHtml(
                                        context = context,
                                        html = html,
                                        jobName = jobName,
                                        onError = onShowMessage
                                    )
                                } catch (e: Exception) {
                                    onShowMessage("فشل تجهيز التقرير للطباعة: ${e.message}")
                                }
                            }
                        },
                        enabled = canPrintReport,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("print_period_report_button")
                    ) {
                        Icon(
                            imageVector = MasroofiIcons.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("طباعة / حفظ PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            exportPeriodCsvLauncher.launch(onGetPeriodCsvFilename())
                        },
                        enabled = hasPeriodTransactions,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("export_period_csv_button")
                    ) {
                        Icon(
                            imageVector = MasroofiIcons.TableView,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تصدير CSV للفترة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (!canPrintReport) {
                    Text(
                        text = "لا توجد معاملات في هذه الفترة للطباعة أو التصدير.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Equal-Height 3-Column Summary Grid (Fixes Uneven Middle Card!)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatCard(
                    title = "الدخل",
                    value = MoneyUtils.formatMinorUnits(summary.periodIncomeMinor, currency, masked = hideBalances),
                    valueColor = financeColors.income,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                SummaryStatCard(
                    title = "المصروفات",
                    value = MoneyUtils.formatMinorUnits(summary.periodExpenseMinor, currency, masked = hideBalances),
                    valueColor = financeColors.expense,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                SummaryStatCard(
                    title = "الصافي",
                    value = MoneyUtils.formatMinorUnits(
                        summary.periodNetCashFlowMinor,
                        currency,
                        showPlusSign = true,
                        masked = hideBalances
                    ),
                    valueColor = if (summary.periodNetCashFlowMinor >= 0) financeColors.income else financeColors.expense,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // Optional AI Financial Summary ("ملخص ذكي")
        if (uiState.preferences.aiEnabled && uiState.preferences.aiSummaryEnabled) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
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
                                    imageVector = MasroofiIcons.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ملخص ذكي (AI)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = onRequestSmartSummary,
                                enabled = !uiState.isGeneratingSmartSummary,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("generate_smart_summary_btn")
                            ) {
                                if (uiState.isGeneratingSmartSummary) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تلخيص...", maxLines = 1)
                                } else {
                                    Text("توليد ملخص", maxLines = 1)
                                }
                            }
                        }

                        Text(
                            text = "يحسب الأرقام محلياً أولاً ثم يصيغ قراءة مالية مختصرة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (uiState.smartSummaryResultText != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.smartSummaryResultText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .testTag("smart_summary_result_text")
                                )
                            }
                        }

                        if (uiState.smartSummaryError != null) {
                            Text(
                                text = uiState.smartSummaryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Category Breakdown & Drill-down
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "المصروفات حسب التصنيف (اضغط للتفاصيل)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    CategoryDonutAndBarsChart(
                        items = summary.expenseByCategory,
                        currencySymbol = currency,
                        hideAmounts = hideBalances,
                        selectedCategoryId = uiState.selectedReportDrilldownCategoryId,
                        onCategoryClick = { catId ->
                            onSelectCategoryDrilldown(catId ?: MasroofiViewModel.DRILLDOWN_UNCATEGORIZED)
                        }
                    )

                    summary.expenseByCategory.forEach { catItem ->
                        val targetKey = catItem.categoryId ?: MasroofiViewModel.DRILLDOWN_UNCATEGORIZED
                        val isSelected = uiState.selectedReportDrilldownCategoryId == targetKey
                        Surface(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            onClick = { onSelectCategoryDrilldown(targetKey) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_cat_row_${catItem.categoryId ?: "uncat"}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${catItem.categoryName} (${catItem.transactionCount})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${MoneyUtils.formatMinorUnits(catItem.totalMinorUnits, currency, masked = hideBalances)} • ${String.format(Locale.US, "%.0f", catItem.percentageOfTotal)}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (catItem.percentageOfTotal.toFloat() / 100f).coerceIn(0f, 1f) },
                                    color = Color(catItem.colorHex),
                                    trackColor = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Drill-down Transactions for Selected Category
        if (uiState.selectedReportDrilldownCategoryId != null) {
            val selectedCatName = if (uiState.selectedReportDrilldownCategoryId == MasroofiViewModel.DRILLDOWN_UNCATEGORIZED) {
                "غير مصنف"
            } else {
                categoriesMap[uiState.selectedReportDrilldownCategoryId]?.name ?: "غير مصنف"
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "معاملات تصنيف: $selectedCatName (${drilldownTransactions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onClearCategoryDrilldown) {
                        Text("إخفاء")
                    }
                }
            }

            items(
                items = drilldownTransactions,
                key = { "drill_${it.id}" }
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

        // Daily Spending Trends & Period Comparison
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "اتجاه الإنفاق اليومي والمقارنة الزمنية",
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (summary.dailyTrends.isEmpty()) {
                        Text(
                            text = "لا توجد بيانات يومية كافية في هذه الفترة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        DailySpendingTrendChart(
                            points = summary.dailyTrends,
                            currencySymbol = currency,
                            hideAmounts = hideBalances
                        )
                    }

                    val comp = summary.monthlyComparison
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (!comp.hasComparisonData || comp.percentageChange == null) {
                                Text(
                                    text = "مقارنة مع الفترة السابقة: لا تتوفر بيانات سابقة كافية للمقارنة.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val diffSign = if (comp.differenceMinorUnits > 0) "ارتفع" else if (comp.differenceMinorUnits < 0) "انخفض" else "استقر"
                                val pctAbs = String.format(Locale.US, "%.1f", kotlin.math.abs(comp.percentageChange))
                                Text(
                                    text = "مقارنة بالفترة السابقة: $diffSign الإنفاق بنسبة $pctAbs% (${MoneyUtils.formatMinorUnits(comp.previousPeriodExpenseMinor, currency, masked = hideBalances)} سابقاً مقابل ${MoneyUtils.formatMinorUnits(comp.currentPeriodExpenseMinor, currency, masked = hideBalances)} حالياً).",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category Budgets Status
        if (summary.categoryBudgets.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ميزانيات التصنيفات الفرعية",
                            style = MaterialTheme.typography.titleMedium
                        )
                        summary.categoryBudgets.forEach { cb ->
                            val statusColor = when (cb.status) {
                                BudgetStatus.EXCEEDED -> financeColors.danger
                                BudgetStatus.APPROACHING -> financeColors.warning
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = cb.categoryName ?: "تصنيف",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${MoneyUtils.formatMinorUnits(cb.spentMinorUnits, currency, masked = hideBalances)} / ${MoneyUtils.formatMinorUnits(cb.limitMinorUnits, currency, masked = hideBalances)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (cb.percentageUsed.toFloat() / 100f).coerceIn(0f, 1f) },
                                    color = statusColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
