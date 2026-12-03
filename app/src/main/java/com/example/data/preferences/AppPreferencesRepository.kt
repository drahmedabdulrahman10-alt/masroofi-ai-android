package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.RefundAccountingMode
import com.example.domain.SpendingPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.masroofiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "masroofi_preferences"
)

enum class AiProviderType {
    GEMINI,
    OPENROUTER
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppColorTheme(
    val arabicName: String,
    val arabicSubtitle: String,
    val swatchPrimaryHex: Long,
    val swatchSecondaryHex: Long
) {
    EMERALD("الزمرد الكلاسيكي", "أخضر مالي متوازن", 0xFF0F766EL, 0xFF2DD4BFL),
    ROYAL_SAPPHIRE("الياقوت الملكي", "أزرق مصرفي أنيق", 0xFF1D4ED8L, 0xFF60A5FAL),
    NILE_GOLD("ذهب النيل", "ذهبي دافئ وفخم", 0xFFB45309L, 0xFFFBBF24L),
    AMETHYST("الأرجواني العصري", "بنفسجي حديث", 0xFF6D28D9L, 0xFFC084FCL),
    AMOLED_MIDNIGHT("الأسود الفائق AMOLED", "تباين عالٍ وتوفير بطارية", 0xFF059669L, 0xFF000000L)
}

data class SupportedCurrency(
    val code: String,
    val symbol: String,
    val arabicName: String
)

object SupportedCurrencies {
    val EGP = SupportedCurrency("EGP", "ج.م", "جنيه مصري (ج.م)")
    val SAR = SupportedCurrency("SAR", "ر.س", "ريال سعودي (ر.س)")
    val AED = SupportedCurrency("AED", "د.إ", "درهم إماراتي (د.إ)")
    val USD = SupportedCurrency("USD", "$", "دولار أمريكي ($)")
    val EUR = SupportedCurrency("EUR", "€", "يورو (€)")

    val all = listOf(EGP, SAR, AED, USD, EUR)

    fun fromCode(code: String): SupportedCurrency =
        all.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EGP
}

enum class AutoBackupFrequency(val arabicLabel: String, val intervalMillis: Long) {
    DAILY("يومي", 24L * 60L * 60L * 1000L),
    WEEKLY("أسبوعي", 7L * 24L * 60L * 60L * 1000L)
}

data class AppPreferencesState(
    val currencyCode: String = "EGP",
    val currencySymbol: String = "ج.م",
    val openingBalanceMinorUnits: Long = 0L,
    val openingBalanceConfigured: Boolean = false,
    val aiEnabled: Boolean = true,
    val selectedProvider: AiProviderType = AiProviderType.GEMINI,
    val geminiModelId: String = "gemini-2.5-flash",
    val openRouterModelId: String = "google/gemini-2.5-flash",
    val autoSaveEnabled: Boolean = false,
    val autoSaveConfidenceThreshold: Float = 0.90f,
    val aiSummaryEnabled: Boolean = true,
    val refundAccountingMode: RefundAccountingMode = RefundAccountingMode.INCOME_CATEGORY,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.EMERALD,
    val hideBalances: Boolean = false,
    val categoriesSeeded: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String? = null,
    val autoBackupFolderName: String? = null,
    val autoBackupFrequency: AutoBackupFrequency = AutoBackupFrequency.DAILY,
    val lastAutoBackupAt: Long? = null,
    val lastAutoBackupError: String? = null,
    val lastBackupAt: Long? = null,
    val backupBannerDismissedUntil: Long = 0L,
    val spendingPlan: SpendingPlan? = null
)

class AppPreferencesRepository(
    private val context: Context,
    val secureKeyStorage: SecureKeyStorage = SecureKeyStorage(context),
    private val dataStore: DataStore<Preferences> = context.masroofiDataStore
) {

    private object Keys {
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val OPENING_BALANCE_MINOR = longPreferencesKey("opening_balance_minor")
        val OPENING_BALANCE_CONFIGURED = booleanPreferencesKey("opening_balance_configured")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val SELECTED_PROVIDER = stringPreferencesKey("selected_provider")
        val GEMINI_MODEL_ID = stringPreferencesKey("gemini_model_id")
        val OPENROUTER_MODEL_ID = stringPreferencesKey("openrouter_model_id")
        val AUTO_SAVE_ENABLED = booleanPreferencesKey("auto_save_enabled")
        val AUTO_SAVE_CONFIDENCE = floatPreferencesKey("auto_save_confidence")
        val AI_SUMMARY_ENABLED = booleanPreferencesKey("ai_summary_enabled")
        val REFUND_MODE = stringPreferencesKey("refund_accounting_mode")
        val THEME_PREF = stringPreferencesKey("theme_preference")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val CATEGORIES_SEEDED = booleanPreferencesKey("categories_seeded")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val AUTO_BACKUP_FOLDER_NAME = stringPreferencesKey("auto_backup_folder_name")
        val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
        val LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val BACKUP_BANNER_DISMISSED_UNTIL = longPreferencesKey("backup_banner_dismissed_until")
        val SPENDING_PLAN_AMOUNT_MINOR = longPreferencesKey("spending_plan_amount_minor")
        val SPENDING_PLAN_START_ISO = stringPreferencesKey("spending_plan_start_iso")
        val SPENDING_PLAN_END_ISO = stringPreferencesKey("spending_plan_end_iso")
        val SPENDING_PLAN_AUTO_RENEW = booleanPreferencesKey("spending_plan_auto_renew")
        val SPENDING_PLAN_CREATED_AT = longPreferencesKey("spending_plan_created_at")
    }

    val preferencesFlow: Flow<AppPreferencesState> = dataStore.data.map { prefs ->
        val code = prefs[Keys.CURRENCY_CODE] ?: "EGP"
        val currency = SupportedCurrencies.fromCode(code)
        val provider = runCatching {
            AiProviderType.valueOf(prefs[Keys.SELECTED_PROVIDER] ?: AiProviderType.GEMINI.name)
        }.getOrDefault(AiProviderType.GEMINI)
        val refundMode = runCatching {
            RefundAccountingMode.valueOf(
                prefs[Keys.REFUND_MODE] ?: RefundAccountingMode.INCOME_CATEGORY.name
            )
        }.getOrDefault(RefundAccountingMode.INCOME_CATEGORY)
        val themePref = runCatching {
            ThemePreference.valueOf(prefs[Keys.THEME_PREF] ?: ThemePreference.SYSTEM.name)
        }.getOrDefault(ThemePreference.SYSTEM)
        val colorTheme = runCatching {
            AppColorTheme.valueOf(prefs[Keys.COLOR_THEME] ?: AppColorTheme.EMERALD.name)
        }.getOrDefault(AppColorTheme.EMERALD)
        val autoBackupFrequency = runCatching {
            AutoBackupFrequency.valueOf(
                prefs[Keys.AUTO_BACKUP_FREQUENCY] ?: AutoBackupFrequency.DAILY.name
            )
        }.getOrDefault(AutoBackupFrequency.DAILY)

        val planAmount = prefs[Keys.SPENDING_PLAN_AMOUNT_MINOR]
        val planStart = prefs[Keys.SPENDING_PLAN_START_ISO]?.takeIf { it.isNotBlank() }
        val planEnd = prefs[Keys.SPENDING_PLAN_END_ISO]?.takeIf { it.isNotBlank() }
        val spendingPlan = if (planAmount != null && planAmount > 0L && planStart != null && planEnd != null) {
            SpendingPlan(
                amountMinorUnits = planAmount,
                startIsoDate = planStart,
                endIsoDate = planEnd,
                autoRenew = prefs[Keys.SPENDING_PLAN_AUTO_RENEW] ?: false,
                createdAt = prefs[Keys.SPENDING_PLAN_CREATED_AT] ?: 0L
            )
        } else {
            null
        }

        AppPreferencesState(
            currencyCode = currency.code,
            currencySymbol = currency.symbol,
            openingBalanceMinorUnits = prefs[Keys.OPENING_BALANCE_MINOR] ?: 0L,
            openingBalanceConfigured = prefs[Keys.OPENING_BALANCE_CONFIGURED] ?: false,
            aiEnabled = prefs[Keys.AI_ENABLED] ?: true,
            selectedProvider = provider,
            geminiModelId = prefs[Keys.GEMINI_MODEL_ID]?.takeIf { it.isNotBlank() }
                ?: "gemini-2.5-flash",
            openRouterModelId = prefs[Keys.OPENROUTER_MODEL_ID]?.takeIf { it.isNotBlank() }
                ?: "google/gemini-2.5-flash",
            autoSaveEnabled = prefs[Keys.AUTO_SAVE_ENABLED] ?: false,
            autoSaveConfidenceThreshold = (prefs[Keys.AUTO_SAVE_CONFIDENCE] ?: 0.90f)
                .coerceIn(0.50f, 0.99f),
            aiSummaryEnabled = prefs[Keys.AI_SUMMARY_ENABLED] ?: true,
            refundAccountingMode = refundMode,
            themePreference = themePref,
            colorTheme = colorTheme,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            categoriesSeeded = prefs[Keys.CATEGORIES_SEEDED] ?: false,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
            autoBackupTreeUri = prefs[Keys.AUTO_BACKUP_TREE_URI]?.takeIf { it.isNotBlank() },
            autoBackupFolderName = prefs[Keys.AUTO_BACKUP_FOLDER_NAME]?.takeIf { it.isNotBlank() },
            autoBackupFrequency = autoBackupFrequency,
            lastAutoBackupAt = prefs[Keys.LAST_AUTO_BACKUP_AT],
            lastAutoBackupError = prefs[Keys.LAST_AUTO_BACKUP_ERROR]?.takeIf { it.isNotBlank() },
            lastBackupAt = prefs[Keys.LAST_BACKUP_AT],
            backupBannerDismissedUntil = prefs[Keys.BACKUP_BANNER_DISMISSED_UNTIL] ?: 0L,
            spendingPlan = spendingPlan
        )
    }

    suspend fun getSnapshot(): AppPreferencesState = preferencesFlow.first()

    suspend fun setCurrency(currencyCode: String) {
        val valid = SupportedCurrencies.fromCode(currencyCode)
        dataStore.edit { prefs ->
            prefs[Keys.CURRENCY_CODE] = valid.code
        }
    }

    suspend fun setOpeningBalance(minorUnits: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.OPENING_BALANCE_MINOR] = minorUnits
            prefs[Keys.OPENING_BALANCE_CONFIGURED] = true
        }
    }

    suspend fun setAiConfiguration(
        aiEnabled: Boolean,
        provider: AiProviderType,
        geminiModelId: String,
        openRouterModelId: String,
        autoSaveEnabled: Boolean,
        autoSaveConfidence: Float,
        aiSummaryEnabled: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = aiEnabled
            prefs[Keys.SELECTED_PROVIDER] = provider.name
            prefs[Keys.GEMINI_MODEL_ID] = geminiModelId.trim().ifEmpty { "gemini-2.5-flash" }
            prefs[Keys.OPENROUTER_MODEL_ID] =
                openRouterModelId.trim().ifEmpty { "google/gemini-2.5-flash" }
            prefs[Keys.AUTO_SAVE_ENABLED] = autoSaveEnabled
            prefs[Keys.AUTO_SAVE_CONFIDENCE] = autoSaveConfidence.coerceIn(0.50f, 0.99f)
            prefs[Keys.AI_SUMMARY_ENABLED] = aiSummaryEnabled
        }
    }

    suspend fun setRefundAccountingMode(mode: RefundAccountingMode) {
        dataStore.edit { prefs ->
            prefs[Keys.REFUND_MODE] = mode.name
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_PREF] = theme.name
        }
    }

    suspend fun setColorTheme(colorTheme: AppColorTheme) {
        dataStore.edit { prefs ->
            prefs[Keys.COLOR_THEME] = colorTheme.name
        }
    }

    suspend fun setHideBalances(hidden: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.HIDE_BALANCES] = hidden
        }
    }

    suspend fun markCategoriesSeeded() {
        dataStore.edit { prefs ->
            prefs[Keys.CATEGORIES_SEEDED] = true
        }
    }

    suspend fun setAutoBackupFolder(treeUri: String, folderName: String) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_TREE_URI] = treeUri
            prefs[Keys.AUTO_BACKUP_FOLDER_NAME] = folderName
            prefs[Keys.AUTO_BACKUP_ENABLED] = true
            prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            }
        }
    }

    suspend fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_FREQUENCY] = frequency.name
        }
    }

    suspend fun recordAutoBackupSuccess(timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_BACKUP_AT] = timestampMillis
            prefs[Keys.LAST_BACKUP_AT] = timestampMillis
            prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
        }
    }

    suspend fun recordAutoBackupFailure(errorMessage: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_BACKUP_ERROR] = errorMessage
        }
    }

    suspend fun recordManualBackupSuccess(timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_AT] = timestampMillis
        }
    }

    suspend fun dismissBackupBannerUntil(untilTimestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.BACKUP_BANNER_DISMISSED_UNTIL] = untilTimestampMillis
        }
    }

    suspend fun setSpendingPlan(plan: SpendingPlan) {
        dataStore.edit { prefs ->
            prefs[Keys.SPENDING_PLAN_AMOUNT_MINOR] = plan.amountMinorUnits
            prefs[Keys.SPENDING_PLAN_START_ISO] = plan.startIsoDate
            prefs[Keys.SPENDING_PLAN_END_ISO] = plan.endIsoDate
            prefs[Keys.SPENDING_PLAN_AUTO_RENEW] = plan.autoRenew
            prefs[Keys.SPENDING_PLAN_CREATED_AT] = plan.createdAt
        }
    }

    suspend fun clearSpendingPlan() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.SPENDING_PLAN_AMOUNT_MINOR)
            prefs.remove(Keys.SPENDING_PLAN_START_ISO)
            prefs.remove(Keys.SPENDING_PLAN_END_ISO)
            prefs.remove(Keys.SPENDING_PLAN_AUTO_RENEW)
            prefs.remove(Keys.SPENDING_PLAN_CREATED_AT)
        }
    }

    suspend fun restoreBackupSettings(
        currencyCode: String,
        openingBalanceMinorUnits: Long,
        openingBalanceConfigured: Boolean,
        refundMode: RefundAccountingMode
    ) {
        val valid = SupportedCurrencies.fromCode(currencyCode)
        dataStore.edit { prefs ->
            prefs[Keys.CURRENCY_CODE] = valid.code
            prefs[Keys.OPENING_BALANCE_MINOR] = openingBalanceMinorUnits
            prefs[Keys.OPENING_BALANCE_CONFIGURED] = openingBalanceConfigured
            prefs[Keys.REFUND_MODE] = refundMode.name
            prefs[Keys.CATEGORIES_SEEDED] = true
        }
    }
}
