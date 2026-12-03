<div dir="rtl" align="right">

# تقرير الفحص المعماري الشامل لتطبيق مصروفي الذكي (`Masroofi AI`)

**إعداد:** `Principal Software Architect & Staff Engineer`  
**وضع الفحص:** `Strict Read-Only Audit Mode` (لم يتم تعديل أي ملف مصدري في المشروع)  
**نطاق المراجعة:** البنية المعمارية (`Architecture`)، إدارة الحالة (`State Management`)، قاعدة البيانات (`Room / SQLite`)، الأمان والتشفير (`Android Keystore`)، محرك الذكاء الاصطناعي والمحلل اللغوي المحلي (`AI & NLP Parser`)، طبقة الواجهات وتجربة المستخدم (`Compose UI/UX & Accessibility`)، إعدادات البناء والاعتماديات (`Gradle & Dependencies`)، والاختبارات (`Unit & Robolectric Tests`).

---

## 1. مراجعة البنية المعمارية والوضع الحالي (`System Architecture & Current State Review`)

### 1.1 المكدس التقني (`Tech Stack`) وهيكل المجلدات (`Folder Structure`)
يعتمد المشروع على مكدس أندرويد حديث (`Modern Android Development`) مبني بـ `Kotlin 2.2.10` و `AGP 9.1.1` مع استهداف `compileSdk = 36` و `minSdk = 24`:
- **طبقة العرض (`UI Layer`):** `Jetpack Compose` (`BOM 2024.09.00`) + `Material 3` مع دعم اتجاه `LayoutDirection.Rtl`، وموزعة داخل [MasroofiApp.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/MasroofiApp.kt) وخمس شاشات رئيسية تحت `ui/screens/` ومكونات مشتركة في [CommonComponents.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/components/CommonComponents.kt)، بالإضافة إلى أداة الإملاء الصوتي [MasroofiSpeechHelper.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/speech/MasroofiSpeechHelper.kt).
- **طبقة إدارة الحالة (`ViewModel Layer`):** كلاس مركزي واحد [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt) يدير تدفق `StateFlow<MasroofiUiState>`.
- **طبقة المجال والذكاء الاصطناعي (`Domain & AI Layer`):** حسابات مالية حتمية في [FinancialCalculator.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/FinancialCalculator.kt) وأدوات تحويل العملات والتواريخ في [MoneyUtils.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/MoneyUtils.kt)، مع عميل شبكي `OkHttp` لمزودي `Google Gemini` و `OpenRouter` في [AiProviderClients.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/AiProviderClients.kt) ومحلل قواعد محلي للهجة المصرية في [EgyptianArabicLocalParser.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/EgyptianArabicLocalParser.kt).
- **طبقة البيانات والتخزين المحلي (`Data & Persistence Layer`):** مستودع مركزي [FinanceRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/repository/FinanceRepository.kt) ينسق بين `Room SQLite` ([MasroofiDatabase.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDatabase.kt)، [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt)، [Entities.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/Entities.kt))، وإعدادات `Preferences DataStore` ([AppPreferencesRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/preferences/AppPreferencesRepository.kt))، وتشفير مفاتيح `API` عبر `AndroidKeyStore` ([SecureKeyStorage.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/preferences/SecureKeyStorage.kt))، وتصدير واستعادة النسخ الاحتياطية في [BackupExportManager.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/backup/BackupExportManager.kt).

### 1.2 مخطط تدفق البيانات الحالي (`Current Data Flow`)

</div>

<div dir="ltr">

```
[Compose Screens] ──(Events)──▶ [MasroofiViewModel (949 LOC)]
       ▲                                   │
       │                          combine(5 Flows) on Main Thread!
  uiState: StateFlow              ├─ preferencesFlow (DataStore)
  (32-field Monolith)             ├─ allCategoriesFlow (Room)
       │                          ├─ allTransactionsFlow (Full Table Scan!)
       │                          ├─ allBudgetsFlow (Room)
       │                          └─ interactiveState (Every Keystroke!)
       │                                   │
       └──────────────(Sync Keystore IPC + 6x List Scans)
                                           ▼
                                [FinanceRepository (516 LOC)]
                                 ├── MasroofiDao (Room SQLite)
                                 ├── RemoteAiProviderClient (New OkHttpClient/call)
                                 ├── EgyptianArabicLocalParser (Regex + Moshi Reader)
                                 └── BackupExportManager (Moshi Streaming JSON/CSV)
```

</div>

<div dir="rtl" align="right">

### 1.3 نقاط القوة المعمارية الحالية (`What Is Already Well-Designed`)
1. **تمثيل المبالغ المالية بالوحدات الصغرى الصحيحة (`amountMinorUnits: Long`):** قرار هندسي ممتاز في [Entities.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/Entities.kt#L79) و [MoneyUtils.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/MoneyUtils.kt#L46-L67) بتخزين القروش كأعداد صحيحة (`100 = 1.00`) عبر `BigDecimal`، مما يمنع أخطاء التقريب العشري (`IEEE 754 Floating-Point Drift`).
2. **فصل صارم بين مقترحات الذكاء الاصطناعي والرصيد الفعلي:** لا يدخل أي مقترح من `AI` في حسابات الرصيد أو التقارير إلا بعد اعتماده وحفظه في `Room`، كما أن ميزة `ملخص ذكي` تحسب المجاميع محلياً أولاً عبر `FinancialCalculator` قبل إرسال الإجماليات فقط للنموذج اللغوي.
3. **حفظ الدفعات الذري مع منع التكرار (`Atomic Idempotent Batch Save`):** استخدام `@Transaction` مع فحص `batchOperationId` في [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt#L72-L85) يمنع تكرار حفظ نفس الدفعة عند إعادة المحاولة.
4. **تصميم محلي أولاً (`Local-First`) وشفافية الخصوصية:** يعمل التطبيق بالكامل دون إنترنت أو حساب سحابي، ولا يرسل الصوت الخام لمزودي `AI` بل يستخدم `SpeechRecognizer` المحلي، ويستثني مفاتيح `API` تماماً من ملفات النسخ الاحتياطي `JSON`.
5. **قاعدة اختبارات أولية جيدة (`Unit & Robolectric`):** وجود اختبارات حقيقية في [ExampleUnitTest.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/test/java/com/example/ExampleUnitTest.kt) و [ExampleRobolectricTest.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/test/java/com/example/ExampleRobolectricTest.kt) تغطي الحسابات الأساسية وتحليل الجمل المصرية مع استخدام `testTag` في أغلب عناصر الواجهة.

### 1.4 الاختناقات المعمارية الجوهرية (`Architectural Bottlenecks`)
1. **نمط `God ViewModel` و `Monolithic UiState`:** على عكس وثيقة التصميم الأولية في [implementation_plan.md](file:///c:/projects/masroofi-ai%20%281%29/.aistudio/artifacts/brain/70c0cd43-3abe-4186-8381-f1e6eaee0810/implementation_plan.md#L99-L105) التي خططت لفصل `FinanceViewModel` و `AiEntryViewModel` و `SettingsViewModel`، تم دمج كل شيء في [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L56-L236) (949 سطراً) مع حالة ضخمة من 32 حقلاً تُجمع على `Main Thread`.
2. **تشغيل عمليات فك تشفير `AndroidKeyStore` وحسابات التقارير عند كل ضغطة حرف (`Keystroke Re-computation`):** أي حرف يكتبه المستخدم في مربع نص الذكاء الاصطناعي (`updateAiInputText`) أو شريط البحث (`updateHistoryFilter`) يُطلق دالة `combine` المركزية التي تعيد حساب تقارير الرئيسية وتقارير الفترة وفلاتر السجل **وتستدعي `AndroidKeyStore` مرتين متزامنتين على `Main Thread`**!
3. **تحميل كامل جدول المعاملات في الذاكرة (`Unbounded Full-Table Flow`):** استعلام `observeAllTransactions()` في [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt#L40-L41) يسحب جميع سجلات التاريخ بلا سقف (`LIMIT` أو `Paging`)، وتتم جميع عمليات التصفية والجمع في ذاكرة `JVM` بدلاً من استعلامات `SQLite` المفهرسة.
4. **كسر التغليف المعماري (`Broken Encapsulation`) وغياب `Dependency Injection`:** كشف `val repository: FinanceRepository` كحقل `public` في [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L133) واستدعاؤه مباشرة من طبقة `Compose` في [MasroofiApp.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/MasroofiApp.kt#L285-L289)، وبناء الكائنات يدوياً داخل `MasroofiViewModel.Factory` مع بقاء الحزمة البرمجية تحت الاسم التجريبي `com.example`.

---

## 2. ما يحتاج إلى إصلاح فوري (`What Needs Fixing: Bugs, Security & Technical Debt`)

### 2.1 أخطاء حرجة وفقدان/تشويه بيانات (`Critical Bugs & Data Corruption`)

1. **[خطورة قصوى `P0` — فقدان تصنيفات المعاملات بصمت] فخ `OnConflictStrategy.REPLACE` مع `ForeignKey.SET_NULL`:**
   - **الموقع:** [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt#L27-L28) مقترناً بـ [Entities.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/Entities.kt#L62-L67) و [FinanceRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/repository/FinanceRepository.kt#L258-L265) و [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt#L159-L161).
   - **السبب الجذري:** دالة `upsertCategory` تستخدم `@Insert(onConflict = OnConflictStrategy.REPLACE)`. في محرك `SQLite`، تعليمة `INSERT OR REPLACE` تقوم بـ **`DELETE` للصف القديم أولاً ثم `INSERT` للصف الجديد**. وبما أن جدول `transactions` يرتبط بـ `categories` عبر `onDelete = ForeignKey.SET_NULL`، فإن **مجرد تعديل اسم تصنيف، أو تغيير لونه/أيقونته، أو أرشفته (`setCategoryArchived`)، أو عمل استعادة بوضع الدمج (`mergeBackupDataTransaction`) يؤدي فوراً إلى تصفير `categoryId = NULL` لجميع المعاملات التاريخية المرتبطة بهذا التصنيف وتحويلها إلى "غير مصنف" دون علم المستخدم!**
   - **الحل المطلوب:** استبدال `@Insert(onConflict = REPLACE)` بـ `@Upsert` في `Room` (التي تنفذ `ON CONFLICT DO UPDATE` دون حذف الصف الأب) أو استخدام `@Update` صريح.

2. **[خطورة قصوى `P0` — خطأ مالي صامت في المحلل المحلي] بتر الأعداد المركبة فوق 99 مع تفعيل الحفظ التلقائي:**
   - **الموقع:** [EgyptianArabicLocalParser.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/EgyptianArabicLocalParser.kt#L243-L262) و [EgyptianArabicLocalParser.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/EgyptianArabicLocalParser.kt#L346-L414).
   - **السبب الجذري:** التعبير النمطي `compoundRegex` ودالة `protectCompoundArabicNumbers` يعالجان فقط الآحاد مع العشرات (`21..99` مثل `"خمسة وأربعين"`). عند إدخال جملة شائعة مثل `"دفعت كشف دكتور بمية وخمسين جنيه"` أو `"اشتريت جاكيت بألف وخمسمية جنيه"`، يلتقط `wordAmountRegex` الكلمة الأولى فقط (`"بمية"` = `100` جنيه بدلاً من `150`، أو `"بألف"` = `1000` بدلاً من `1500`!)، ويترك `"وخمسين"` داخل الوصف، ويمنح المعاملة ثقة عالية `confidence = 0.92f` و `isAmbiguous = false`! وفي حال تفعيل `Auto-Save` (`0.90f`)، يحفظ التطبيق مبلغاً خاطئاً تلقائياً!

3. **[خطورة عالية `P0` — خطأ في الخط العربي المدمج] ملف `cairo.ttf` لا يحتوي على أي حرف عربي (`0 Arabic Glyphs`):**
   - **الموقع:** [cairo.ttf](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/font/cairo.ttf) و [Type.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/theme/Type.kt#L11-L16).
   - **السبب الجذري:** بفحص جدول `cmap` الثنائي لملف `cairo.ttf` (حجمه `33,672` بايت فقط)، تبين أنه يغطي النطاق اللاتيني فقط (`U+0020..U+00FF`) ولا يحتوي مطلقاً على نطاق الحروف العربية (`U+0600..U+06FF`) ولا على جدول الأوزان المتغيرة `fvar`! لذلك يسقط كل النص العربي في التطبيق بصمت إلى خط النظام الافتراضي، بينما تُرسم الأرقام الإنجليزية بخط `Cairo` بوزن `Regular` واحد مكرر 4 مرات في `CairoFontFamily`.

4. **[خطورة عالية `P1` — تكرار المعاملات والتصنيفات عند تدوير الشاشة] عدم تطابق `remember` مع `rememberSaveable`:**
   - **الموقع:** [MasroofiApp.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/MasroofiApp.kt#L108-L111) و [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L134-L136).
   - **السبب الجذري:** المتغير `showManualDialog` محفوظ عبر `rememberSaveable` بينما `editingTransaction` محفوظ عبر `remember` عادي. عند فتح معاملة للتعديل ثم تدوير الهاتف (أو تغيير وضع النظام الليلي)، تبقى النافذة مفتوحة مع النصوص، لكن `editingTransaction` يصبح `null`، فعند الضغط على `"حفظ"` ينشئ التطبيق **معاملة مكررة جديدة** بدلاً من تحديث المعاملة الأصلية! نفس الخلل تماماً يحدث مع `editingCategory` و `showCategoryModal`.

5. **[خطورة عالية `P1` — تجاهل رسائل النجاح والفشل في النسخ الاحتياطي وتصدير `CSV`] دالة `onShowMessage` فارغة تماماً:**
   - **الموقع:** [MasroofiApp.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/MasroofiApp.kt#L290) مقترناً بـ [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L161-L203).
   - **السبب الجذري:** تم تمرير `onShowMessage = { /* handled via snackbar or toast */ }` كدالة فارغة لا تفعل شيئاً! لذلك عند تصدير نسخة `JSON`، أو تصدير `CSV`، أو فشل قراءة ملف استعادة، لا تظهر للمستخدم أي رسالة نجاح أو خطأ على الإطلاق.

6. **[خطورة عالية `P1` — خلل محاسبي في تعدد العملات (`Multi-Currency Blindness`)]:**
   - **الموقع:** [FinancialCalculator.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/FinancialCalculator.kt#L75-L110) و [CommonComponents.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/components/CommonComponents.kt#L241-L245) و [MoneyUtils.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/MoneyUtils.kt#L46-L55).
   - **السبب الجذري:** المحلل المحلي والذكي يستخرج عملات مختلفة لكل معاملة (`USD`، `SAR`، `EGP`...) ويخزنها في `TransactionEntity.currencyCode`، كما يمكن للمستخدم تغيير العملة من الإعدادات، لكن `FinancialCalculator` يجمع `amountMinorUnits` مباشرة دون تفريق أو تحويل عملة (فيجمع `10 USD` + `50 EGP` = `60`!)، وبطاقة المعاملة تعرض دائماً رمز العملة العام `prefs.currencySymbol` بدلاً من عملة المعاملة الفعلية، كما أن `parseAmountToMinorUnits` لا يزيل رموز `SAR` أو `USD` أو `AED` أو `EUR` أو `\$` أو `€`.

7. **[خطورة عالية `P1` — أربعة أخطاء مترابطة في محاسبة الاسترداد (`Refund Accounting`)]:**
   - **أ)** إعداد `refundAccountingMode` في [AppPreferencesRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/preferences/AppPreferencesRepository.kt#L63) ودالة `updateRefundAccountingMode` في [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L694-L699) غير مربوطين بأي عنصر في واجهة الإعدادات ولا يقرأهما نموذج الإدخال أو المحلل!
   - **ب)** في [FinancialCalculator.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/FinancialCalculator.kt#L82-L110)، دالة `calculateTotalExpenses` تقص الناتج عند الصفر `.coerceAtLeast(0L)` بينما `calculateCurrentBalance` لا تفعل ذلك؛ فإذا استرد المستخدم مبلغاً أكبر من مصروفات الشهر الحالي، يرتفع الرصيد النقدي بينما يظهر صافي التدفق `0` وتختفي الزيادة من الدخل والمصروفات معاً!
   - **ج)** في [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L142-L146)، خريطة `categoryTotalsMap` تجمع مبالغ الاسترداد (`isRefundOffset = true`) **بالإضافة** إلى المصروفات بدلاً من خصمها!
   - **د)** بطاقة المراجعة في [AiEntrySheetScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/AiEntrySheetScreen.kt#L437-L468) تجمع مقترحات الدخل والمصروفات معاً بلا إشارة (`8000 مرتب + 2000 إيجار = الإجمالي: 10,000 ج.م`!) ولا توفر خيار `isRefundOffset`.

8. **[خطورة متوسطة-عالية `P1` — تعطل Drill-Down لتصنيف "غير مصنف" ومقارنة ميزانية خاطئة في التقارير]:**
   - **تعطل النقر على `"غير مصنف"`:** في [ReportsScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/ReportsScreen.kt#L88-L93) و [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L613-L618)، المعاملات غير المصنفة تحمل `categoryId = null`، وهو نفس القيمة الابتدائية لـ `selectedReportDrilldownCategoryId` (`null == null`)، فلا يُفتح قسم المعاملات مطلقاً عند الضغط على `"غير مصنف"`.
   - **مقارنة مصروفات سنة كاملة بميزانية شهر واحد:** في [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L181-L182)، عند اختيار فلتر `"هذه السنة"` (`CURRENT_YEAR`)، يجلب الكود ميزانية شهر يناير فقط (`reportStart`) ويقارن بها إنفاق 12 شهراً كاملة!
   - **ميزانيات التصنيفات اليتيمة وغير القابلة للحذف:** جدول `BudgetEntity` في [Entities.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/Entities.kt#L92-L105) يفتقر إلى `ForeignKey` مع `CategoryEntity`، ودالة `onDeleteBudget` في [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L100) غير مستخدمة إطلاقاً، فلا يستطيع المستخدم رؤية أو حذف أي ميزانية تصنيف بعد إنشائها.

9. **[خطورة متوسطة `P1` — أخطاء التطابق الجزئي (`Substring False Positives`) والفاصلة العربية]:**
   - في [EgyptianArabicLocalParser.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/EgyptianArabicLocalParser.kt#L99-L103) و (`L472-L480`): فحص `.contains(kw)` بدون حدود كلمات يحول مصروفات طبيعية مثل `"اشتريت هدية لأمي بـ 300 جنيه"` (تحتوي `"هدية"`) أو `"تذكرة دخول السينما 100"` (تحتوي `"دخل"`) إلى **معاملات دخل (`INCOME`)**! كما أن الكلمات القصيرة مثل `"وي"` و `"نت"` في القاموس أو في `CategoryRuleEntity` (`length >= 2` في [FinanceRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/repository/FinanceRepository.kt#L222)) تتطابق عشوائياً داخل كلمات مثل `"مشويات"` و `"أدوية"` و `"كانتين"`.
   - في [MoneyUtils.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/MoneyUtils.kt#L35): تحويل الفاصلة العربية `'،'` (`U+060C`) دائماً إلى نقطة عشرية `'.'` يجعل إدخال `"١،٥٠٠"` يُفسَّر كـ `1.5` جنيه بدلاً من `1500` جنيه!

---

### 2.2 المخاطر الأمنية (`Security & Privacy Vulnerabilities`)

1. **[خطورة عالية `P0`] بديل `JVM_FALLBACK` غير المشفر داخل كود الإنتاج + تفعيل النسخ السحابي التلقائي (`allowBackup="true"`):**
   - في [SecureKeyStorage.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/preferences/SecureKeyStorage.kt#L33-L40): إذا فشل `encryptWithKeystore` لأي سبب عابر في `Keystore` على هاتف حقيقي، يحفظ الكود مفتاح `API` بصيغة `Base64` مكشوفة (`"JVM_FALLBACK:$encoded"`) في `SharedPreferences`!
   - وفي [AndroidManifest.xml](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/AndroidManifest.xml#L19-L21) تم تفعيل `android:allowBackup="true"` بينما ملفا [backup_rules.xml](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/xml/backup_rules.xml) و [data_extraction_rules.xml](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/xml/data_extraction_rules.xml) فارغان بالكامل (تعليقات فقط)! هذا يرفع قاعدة البيانات المالية وملف `masroofi_secure_keys.xml` إلى `Google Drive Auto Backup`، وعند استعادتها على جهاز جديد يفشل فك تشفير `GCM` بصمت لأن مفتاح `AndroidKeyStore` مرتبط بعتاد الجهاز القديم.

2. **[خطورة متوسطة `P1`] ثغرة حقن المعادلات في ملفات الجداول (`CSV Formula Injection`):**
   - في [BackupExportManager.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/backup/BackupExportManager.kt#L484-L492): دالة `escapeCsvField` لا تحيّد النصوص التي تبدأ بـ `=` أو `+` أو `-` أو `@` (سواء من إدخال المستخدم أو من مخرجات نموذج `OpenRouter` خارجي)، مما يسمح بتنفيذ معادلات عند فتح الملف في `Excel` أو `Google Sheets`.

3. **[خطورة متوسطة `P1`] تعطيل تصغير وتشويش الكود في نسخة الإطلاق (`isMinifyEnabled = false`):**
   - في [app/build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/app/build.gradle.kts#L46) و [proguard-rules.pro](file:///c:/projects/masroofi-ai%20%281%29/app/proguard-rules.pro): نسخة `release` غير مشفرة أو مقلصة بـ `R8`، مما يبقي أسماء الكلاسات واضحة للهندسة العكسية ويُضخّم حجم `APK` بأكثر من **25 ميجابايت** بسبب حزمة `material-icons-extended` الكاملة!

4. **[خطورة منخفضة-متوسطة `P2`] غياب حماية لقطات الشاشة (`FLAG_SECURE`) وقفل البصمة (`Biometric App Lock`):**
   - تظهر الأرصدة ومفاتيح `API` عند إظهارها (`showApiKeyPlain`) في مصغرات مبدل التطبيقات (`Recents Thumbnail`) دون خيار حماية بيومترية.

---

### 2.3 اختناقات الأداء (`Performance Bottlenecks`)

1. **استدعاء `AndroidKeyStore` المتزامن وحسابات التقارير على `Main Thread` مع كل حرف يُكتب:**
   - في [MasroofiViewModel.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/viewmodel/MasroofiViewModel.kt#L144-L232) (`L197-L198`)، يتم فك تشفير مفتاحي `Gemini` و `OpenRouter` عبر `KeyStore` + `Cipher.doFinal` وإعادة بناء الملخصات المالية في كل مرة يتغير فيها `interactiveState` (حتى أثناء الكتابة السريعة في حقل `AI`!).
2. **إنشاء كائن `OkHttpClient` جديد ومجمع اتصالات (`ConnectionPool`) لكل طلب ذكاء اصطناعي:**
   - في [FinanceRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/repository/FinanceRepository.kt#L370-L374) و (`L429`، `L447`) مقترناً بـ [AiProviderClients.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/AiProviderClients.kt#L26) و (`L336`): كل استدعاء ينشئ `OkHttpClient` جديداً بخيوطه ومقابس `TLS` الخاصة بدلاً من مشاركة عميل واحد (`Singleton`).
3. **إنشاء متكرر لكائنات `SimpleDateFormat` و `Calendar` داخل الحلقات التكرارية:**
   - في [MoneyUtils.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/MoneyUtils.kt#L136-L173) يتم إنشاء `SimpleDateFormat` لكل عنصر أثناء التجميع اليومي في `TransactionsScreen` و `calculateDailyTrends` وتصدير `CSV`.
4. **عدم استخدام `Virtualization` لقوائم التصنيفات الطويلة:**
   - في [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L273) يتم رسم جميع التصنيفات داخل `item` واحد عبر `forEach` بدلاً من عناصر `items(...)` الكسولة في `LazyColumn`.

---

### 2.4 الكود الميت والاعتماديات المتضخمة (`Dead Code & Messy Dependencies`)

| الفئة | الموقع الدقيق | التفاصيل والإجراء المطلوب |
| :--- | :--- | :--- |
| **إضافات `Gradle` غير مستخدمة** | [build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/build.gradle.kts#L6-L7) و [app/build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/app/build.gradle.kts#L7-L8) | إضافتا `google-services` و `secrets-gradle-plugin` مفعلتان رغم عدم استخدام `Firebase` أو `BuildConfig.GEMINI_API_KEY` في الكود نهائياً. |
| **مكتبات مدمجة في `APK` بلا أي استخدام** | [app/build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/app/build.gradle.kts#L109-L143) | مكتبات `retrofit`، `converter-moshi`، `logging-interceptor`، `moshi-kotlin` (الانعكاسية الثقيلة)، و `ksp(moshi-kotlin-codegen)` مضافة في `implementation` دون استدعاء واحد في المشروع! |
| **ازدواجية مكتبات `JSON` وإصدارات قديمة** | [AiProviderClients.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/domain/ai/AiProviderClients.kt#L11-L12) و [libs.versions.toml](file:///c:/projects/masroofi-ai%20%281%29/gradle/libs.versions.toml#L32-L33) | استخدام `org.json.JSONObject` في الشبكة و `Moshi JsonReader` في النسخ الاحتياطي، مع إصدار `OkHttp 4.10.0` القديم (منذ 2022). |
| **16 اعتمادية معلقة (`Commented-out`)** | [app/build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/app/build.gradle.kts#L87-L127) و [libs.versions.toml](file:///c:/projects/masroofi-ai%20%281%29/gradle/libs.versions.toml#L21-L43) | بقايا قالب `AI Studio` (`CameraX`، `Firebase`، `Play Services Location`، `Credentials`، `Coil`، `Accompanist`). |
| **دوال ومعاملات ميتة (`Dead Code`)** | [FinanceRepository.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/repository/FinanceRepository.kt#L314-L330)، [MasroofiDao.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDao.kt#L58-L123)، [Theme.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/theme/Theme.kt#L87-L92) | `resolveActiveProviderClient`، `countTransactionsForCategory`، `updateRefundAccountingMode`، `MyApplicationTheme`، `updateTransaction`، `observeBudgetsForMonth`، `deleteCategoryRule`. |
| **ملفات موارد مهملة (`Unused Resources`)** | [strings.xml](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/values/strings.xml) و [colors.xml](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/values/colors.xml) | 17 نصاً في `strings.xml` وألوان القالب الافتراضي في `colors.xml` غير مستخدمة إطلاقاً بسبب كتابة النصوص مباشرة (`Hardcoded`) في ملفات `Compose`. |
| **إعدادات `Room` والحزمة** | [MasroofiDatabase.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/data/local/MasroofiDatabase.kt#L19) و [app/build.gradle.kts](file:///c:/projects/masroofi-ai%20%281%29/app/build.gradle.kts#L12) | `exportSchema = false` يمنع تتبع ترحيلات قاعدة البيانات، واسم النطاق `namespace = "com.example"` بقي على القالب الافتراضي. |

---

## 3. التعديلات المقترحة (`Proposed Modifications: Refactoring & UX/Performance Upgrades`)

### 3.1 إعادة الهيكلة المعمارية وتحسين الأداء (`Architecture & Performance Refactoring`)

1. **تفكيك `MasroofiViewModel` إلى `ViewModels` متخصصة لكل ميزة مع `Hilt` (أو `AppContainer` خفيف):**
   - فصل المسؤوليات إلى:
     - `DashboardViewModel`: يراقب إحصائيات الشهر المحدد والرصيد الحالي فقط.
     - `TransactionsViewModel`: يدير البحث والفلترة مع `debounce(250ms)` واستعلامات `Room` المصفاة أو `Paging 3`.
     - `AiEntryViewModel`: يدير حالة النص الصوتي/الكتابي والمسودات المقترحة بمعزل تام عن شاشات التقارير حتى لا يُعاد حساب الميزانيات مع كل حرف.
     - `ReportsViewModel`: يدير فلاتر الفترات والرسوم البيانية و `ملخص ذكي`.
     - `SettingsViewModel`: يدير `DataStore`، `SecureKeyStorage` (مع تحميل حالة المفاتيح مرة واحدة على `Dispatchers.IO` وعند التحديث فقط)، والنسخ الاحتياطي عبر `Channel` للأحداث العابرة (`One-off UI Events`).

2. **نقل عمليات الفلترة والتجميع إلى `SQLite` وتنفيذ الحسابات على `Dispatchers.Default`:**
   - إضافة استعلامات `@Query` في `MasroofiDao` لحساب المجاميع (`SUM`) والتوزيع حسب التصنيف لفترة محددة مباشرة في `SQLite` مع فهرس مركب `Index(value = ["transactionDate", "type", "categoryId"])`.
   - استخدام `flowOn(Dispatchers.Default)` لأي تحويلات قائمة متبقية، وتفعيل `coreLibraryDesugaring` لاستبدال `Calendar` و `SimpleDateFormat` بمكتبة `java.time` (`LocalDate`، `YearMonth`، `DateTimeFormatter` غير القابلة للتغيير والآمنة للخيوط).

3. **توحيد طبقة الشبكة و `JSON` وتفعيل `R8`:**
   - الاحتفاظ بمثيل مشترك وحيد (`Singleton`) من `OkHttpClient`، وتوحيد تحليل `JSON` عبر `Moshi Codegen` (`@JsonClass(generateAdapter = true)`) بدلاً من الخلط بين `org.json` و `JsonReader` اليدوي الطويل، وحذف `retrofit` و `moshi-kotlin` الانعكاسي.
   - تفعيل `isMinifyEnabled = true` و `isShrinkResources = true` في `release` مع كتابة قواعد `proguard-rules.pro` الدقيقة، أو استبدال `material-icons-extended` بملفات `Vector Drawable` للأيقونات الـ 25 المستخدمة فقط لتقليص حجم التطبيق بأكثر من 80%.

### 3.2 تحسينات واجهة وتجربة المستخدم وإمكانية الوصول (`UI/UX Polish & Accessibility`)

1. **إصلاح الخط العربي ودعم الأرقام المجدولة (`Tabular Figures`) واتجاه `BiDi`:**
   - تضمين ملف خط `Cairo` المتغير الكامل (`Arabic + Latin Variable Font`) أو الأوزان الأربعة الحقيقية (`Regular`, `Medium`, `SemiBold`, `Bold`)، وتفعيل `fontFeatureSettings = "tnum"` في أنماط الأرقام المالية لمنع اهتزاز المحاذاة، وتغليف المبالغ الموقعة بعلامات العزل الاتجاهي `\u2066...\u2069` لضمان ثبات إشارة `+`/`-` بجوار الرقم دائماً في سياق `RTL`.

2. **إصلاح تباين الألوان في الوضع الداكن (`Dark Mode Semantic Tokens`):**
   - إنشاء `ExtendedFinanceColors` عبر `CompositionLocalProvider` داخل [Theme.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/theme/Theme.kt) يبدل تلقائياً بين `IncomeGreenLight`/`IncomeGreenDark` و `ExpenseRedLight`/`ExpenseRedDark` و `WarningAmberLight`/`WarningAmberDark` لتحقيق معيار التباين `WCAG AA >= 4.5:1` على الخلفيات الداكنة (`#1E293B`).

3. **استبدال حقول التاريخ النصية (`YYYY-MM-DD`) بمكون `Material 3 DatePickerDialog` وأزرار سريعة:**
   - في نافذة الإضافة اليدوية، وشاشة مراجعة `AI`، وفلاتر المعاملات والتقارير: استبدال الكتابة اليدوية للتاريخ بـ `DatePickerDialog` أصلي مع شرائح اختيار سريعة (`اليوم`، `أمس`، `أول أمس`).

4. **تحسين التفاعل، إمكانية الوصول (`Accessibility`)، والأمان البصري للعمليات الحساسة:**
   - رفع جميع مساحات اللمس (`Touch Targets`) لأزرار اختيار الشهر في [HomeScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/HomeScreen.kt#L138-L160) ومربعات اختيار الأيقونات والألوان في [SettingsAndCategoriesScreen.kt](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/java/com/example/ui/screens/SettingsAndCategoriesScreen.kt#L1035-L1072) إلى `48.dp` كحد أدنى، مع إضافة وصف صوتي `semantics { contentDescription = ... }` للألوان والرسوم البيانية لدعم قارئ الشاشة `TalkBack`، واستخدام `Icons.AutoMirrored` لأسهم التنقل.
   - إضافة زر `"تراجع" (Undo)` في `Snackbar` عند حذف معاملة، وإضافة نافذة تأكيد عند محاولة إغلاق شاشة `AI` وفيها مسودات غير محفوظة، وعرض قائمة الميزانيات الفرعية وقواعد التصنيف المتعلمة في الإعدادات مع إمكانية تعديلها وحذفها.
   - إصلاح رسم الدونات (`CategoryDonutAndBarsChart`) لتطبيع الزوايا دون تجاوز `360°` وعرض شريحة `"+N فئات أخرى"`، وإصلاح `DailySpendingTrendChart` لتمثيل الأيام الصفرية على المحور الزمني مع إظهار القيمة عند اللمس (`Tap Tooltip`).

---

## 4. الإضافات المقترحة عالية الأثر (`Proposed Additions: High-Impact New Features`)

### 4.1 ميزات أساسية تخدم رؤية المنتج (`Core Product Features`)
1. **تعدد المحافظ والحسابات (`Multi-Wallet / Accounts`) مع التحويل بينها:**
   - في السوق المصري، يوزع المستخدم أمواله يومياً بين `كاش (النقدية)`، `حساب بنكي / InstaPay`، `محفظة إلكترونية (Vodafone Cash / Fawry)`، و `بطاقة ائتمان / مسبقة الدفع`. إضافة كيان `AccountEntity` مع معاملات `TRANSFER` بين الحسابات دون تضخيم الدخل أو المصروفات يمثل قفزة هائلة في الواقعية المالية.
2. **المعاملات والفواتير المتكررة (`Recurring Transactions & Subscriptions`):**
   - جدولة تلقائية عبر `WorkManager` للمرتب الشهري، الإيجار، فاتورة الإنترنت، واشتراكات التطبيقات، مع خيار التنبيه للتأكيد بضغطة واحدة أو التسجيل التلقائي في يوم الاستحقاق.
3. **أهداف الادخار و "الجمعيات" الشهرية (`Savings Goals & Rotating ROSCA / جمعية`):**
   - ميزة محلية أصيلة تناسب المستخدم المصري والعربي لمتابعة أقساط "الجمعية" الشهرية وموعد القبض وأهداف الادخار الخاصة.
4. **أداة الشاشة الرئيسية والإعدادات السريعة (`Home Screen Glance Widget & Quick Settings Tile`):**
   - ويدجت `Jetpack Glance` يعرض الرصيد المتبقي من ميزانية الشهر مع زرَي `"صوت ذكي 🎤"` و `"مصروف سريع +"` يفتحان نافذة الإدخال مباشرة في ثانية واحدة.
5. **قفل التطبيق بالبصمة وإخفاء الرصيد (`Biometric Lock & Privacy Blur Mode`):**
   - دعم `AndroidX BiometricPrompt` مع زر عين سريع على البطاقة الرئيسية لإخفاء الأرقام (`•••• ج.م`) في الأماكن العامة وتفعيل `FLAG_SECURE` اختيارياً.

### 4.2 البنية التحتية الهندسية والجودة (`Testing, CI/CD & Offline-First Reliability`)
1. **تصدير مخطط `Room` واختبارات الترحيل الآلية (`Schema Export & MigrationTestHelper`):**
   - تفعيل `exportSchema = true` وإضافة اختبارات تضمن عدم ضياع قرش واحد عند ترقية قاعدة البيانات من إصدار لآخر.
2. **أنبوب تكامل مستمر (`GitHub Actions CI/CD Pipeline`):**
   - تشغيل تلقائي لـ `ktlint` / `detekt`، و `Android Lint`، واختبارات `Unit + Robolectric`، وبناء نسخة `Release` موقعة مع فحص حجم `APK` عند كل `Pull Request`.
3. **نسخ احتياطي محلي مجدول ومشفر (`Encrypted Automated Local Backups`):**
   - حفظ نسخة احتياطية دورية عبر `WorkManager` في مجلد يختاره المستخدم عبر `SAF Persistable URI Permission` مع خيار تشفير النسخة بكلمة مرور (`PBKDF2 + AES-GCM`).

---

## 5. كيف نجعل المشروع أذكى وأفضل (`How to Make the Project Smarter & Better: Smart UX, Automation & AI`)

1. **التحويل التلقائي الذكي للمحلل المحلي عند انقطاع الشبكة (`Seamless Offline AI Fallback`):**
   - بدلاً من إظهار رسالة فشل عند انقطاع الإنترنت أو انتهاء حصة `Rate Limit` في `Gemini`/`OpenRouter`، يقوم التطبيق تلقائياً (أو بضغطة زر واحدة على بطاقة التنبيه) بتمرير النص إلى `EgyptianArabicLocalParser` مع شارة توضيحية `"تم التحليل محلياً لعدم توفر الإنترنت"`، وبذلك لا تتعطل عملية الإدخال أبداً.

2. **تطوير المحلل المحلي ليفهم التواريخ النسبية والأعداد المركبة الكاملة بالعامية المصرية:**
   - دعم التعبيرات الزمنية الطبيعية محلياً بدون إنترنت: `"امبارح"`، `"أول امبارح"`، `"يوم الجمعة اللي فاتت"`، `"أول الشهر"`، وتحويلها تلقائياً إلى تاريخ `ISO` الدقيق مع إزالتها من حقل الوصف.
   - بناء محلل أعداد عربية تراكمي (`Additive/Multiplicative Arabic Number Parser`) يفهم `"مية وخمسين"` (`150`)، `"ميتين وخمسة وتلاتين ونص"` (`235.50`)، `"تلات تلاف وربعمية"` (`3400`)، و `"ربع مية"` (`400`) بدقة 100% باستخدام حدود كلمات `Unicode` آمنة تمنع التطابق الجزئي الخاطئ.

3. **مسح الفواتير والإيصالات بالكاميرا (`Receipt & Invoice Vision OCR`):**
   - إتاحة التقاط صورة فاتورة سوبرماركت أو إيصال مطعم داخل شاشة `AI Entry`، واستخراج الأصناف أو الإجمالي محلياً عبر `Google ML Kit Text Recognition` أو إرسال الصورة (بموافقة صريحة) إلى `Gemini Flash Vision` مع تطبيق `responseSchema` الصارم لتحويل الفاتورة كاملة إلى مسودات قابلة للمراجعة في ثوانٍ.

4. **تحليل رسائل وإشعارات البنوك والمحافظ المصرية محلياً (`Smart Bank/InstaPay/Wallet SMS & Clipboard Parser`):**
   - بدون طلب صلاحية `READ_SMS` الحساسة على متجر `Google Play`، يمكن إضافة ميزة **"لصق ذكي لرسالة البنك"** (أو `NotificationListenerService` اختياري محلي بالكامل) يتعرف تلقائياً على قوالب رسائل `InstaPay`، `Vodafone Cash`، `CIB`، `البنك الأهلي NBE`، `بنك مصر`، و `Fawry` لاستخراج المبلغ، اسم التاجر، التاريخ، ونوع العملية فوراً.

5. **الإكمال التلقائي التنبؤي والتعلم الذكي المبني على الكلمات المفتاحية (`Smart Autocomplete & Tokenized Rule Learning`):**
   - في نافذة الإضافة اليدوية، بمجرد كتابة أول حرفين (مثلاً `"قهـ"` -> `"قهوة"`), يقترح التطبيق تلقائياً التصنيف المعتاد (`أكل وشرب`) ومتوسط السعر الأخير (`25 ج.م`) والمحفظة المعتادة استناداً إلى تكرار المعاملات السابقة (`Frequency + Recency Heuristics`).
   - تحسين `CategoryRuleEntity` لتخزين الجذور/الكلمات المفتاحية المنقّاة مع وزن ثقة (`hitCount`) ومطابقة الكلمات الكاملة فقط بدلاً من حفظ الجملة الطويلة كاملة.

6. **التنبؤ بمعدل استهلاك الميزانية وكشف الشذوذ المالي (`Burn-Rate Forecasting & Anomaly Alerts`):**
   - حساب سرعة الإنفاق اليومية (`Daily Burn Rate`) محلياً وإظهار تنبيه استباقي ذكي في الرئيسية والتقارير مثل: *"بمعدل إنفاقك الحالي في (أكل وشرب)، ستتجاوز ميزانية التصنيف قبل نهاية الشهر بـ 9 أيام — الحد اليومي الموصى به للمتبقي من الشهر هو 85 ج.م"*.
   - استخدام المخطط المهيكل الإلزامي `responseSchema` في `Gemini API` لضمان استجابات خالية تماماً من أخطاء تنسيق `JSON`.

---

## 6. خارطة طريق التنفيذ المرحلية (`Phased Implementation Roadmap`)

| المرحلة | البند / المهمة الهندسية | الملفات المستهدفة | الجهد (`Effort`) | الأثر (`Impact`) | الأولوية |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **Phase 1**<br>*إصلاحات حرجة ومكاسب سريعة* | **1.1** إصلاح كارثة `OnConflictStrategy.REPLACE` في `upsertCategory` و `mergeBackupDataTransaction` باستخدام `@Upsert` لحماية `categoryId` من التصفير | `MasroofiDao.kt` | منخفض (`S`) | حرج جداً (`Critical`) | `P0` |
| **Phase 1** | **1.2** استبدال ملف الخط [cairo.ttf](file:///c:/projects/masroofi-ai%20%281%29/app/src/main/res/font/cairo.ttf) بنسخة `Cairo` الكاملة الداعمة للعربية واللاتينية مع الأوزان الصحيحة و `tnum` | `res/font/`, `Type.kt` | منخفض (`S`) | عالٍ جداً (`High`) | `P0` |
| **Phase 1** | **1.3** إصلاح أمان المفاتيح والنسخ السحابي: إزالة `JVM_FALLBACK` من كود الإنتاج وضبط قواعد `backup_rules.xml` و `data_extraction_rules.xml` وتحصين `CSV` ضد حقن المعادلات | `SecureKeyStorage.kt`, `res/xml/`, `BackupExportManager.kt` | منخفض (`S`) | حرج (`Critical`) | `P0` |
| **Phase 1** | **1.4** إصلاح فقدان حالة التعديل عند تدوير الشاشة (`editingTransactionId` / `editingCategoryId` في `rememberSaveable`) وتوصيل `onShowMessage` بـ `Snackbar` | `MasroofiApp.kt`, `SettingsAndCategoriesScreen.kt` | منخفض (`S`) | عالٍ (`High`) | `P0` |
| **Phase 1** | **1.5** إصلاح الأعداد المركبة فوق 99 (`مية وخمسين`، `ألف وخمسمية`) والفاصلة العربية وحدود الكلمات (`Word Boundaries`) لمنع تصنيف `"هدية"` كمرتب/دخل | `EgyptianArabicLocalParser.kt`, `MoneyUtils.kt` | متوسط (`M`) | حرج (`Critical`) | `P0` |
| **Phase 1** | **1.6** إصلاح محاسبة الاسترداد (`Refunds`)، وفصل الدخل عن المصروف في ملخص مراجعة `AI`، وإصلاح النقر على `"غير مصنف"` في التقارير وميزانية الفترة السنوية | `FinancialCalculator.kt`, `AiEntrySheetScreen.kt`, `ReportsScreen.kt`, `MasroofiViewModel.kt` | متوسط (`M`) | عالٍ (`High`) | `P1` |
| **Phase 1** | **1.7** تنظيف الاعتماديات الميتة (`Retrofit`, `Moshi Reflection`, `google-services`, `secrets`) ومشاركة مثيل `OkHttpClient` واحد وتفعيل `R8` مع قواعد `ProGuard` | `build.gradle.kts`, `libs.versions.toml`, `proguard-rules.pro`, `FinanceRepository.kt` | منخفض (`S`) | عالٍ (`High`) | `P1` |
| **Phase 2**<br>*إعادة هيكلة معمارية وتحسينات أساسية* | **2.1** تفكيك `MasroofiViewModel` إلى `ViewModels` مستقلة، وإخراج قراءة `AndroidKeyStore` من `combine` على `Main Thread`، وإغلاق `public repository` | `ui/viewmodel/`, `data/` | متوسط-كبير (`L`) | عالٍ جداً (`High`) | `P1` |
| **Phase 2** | **2.2** نقل التجميعات والفلترة إلى استعلامات `Room SQL` مفهرسة مع `Paging 3` وتفعيل `exportSchema = true` و `java.time` (`Desugaring`) | `MasroofiDao.kt`, `MasroofiDatabase.kt`, `MoneyUtils.kt` | متوسط (`M`) | عالٍ (`High`) | `P1` |
| **Phase 2** | **2.3** دعم نظام الألوان الدلالي للوضع الداكن (`ExtendedFinanceColors`)، واستبدال حقول التاريخ بـ `DatePickerDialog`، ورفع معايير `Accessibility` و `Touch Targets`، وإضافة `Undo` للحذف | `Theme.kt`, `CommonComponents.kt`, `ui/screens/` | متوسط (`M`) | عالٍ (`High`) | `P1` |
| **Phase 2** | **2.4** معالجة تعدد العملات بدقة (عرض عملة كل معاملة وفصل/تحويل الأرصدة حسب العملة) وإضافة واجهة إدارة الميزانيات الفرعية وقواعد التصنيف المتعلمة | `FinancialCalculator.kt`, `SettingsAndCategoriesScreen.kt` | متوسط (`M`) | متوسط-عالٍ (`Med-High`) | `P2` |
| **Phase 2** | **2.5** إعداد `GitHub Actions CI` مع اختبارات ترحيل `Room` وتوسيع اختبارات الحالات الحدية | `.github/workflows/`, `app/src/test/` | منخفض-متوسط (`M`) | متوسط-عالٍ (`Med-High`) | `P2` |
| **Phase 3**<br>*ميزات ذكية وإضافات الجيل القادم* | **3.1** التحول التلقائي للمحلل المحلي عند انقطاع الشبكة (`Offline Fallback`) + دعم التواريخ النسبية (`امبارح`، `أول امبارح`) + تفعيل `Gemini responseSchema` | `FinanceRepository.kt`, `EgyptianArabicLocalParser.kt`, `AiProviderClients.kt` | منخفض-متوسط (`M`) | عالٍ جداً (`High`) | `P1` |
| **Phase 3** | **3.2** الإكمال التلقائي الذكي في الإدخال اليدوي والتنبؤ بسرعة استنزاف الميزانية (`Burn-Rate Alerts`) | `domain/`, `HomeScreen.kt`, `ReportsScreen.kt` | متوسط (`M`) | عالٍ (`High`) | `P2` |
| **Phase 3** | **3.3** دعم تعدد المحافظ (`كاش`، `InstaPay`، `Vodafone Cash`) والمعاملات المتكررة عبر `WorkManager` وميزة "الجمعيات" وأهداف الادخار | `data/local/`, `domain/`, `ui/screens/` | كبير (`L`) | عالٍ جداً (`High`) | `P2` |
| **Phase 3** | **3.4** مسح الإيصالات بالكاميرا (`Receipt Vision OCR`) + لصق وتحليل رسائل البنوك والمحافظ المصرية محلياً + ويدجت الشاشة الرئيسية وقفل البصمة | `ui/screens/`, `widget/`, `security/` | كبير (`L`) | عالٍ جداً (`High`) | `P3` |

</div>
