package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultWallets
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.data.preferences.SupportedCurrencies
import com.example.domain.CategoryBreakdownItem
import com.example.domain.DailySpendingPoint
import com.example.domain.MoneyUtils
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import com.example.ui.viewmodel.QuickTransactionTemplate
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

object CategoryIconHelper {
    val availableIcons = listOf(
        "restaurant" to "طعام ومطاعم",
        "shopping_basket" to "تسوق وطلبات",
        "directions_car" to "مواصلات",
        "school" to "دراسة",
        "medical_services" to "صحة وأدوية",
        "fitness_center" to "رياضة",
        "checkroom" to "ملابس",
        "movie" to "ترفيه",
        "receipt_long" to "فواتير",
        "payments" to "مرتب ودخل",
        "work" to "عمل حر",
        "card_giftcard" to "هدايا",
        "replay" to "استرداد",
        "account_balance_wallet" to "محفظة",
        "category" to "عام"
    )

    val availableColorsWithNames = listOf(
        0xFF0F766EL to "أخضر زمردي",
        0xFFEA580CL to "برتقالي دافئ",
        0xFF2563EBL to "أزرق ملكي",
        0xFF7C3AEDL to "بنفسجي",
        0xFFDC2626L to "أحمر قرمزي",
        0xFF16A34AL to "أخضر طبيعي",
        0xFFDB2777L to "وردي",
        0xFFD97706L to "كهرماني",
        0xFF475569L to "رمادي أردوازي",
        0xFF0284C7L to "أزرق سماوي"
    )

    fun getIcon(name: String?): ImageVector {
        return when (name) {
            "restaurant" -> MasroofiIcons.Restaurant
            "shopping_basket" -> MasroofiIcons.ShoppingBasket
            "directions_car" -> MasroofiIcons.DirectionsCar
            "school" -> MasroofiIcons.School
            "medical_services" -> MasroofiIcons.MedicalServices
            "fitness_center" -> MasroofiIcons.FitnessCenter
            "checkroom" -> MasroofiIcons.Checkroom
            "movie" -> MasroofiIcons.Movie
            "receipt_long" -> MasroofiIcons.ReceiptLong
            "payments" -> MasroofiIcons.Payments
            "work" -> MasroofiIcons.Work
            "card_giftcard" -> MasroofiIcons.CardGiftcard
            "replay" -> MasroofiIcons.Replay
            "account_balance_wallet" -> MasroofiIcons.AccountBalanceWallet
            "bolt" -> MasroofiIcons.Bolt
            "smartphone" -> MasroofiIcons.Smartphone
            "credit_card" -> MasroofiIcons.CreditCard
            "category" -> MasroofiIcons.Category
            else -> MasroofiIcons.HelpOutline
        }
    }
}

@Composable
fun TransactionItemCard(
    transaction: TransactionEntity,
    category: CategoryEntity?,
    currencySymbol: String,
    hideAmounts: Boolean = false,
    onEdit: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = MasroofiFinanceTheme.colors
    val isIncome = transaction.type == TransactionType.INCOME
    val accentColor = if (isIncome) financeColors.income else financeColors.expense
    val categoryColor = category?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.outline
    val displayCurrencySymbol = remember(transaction.currencyCode, currencySymbol) {
        if (transaction.currencyCode.isBlank()) {
            currencySymbol
        } else {
            SupportedCurrencies.fromCode(transaction.currencyCode).symbol
        }
    }
    val walletLabel = remember(transaction.walletId) {
        DefaultWallets.fromId(transaction.walletId).arabicName
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onEdit(transaction) }
            .testTag("transaction_card_${transaction.id}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(categoryColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = CategoryIconHelper.getIcon(category?.iconName),
                    contentDescription = category?.name ?: "غير مصنف",
                    tint = categoryColor,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = transaction.description,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (transaction.source == TransactionSource.AI_BATCH) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (transaction.isRefundOffset) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "استرداد",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${category?.name ?: "غير مصنف"} • $walletLabel • ${MoneyUtils.formatShortArabicDate(transaction.transactionDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (transaction.notes.isNotBlank()) {
                    Text(
                        text = transaction.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(horizontalAlignment = Alignment.End) {
                val signedMinor = if (isIncome) transaction.amountMinorUnits else -transaction.amountMinorUnits
                Text(
                    text = MoneyUtils.formatMinorUnits(
                        minorUnits = signedMinor,
                        currencySymbol = displayCurrencySymbol,
                        showPlusSign = true,
                        masked = hideAmounts
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1
                )
                Row {
                    IconButton(
                        onClick = { onEdit(transaction) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("edit_tx_${transaction.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "تعديل معاملة ${transaction.description}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDelete(transaction) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("delete_tx_${transaction.id}")
                    ) {
                        Icon(
                            imageVector = MasroofiIcons.DeleteOutline,
                            contentDescription = "حذف معاملة ${transaction.description}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryDonutAndBarsChart(
    items: List<CategoryBreakdownItem>,
    currencySymbol: String,
    hideAmounts: Boolean = false,
    selectedCategoryId: String? = null,
    onCategoryClick: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "لا توجد مصروفات مسجلة لعرض الرسم البياني",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val rawSweeps = remember(items) {
        val initial = items.map { ((it.percentageOfTotal.toFloat() / 100f) * 360f).coerceAtLeast(2f) }
        val sum = initial.sum().coerceAtLeast(1f)
        initial.map { (it / sum) * 360f }
    }

    val chartAccessibilitySummary = remember(items, currencySymbol) {
        val top = items.first()
        "مخطط توزيع المصروفات عبر ${items.size} فئات. أعلى فئة: ${top.categoryName}"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .padding(6.dp)
                    .semantics { contentDescription = chartAccessibilitySummary },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(110.dp)) {
                    val strokeWidth = 20.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    var startAngle = -90f
                    items.forEachIndexed { idx, item ->
                        val sweep = rawSweeps[idx]
                        drawArc(
                            color = Color(item.colorHex),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
                Text(
                    text = "${items.size} فئات",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.take(5).forEach { item ->
                    val itemMatchKey = item.categoryId ?: "__UNCATEGORIZED__"
                    val isSelected = selectedCategoryId != null &&
                        (selectedCategoryId == item.categoryId || selectedCategoryId == itemMatchKey)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else Color.Transparent
                            )
                            .clickable(enabled = onCategoryClick != null) {
                                onCategoryClick?.invoke(item.categoryId)
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.colorHex))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = MoneyUtils.formatMinorUnits(
                                item.totalMinorUnits,
                                currencySymbol,
                                masked = hideAmounts
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                if (items.size > 5) {
                    Text(
                        text = "+${items.size - 5} فئات أخرى في التقارير",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DailySpendingTrendChart(
    points: List<DailySpendingPoint>,
    currencySymbol: String,
    hideAmounts: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val recentPoints = remember(points) { points.takeLast(10) }
    val maxExpense = remember(recentPoints) {
        recentPoints.maxOfOrNull { it.expenseMinorUnits }?.coerceAtLeast(1L) ?: 1L
    }
    var selectedIsoDate by remember { mutableStateOf<String?>(null) }
    val selectedPoint = recentPoints.firstOrNull { it.isoDate == selectedIsoDate }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "مخطط الإنفاق اليومي" }
    ) {
        if (selectedPoint != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text = "${selectedPoint.isoDate}: ${MoneyUtils.formatMinorUnits(selectedPoint.expenseMinorUnits, currencySymbol, masked = hideAmounts)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            for (pt in recentPoints) {
                val hasSpend = pt.expenseMinorUnits > 0L
                val fraction = if (hasSpend) {
                    (pt.expenseMinorUnits.toFloat() / maxExpense.toFloat()).coerceIn(0.08f, 1f)
                } else {
                    0.03f
                }
                val isSelected = pt.isoDate == selectedIsoDate
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            selectedIsoDate = if (isSelected) null else pt.isoDate
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height((80 * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.tertiary
                                    hasSpend -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                }
                            )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = pt.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDateSelectorField(
    isoDate: String,
    onIsoDateChange: (String) -> Unit,
    label: String = "التاريخ (YYYY-MM-DD)",
    showQuickChips: Boolean = false,
    textFieldTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val todayIso = remember { MoneyUtils.todayIsoDate() }
    val yesterdayIso = remember(todayIso) { MoneyUtils.shiftIsoDate(todayIso, -1) }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = isoDate,
            onValueChange = onIsoDateChange,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                IconButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = MasroofiIcons.CalendarMonth,
                        contentDescription = "اختيار التاريخ من التقويم"
                    )
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .let { mod -> if (textFieldTestTag != null) mod.testTag(textFieldTestTag) else mod }
        )

        if (showQuickChips) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                AssistChip(
                    onClick = { onIsoDateChange(todayIso) },
                    label = { Text("اليوم", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = { onIsoDateChange(yesterdayIso) },
                    label = { Text("أمس", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(isoDate) {
            runCatching {
                java.time.LocalDate.parse(MoneyUtils.normalizeDigits(isoDate.trim()))
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = pickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val pickedIso = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            onIsoDateChange(pickedIso)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("اختيار")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("إلغاء")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualTransactionDialog(
    initialType: TransactionType = TransactionType.EXPENSE,
    existingTransaction: TransactionEntity? = null,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    defaultRefundMode: RefundAccountingMode = RefundAccountingMode.INCOME_CATEGORY,
    quickTemplates: List<QuickTransactionTemplate> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        description: String,
        amountText: String,
        type: TransactionType,
        categoryId: String?,
        isoDate: String,
        notes: String,
        isRefundOffset: Boolean,
        walletId: String
    ) -> Unit
) {
    var selectedType by rememberSaveable {
        mutableStateOf(existingTransaction?.type ?: initialType)
    }
    var description by rememberSaveable {
        mutableStateOf(existingTransaction?.description ?: "")
    }
    var amountText by rememberSaveable {
        mutableStateOf(
            existingTransaction?.let { MoneyUtils.formatPlainMajorAmount(it.amountMinorUnits) } ?: ""
        )
    }
    var isoDate by rememberSaveable {
        mutableStateOf(
            existingTransaction?.let { MoneyUtils.epochMillisToIsoDate(it.transactionDate) }
                ?: MoneyUtils.todayIsoDate()
        )
    }
    var notes by rememberSaveable {
        mutableStateOf(existingTransaction?.notes ?: "")
    }
    var walletId by rememberSaveable {
        mutableStateOf(existingTransaction?.walletId ?: DefaultWallets.CASH)
    }
    var isRefundOffset by rememberSaveable {
        mutableStateOf(
            existingTransaction?.isRefundOffset
                ?: (initialType == TransactionType.INCOME && defaultRefundMode == RefundAccountingMode.EXPENSE_OFFSET)
        )
    }
    var userManuallyPickedCategory by rememberSaveable {
        mutableStateOf(existingTransaction != null)
    }

    val eligibleCategories = remember(categories, selectedType, isRefundOffset) {
        val targetType = if (selectedType == TransactionType.INCOME && isRefundOffset) {
            TransactionType.EXPENSE
        } else {
            selectedType
        }
        categories.filter {
            (!it.isArchived || it.id == existingTransaction?.categoryId) && it.type == targetType
        }
    }

    var selectedCategoryId by rememberSaveable {
        mutableStateOf(
            existingTransaction?.categoryId ?: eligibleCategories.firstOrNull()?.id
        )
    }

    val matchingTemplates = remember(quickTemplates, selectedType) {
        quickTemplates.filter { it.type == selectedType }.take(4)
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingTransaction != null) "تعديل معاملة" else "إضافة معاملة سريعة",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == TransactionType.EXPENSE,
                        onClick = {
                            selectedType = TransactionType.EXPENSE
                            isRefundOffset = false
                            selectedCategoryId = categories
                                .firstOrNull { !it.isArchived && it.type == TransactionType.EXPENSE }?.id
                        },
                        label = { Text("مصروف") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_type_expense")
                    )
                    FilterChip(
                        selected = selectedType == TransactionType.INCOME,
                        onClick = {
                            selectedType = TransactionType.INCOME
                            selectedCategoryId = categories
                                .firstOrNull { !it.isArchived && it.type == TransactionType.INCOME }?.id
                        },
                        label = { Text("دخل") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_type_income")
                    )
                }

                if (existingTransaction == null && matchingTemplates.isNotEmpty()) {
                    Text(
                        text = "اقتراحات سريعة من معاملاتك المعتادة:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        matchingTemplates.forEach { tpl ->
                            AssistChip(
                                onClick = {
                                    description = tpl.description
                                    amountText = MoneyUtils.formatPlainMajorAmount(tpl.lastAmountMinorUnits)
                                    if (tpl.categoryId != null) {
                                        selectedCategoryId = tpl.categoryId
                                        userManuallyPickedCategory = true
                                    }
                                    errorMessage = null
                                },
                                label = {
                                    Text(
                                        "${tpl.description} (${MoneyUtils.formatPlainMajorAmount(tpl.lastAmountMinorUnits)})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { newText ->
                        description = newText
                        errorMessage = null
                        if (!userManuallyPickedCategory && newText.trim().length >= 2) {
                            val matchedTpl = matchingTemplates.firstOrNull {
                                it.description.equals(newText.trim(), ignoreCase = true)
                            }
                            if (matchedTpl?.categoryId != null) {
                                selectedCategoryId = matchedTpl.categoryId
                            }
                        }
                    },
                    label = { Text("الوصف (مثال: قهوة، تاكسي، مرتب)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_description_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text("المبلغ ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_amount_input")
                )

                Text(
                    text = "المحفظة / وسيلة الدفع:",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DefaultWallets.all.forEach { w ->
                        FilterChip(
                            selected = walletId == w.id,
                            onClick = { walletId = w.id },
                            label = { Text(w.arabicName) }
                        )
                    }
                }

                IsoDateSelectorField(
                    isoDate = isoDate,
                    onIsoDateChange = {
                        isoDate = it
                        errorMessage = null
                    },
                    showQuickChips = true,
                    textFieldTestTag = "manual_date_input"
                )

                if (selectedType == TransactionType.INCOME) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isRefundOffset = !isRefundOffset
                                val targetType = if (isRefundOffset) TransactionType.EXPENSE else TransactionType.INCOME
                                selectedCategoryId = categories.firstOrNull { !it.isArchived && it.type == targetType }?.id
                            }
                    ) {
                        Checkbox(
                            checked = isRefundOffset,
                            onCheckedChange = { checked ->
                                isRefundOffset = checked
                                val targetType = if (checked) TransactionType.EXPENSE else TransactionType.INCOME
                                selectedCategoryId = categories.firstOrNull { !it.isArchived && it.type == targetType }?.id
                            }
                        )
                        Text(
                            text = "هذا المبلغ استرداد لمصروف سابق (يُخصم من إجمالي المصروفات)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Text(
                    text = "التصنيف:",
                    style = MaterialTheme.typography.labelLarge
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    eligibleCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = cat.id
                                userManuallyPickedCategory = true
                            },
                            label = { Text(cat.name) },
                            modifier = Modifier.testTag("manual_cat_${cat.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات اختيارية") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_notes_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("manual_validation_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanDesc = description.trim()
                    val minor = MoneyUtils.parseAmountToMinorUnits(amountText)
                    val dateEpoch = MoneyUtils.isoDateToEpochMillis(isoDate)
                    when {
                        cleanDesc.isEmpty() -> errorMessage = "يرجى إدخال وصف المعاملة"
                        minor == null || minor <= 0L -> errorMessage = "يرجى إدخال مبلغ صحيح أكبر من الصفر"
                        dateEpoch == null -> errorMessage = "يرجى إدخال تاريخ صحيح بالصيغة YYYY-MM-DD"
                        else -> {
                            onSave(
                                existingTransaction?.id,
                                cleanDesc,
                                amountText,
                                selectedType,
                                selectedCategoryId,
                                isoDate,
                                notes,
                                isRefundOffset,
                                walletId
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("manual_save_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("manual_cancel_button")
            ) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text("تأكيد الحذف")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_button")
            ) {
                Text("إلغاء")
            }
        }
    )
}
