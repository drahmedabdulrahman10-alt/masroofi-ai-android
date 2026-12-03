package com.example.domain.ai

import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.DefaultWallets
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionType
import com.example.domain.MoneyUtils
import com.squareup.moshi.JsonReader
import okio.Buffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Deterministic Egyptian Arabic, Standard Arabic, English, and Bank/Wallet SMS transaction parser
 * plus strict JSON response validator.
 *
 * Enforces all strict AI & Category rules:
 * - Never invents categories; matches only against non-archived eligible categories.
 * - Uses Unicode-safe word boundaries so short tokens ("وي", "نت", "دخل", "هدية") never false-match.
 * - Accurately parses compound Egyptian Arabic numbers across thousands, hundreds, tens, units, and fractions.
 * - Resolves relative dates ("امبارح", "أمس", "أول امبارح", "النهاردة") offline.
 * - Remembers and applies user category rules.
 * - Never invents missing amounts; flags ambiguous items for mandatory user confirmation.
 */
object EgyptianArabicLocalParser {

    private val numberWordsMap = mapOf(
        "نص" to 0.5,
        "نصف" to 0.5,
        "ربع" to 0.25,
        "واحد" to 1.0,
        "جنيه" to 1.0,
        "جنيهين" to 2.0,
        "اتنين" to 2.0,
        "اثنين" to 2.0,
        "تلاتة" to 3.0,
        "ثلاثة" to 3.0,
        "تلات" to 3.0,
        "ثلاث" to 3.0,
        "اربعة" to 4.0,
        "أربعة" to 4.0,
        "اربع" to 4.0,
        "أربع" to 4.0,
        "خمسة" to 5.0,
        "خمس" to 5.0,
        "ستة" to 6.0,
        "ست" to 6.0,
        "سبعة" to 7.0,
        "سبع" to 7.0,
        "تمانية" to 8.0,
        "ثمانية" to 8.0,
        "تمن" to 8.0,
        "تسعة" to 9.0,
        "تسع" to 9.0,
        "عشرة" to 10.0,
        "عشر" to 10.0,
        "حداشر" to 11.0,
        "أحد عشر" to 11.0,
        "اتناشر" to 12.0,
        "اثنا عشر" to 12.0,
        "تلتاشر" to 13.0,
        "اربعتاشر" to 14.0,
        "خمستاشر" to 15.0,
        "خمسة عشر" to 15.0,
        "ستاشر" to 16.0,
        "سبعتاشر" to 17.0,
        "تمنتاشر" to 18.0,
        "تسعتاشر" to 19.0,
        "عشرين" to 20.0,
        "تلاتين" to 30.0,
        "ثلاثين" to 30.0,
        "اربعين" to 40.0,
        "أربعين" to 40.0,
        "خمسين" to 50.0,
        "ستين" to 60.0,
        "سبعين" to 70.0,
        "تمانين" to 80.0,
        "ثمانين" to 80.0,
        "تسعين" to 90.0,
        "مية" to 100.0,
        "مائة" to 100.0,
        "مئة" to 100.0,
        "ميت" to 100.0,
        "ميتين" to 200.0,
        "متين" to 200.0,
        "مائتين" to 200.0,
        "مئتين" to 200.0,
        "تلتمية" to 300.0,
        "ثلاثمائة" to 300.0,
        "ربعمية" to 400.0,
        "أربعمائة" to 400.0,
        "خمسمية" to 500.0,
        "خمسمائة" to 500.0,
        "ستمية" to 600.0,
        "سبعمية" to 700.0,
        "تمنمية" to 800.0,
        "تسعمية" to 900.0,
        "الف" to 1000.0,
        "ألف" to 1000.0,
        "الفين" to 2000.0,
        "ألفين" to 2000.0,
        "تلات تلاف" to 3000.0,
        "ثلاثة آلاف" to 3000.0,
        "اربع تلاف" to 4000.0,
        "أربعة آلاف" to 4000.0,
        "خمس تلاف" to 5000.0,
        "خمسة آلاف" to 5000.0,
        "ست تلاف" to 6000.0,
        "سبع تلاف" to 7000.0,
        "تمن تلاف" to 8000.0,
        "تسع تلاف" to 9000.0,
        "عشر تلاف" to 10000.0,
        "عشرة آلاف" to 10000.0
    )

    private val strongExpenseIndicators = listOf(
        "اشتريت", "دفعت", "صرفت", "ركبت", "جبت", "حاسبت", "شحنت", "سددت", "كلت", "شربت",
        "تم خصم", "خصم مبلغ", "سحب نقدي", "مشتريات", "سداد",
        "bought", "paid", "spent", "debited", "charged"
    )

    private val incomeActionKeywords = listOf(
        "قبضت", "مرتب", "راتب", "استلمت", "جالي", "حصلت", "ارباح", "أرباح",
        "فريلانسر", "عمل حر", "مكافأة", "مكافاه", "استرداد", "مرتجع", "كاش باك", "حافز", "عمولة",
        "تم إيداع", "تم ايداع", "تم إضافة", "وارد",
        "salary", "income", "freelance", "bonus", "refund", "cashback", "received", "earned", "credited"
    )

    private val refundKeywords = listOf(
        "استرداد", "مرجع", "مرتجع", "كاش باك", "refund", "cashback"
    )

    private val expenseActionPrefixes = listOf(
        "اشتريت", "دفعت", "صرفت", "ركبت", "جبت", "حاسبت", "شحنت", "سددت", "كلت", "شربت",
        "تم خصم مبلغ", "تم خصم", "تم سداد", "تم تحويل مبلغ", "تم تحويل",
        "bought", "paid", "spent"
    )

    private val categoryKeywordDictionary: Map<String, List<String>> = mapOf(
        "أكل وشرب" to listOf(
            "طماطم", "جبنة", "عيش", "خبز", "أكل", "اكل", "شرب", "قهوة", "شاي", "عصير",
            "مطعم", "فطار", "غدا", "غداء", "عشا", "عشاء", "ساندوتش", "كشري", "فول", "طعمية",
            "لبن", "حليب", "فراخ", "لحمة", "سمك", "فاكهة", "خضار", "بطاطس", "مية", "نسكافيه",
            "سوبرماركت", "بقالة", "حلويات", "كارفور", "طلبات", "food", "coffee", "lunch", "dinner",
            "breakfast", "tomatoes", "cheese", "bread", "groceries", "restaurant", "carrefour", "talabat"
        ),
        "طلبات البيت" to listOf(
            "للبيت", "البيت", "منظفات", "مسحوق", "صابون", "مناديل", "أنبوبة", "انبوبة",
            "إيجار", "ايجار", "صيانة", "مطبخ", "سوبر ماركت", "خزين", "home", "rent", "house"
        ),
        "مواصلات" to listOf(
            "تاكسي", "أوبر", "اوبر", "كريم", "ديدي", "ميكروباص", "مترو", "أتوبيس", "اتوبيس", "مواصلات",
            "بنزين", "ركبت", "قطر", "قطار", "توصيلة", "جراج", "ركنة", "taxi", "uber", "careem", "metro",
            "bus", "fuel", "gas", "transport"
        ),
        "دراسة" to listOf(
            "دراسة", "كورس", "كتاب", "كتب", "ملازم", "جامعة", "مدرسة", "دروس", "درس",
            "امتحان", "أدوات مكتبية", "كلية", "study", "course", "book", "tuition", "school"
        ),
        "صحة وأدوية" to listOf(
            "دواء", "أدوية", "ادوية", "صيدلية", "دكتور", "طبيب", "كشف", "تحاليل", "أشعة",
            "مستشفى", "علاج", "فيتامين", "مسكن", "medicine", "pharmacy", "doctor", "health"
        ),
        "رياضة" to listOf(
            "جيم", "رياضة", "تمرين", "نادي", "سباحة", "كورة", "حجز ملعب", "بروتين",
            "gym", "sport", "fitness", "workout"
        ),
        "ملابس" to listOf(
            "ملابس", "هدوم", "قميص", "بنطلون", "تيشيرت", "جزمة", "حذاء", "جاكيت", "فستان",
            "شراب", "كوتشي", "clothes", "shirt", "shoes", "jacket"
        ),
        "ترفيه" to listOf(
            "ترفيه", "سينما", "خروجة", "لعبة", "رحلة", "مصيف", "كافيه", "بلايستيشن", "تذكرة",
            "cinema", "movie", "game", "outing", "entertainment"
        ),
        "فواتير واشتراكات" to listOf(
            "فاتورة", "فواتير", "كهرباء", "غاز", "مياه", "إنترنت", "انترنت", "نت", "باقة",
            "موبايل", "رصيد", "فودافون", "اتصالات", "اورنج", "شركة وي", "اشتراك", "نتفليكس", "فوري",
            "bill", "internet", "electricity", "water", "subscription", "mobile", "vodafone", "fawry"
        ),
        "مرتب" to listOf("مرتب", "راتب", "قبضت", "معاش", "salary", "payroll"),
        "عمل حر" to listOf("عمل حر", "فريلانسر", "مشروع", "عميل", "freelance", "client"),
        "مكافآت وهدايا" to listOf("هدية", "مكافأة", "مكافاه", "عيدية", "حافز", "gift", "bonus"),
        "استرداد" to listOf("استرداد", "مرجع", "مرتجع", "كاش باك", "refund", "cashback")
    )

    private val thousandsTokens = listOf(
        "عشر تلاف" to 10000.0, "عشرة آلاف" to 10000.0,
        "تسع تلاف" to 9000.0, "تمن تلاف" to 8000.0, "سبع تلاف" to 7000.0,
        "ست تلاف" to 6000.0, "خمس تلاف" to 5000.0, "خمسة آلاف" to 5000.0,
        "اربع تلاف" to 4000.0, "أربعة آلاف" to 4000.0,
        "تلات تلاف" to 3000.0, "ثلاثة آلاف" to 3000.0,
        "ألفين" to 2000.0, "الفين" to 2000.0,
        "ألف" to 1000.0, "الف" to 1000.0
    )

    private val hundredsTokens = listOf(
        "تسعمية" to 900.0, "تمنمية" to 800.0, "سبعمية" to 700.0, "ستمية" to 600.0,
        "خمسمية" to 500.0, "خمسمائة" to 500.0, "خمس مية" to 500.0,
        "ربعمية" to 400.0, "أربعمائة" to 400.0, "ربع مية" to 400.0,
        "تلتمية" to 300.0, "ثلاثمائة" to 300.0, "تلات مية" to 300.0,
        "ميتين" to 200.0, "متين" to 200.0, "مائتين" to 200.0, "مئتين" to 200.0,
        "مية" to 100.0, "مائة" to 100.0, "مئة" to 100.0
    )

    private val teensAndUnitsTokens = listOf(
        "تسعتاشر" to 19.0, "تمنتاشر" to 18.0, "سبعتاشر" to 17.0, "ستاشر" to 16.0,
        "خمستاشر" to 15.0, "خمسة عشر" to 15.0, "اربعتاشر" to 14.0, "تلتاشر" to 13.0,
        "اتناشر" to 12.0, "اثنا عشر" to 12.0, "حداشر" to 11.0, "أحد عشر" to 11.0,
        "عشرة" to 10.0, "عشر" to 10.0,
        "تسعة" to 9.0, "تمانية" to 8.0, "ثمانية" to 8.0, "سبعة" to 7.0,
        "ستة" to 6.0, "خمسة" to 5.0, "أربعة" to 4.0, "اربعة" to 4.0,
        "ثلاثة" to 3.0, "تلاتة" to 3.0, "اثنين" to 2.0, "اتنين" to 2.0, "واحد" to 1.0
    )

    private val tensTokens = listOf(
        "تسعين" to 90.0, "ثمانين" to 80.0, "تمانين" to 80.0, "سبعين" to 70.0,
        "ستين" to 60.0, "خمسين" to 50.0, "أربعين" to 40.0, "اربعين" to 40.0,
        "ثلاثين" to 30.0, "تلاتين" to 30.0, "عشرين" to 20.0
    )

    // Precompiled Regex patterns & bounded keyword cache (PERF-03 — eliminates hundreds of Pattern.compile calls per parse)
    private val lineSplitRegex = Regex("""[\r\n؛;]+""")
    private val splitPatternRegex = Regex(
        """(?<=(?:جنيه|ج\.م|ريال|ر\.س|دولار|درهم|د\.إ|قرش|EGP|USD|SAR|AED|\d))\s+(?:و\s*|كمان\s+|ثم\s+|،\s*)|(?:\s+و\s*(?=(?:اشتريت|دفعت|صرفت|ركبت|جبت|قبضت|حاسبت|شحنت|سددت|استلمت)(?:\s|$)))"""
    )
    private val joinNumbersRegex: Regex by lazy {
        val allNumberWords = (
            thousandsTokens.map { it.first } +
                hundredsTokens.map { it.first } +
                teensAndUnitsTokens.map { it.first } +
                tensTokens.map { it.first }
            ).distinct().sortedByDescending { it.length }
        val numUnion = allNumberWords.joinToString("|") { Regex.escape(it) }
        Regex("""($numUnion)\s+و\s*($numUnion)""")
    }
    private val twoDaysAgoRegex = Regex("""(?<![\p{L}\p{N}])(?:أول\s+امبارح|اول\s+امبارح|أول\s+إمبارح|أول\s+أمس|اول\s+امس)(?![\p{L}\p{N}])""")
    private val yesterdayRegex = Regex("""(?<![\p{L}\p{N}])(?:امبارح|إمبارح|أمس|امس|yesterday)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
    private val todayWordRegex = Regex("""(?<![\p{L}\p{N}])(?:النهاردة|النهارده|اليوم|today)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
    private val explicitIsoRegex = Regex("""(?<!\d)(\d{4}-\d{2}-\d{2})(?!\d)""")
    private val explicitCurrencyNumericRegex = Regex(
        """(?:بـ?\s*)?(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?\s*(?:ونص|و\s*نص|وربع|و\s*ربع)?\s*(?:جنيه|ج\.م|جنية|ريال|ر\.س|دولار|درهم|د\.إ|يورو|EGP|SAR|USD|AED|EUR|[$€])""",
        RegexOption.IGNORE_CASE
    )
    private val biNumberRegex = Regex("""(?<![\p{L}\p{N}])بـ?\s*(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?""")
    private val trailingOrStandaloneNumberRegex = Regex("""(?:^|\s)(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?(?:\s*$)""")
    private val fullCompoundWordAmountRegex: Regex by lazy {
        val thousandsPat = thousandsTokens.joinToString("|") { Regex.escape(it.first) }
        val hundredsPat = hundredsTokens.joinToString("|") { Regex.escape(it.first) }
        val unitsPat = teensAndUnitsTokens.joinToString("|") { Regex.escape(it.first) }
        val tensPat = tensTokens.joinToString("|") { Regex.escape(it.first) }
        val currencyTail = """(?:\s*(?:جنيه|ج\.م|جنية|ريال|ر\.س|دولار|درهم|يورو|EGP|SAR|USD|AED|EUR))"""
        val subHundredPat = """(?:(?:$unitsPat)\s+و\s*(?:$tensPat)|(?:$tensPat)|(?:$unitsPat))"""
        val fullNumberCore = buildString {
            append("""(?:(?:$thousandsPat)(?:\s+و\s*(?:$hundredsPat))?(?:\s+و\s*$subHundredPat)?""")
            append("""|(?:$hundredsPat)(?:\s+و\s*$subHundredPat)?""")
            append("""|$subHundredPat""")
            append("""|جنيهين)""")
        }
        Regex(
            """(?<![\p{L}\p{N}])(?:(بـ?\s*)($fullNumberCore)(?:\s+(ونص|ونصف|و\s*نص|وربع|و\s*ربع))?$currencyTail?|($fullNumberCore)(?:\s+(ونص|ونصف|و\s*نص|وربع|و\s*ربع))?$currencyTail)(?![\p{L}\p{N}])"""
        )
    }
    private val andSplitRegex = Regex("""\s+و\s*""")
    private val residualCurrencyRegex = Regex(
        """(?:^|\s)(?:جنيه|جنية|ج\.م|ر\.س|د\.إ|EGP|USD|SAR|AED|EUR)(?=\s|$)""",
        RegexOption.IGNORE_CASE
    )
    private val bankCardPrefixRegex = Regex("""من\s+بطاقتك\s+(?:لدى|عند)\s+""")
    private val verbStripRegexList: List<Regex> by lazy {
        (expenseActionPrefixes + listOf("قبضت", "استلمت", "جالي", "تم إيداع", "تم ايداع")).map { verb ->
            Regex("""^\s*${Regex.escape(verb)}\s+(?:على\s+|في\s+|لدى\s+)?""")
        }
    }
    private val leadingPrepositionRegex = Regex("""^(?:على|في|لدى|إلى|الى|بـ|ب)\s+""")
    private val trailingBiRegex = Regex("""\s+بـ?\s*$""")
    private val multiSpaceRegex = Regex("""\s+""")
    private val boundedKeywordRegexCache = ConcurrentHashMap<String, Regex>()

    /**
     * Parses free-form Egyptian Arabic, Arabic, English, or Bank/Wallet SMS text into validated drafts.
     */
    fun parseNaturalText(
        rawText: String,
        todayIsoDate: String,
        defaultCurrency: String,
        eligibleCategories: List<CategoryEntity>,
        learnedRules: List<CategoryRuleEntity>,
        refundAccountingMode: RefundAccountingMode = RefundAccountingMode.INCOME_CATEGORY
    ): AiParseResult {
        val activeCategories = eligibleCategories.filter { !it.isArchived }
        val normalizedInput = MoneyUtils.normalizeDigits(rawText.trim())
        if (normalizedInput.isBlank()) {
            return AiParseResult(
                proposals = emptyList(),
                needsClarification = true,
                clarificationQuestion = "يرجى كتابة أو نطق معاملة واحدة على الأقل.",
                providerSourceLabel = "المحلل المحلي",
                errorMessage = "النص المدخل فارغ."
            )
        }

        val segments = splitIntoTransactionSegments(normalizedInput)
        val proposals = mutableListOf<ProposedTransactionDraft>()

        for (segment in segments) {
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) continue
            val draft = parseSingleSegment(
                segment = trimmed,
                todayIsoDate = todayIsoDate,
                defaultCurrency = defaultCurrency,
                activeCategories = activeCategories,
                learnedRules = learnedRules,
                refundAccountingMode = refundAccountingMode
            )
            if (draft != null) {
                proposals.add(draft)
            }
        }

        val hasAmbiguous = proposals.any { it.isAmbiguous || it.amountMinorUnits == null }
        val clarification = when {
            proposals.isEmpty() -> "لم نتمكن من استخراج معاملات مالية واضحة. يرجى توضيح الصنف والمبلغ."
            hasAmbiguous -> "بعض المعاملات تحتاج إلى تأكيد المبلغ أو التصنيف قبل الحفظ."
            else -> null
        }

        return AiParseResult(
            proposals = proposals,
            needsClarification = proposals.isEmpty() || hasAmbiguous,
            clarificationQuestion = clarification,
            providerSourceLabel = "محلل مصروفي الذكي (محلي)"
        )
    }

    /**
     * Splits multi-line or compound Arabic/English sentences into discrete transaction clauses
     * without breaking compound Arabic numbers (e.g. "بألف وخمسمية وخمسة وأربعين") or category phrases.
     */
    fun splitIntoTransactionSegments(text: String): List<String> {
        val lines = text.split(lineSplitRegex)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val result = mutableListOf<String>()

        for (line in lines) {
            val protectedLine = protectCompoundArabicNumbers(line)
            val parts = protectedLine.split(splitPatternRegex)
            for (part in parts) {
                val restored = restoreProtectedNumbers(part).trim()
                    .trim(',', '،', '.', '-')
                    .trim()
                if (restored.isNotBlank()) {
                    result.add(restored)
                }
            }
        }
        return result
    }

    private fun protectCompoundArabicNumbers(input: String): String {
        var out = input
        // Iteratively join "<numberWord> و<numberWord>" so multi-part numbers stay intact
        repeat(3) {
            out = joinNumbersRegex.replace(out) { m ->
                "${m.groupValues[1]}_AND_${m.groupValues[2]}"
            }
        }

        out = out.replace("أكل وشرب", "أكل_AND_شرب")
        out = out.replace("اكل وشرب", "اكل_AND_شرب")
        out = out.replace("صحة وأدوية", "صحة_AND_أدوية")
        out = out.replace("فواتير واشتراكات", "فواتير_AND_اشتراكات")
        out = out.replace("مكافآت وهدايا", "مكافآت_AND_هدايا")
        out = out.replace("ونص", "_AND_HALF")
        out = out.replace("و نص", "_AND_HALF")
        out = out.replace("ونصف", "_AND_HALF")
        out = out.replace("وربع", "_AND_QUARTER")
        out = out.replace("و ربع", "_AND_QUARTER")
        return out
    }

    private fun restoreProtectedNumbers(input: String): String {
        return input
            .replace("_AND_HALF", " ونص")
            .replace("_AND_QUARTER", " وربع")
            .replace("_AND_", " و")
    }

    private data class ExtractedRelativeDate(
        val isoDate: String,
        val matchedSpan: String?
    )

    private fun extractRelativeDate(segment: String, todayIsoDate: String): ExtractedRelativeDate {
        twoDaysAgoRegex.find(segment)?.let { m ->
            return ExtractedRelativeDate(MoneyUtils.shiftIsoDate(todayIsoDate, -2), m.value)
        }

        yesterdayRegex.find(segment)?.let { m ->
            return ExtractedRelativeDate(MoneyUtils.shiftIsoDate(todayIsoDate, -1), m.value)
        }

        todayWordRegex.find(segment)?.let { m ->
            return ExtractedRelativeDate(todayIsoDate, m.value)
        }

        explicitIsoRegex.find(segment)?.let { m ->
            if (MoneyUtils.isoDateToEpochMillis(m.groupValues[1]) != null) {
                return ExtractedRelativeDate(m.groupValues[1], m.value)
            }
        }

        return ExtractedRelativeDate(todayIsoDate, null)
    }

    private fun parseSingleSegment(
        segment: String,
        todayIsoDate: String,
        defaultCurrency: String,
        activeCategories: List<CategoryEntity>,
        learnedRules: List<CategoryRuleEntity>,
        refundAccountingMode: RefundAccountingMode
    ): ProposedTransactionDraft? {
        val dateExtraction = extractRelativeDate(segment, todayIsoDate)
        val segmentWithoutDate = if (dateExtraction.matchedSpan != null) {
            segment.replaceFirst(dateExtraction.matchedSpan, " ").trim()
        } else {
            segment
        }

        val txType = detectTransactionType(segmentWithoutDate)
        val isRefund = txType == TransactionType.INCOME &&
            refundKeywords.any { containsKeywordBounded(segmentWithoutDate, it) }
        val useRefundOffset = isRefund && refundAccountingMode == RefundAccountingMode.EXPENSE_OFFSET

        val extractedAmount = extractMonetaryAmount(segmentWithoutDate)
        val cleanDescription = extractCleanDescription(segmentWithoutDate, extractedAmount?.matchedSpan)

        if (cleanDescription.isBlank() && extractedAmount == null) {
            return null
        }

        val finalDesc = cleanDescription.ifBlank {
            if (txType == TransactionType.INCOME) "دخل" else "مصروف"
        }

        val amountMinor = extractedAmount?.minorUnits
        val isAmbiguousAmount = amountMinor == null || amountMinor <= 0L || extractedAmount.isUncertain

        val categoryMatchType = if (useRefundOffset) TransactionType.EXPENSE else txType
        val matchedCategory = matchBestCategory(
            description = finalDesc,
            fullSegment = segmentWithoutDate,
            type = categoryMatchType,
            activeCategories = activeCategories,
            learnedRules = learnedRules
        )

        val isAmbiguousCategory = matchedCategory == null
        val confidence = when {
            isAmbiguousAmount -> 0.40f
            isAmbiguousCategory -> 0.65f
            extractedAmount?.fromWords == true -> 0.92f
            else -> 0.96f
        }

        val ambiguityReason = when {
            amountMinor == null || amountMinor <= 0L -> "المبلغ غير محدد أو غير واضح"
            extractedAmount.isUncertain -> "يرجى تأكيد قيمة المبلغ"
            isAmbiguousCategory -> "لم يتم العثور على تصنيف مطابق، يرجى اختيار التصنيف"
            else -> null
        }

        return ProposedTransactionDraft(
            description = finalDesc,
            amountText = if (amountMinor != null && amountMinor > 0L) {
                MoneyUtils.formatPlainMajorAmount(amountMinor)
            } else {
                ""
            },
            amountMinorUnits = amountMinor,
            currencyCode = extractedAmount?.currencyCode ?: defaultCurrency,
            type = txType,
            isoDate = dateExtraction.isoDate,
            categoryId = matchedCategory?.id,
            notes = "",
            confidence = confidence,
            isAmbiguous = isAmbiguousAmount || isAmbiguousCategory,
            ambiguityReason = ambiguityReason,
            isRefundOffset = useRefundOffset,
            walletId = detectWalletId(segmentWithoutDate)
        )
    }

    private fun detectWalletId(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("انستاباي") || lower.contains("إنستاباي") || lower.contains("instapay") ->
                DefaultWallets.INSTAPAY
            lower.contains("فودافون كاش") || lower.contains("اتصالات كاش") || lower.contains("اورنج كاش") ||
                lower.contains("محفظة") || lower.contains("فوري") || lower.contains("wallet") ->
                DefaultWallets.MOBILE_WALLET
            lower.contains("بطاقتك") || lower.contains("البطاقة") || lower.contains("فيزا") ||
                lower.contains("ماستركارد") || lower.contains("كارت") || lower.contains("visa") ->
                DefaultWallets.BANK_CARD
            else -> DefaultWallets.CASH
        }
    }

    private data class ExtractedAmount(
        val minorUnits: Long,
        val matchedSpan: String,
        val currencyCode: String? = null,
        val fromWords: Boolean = false,
        val isUncertain: Boolean = false
    )

    private fun extractMonetaryAmount(segment: String): ExtractedAmount? {
        val normalized = MoneyUtils.normalizeDigits(segment)

        // 1. Check multi-tier compound & single Arabic number words first (thousands + hundreds + units + tens + fractions)
        extractCompoundArabicWordAmount(normalized)?.let { return it }

        // 2. Check explicit numeric figures (supporting thousands commas like 1,200.50) with optional 'بـ' or currency
        val explicitMatch = explicitCurrencyNumericRegex.find(normalized)
        if (explicitMatch != null) {
            val integerPart = explicitMatch.groupValues[1].replace(",", "")
            val decimalPart = explicitMatch.groupValues[2]
            val numericStr = if (decimalPart.isNotEmpty()) "$integerPart.$decimalPart" else integerPart
            val baseVal = numericStr.toDoubleOrNull() ?: 0.0
            val extra = when {
                explicitMatch.value.contains("نص") -> 0.5
                explicitMatch.value.contains("ربع") -> 0.25
                else -> 0.0
            }
            val total = baseVal + extra
            if (total > 0) {
                return ExtractedAmount(
                    minorUnits = kotlin.math.round(total * 100).toLong(),
                    matchedSpan = explicitMatch.value,
                    currencyCode = detectCurrencyInSpan(explicitMatch.value)
                )
            }
        }

        // 3. Number prefixed with بـ or ب (e.g., "بـ 300", "ب20")
        val biMatch = biNumberRegex.find(normalized)
        if (biMatch != null) {
            val numStr = biMatch.groupValues[1].replace(",", "") +
                (if (biMatch.groupValues[2].isNotEmpty()) ".${biMatch.groupValues[2]}" else "")
            val value = numStr.toDoubleOrNull() ?: 0.0
            if (value > 0) {
                return ExtractedAmount(
                    minorUnits = kotlin.math.round(value * 100).toLong(),
                    matchedSpan = biMatch.value
                )
            }
        }

        // 4. Shorthand line item: "<description> <number>" (e.g. "طماطم 20", "دفعت إيجار 2,000")
        val trailingMatch = trailingOrStandaloneNumberRegex.find(normalized.trim())
        if (trailingMatch != null) {
            val numStr = trailingMatch.groupValues[1].replace(",", "") +
                (if (trailingMatch.groupValues[2].isNotEmpty()) ".${trailingMatch.groupValues[2]}" else "")
            val value = numStr.toDoubleOrNull() ?: 0.0
            if (value > 0) {
                return ExtractedAmount(
                    minorUnits = kotlin.math.round(value * 100).toLong(),
                    matchedSpan = trailingMatch.value
                )
            }
        }

        return null
    }

    /**
     * Parses compound Arabic number phrases cleanly across thousands, hundreds, units, tens, and fractions.
     */
    private fun extractCompoundArabicWordAmount(normalized: String): ExtractedAmount? {
        val match = fullCompoundWordAmountRegex.find(normalized) ?: return null
        val corePhrase = match.groupValues[2].ifEmpty { match.groupValues[4] }
        val fractionPhrase = match.groupValues[3].ifEmpty { match.groupValues[5] }

        val coreValue = evaluateArabicNumberPhrase(corePhrase)
        if (coreValue <= 0.0) return null

        // In Egyptian Arabic, "ألف ونص" means 1,500 (not 1000.50!), whereas "عشرين ونص" means 20.50
        val fractionValue = when {
            fractionPhrase.contains("نص") -> if (coreValue == 1000.0) 500.0 else 0.5
            fractionPhrase.contains("ربع") -> if (coreValue == 1000.0) 250.0 else 0.25
            else -> 0.0
        }

        val total = coreValue + fractionValue
        return ExtractedAmount(
            minorUnits = kotlin.math.round(total * 100).toLong(),
            matchedSpan = match.value,
            currencyCode = detectCurrencyInSpan(match.value),
            fromWords = true
        )
    }

    private fun evaluateArabicNumberPhrase(phrase: String): Double {
        val parts = phrase.split(andSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }
        var sum = 0.0
        for (part in parts) {
            val value = thousandsTokens.firstOrNull { it.first == part }?.second
                ?: hundredsTokens.firstOrNull { it.first == part }?.second
                ?: tensTokens.firstOrNull { it.first == part }?.second
                ?: teensAndUnitsTokens.firstOrNull { it.first == part }?.second
                ?: numberWordsMap[part]
                ?: 0.0
            sum += value
        }
        return sum
    }

    private fun detectCurrencyInSpan(span: String): String? {
        val upper = span.uppercase(Locale.US)
        return when {
            upper.contains("USD") || span.contains("دولار") || span.contains("$") -> "USD"
            upper.contains("SAR") || span.contains("ريال") || span.contains("ر.س") -> "SAR"
            upper.contains("AED") || span.contains("درهم") || span.contains("د.إ") -> "AED"
            upper.contains("EUR") || span.contains("يورو") || span.contains("€") -> "EUR"
            upper.contains("EGP") || span.contains("جنيه") || span.contains("جنية") || span.contains("ج.م") -> "EGP"
            else -> null
        }
    }

    private fun extractCleanDescription(segment: String, matchedAmountSpan: String?): String {
        var cleaned = segment
        if (!matchedAmountSpan.isNullOrBlank()) {
            cleaned = cleaned.replaceFirst(matchedAmountSpan, " ")
        }
        // Remove residual standalone currency words using Unicode-safe whitespace boundaries
        cleaned = cleaned.replace(residualCurrencyRegex, " ")
        // Clean common bank SMS boilerplate prefixes while preserving merchant/counterparty description
        cleaned = cleaned.replace(bankCardPrefixRegex, "")
        for (verbRegex in verbStripRegexList) {
            cleaned = cleaned.replace(verbRegex, "")
        }
        cleaned = cleaned.replace(leadingPrepositionRegex, "")
        cleaned = cleaned.replace(trailingBiRegex, "")
        return cleaned.replace(multiSpaceRegex, " ").trim()
    }

    fun detectTransactionType(text: String): TransactionType {
        // Explicit expense verbs take precedence so "اشتريت هدية" or "دفعت اشتراك" is never misclassified as INCOME
        for (expKw in strongExpenseIndicators) {
            if (containsKeywordBounded(text, expKw)) {
                return TransactionType.EXPENSE
            }
        }
        for (incKw in incomeActionKeywords) {
            if (containsKeywordBounded(text, incKw)) {
                return TransactionType.INCOME
            }
        }
        // Standalone "هدية" / "دخل" only when bounded as complete words without expense context
        if (containsKeywordBounded(text, "دخل") || containsKeywordBounded(text, "هدية")) {
            return TransactionType.INCOME
        }
        return TransactionType.EXPENSE
    }

    /**
     * Unicode-safe Arabic/Latin word-boundary matcher.
     * Prevents false substring matches such as "دخل" inside "دخول", "وي" inside "مشويات"/"أدوية",
     * or "نت" inside "كانتين".
     */
    internal fun containsKeywordBounded(text: String, keyword: String): Boolean {
        val cleanKw = keyword.trim()
        if (cleanKw.isEmpty()) return false
        val pattern = boundedKeywordRegexCache.getOrPut(cleanKw) {
            if (cleanKw.length <= 3) {
                Regex("""(?<![\p{L}\p{N}])(?:ال)?${Regex.escape(cleanKw)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
            } else {
                Regex("""(?<![\p{L}\p{N}])(?:ال|ب|ل|و|ف)?${Regex.escape(cleanKw)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
            }
        }
        return pattern.containsMatchIn(text)
    }

    /**
     * Strictly selects from the user's active, non-archived categories.
     * Checks learned user rules first, then exact category name match, then semantic dictionary.
     * Returns null if no suitable active category exists (never guesses a random category).
     */
    fun matchBestCategory(
        description: String,
        fullSegment: String,
        type: TransactionType,
        activeCategories: List<CategoryEntity>,
        learnedRules: List<CategoryRuleEntity>
    ): CategoryEntity? {
        val eligibleForType = activeCategories.filter { !it.isArchived && it.type == type }
        if (eligibleForType.isEmpty()) return null
        val byId = eligibleForType.associateBy { it.id }

        val normalizedDesc = description.lowercase(Locale.ROOT).trim()
        val normalizedFull = fullSegment.lowercase(Locale.ROOT).trim()

        // 1. Check user's learned category rules first (using safe word boundaries)
        for (rule in learnedRules) {
            if (rule.transactionType == type) {
                val kw = rule.keyword.lowercase(Locale.ROOT).trim()
                if (kw.isNotEmpty() && (
                        normalizedDesc == kw ||
                            containsKeywordBounded(normalizedDesc, kw) ||
                            containsKeywordBounded(normalizedFull, kw)
                        )
                ) {
                    val cat = byId[rule.categoryId]
                    if (cat != null) return cat
                }
            }
        }

        // 2. Direct match with an existing active category name
        for (cat in eligibleForType) {
            val catNameLower = cat.name.lowercase(Locale.ROOT).trim()
            if (catNameLower.isNotEmpty() && catNameLower != "أخرى" && catNameLower != "دخل آخر") {
                if (containsKeywordBounded(normalizedDesc, catNameLower) ||
                    containsKeywordBounded(normalizedFull, catNameLower)
                ) {
                    return cat
                }
            }
        }

        // 3. Dictionary keyword matching against active categories by name
        for ((canonicalCatName, keywords) in categoryKeywordDictionary) {
            val matchingCategory = eligibleForType.firstOrNull {
                it.name.trim() == canonicalCatName || it.name.contains(canonicalCatName)
            } ?: continue

            for (kw in keywords) {
                if (containsKeywordBounded(normalizedDesc, kw) ||
                    containsKeywordBounded(normalizedFull, kw)
                ) {
                    return matchingCategory
                }
            }
        }

        return null
    }

    /**
     * Validates a raw JSON string returned by an external AI model (Gemini or OpenRouter)
     * against the strict Masroofi schema and current database categories using Moshi JsonReader.
     */
    fun validateAndMapAiJsonResponse(
        rawJsonResponse: String,
        todayIsoDate: String,
        defaultCurrency: String,
        eligibleCategories: List<CategoryEntity>,
        learnedRules: List<CategoryRuleEntity>,
        providerLabel: String,
        refundAccountingMode: RefundAccountingMode = RefundAccountingMode.INCOME_CATEGORY,
        originalUserText: String = ""
    ): Result<AiParseResult> {
        val activeCategories = eligibleCategories.filter { !it.isArchived }
        val activeCategoryMap = activeCategories.associateBy { it.id }

        val cleanedJson = extractJsonObjectString(rawJsonResponse)
            ?: return Result.failure(AiServiceException.MalformedResponse())

        return try {
            val buffer = Buffer().writeUtf8(cleanedJson)
            val reader = JsonReader.of(buffer)

            var modelNeedsClarification = false
            var modelClarificationQ: String? = null
            val drafts = mutableListOf<ProposedTransactionDraft>()

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "needsClarification" -> {
                        modelNeedsClarification = if (reader.peek() == JsonReader.Token.BOOLEAN) {
                            reader.nextBoolean()
                        } else {
                            reader.skipValue()
                            false
                        }
                    }
                    "clarificationQuestion" -> {
                        modelClarificationQ = readNullableString(reader)?.takeIf {
                            it.isNotBlank() && it != "null"
                        }
                    }
                    "transactions" -> {
                        if (reader.peek() == JsonReader.Token.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val parsedDraft = parseSingleJsonTransaction(
                                    reader = reader,
                                    todayIsoDate = todayIsoDate,
                                    defaultCurrency = defaultCurrency,
                                    activeCategories = activeCategories,
                                    activeCategoryMap = activeCategoryMap,
                                    learnedRules = learnedRules,
                                    refundAccountingMode = refundAccountingMode
                                )
                                if (parsedDraft != null) {
                                    drafts.add(parsedDraft)
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (drafts.isEmpty() && !modelNeedsClarification) {
                return Result.failure(AiServiceException.EmptyResponse())
            }

            val resolvedDrafts = if (
                drafts.size == 1 &&
                drafts[0].walletId == DefaultWallets.CASH &&
                originalUserText.isNotBlank()
            ) {
                val fallbackWallet = detectWalletId(originalUserText)
                if (fallbackWallet != DefaultWallets.CASH) {
                    listOf(drafts[0].copy(walletId = fallbackWallet))
                } else {
                    drafts
                }
            } else {
                drafts
            }

            val anyAmbiguous = modelNeedsClarification || resolvedDrafts.any { it.isAmbiguous }
            val finalQuestion = modelClarificationQ ?: if (anyAmbiguous) {
                "يرجى مراجعة المعاملات المقترحة وتأكيد الحقول غير المكتملة قبل الحفظ."
            } else {
                null
            }

            Result.success(
                AiParseResult(
                    proposals = resolvedDrafts,
                    needsClarification = anyAmbiguous,
                    clarificationQuestion = finalQuestion,
                    providerSourceLabel = providerLabel
                )
            )
        } catch (e: AiServiceException) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(AiServiceException.MalformedResponse())
        }
    }

    private fun parseSingleJsonTransaction(
        reader: JsonReader,
        todayIsoDate: String,
        defaultCurrency: String,
        activeCategories: List<CategoryEntity>,
        activeCategoryMap: Map<String, CategoryEntity>,
        learnedRules: List<CategoryRuleEntity>,
        refundAccountingMode: RefundAccountingMode
    ): ProposedTransactionDraft? {
        var description = ""
        var rawAmount = ""
        var rawCurrency: String? = null
        var rawType = "EXPENSE"
        var rawDate = todayIsoDate
        var rawCatId: String? = null
        var rawWalletId: String? = null
        var notes = ""
        var confidence = 0.85f

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "description" -> description = readNullableString(reader).orEmpty().trim()
                "amount" -> rawAmount = readNullableString(reader).orEmpty().trim()
                "currency" -> rawCurrency = readNullableString(reader)?.trim()
                "type" -> rawType = readNullableString(reader).orEmpty().uppercase(Locale.US).trim()
                "date" -> rawDate = readNullableString(reader).orEmpty().trim()
                "categoryId" -> rawCatId = readNullableString(reader)?.trim()?.takeIf {
                    it.isNotBlank() && it != "null"
                }
                "walletId" -> rawWalletId = readNullableString(reader)?.trim()?.takeIf {
                    it.isNotBlank() && it != "null"
                }
                "notes" -> notes = readNullableString(reader)?.takeIf { it != "null" }.orEmpty().trim()
                "confidence" -> {
                    confidence = when (reader.peek()) {
                        JsonReader.Token.NUMBER -> reader.nextDouble().toFloat().coerceIn(0f, 1f)
                        JsonReader.Token.STRING -> reader.nextString().toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.85f
                        else -> {
                            reader.skipValue()
                            0.85f
                        }
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        val type = when (rawType) {
            "EXPENSE" -> TransactionType.EXPENSE
            "INCOME" -> TransactionType.INCOME
            else -> throw AiServiceException.MalformedResponse(
                "نوع معاملة غير مدعوم في استجابة الذكاء الاصطناعي: $rawType"
            )
        }

        val validDateEpoch = MoneyUtils.isoDateToEpochMillis(rawDate.ifEmpty { todayIsoDate })
        val finalIsoDate = if (validDateEpoch != null) {
            MoneyUtils.epochMillisToIsoDate(validDateEpoch)
        } else {
            todayIsoDate
        }

        val amountMinor = MoneyUtils.parseAmountToMinorUnits(rawAmount)

        val isRefund = type == TransactionType.INCOME &&
            refundKeywords.any { containsKeywordBounded(description, it) }
        val useRefundOffset = isRefund && refundAccountingMode == RefundAccountingMode.EXPENSE_OFFSET
        val expectedCatType = if (useRefundOffset) TransactionType.EXPENSE else type

        // If the AI model explicitly returned a non-null categoryId that is NOT in activeCategoryMap
        // (e.g. an invented ID or an archived category ID), treat it strictly as uncategorized (null)
        val verifiedCategory: CategoryEntity? = if (rawCatId != null) {
            activeCategoryMap[rawCatId]?.takeIf { it.type == expectedCatType && !it.isArchived }
        } else {
            matchBestCategory(
                description = description,
                fullSegment = description,
                type = expectedCatType,
                activeCategories = activeCategories,
                learnedRules = learnedRules
            )
        }

        val isMissingOrInvalidAmount = amountMinor == null || amountMinor <= 0L
        val isUncategorized = verifiedCategory == null
        val isLowConfidence = confidence < 0.75f
        val isAmbiguous = isMissingOrInvalidAmount || isUncategorized || isLowConfidence

        val ambiguityReason = when {
            isMissingOrInvalidAmount -> "المبلغ مفقود أو غير صالح، يرجى إدخاله يدوياً"
            isUncategorized -> "التصنيف غير محدد، يرجى اختيار تصنيف مناسب"
            isLowConfidence -> "درجة الثقة منخفضة، يرجى مراجعة البيانات"
            else -> null
        }

        if (description.isBlank() && amountMinor == null) return null

        val explicitWallet = rawWalletId?.let { candidate ->
            DefaultWallets.all.firstOrNull { it.id.equals(candidate, ignoreCase = true) }?.id
        }
        val finalWalletId = if (explicitWallet != null && explicitWallet != DefaultWallets.CASH) {
            explicitWallet
        } else {
            val detectedFromFields = detectWalletId("$description $notes")
            if (detectedFromFields != DefaultWallets.CASH) {
                detectedFromFields
            } else {
                explicitWallet ?: DefaultWallets.CASH
            }
        }

        return ProposedTransactionDraft(
            description = description.ifBlank { "معاملة بدون وصف" },
            amountText = if (amountMinor != null && amountMinor > 0L) {
                MoneyUtils.formatPlainMajorAmount(amountMinor)
            } else {
                ""
            },
            amountMinorUnits = amountMinor,
            currencyCode = rawCurrency?.takeIf { it.isNotBlank() && it != "null" } ?: defaultCurrency,
            type = type,
            isoDate = finalIsoDate,
            categoryId = verifiedCategory?.id,
            notes = notes,
            confidence = confidence,
            isAmbiguous = isAmbiguous,
            ambiguityReason = ambiguityReason,
            isRefundOffset = useRefundOffset,
            walletId = finalWalletId
        )
    }

    private fun readNullableString(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.STRING -> reader.nextString()
            JsonReader.Token.NUMBER -> reader.nextDouble().toString()
            JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun extractJsonObjectString(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace < 0 || lastBrace <= firstBrace) return null
        return trimmed.substring(firstBrace, lastBrace + 1)
    }
}
