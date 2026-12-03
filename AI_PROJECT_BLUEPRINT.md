# AI_PROJECT_BLUEPRINT.md — Masroofi AI (مصروفي الذكي)

> **Purpose:** Authoritative architectural constitution, fragile-invariants contract, and numbered remediation ledger for AI coding agents working on **Masroofi AI (`com.aistudio.masroofiai.egxfin`)**.
> **Audit Mode When Generated:** `STRICT READ-ONLY` (Zero existing source files were modified to produce this blueprint).
> **Baseline Verification Status:** `22/22` unit & Robolectric Compose tests passing (`:app:testDebugUnitTest`), Room schema `v3` exported, APK verified on physical device (`Samsung Galaxy A23` / `SM-A235F`, Android 14).

---

## 1. Architecture & Data Flow Map

### 1.1 Tech Stack & Build Configuration
- **Platform:** Native Android (`minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`)
- **Language & Compiler:** Kotlin `2.2.10`, Java `17` target + `coreLibraryDesugaring` (`desugar_jdk_libs:2.1.4` for `java.time` on API 24–25), KSP `2.3.5`
- **Build System:** Android Gradle Plugin `9.1.1`, Gradle `9.3.1` (`gradle/libs.versions.toml`, `app/build.gradle.kts`)
- **UI Layer:** Jetpack Compose (`compose-bom:2024.09.00`) + Material 3, single-Activity architecture, forced RTL (`LayoutDirection.Rtl`), bundled variable `Cairo` Arabic/Latin font (`res/font/cairo.ttf`) with tabular numerals (`tnum`)
- **Local Persistence:**
  - **Relational Ledger:** Room SQLite `2.7.0` (`MasroofiDatabase`, `version = 3`, schemas exported to `app/schemas/com.example.data.local.MasroofiDatabase/{2,3}.json`)
  - **User Preferences:** Jetpack DataStore Preferences `1.1.7` (`AppPreferencesRepository`)
  - **API Credentials:** Hardware-backed `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit key) storing Base64 `GCM:<iv>:<ciphertext>` in `SharedPreferences("masroofi_secure_keys")` (`SecureKeyStorage`)
- **Networking & Serialization:** OkHttp `4.12.0` (singleton `sharedOkHttpClient`), streaming Moshi `1.15.2` (`JsonReader` / `JsonWriter` — zero reflection) + `org.json` for AI REST payloads (`Google Gemini v1beta` & `OpenRouter v1`)
- **Speech Input:** Android `SpeechRecognizer` (`ar-EG` free-form speech-to-text on-device/system service; raw audio is never sent to LLM APIs)

### 1.2 Actual Directory & File Map
```text
c:\projects\masroofi-ai (1)\
├── build.gradle.kts                          # Root plugin declarations (AGP, Kotlin Compose, KSP)
├── settings.gradle.kts                       # Repositories & single module include(":app")
├── gradle.properties                         # JVM args, config cache, leftover googleServices flag
├── gradle/
│   ├── libs.versions.toml                    # Version catalog
│   └── wrapper/gradle-wrapper.properties     # Wrapper properties (NOTE: gradlew scripts & jar missing)
├── .aistudio/                                # [LEFTOVER] Old AI Studio brain planning artifacts
├── .env.example                              # [LEFTOVER] Old build-time GEMINI_API_KEY template
├── metadata.json                             # [LEFTOVER] AI Studio web-frame metadata
├── PROJECT_AUDIT_REPORT.md                   # Previous initial audit report
├── masroofi_ui_ux_prototype.html             # Approved UI/UX v2.0 HTML prototype
└── app/
    ├── build.gradle.kts                      # Module config, signingConfigs, R8, KSP Room schema arg
    ├── proguard-rules.pro                    # R8 keep rules for Room, Coroutines, OkHttp/Moshi
    ├── schemas/com.example.data.local.MasroofiDatabase/
    │   ├── 2.json                            # Exported Room v2 schema
    │   └── 3.json                            # Exported Room v3 schema (adds transactions.walletId)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml           # Permissions (INTERNET, ACCESS_NETWORK_STATE, RECORD_AUDIO) + MainActivity
        │   ├── res/
        │   │   ├── font/cairo.ttf            # Full Arabic+Latin variable Cairo font (599 KB)
        │   │   ├── values/{strings,colors,themes}.xml
        │   │   └── xml/{backup_rules,data_extraction_rules}.xml
        │   └── java/com/example/
        │       ├── MainActivity.kt           # Entry Activity -> MasroofiViewModel.Factory -> MasroofiApp
        │       ├── data/
        │       │   ├── local/
        │       │   │   ├── Entities.kt       # TransactionEntity, CategoryEntity, BudgetEntity, CategoryRuleEntity, DefaultCategories, DefaultWallets
        │       │   │   ├── MasroofiDao.kt    # @Upsert & @Transaction Room queries
        │       │   │   └── MasroofiDatabase.kt # Room singleton + MIGRATION_1_2 + MIGRATION_2_3
        │       │   ├── preferences/
        │       │   │   ├── AppPreferencesRepository.kt # DataStore state (Currency, Theme, AppColorTheme, AI config, Opening Balance, HideBalances)
        │       │   │   └── SecureKeyStorage.kt # AndroidKeyStore AES-GCM API key encryption + RAM cache
        │       │   ├── backup/
        │       │   │   └── BackupExportManager.kt # Moshi streaming JSON backup/restore + formula-safe UTF-8 BOM CSV export
        │       │   └── repository/
        │       │       └── FinanceRepository.kt # Single source of truth coordinator (Room + DataStore + AI + Backups)
        │       ├── domain/
        │       │   ├── MoneyUtils.kt         # BigDecimal minor-unit parsing/formatting, Arabic digit normalization, java.time helpers
        │       │   ├── FinancialCalculator.kt # Pure accounting math, refund surplus invariant, budgets, burn-rate forecast, trends
        │       │   └── ai/
        │       │       ├── AiModels.kt       # ProposedTransactionDraft, AiParseResult, AiServiceException, AiProviderClient
        │       │       ├── AiProviderClients.kt # RemoteAiProviderClient (Gemini responseSchema + OpenRouter JSON mode)
        │       │       └── EgyptianArabicLocalParser.kt # Offline Egyptian Arabic/SMS NLP parser + AI JSON validator
        │       └── ui/
        │           ├── MasroofiApp.kt        # Root theme wrapper, destination router, bottom bar with raised center AI button, global dialogs
        │           ├── viewmodel/MasroofiViewModel.kt # Unidirectional StateFlow (computedLedgerFlow on Dispatchers.Default)
        │           ├── theme/{Color,Theme,Type}.kt # 5 Light/Dark color themes, MasroofiFinanceColors, RTL + Cairo Typography
        │           ├── speech/MasroofiSpeechHelper.kt # SpeechRecognizer lifecycle wrapper
        │           ├── components/CommonComponents.kt # TransactionItemCard, Donut/Bar & Daily charts, IsoDateSelectorField, ManualTransactionDialog
        │           └── screens/
        │               ├── HomeScreen.kt     # Wallet pills, Bento Hero card, Quick Actions, Budget + BurnRate, Donut, Recent txs
        │               ├── TransactionsScreen.kt # Search, Type/Wallet/Category/Amount/Date filters, date-grouped ledger
        │               ├── ReportsScreen.kt  # Period chips, equal-height 3-stat row, Smart Summary, Category drilldown, Daily trend
        │               ├── AiEntrySheetScreen.kt # Voice/Clipboard/Text multi-entry, 3-stat batch review, editable draft cards
        │               └── SettingsAndCategoriesScreen.kt # 5-Theme gallery, Appearance/Currency/Refund, Segmented Categories, AI config, Backup/CSV
        ├── test/java/com/example/
        │   ├── ExampleUnitTest.kt            # 17 pure JVM tests (math, parser, SMS, compound Arabic numbers, CSV security)
        │   └── ExampleRobolectricTest.kt     # 5 Robolectric + Compose UI integration tests
        └── androidTest/java/com/example/
            └── ExampleInstrumentedTest.kt    # Boilerplate template stub
```

### 1.3 End-to-End Runtime Data Flow
1. **Startup:** `MainActivity.onCreate` instantiates `MasroofiViewModel` via `MasroofiViewModel.Factory(applicationContext)` (`MainActivity.kt:L16-19`), wiring `MasroofiDatabase.getInstance`, `AppPreferencesRepository`, and `FinanceRepository`.
2. **Initialization:** `MasroofiViewModel.init` (`MasroofiViewModel.kt:L192-197`) seeds the 15 default Arabic categories if needed (`FinanceRepository.ensureDefaultCategoriesSeeded`) and loads masked API-key metadata on `Dispatchers.IO`.
3. **Reactive State Pipeline:**
   - `computedLedgerFlow` (`MasroofiViewModel.kt:L216-306`) combines `preferencesFlow`, `allCategoriesFlow`, `allTransactionsFlow`, `allBudgetsFlow`, and `analyticsFilterState` on `Dispatchers.Default`, invoking `FinancialCalculator.buildSummary(...)` to produce `homeSummary`, `reportSummary`, `filteredHistoryTransactions`, and `quickTemplates`.
   - `uiState` (`MasroofiViewModel.kt:L308-356`) merges `computedLedgerFlow` with `categoryRulesFlow`, `keyMetadataState`, and `transientState` into a single `StateFlow<MasroofiUiState>` collected via `collectAsStateWithLifecycle()` in `MasroofiApp.kt:L119`.
4. **Write Paths:**
   - **Manual Entry:** `ManualTransactionDialog` → `viewModel.saveManualTransaction` → `FinanceRepository.saveManualTransaction` (Mutex + duplicate check + category verification) → `dao.upsertTransaction`.
   - **AI / Voice Batch Entry:** `MasroofiSpeechHelper` / text / clipboard → `viewModel.analyzeAiInput` → `FinanceRepository.parseMultiTransactionsWithAi` → either `RemoteAiProviderClient` (validated through `EgyptianArabicLocalParser.validateAndMapAiJsonResponse`) or offline `EgyptianArabicLocalParser.parseNaturalText` → user edits drafts in `AiEntrySheetScreen` → `FinanceRepository.saveReviewedBatchTransactions` → atomic `dao.insertBatchWithIdempotency(batchOperationId, entities)`.

---

## 2. Canonical Project Rules (المصدر الوحيد للحقيقة)

Every future modification MUST obey these canonical patterns and NEVER reintroduce deprecated patterns:

| Concern | Canonical Pattern (MUST USE) | Forbidden Anti-Pattern (NEVER USE) |
| :--- | :--- | :--- |
| **Monetary Storage & Math** | Store & sum amounts strictly as `Long` minor units (`100L = 1.00`) parsed via `MoneyUtils.parseAmountToMinorUnits` (`BigDecimal` `HALF_UP`) and aggregated via `FinancialCalculator`. | Never use `Float` or `Double` to store or sum money; never mix foreign-currency minor units (`1 USD != 1 EGP`). |
| **Room Persistence** | Use `@Upsert` (`MasroofiDao.kt:L32-36, L69-73, L108-112, L130-134`) for all entity creates/updates; wrap multi-step writes in `@Transaction`. | **NEVER** use `@Insert(onConflict = OnConflictStrategy.REPLACE)` on `CategoryEntity` — SQLite `REPLACE` deletes the parent row first and triggers `ForeignKey.SET_NULL` on all linked `transactions`! |
| **AI Output Handling** | Treat LLM output as untrusted text. Validate JSON via streaming Moshi `JsonReader` in `EgyptianArabicLocalParser.validateAndMapAiJsonResponse`, verify `categoryId` against non-archived Room categories of matching `TransactionType`, and never invent missing amounts. | Never auto-create categories from AI responses, never fabricate amounts when `amount` is missing, and never use reflection-based `moshi-kotlin`. |
| **API Key Security** | Store user API keys exclusively via `SecureKeyStorage` (`AndroidKeyStore` `AES/GCM/NoPadding`). Pass Gemini keys in `x-goog-api-key` HTTP header. | Never store keys in `DataStore`, plaintext `SharedPreferences`, `.env`, `BuildConfig`, URL query params (`?key=`), logs, or JSON backups. |
| **UI Layout & Typography** | Wrap screens in `MasroofiTheme` (`LayoutDirection.Rtl` + `CairoFontFamily` with `tnum`). Use `Modifier.defaultMinSize(minHeight = 46.dp..50.dp)` on buttons and `IntrinsicSize.Min` + `fillMaxHeight()` on side-by-side stat cards. | Never use fixed `.height(48.dp)` on buttons containing Arabic text (clips under Samsung One UI font scaling & High Contrast Fonts). |
| **Dependency Injection in Tests** | Inject `Room.inMemoryDatabaseBuilder`, `InMemoryPreferencesDataStore` (`DataStore<Preferences>`), and `customAiClientOverride` into `AppPreferencesRepository` / `FinanceRepository`. | Never rely on top-level `Context.masroofiDataStore` file singletons inside JVM/Robolectric tests (causes cross-test pollution and Windows NTFS file-rename locks). |

---

## 3. Fragile Zones & Do-Not-Break Invariants

1. **AI Studio Signing Configuration (`app/build.gradle.kts:L21-54`):**
   - Comments explicitly warn: *"Do not remove or modify these signingConfigs / signingConfig assignments."* Keep `signingConfigs.create("release")` and `signingConfigs.create("debugConfig")` intact.
2. **Room Schema & Migration Chain (`MasroofiDatabase.kt:L11-63` & `app/schemas/`):**
   - Production devices already have `version = 3` (`masroofi_finance.db`). Changing any `@Entity` field or `@Index` in `Entities.kt` without incrementing `version` and adding `MIGRATION_3_4` will crash the app on launch (`IllegalStateException: Room cannot verify the data integrity`).
3. **Accounting Balance Identity (`FinancialCalculator.kt:L91-142`):**
   - For any set of same-currency transactions, `calculateTotalIncome(txs) - calculateTotalExpenses(txs)` MUST equal the exact net cash flow even when `isRefundOffset = true` transactions exceed gross expenses in a given period (`excessRefundSurplus` at `L109`). Do not break this invariant.
4. **Idempotent Batch Commits (`MasroofiDao.kt:L86-99`):**
   - `insertBatchWithIdempotency(batchOperationId, transactions)` prevents double-saving AI batches on rapid taps or retries. Keep `batchOperationId` stable per `AiParseResult`.
5. **Compose UI Test Tags (`ExampleRobolectricTest.kt`):**
   - Preserve these `testTag` identifiers when refactoring UI components: `current_balance_card`, `bottom_nav_ai_fab`, `home_screen_list`, `quick_action_ai_entry`, `ai_input_textfield`, `ai_entry_screen_list`, `ai_analyze_button`, `ai_entry_close_button`, `nav_tab_home`, `nav_tab_transactions`, `nav_tab_reports`, `nav_tab_settings`, `settings_screen_list`, `themes_and_appearance_section`, `themes_lazy_row`, `theme_card_<NAME>`.
6. **Windows Host Build Invocation:**
   - Because `gradle-wrapper.jar` / `gradlew.bat` are currently absent from `gradle/wrapper/`, invoke the cached Gradle 9.3.1 binary with `JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"` and `ANDROID_HOME="C:\Users\dr011\AppData\Local\Android\Sdk"` until `LEFT-04` restores wrapper scripts.

---

## 4. Master Remediation Ledger (سجل الإصلاحات المرقّم)

Every ID below matches `vibe-audit-slides.html` 1-to-1.

### Summary Table

| ID | Category | Severity | File(s) & Lines | Short Summary | Phase | Status |
| :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| `DEAD-01` | Dead Code | Cleanup | `app/src/main/res/values/strings.xml:L3-18`, `colors.xml:L3-4` | 16 unused `<string>` entries & 2 unused `<color>` entries never referenced in code or XML | 1 | `[DONE]` |
| `DEAD-02` | Dead Code | Cleanup | `AppPreferencesRepository.kt:L163-168` | Orphaned `clearOpeningBalance()` function with zero callers | 1 | `[DONE]` |
| `DEAD-03` | Dead Code | Cleanup | `CommonComponents.kt:L135`, `SecureKeyStorage.kt:L86` | Unused `CategoryIconHelper.availableColors` list & unused `SecureKeyStorage.hasApiKey()` | 1 | `[DONE]` |
| `DEAD-04` | Dead Code | Cleanup | `gradle/libs.versions.toml:L15`, `app/build.gradle.kts:L89,L118`, `AndroidManifest.xml:L6` | Unused `roomKtx` version key, unused Compose `@Preview` tooling dependencies, unused `ACCESS_NETWORK_STATE` permission | 1 | `[DONE]` |
| `BUG-01` | Bug / Data Loss | **Critical** | `FinanceRepository.kt:L490-505` | `RestoreMode.MERGE_BY_ID` unconditionally overwrites current `openingBalanceMinorUnits`, `currencyCode`, and `refundAccountingMode` | 2 | `[DONE]` |
| `BUG-02` | Bug / AI Logic | **High** | `AiProviderClients.kt:L213-261,L362-386`, `EgyptianArabicLocalParser.kt:L840-954` | Remote AI schema/prompt omits `walletId`, causing Gemini/OpenRouter parses to lose `"انستاباي"` / `"فودافون كاش"` and default to `CASH` | 2 | `[DONE]` |
| `BUG-03` | Bug / Logic | Medium | `FinanceRepository.kt:L95-102`, `MasroofiViewModel.kt:L403-420` | Manual duplicate check omits `walletId`, and manual saves never call `rememberCategoryCorrection` to learn user habits | 2 | `[DONE]` |
| `BUG-04` | Bug / Privacy & Export | Medium | `BackupExportManager.kt:L471-486`, `CommonComponents.kt:L473-504`, `SettingsAndCategoriesScreen.kt:L684` | CSV export drops `Wallet` & `RefundOffset` columns; `DailySpendingTrendChart` & category budget rows ignore `hideBalances` privacy mask | 2 | `[DONE]` |
| `SEC-01` | Security / Privacy | **High** | `app/src/main/res/xml/backup_rules.xml:L2-8`, `data_extraction_rules.xml:L2-14` | `datastore/masroofi_preferences.preferences_pb` is not excluded from cloud backup/transfer, leaking opening balance & causing DB/DataStore state desync on reinstall | 2 | `[DONE]` |
| `SEC-02` | Security / Privacy | Medium | `MainActivity.kt:L11-22` | `FLAG_SECURE` is not applied when `hideBalances` is enabled, allowing Android Recents screenshots to expose hidden financial figures | 2 | `[DONE]` |
| `SEC-03` | Security / Input | Low | `AiEntrySheetScreen.kt:L331-336` | Clipboard paste button appends unbounded clipboard text into UI state without length cap (`4,000` chars) | 2 | `[DONE]` |
| `LEFT-01` | Leftover Artifact | Cleanup | `.aistudio/**`, `metadata.json:L1-6`, `.env.example:L1-7`, `gradle.properties:L28` | Leftover AI Studio brain folder, web-iframe `metadata.json`, obsolete build-time `.env.example`, and unused `googleServices.missing.passthrough` property | 3 | `[DONE]` |
| `LEFT-02` | Leftover Artifact | Low | `app/src/main/res/values/themes.xml:L4`, `AndroidManifest.xml:L26,L32`, `ExampleInstrumentedTest.kt:L1-22` | Template `Theme.MyApplication` style name and boilerplate `ExampleInstrumentedTest` stub (`namespace = com.example` kept documented to avoid breaking Room schema path unless explicitly migrated) | 3 | `[DONE]` |
| `LEFT-03` | Leftover Code | Low | `MasroofiViewModel.kt:L801-816`, `MoneyUtils.kt:L163-165` | Identical duplicate `else if` / `else` branch in `selectReportCategoryDrilldown` + `formatArabicReadableDate` returning raw ISO date instead of Arabic date | 3 | `[DONE]` |
| `LEFT-04` | Project Hygiene | Low | `gradle/wrapper/gradle-wrapper.properties`, root prototype/report docs | Missing `gradlew` / `gradlew.bat` / `gradle-wrapper.jar` alongside wrapper config; root HTML/report docs organization | 3 | `[DONE]` |
| `UX-01` | UX / Discoverability | **High** | `SettingsAndCategoriesScreen.kt`, `SettingsSections.kt` | **All 5 themes visible simultaneously:** Replaced hidden 2-card `LazyRow` with a visible 2-column responsive grid showing `EMERALD`, `ROYAL_SAPPHIRE`, `NILE_GOLD`, `AMETHYST`, and `AMOLED_MIDNIGHT` at once | 4 | `[DONE]` |
| `UX-02` | UX / Consistency | Medium | `SettingsSections.kt`, `HomeScreen.kt` | AI settings switches & provider chips now persist immediately on tap; wallet filter displays clear balance-scope subtitle on Home | 4 | `[DONE]` |
| `UX-03` | Maintainability | Medium | `SettingsAndCategoriesScreen.kt` (`414L`), `SettingsSections.kt` (`612L`) | Modularized monolithic `1,411`-line Settings screen into cohesive section composables | 4 | `[DONE]` |
| `PERF-01` | APK Size & Build | **High** | `app/build.gradle.kts:L84`, `MasroofiIcons.kt` | Removed `material-icons-extended` (~25+ MB AAR) and bundled lightweight 24dp `ImageVector`s in `MasroofiIcons` | 4 | `[DONE]` |
| `PERF-02` | DB & Batch Perf | Medium | `FinanceRepository.kt:L188-256`, `MasroofiDao.kt:L86-102` | Batched `CategoryRuleEntity` upserts inside `insertBatchWithIdempotency` `@Transaction` (eliminating N+1 writes) | 4 | `[DONE]` |
| `PERF-03` | CPU & API Cost | Medium | `EgyptianArabicLocalParser.kt:L223-280`, `MasroofiViewModel.kt:L190,L849` | Precompiled all parser `Regex` patterns + bounded keyword cache & added `smartSummaryCache` to avoid duplicate paid API calls | 4 | `[DONE]` |

---

### Detailed Technical Specifications per Item

#### `DEAD-01` — Unused XML Strings & Colors `[DONE]`
- **Files:** `app/src/main/res/values/strings.xml:L3-18`, `app/src/main/res/values/colors.xml:L1-5`
- **Change:** Keep `<string name="app_name">Masroofi AI</string>` in `strings.xml` (referenced by `AndroidManifest.xml:L23,L30`) and remove the 16 unreferenced strings (`L3-18`). Delete `colors.xml` or empty its unused `<color>` tags (`emerald_primary`, `emerald_dark`).
- **Verification:** Run `:app:assembleDebug` — zero missing resource errors.

#### `DEAD-02` — Orphaned `clearOpeningBalance()` `[DONE]`
- **Files:** `app/src/main/java/com/example/data/preferences/AppPreferencesRepository.kt:L163-168`
- **Change:** Remove unused `suspend fun clearOpeningBalance()` (users set opening balance to `0` via `setOpeningBalance(0L)`).
- **Verification:** `:app:compileDebugKotlin` succeeds cleanly.

#### `DEAD-03` — Unused Helper Members `[DONE]`
- **Files:** `CommonComponents.kt:L135` (`val availableColors: List<Long>`), `SecureKeyStorage.kt:L86` (`fun hasApiKey(...)`)
- **Change:** Remove both dead members.
- **Verification:** `:app:testDebugUnitTest` compiles and passes.

#### `DEAD-04` — Unused Catalog Version, Preview Tooling & Manifest Permission `[DONE]`
- **Files:** `gradle/libs.versions.toml:L15`, `app/build.gradle.kts:L89,L118`, `app/src/main/AndroidManifest.xml:L6`
- **Change:** Remove unused `roomKtx = "2.7.0"` in `libs.versions.toml:L15`; remove `androidx.compose.ui.tooling.preview` & `androidx.compose.ui.tooling` if no `@Preview` annotations are used; remove unused `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` from `AndroidManifest.xml:L6`.
- **Verification:** `:app:testDebugUnitTest :app:assembleDebug` passes.

#### `BUG-01` — Protect Local Settings During `MERGE_BY_ID` Backup Restore `[DONE]`
- **Files:** `app/src/main/java/com/example/data/repository/FinanceRepository.kt:L476-509`
- **Change:** In `applyValidatedBackup(payload, mode)`:
  - When `mode == RestoreMode.REPLACE_ALL`: call `preferencesRepository.restoreBackupSettings(...)` as currently done.
  - When `mode == RestoreMode.MERGE_BY_ID`: preserve the user's existing `currencyCode`, `openingBalanceMinorUnits`, and `refundAccountingMode` UNLESS `!currentPrefs.openingBalanceConfigured && payload.openingBalanceConfigured` (only adopt backup opening balance if local ledger had none configured).
- **Verification:** Add unit/Robolectric assertion in `ExampleRobolectricTest.kt` confirming `MERGE_BY_ID` does not overwrite an already-configured local `openingBalanceMinorUnits`.

#### `BUG-02` — Add `walletId` & `isRefundOffset` Awareness to Remote AI Schema & Prompt `[DONE]`
- **Files:** `AiProviderClients.kt:L213-261, L362-386`, `EgyptianArabicLocalParser.kt:L748-954`, `FinanceRepository.kt:L377-394`
- **Change:**
  1. Add optional `"walletId"` (`enum: ["CASH", "INSTAPAY", "MOBILE_WALLET", "BANK_CARD"]`) to `buildGeminiResponseSchema()` (`AiProviderClients.kt:L214-228`) and `SYSTEM_INSTRUCTION_JSON_PARSER` (`L365-386`).
  2. Pass `userText` into `validateAndMapAiJsonResponse(...)` so `parseSingleJsonTransaction` reads JSON `"walletId"` first and falls back to `detectWalletId("$description $notes $userText")` when single-transaction or matched!
- **Verification:** Add unit test in `ExampleUnitTest.kt` verifying `validateAndMapAiJsonResponse` preserves `"INSTAPAY"` / `"MOBILE_WALLET"` from AI JSON and fallback context.

#### `BUG-03` — Include `walletId` in Manual Duplicate Signature & Learn Manual Category Rules `[DONE]`
- **Files:** `FinanceRepository.kt:L95-149`
- **Change:**
  1. Update `L96` to `val signature = "$cleanDesc|$amountMinorUnits|$type|$categoryId|$transactionDate|$walletId"`.
  2. When saving a manual transaction with `verifiedCategoryId != null && cleanDesc.length >= 3`, call `rememberCategoryCorrection(cleanDesc, verifiedCategoryId, if (isRefundOffset) TransactionType.EXPENSE else type)` so manual entries train the local smart parser too!
- **Verification:** Unit/Robolectric test saving two same-day entries across `CASH` and `INSTAPAY` succeeds and creates a `CategoryRuleEntity`.

#### `BUG-04` — Complete CSV Columns (`Wallet`, `IsRefundOffset`) & Enforce `hideBalances` Everywhere `[DONE]`
- **Files:** `BackupExportManager.kt:L465-488`, `CommonComponents.kt:L473-504`, `ReportsScreen.kt:L456-459`, `SettingsAndCategoriesScreen.kt:L684`
- **Change:**
  1. Update CSV header in `BackupExportManager.kt:L471` to `"Date,Description,Type,Amount,Currency,Wallet,Category,RefundOffset,Notes\r\n"` and output `DefaultWallets.fromId(tx.walletId).arabicName` + `if (tx.isRefundOffset) "YES" else "NO"`.
  2. Add `hideAmounts: Boolean = false` parameter to `DailySpendingTrendChart` (`CommonComponents.kt:L473`) and pass `masked = hideAmounts` at `L498` (wired from `ReportsScreen.kt:L456`).
  3. Pass `masked = prefs.hideBalances` at `SettingsAndCategoriesScreen.kt:L684`.
- **Verification:** Update `ExampleUnitTest` CSV test + verify visually with privacy eye enabled.

#### `SEC-01` — Exclude `DataStore` Ledger Preferences from Unencrypted Cloud Backup `[DONE]`
- **Files:** `app/src/main/res/xml/backup_rules.xml:L2-8`, `app/src/main/res/xml/data_extraction_rules.xml:L2-14`
- **Change:** Add `<exclude domain="file" path="datastore/masroofi_preferences.preferences_pb" />` to `<full-backup-content>`, `<cloud-backup>`, and `<device-transfer>` so `openingBalanceMinorUnits` and `categoriesSeeded` stay strictly synchronized with `masroofi_finance.db` and never leak to unencrypted cloud backups.
- **Verification:** `:app:assembleDebug` validates XML backup schemas via AAPT2.

#### `SEC-02` — Apply `WindowManager.LayoutParams.FLAG_SECURE` When `hideBalances` Is Active `[DONE]`
- **Files:** `MainActivity.kt:L11-22` (or `LaunchedEffect(uiState.preferences.hideBalances)` in `MasroofiApp.kt`)
- **Change:** Observe `uiState.preferences.hideBalances`; when `true`, set `activity.window.setFlags(FLAG_SECURE, FLAG_SECURE)` so Android Recents / app-switcher thumbnails blank out sensitive screens; clear flag when `false`.
- **Verification:** Toggle `إخفاء` on Home and verify Android Recents hides window preview without crashing Robolectric tests.

#### `SEC-03` — Cap Clipboard Paste Input Length `[DONE]`
- **Files:** `AiEntrySheetScreen.kt:L331-336`
- **Change:** Cap pasted clipboard string with `.take(4000)` before calling `onAppendSpeechText(...)`, showing a friendly message if truncated.
- **Verification:** `:app:testDebugUnitTest` passes.

#### `LEFT-01` .. `LEFT-04` — Clean Leftover Artifacts & Legacy Branches `[DONE]`
- **Files:**
  - `LEFT-01` `[DONE]`: Removed `.aistudio/`, `.env.example`, `metadata.json`, and `googleServices.missing.passthrough=true` in `gradle.properties`.
  - `LEFT-02` `[DONE]`: Renamed `Theme.MyApplication` to `Theme.MasroofiAI` in `res/values/themes.xml` and `AndroidManifest.xml`; upgraded `ExampleInstrumentedTest.kt` to a package + Room v3 smoke check.
  - `LEFT-03` `[DONE]`: Simplified `MasroofiViewModel.selectReportCategoryDrilldown` (`L801-811`) and upgraded `MoneyUtils.formatArabicReadableDate` (`"18 نوفمبر 2026"`) + `formatShortArabicDate` (`"18 نوفمبر"`).
  - `LEFT-04` `[DONE]`: Generated standard Gradle Wrapper scripts (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`) and updated `README.md`.
- **Verification:** `.\gradlew.bat :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:assembleDebug` succeeded cleanly.

#### `UX-01` — Make All 5 Color Themes Immediately Visible Without Hidden Horizontal Scroll `[DONE]`
- **Files:** `SettingsSections.kt`, `SettingsAndCategoriesScreen.kt`
- **Root Cause Confirmed:** Previously `LazyRow` (`themes_lazy_row`) rendered `5` cards of fixed `.width(152.dp)` inside a padded `Card` with zero edge peek of card #3.
- **Change:** Replaced `LazyRow` with a visible 2-column responsive grid (`AppColorTheme.entries.chunked(2)`) displaying all 5 theme cards immediately on screen (`2 + 2 + 1` full-width `AMOLED` card), keeping `themes_lazy_row` and `theme_card_${themeItem.name}` intact.
- **Verification:** Verified in `ExampleRobolectricTest` and visually on connected `SM-A235F`.

#### `UX-02` — Auto-Save Non-Secret AI Toggles & Clarify Multi-Wallet Balance Scope `[DONE]`
- **Files:** `SettingsAndCategoriesScreen.kt`, `SettingsSections.kt`, `HomeScreen.kt`
- **Change:** Persisted `aiEnabled`, `selectedProvider`, `autoSaveEnabled`, `autoSaveConfidence`, and `aiSummaryEnabled` immediately when toggled, and added explanatory wallet-scope note inside `HomeScreen` Hero Card.
- **Verification:** `:app:testDebugUnitTest` passed.

#### `UX-03` — Modularize Large Screen Files `[DONE]`
- **Files:** `SettingsAndCategoriesScreen.kt` (`414` lines), `SettingsSections.kt` (`612` lines)
- **Change:** Extracted `ThemesAndAppearanceSectionCard`, `CategoriesManagementSectionCard`, `AiProviderSettingsSectionCard`, `BackupAndExportSectionCard`, and `CategoryEditDialog` into `SettingsSections.kt`.
- **Verification:** `:app:testDebugUnitTest :app:assembleDebug` passed with zero UI regressions.

#### `PERF-01` — Replace Heavy `material-icons-extended` with Lightweight Vector Icons `[DONE]`
- **Files:** `app/build.gradle.kts`, `gradle/libs.versions.toml`, `MasroofiIcons.kt`, UI screens
- **Change:** Replaced all non-core `Icons.Default.*` icons with compact 24dp `ImageVector` definitions in `MasroofiIcons.kt` and removed `androidx.compose.material:material-icons-extended`.
- **Verification:** Debug APK shrunk dramatically and all 23 unit/UI tests passed.

#### `PERF-02` — Atomic Batch Upsert for Learned Category Rules `[DONE]`
- **Files:** `MasroofiDao.kt`, `FinanceRepository.kt`
- **Change:** Collected deduplicated `CategoryRuleEntity` items in memory and committed them atomically inside `dao.insertBatchWithIdempotency(batchOperationId, entities, rulesToUpsert)`.
- **Verification:** `ExampleRobolectricTest` batch save test passed.

#### `PERF-03` — Precompile Parser Regexes & Cache AI Smart Summaries `[DONE]`
- **Files:** `EgyptianArabicLocalParser.kt`, `MasroofiViewModel.kt`
- **Change:** Hoisted all parser `Regex` instances + `ConcurrentHashMap<String, Regex>` bounded-keyword cache, and added `smartSummaryCache` in `MasroofiViewModel` invalidated on AI config changes.
- **Verification:** All parser/math unit tests in `ExampleUnitTest` passed.

---

## 5. Phased Execution Plan

Execute strictly in these 4 sequential, independently verifiable batches:

### Phase 1 — 100% Safe Dead-Code & Unused Dependency Cleanup (Zero Logic Change) `[DONE]`
- **Scope:** `DEAD-01` `[DONE]`, `DEAD-02` `[DONE]`, `DEAD-03` `[DONE]`, `DEAD-04` `[DONE]`
- **Risk Level:** Near Zero (removes unreferenced declarations only)
- **Gate Check:** `gradle.bat :app:testDebugUnitTest :app:assembleDebug` (`22/22` green — Verified!)

### Phase 2 — Critical Data-Safety Bugs & Security/Privacy Hardening `[DONE]`
- **Scope:** `BUG-01` `[DONE]`, `BUG-02` `[DONE]`, `BUG-03` `[DONE]`, `BUG-04` `[DONE]`, `SEC-01` `[DONE]`, `SEC-02` `[DONE]`, `SEC-03` `[DONE]`
- **Risk Level:** Low–Medium (touches backup merge, remote AI schema, CSV columns, XML backup rules, and `FLAG_SECURE`)
- **Gate Check:** Add new unit/Robolectric tests for `MERGE_BY_ID` balance preservation, remote AI `walletId`, and 9-column CSV export; verify `testDebugUnitTest` + `assembleDebug` pass (`23/23` green — Verified!).

### Phase 3 — Consolidating Leftover Vibe-Coding Artifacts & Legacy Stubs `[DONE]`
- **Scope:** `LEFT-01` `[DONE]`, `LEFT-02` `[DONE]`, `LEFT-03` `[DONE]`, `LEFT-04` `[DONE]`
- **Risk Level:** Low (removes `.aistudio/`, `.env.example`, `metadata.json`, dead `else if`, renames `Theme.MyApplication`, upgrades `formatArabicReadableDate`, adds Gradle Wrapper)
- **Gate Check:** `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug` succeeds standalone from project root (`23/23` green — Verified!).

### Phase 4 — UX Polish (All 5 Themes Visible!), APK Slimming & Performance Optimization `[DONE]`
- **Scope:** `UX-01` `[DONE]`, `UX-02` `[DONE]`, `UX-03` `[DONE]`, `PERF-01` `[DONE]`, `PERF-02` `[DONE]`, `PERF-03` `[DONE]`
- **Risk Level:** Medium (replaces hidden 2-card `LazyRow` with full 5-theme grid, removes `material-icons-extended`, batches `CategoryRuleEntity` inside `@Transaction`, precompiles `Regex` & caches AI summaries, modularizes large Settings screen)
- **Gate Check:** Full `testDebugUnitTest` (`23/23` green) + `assembleDebug` + live `adb install -r` visual verification on connected device confirming all 5 themes (`الزمرد الكلاسيكي`, `الياقوت الملكي`, `ذهب النيل`, `الأرجواني العصري`, `الأسود الفائق AMOLED`) appear simultaneously on screen — **Verified!**
