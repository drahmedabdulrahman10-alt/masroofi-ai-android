package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionType
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.AppPreferencesState
import com.example.data.preferences.AutoBackupFrequency
import com.example.data.preferences.SupportedCurrencies
import com.example.data.preferences.ThemePreference
import com.example.domain.MoneyUtils
import com.example.ui.components.CategoryIconHelper
import com.example.ui.theme.MasroofiIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemesAndAppearanceSectionCard(
    prefs: AppPreferencesState,
    onUpdateColorTheme: (AppColorTheme) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onUpdateRefundMode: (RefundAccountingMode) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("themes_and_appearance_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = MasroofiIcons.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "السمات اللونية والمظهر (5 سمات)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اختر الطابع اللوني المفضل لك مع الوضع النهاري أو الليلي",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // UX-01: Visible 2-Column Responsive Grid displaying ALL 5 Themes simultaneously (Zero hidden scroll!)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("themes_lazy_row")
            ) {
                AppColorTheme.entries.chunked(2).forEach { rowThemes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowThemes.forEach { themeItem ->
                            val isSelected = prefs.colorTheme == themeItem
                            Surface(
                                onClick = { onUpdateColorTheme(themeItem) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .testTag("theme_card_${themeItem.name}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            Color(themeItem.swatchPrimaryHex),
                                                            Color(themeItem.swatchSecondaryHex)
                                                        )
                                                    )
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                )
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "مفعل",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = themeItem.arabicName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = themeItem.arabicSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text("إضاءة الواجهة:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = prefs.themePreference == ThemePreference.SYSTEM,
                    onClick = { onUpdateTheme(ThemePreference.SYSTEM) },
                    label = { Text("تلقائي") }
                )
                FilterChip(
                    selected = prefs.themePreference == ThemePreference.LIGHT,
                    onClick = { onUpdateTheme(ThemePreference.LIGHT) },
                    label = { Text("فاتح") }
                )
                FilterChip(
                    selected = prefs.themePreference == ThemePreference.DARK,
                    onClick = { onUpdateTheme(ThemePreference.DARK) },
                    label = { Text("داكن") }
                )
            }

            HorizontalDivider()

            Text("العملة الافتراضية:", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SupportedCurrencies.all.forEach { curr ->
                    FilterChip(
                        selected = prefs.currencyCode == curr.code,
                        onClick = { onUpdateCurrency(curr.code) },
                        label = { Text(curr.arabicName) },
                        modifier = Modifier.testTag("currency_chip_${curr.code}")
                    )
                }
            }

            Text("طريقة معالجة المبالغ المستردة:", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = prefs.refundAccountingMode == RefundAccountingMode.INCOME_CATEGORY,
                    onClick = { onUpdateRefundMode(RefundAccountingMode.INCOME_CATEGORY) },
                    label = { Text("تسجيل كفئة دخل (استرداد)") }
                )
                FilterChip(
                    selected = prefs.refundAccountingMode == RefundAccountingMode.EXPENSE_OFFSET,
                    onClick = { onUpdateRefundMode(RefundAccountingMode.EXPENSE_OFFSET) },
                    label = { Text("خصم مباشر من المصروفات") }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoriesManagementSectionCard(
    allCategoriesCount: Int,
    expenseCategoriesCount: Int,
    incomeCategoriesCount: Int,
    selectedCategoryTab: TransactionType,
    onSelectCategoryTab: (TransactionType) -> Unit,
    displayedCategories: List<CategoryEntity>,
    currentTabTotalCount: Int,
    showAllCategoriesInTab: Boolean,
    onToggleShowAll: () -> Unit,
    categoryTotalsMap: Map<String?, Long>,
    categoriesMap: Map<String, CategoryEntity>,
    currencySymbol: String,
    hideBalances: Boolean,
    selectedHomeYearMonth: String,
    activeMonthCategoryBudgets: List<BudgetEntity>,
    categoryRules: List<CategoryRuleEntity>,
    onAddNewCategory: () -> Unit,
    onEditCategory: (CategoryEntity) -> Unit,
    onToggleArchiveCategory: (CategoryEntity) -> Unit,
    onRequestDeleteCategory: (CategoryEntity) -> Unit,
    onOpenCategoryBudgetModal: () -> Unit,
    onDeleteBudget: (String) -> Unit,
    onDeleteLearnedRule: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("categories_management_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إدارة التصنيفات ($allCategoriesCount)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مقسمة حسب النوع لسهولة التعديل والأرشفة",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddNewCategory,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("add_category_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("جديد", maxLines = 1)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val expSelected = selectedCategoryTab == TransactionType.EXPENSE
                    Surface(
                        onClick = { onSelectCategoryTab(TransactionType.EXPENSE) },
                        color = if (expSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "المصروفات ($expenseCategoriesCount)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (expSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    val incSelected = selectedCategoryTab == TransactionType.INCOME
                    Surface(
                        onClick = { onSelectCategoryTab(TransactionType.INCOME) },
                        color = if (incSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "الدخل ($incomeCategoriesCount)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (incSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            displayedCategories.forEach { cat ->
                val catTotal = categoryTotalsMap[cat.id] ?: 0L
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = if (cat.isArchived) 0.22f else 0.45f
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(cat.colorHex).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CategoryIconHelper.getIcon(cat.iconName),
                                contentDescription = cat.name,
                                tint = Color(cat.colorHex),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (cat.isArchived) "${cat.name} (مؤرشف)" else cat.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "المسجل: ${MoneyUtils.formatMinorUnits(catTotal, currencySymbol, masked = hideBalances)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }

                        IconButton(
                            onClick = { onEditCategory(cat) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "تعديل التصنيف ${cat.name}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onToggleArchiveCategory(cat) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = if (cat.isArchived) MasroofiIcons.Unarchive else MasroofiIcons.Archive,
                                contentDescription = if (cat.isArchived) "استعادة التصنيف ${cat.name}" else "أرشفة التصنيف ${cat.name}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRequestDeleteCategory(cat) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = MasroofiIcons.DeleteOutline,
                                contentDescription = "حذف التصنيف ${cat.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (currentTabTotalCount > 5) {
                TextButton(
                    onClick = onToggleShowAll,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        if (showAllCategoriesInTab) {
                            "طي القائمة"
                        } else {
                            "عرض كل التصنيفات ($currentTabTotalCount)"
                        }
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ميزانيات التصنيفات ($selectedHomeYearMonth)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onOpenCategoryBudgetModal,
                    modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ميزانية تصنيف", maxLines = 1)
                }
            }

            if (activeMonthCategoryBudgets.isNotEmpty()) {
                activeMonthCategoryBudgets.forEach { budget ->
                    val catName = budget.categoryId?.let { categoriesMap[it]?.name } ?: "تصنيف"
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$catName: ${MoneyUtils.formatMinorUnits(budget.limitMinorUnits, currencySymbol, masked = hideBalances)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            IconButton(
                                onClick = { onDeleteBudget(budget.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = MasroofiIcons.DeleteOutline,
                                    contentDescription = "حذف ميزانية $catName",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (categoryRules.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "قواعد التصنيف المتعلمة تلقائياً (${categoryRules.size}):",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categoryRules.forEach { rule ->
                        val catName = categoriesMap[rule.categoryId]?.name ?: "غير مصنف"
                        InputChip(
                            selected = false,
                            onClick = { onDeleteLearnedRule(rule.keyword) },
                            label = {
                                Text(
                                    "${rule.keyword} ← $catName",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "حذف القاعدة ${rule.keyword}",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiProviderSettingsSectionCard(
    aiEnabled: Boolean,
    onAiEnabledChange: (Boolean) -> Unit,
    selectedProvider: AiProviderType,
    onSelectedProviderChange: (AiProviderType) -> Unit,
    geminiModel: String,
    onGeminiModelChange: (String) -> Unit,
    openRouterModel: String,
    onOpenRouterModelChange: (String) -> Unit,
    apiKeyInput: String,
    onApiKeyInputChange: (String) -> Unit,
    showApiKeyPlain: Boolean,
    onToggleShowApiKeyPlain: () -> Unit,
    autoSaveEnabled: Boolean,
    onAutoSaveEnabledChange: (Boolean) -> Unit,
    autoSaveConfidence: Float,
    onAutoSaveConfidenceChange: (Float) -> Unit,
    onAutoSaveConfidenceCommit: () -> Unit,
    aiSummaryEnabled: Boolean,
    onAiSummaryEnabledChange: (Boolean) -> Unit,
    maskedGeminiKey: String,
    maskedOpenRouterKey: String,
    hasGeminiKey: Boolean,
    hasOpenRouterKey: Boolean,
    isTestingConnection: Boolean,
    connectionTestMessage: String?,
    connectionTestSuccess: Boolean?,
    onRemoveApiKey: (AiProviderType) -> Unit,
    onTestConnection: () -> Unit,
    onSaveSettingsAndKey: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_provider_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إعدادات الذكاء الاصطناعي (AI)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "دعم Google Gemini و OpenRouter مع تشفير Android Keystore",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = aiEnabled,
                    onCheckedChange = onAiEnabledChange,
                    modifier = Modifier.testTag("ai_enabled_switch")
                )
            }

            HorizontalDivider()

            Text(
                text = "مزود الخدمة:",
                style = MaterialTheme.typography.labelLarge
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedProvider == AiProviderType.GEMINI,
                    onClick = { onSelectedProviderChange(AiProviderType.GEMINI) },
                    label = { Text("Google Gemini") },
                    modifier = Modifier.testTag("provider_chip_gemini")
                )
                FilterChip(
                    selected = selectedProvider == AiProviderType.OPENROUTER,
                    onClick = { onSelectedProviderChange(AiProviderType.OPENROUTER) },
                    label = { Text("OpenRouter") },
                    modifier = Modifier.testTag("provider_chip_openrouter")
                )
            }

            val currentMaskedKey = if (selectedProvider == AiProviderType.GEMINI) {
                maskedGeminiKey
            } else {
                maskedOpenRouterKey
            }
            val hasSavedKey = if (selectedProvider == AiProviderType.GEMINI) {
                hasGeminiKey
            } else {
                hasOpenRouterKey
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = MasroofiIcons.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "المفتاح المحفوظ: $currentMaskedKey",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (hasSavedKey) {
                    TextButton(
                        onClick = { onRemoveApiKey(selectedProvider) },
                        modifier = Modifier.testTag("remove_api_key_btn")
                    ) {
                        Text("حذف", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = onApiKeyInputChange,
                label = {
                    Text(
                        if (selectedProvider == AiProviderType.GEMINI) {
                            "مفتاح Gemini API (اختياري للتحديث)"
                        } else {
                            "مفتاح OpenRouter API (اختياري للتحديث)"
                        }
                    )
                },
                visualTransformation = if (showApiKeyPlain) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = onToggleShowApiKeyPlain) {
                        Icon(
                            imageVector = if (showApiKeyPlain) MasroofiIcons.VisibilityOff else MasroofiIcons.Visibility,
                            contentDescription = if (showApiKeyPlain) "إخفاء المفتاح" else "إظهار المفتاح"
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input_field")
            )

            if (selectedProvider == AiProviderType.GEMINI) {
                OutlinedTextField(
                    value = geminiModel,
                    onValueChange = onGeminiModelChange,
                    label = { Text("نموذج Gemini (مثال: gemini-2.5-flash)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_model_input")
                )
            } else {
                OutlinedTextField(
                    value = openRouterModel,
                    onValueChange = onOpenRouterModelChange,
                    label = { Text("نموذج OpenRouter (مثال: google/gemini-2.5-flash)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("openrouter_model_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الحفظ التلقائي (Auto-Save)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "يحفظ تلقائياً فقط المعاملات المكتملة عالية الثقة",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoSaveEnabled,
                    onCheckedChange = onAutoSaveEnabledChange,
                    modifier = Modifier.testTag("auto_save_switch")
                )
            }

            if (autoSaveEnabled) {
                Column {
                    Text(
                        text = "حد الثقة للحفظ التلقائي: ${(autoSaveConfidence * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = autoSaveConfidence,
                        onValueChange = onAutoSaveConfidenceChange,
                        onValueChangeFinished = onAutoSaveConfidenceCommit,
                        valueRange = 0.70f..0.99f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "تفعيل (ملخص ذكي) في التقارير",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = aiSummaryEnabled,
                    onCheckedChange = onAiSummaryEnabledChange
                )
            }

            if (connectionTestMessage != null) {
                Surface(
                    color = if (connectionTestSuccess == true) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connection_test_result_banner")
                ) {
                    Text(
                        text = connectionTestMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (connectionTestSuccess == true) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !isTestingConnection,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("test_ai_connection_btn")
                ) {
                    if (isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("اختبار الاتصال", maxLines = 1)
                }

                Button(
                    onClick = onSaveSettingsAndKey,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("save_ai_settings_btn")
                ) {
                    Text("حفظ الإعدادات", maxLines = 1)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MasroofiIcons.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "تُشفر مفاتيح API محلياً عبر Android Keystore ولا تُضمّن أبداً في ملفات النسخ الاحتياطي.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun BackupAndExportSectionCard(
    onExportJsonBackup: () -> Unit,
    onImportJsonBackup: () -> Unit,
    onExportCsv: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_export_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "النسخ الاحتياطي وتصدير البيانات",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "احفظ نسخة احتياطية كاملة (JSON) أو صدّر معاملاتك إلى جدول بيانات (CSV) متوافق مع Excel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExportJsonBackup,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("export_backup_json_btn")
                ) {
                    Icon(imageVector = MasroofiIcons.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تصدير JSON", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onImportJsonBackup,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("import_backup_json_btn")
                ) {
                    Icon(imageVector = MasroofiIcons.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("استعادة JSON", maxLines = 1)
                }
            }

            FilledTonalButton(
                onClick = onExportCsv,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
                    .testTag("export_csv_btn")
            ) {
                Icon(imageVector = MasroofiIcons.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("تصدير المعاملات إلى ملف جدول (CSV)")
            }
        }
    }
}

@Composable
internal fun AutoBackupSectionCard(
    prefs: AppPreferencesState,
    isRunningAutoBackup: Boolean,
    onPickFolder: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectFrequency: (AutoBackupFrequency) -> Unit,
    onRunBackupNow: () -> Unit
) {
    val hasFolder = !prefs.autoBackupTreeUri.isNullOrBlank()
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auto_backup_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "النسخ الاحتياطي التلقائي",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "حفظ نسخة محلية تلقائياً في مجلد على جهازك (يحتفظ بآخر 10 نسخ).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = prefs.autoBackupEnabled,
                    onCheckedChange = { checked ->
                        if (checked && !hasFolder) {
                            onPickFolder()
                        } else {
                            onToggleEnabled(checked)
                        }
                    },
                    modifier = Modifier.testTag("auto_backup_toggle")
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (hasFolder) {
                            "المجلد المختار: ${prefs.autoBackupFolderName ?: "مجلد النسخ الاحتياطي"}"
                        } else {
                            "لم يتم اختيار مجلد الحفظ بعد"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (prefs.lastAutoBackupAt != null) {
                        Text(
                            text = "آخر نسخة تلقائية: ${MoneyUtils.formatArabicReadableDate(prefs.lastAutoBackupAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!prefs.lastAutoBackupError.isNullOrBlank()) {
                        Text(
                            text = prefs.lastAutoBackupError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickFolder,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("pick_auto_backup_folder_btn")
                ) {
                    Text("اختيار مجلد الحفظ", maxLines = 1)
                }

                Button(
                    onClick = onRunBackupNow,
                    enabled = hasFolder && !isRunningAutoBackup,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .testTag("run_auto_backup_now_btn")
                ) {
                    if (isRunningAutoBackup) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("نسخ الآن", maxLines = 1)
                }
            }

            Text("تكرار النسخ التلقائي:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoBackupFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = prefs.autoBackupFrequency == freq,
                        onClick = { onSelectFrequency(freq) },
                        label = { Text(freq.arabicLabel) },
                        modifier = Modifier.testTag("auto_backup_freq_${freq.name}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryEditDialog(
    existingCategory: CategoryEntity?,
    initialType: TransactionType = TransactionType.EXPENSE,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        type: TransactionType,
        iconName: String,
        colorHex: Long,
        isArchived: Boolean
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existingCategory?.name ?: "") }
    var type by rememberSaveable {
        mutableStateOf(existingCategory?.type ?: initialType)
    }
    var iconName by rememberSaveable {
        mutableStateOf(existingCategory?.iconName ?: "category")
    }
    var colorHex by rememberSaveable {
        mutableLongStateOf(existingCategory?.colorHex ?: 0xFF0F766EL)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existingCategory != null) "تعديل التصنيف" else "إضافة تصنيف جديد")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم التصنيف") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TransactionType.EXPENSE,
                        onClick = { type = TransactionType.EXPENSE },
                        label = { Text("مصروف") }
                    )
                    FilterChip(
                        selected = type == TransactionType.INCOME,
                        onClick = { type = TransactionType.INCOME },
                        label = { Text("دخل") }
                    )
                }

                Text("الأيقونة:", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CategoryIconHelper.availableIcons.forEach { (key, label) ->
                        val isSelected = iconName == key
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { iconName = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CategoryIconHelper.getIcon(key),
                                contentDescription = label,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("اللون:", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CategoryIconHelper.availableColorsWithNames.forEach { (hex, colorLabel) ->
                        val isSelected = colorHex == hex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { colorHex = hex }
                                .semantics {
                                    contentDescription = if (isSelected) "لون $colorLabel (محدد)" else "لون $colorLabel"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (isSelected) 3.dp else 0.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existingCategory?.id,
                        name,
                        type,
                        iconName,
                        colorHex,
                        existingCategory?.isArchived ?: false
                    )
                },
                modifier = Modifier.testTag("save_category_confirm_btn")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
