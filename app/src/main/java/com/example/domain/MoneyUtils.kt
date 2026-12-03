package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exact monetary and date utilities for Masroofi AI.
 * Stores all monetary amounts in integer minor units (e.g., 100 piastres = 1.00 EGP)
 * and uses immutable thread-safe java.time APIs (via coreLibraryDesugaring on API 24+).
 */
object MoneyUtils {

    private val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    private val currencyStripRegex = Regex(
        """(?i)(?:ج\.م|جنيه|جنية|ر\.س|ريال|د\.إ|درهم|يورو|دولار|EGP|SAR|AED|USD|EUR|[$€])"""
    )
    private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

    /**
     * Converts Eastern Arabic and Persian numerals as well as Arabic decimal/thousands separators
     * into standard Western ASCII digits and decimal points.
     * Distinguishes Arabic thousands comma (e.g. "١،٥٠٠" -> "1,500") from decimal comma ("٤٥،٥٠" -> "45.50").
     */
    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        val digitNormalized = StringBuilder(input.length)
        for (ch in input) {
            val arabicIdx = arabicDigits.indexOf(ch)
            val persianIdx = persianDigits.indexOf(ch)
            when {
                arabicIdx >= 0 -> digitNormalized.append(('0'.code + arabicIdx).toChar())
                persianIdx >= 0 -> digitNormalized.append(('0'.code + persianIdx).toChar())
                ch == '٫' -> digitNormalized.append('.')
                else -> digitNormalized.append(ch)
            }
        }
        val intermediate = digitNormalized.toString()
        if (!intermediate.contains('،')) return intermediate

        // Replace '،' followed by exactly 3 digits (thousands separator) with ',', otherwise '.' when between digits
        return intermediate
            .replace(Regex("""(?<=\d)،(?=\d{3}(?!\d))"""), ",")
            .replace(Regex("""(?<=\d)،(?=\d{1,2}(?!\d))"""), ".")
    }

    /**
     * Parses a user-entered or AI-generated amount string into integer minor units (100 = 1.00).
     * Returns null if invalid, zero, negative, or overflowed.
     */
    fun parseAmountToMinorUnits(rawInput: String?): Long? {
        if (rawInput.isNullOrBlank()) return null
        val cleaned = normalizeDigits(rawInput.trim())
            .replace(",", "")
            .replace(currencyStripRegex, "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd <= BigDecimal.ZERO) return null
            // Reject astronomical / unrealistic single transaction amounts (> 1 billion)
            if (bd > BigDecimal("1000000000")) return null
            val scaled = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            val minor = scaled.longValueExact()
            if (minor <= 0L) null else minor
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses a signed or zero balance value (such as Opening Balance) into minor units.
     */
    fun parseSignedAmountToMinorUnits(rawInput: String?): Long? {
        if (rawInput.isNullOrBlank()) return null
        val cleaned = normalizeDigits(rawInput.trim())
            .replace(",", "")
            .replace(currencyStripRegex, "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd.abs() > BigDecimal("10000000000")) return null
            bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Formats integer minor units for readable display in the UI.
     * E.g., 2000L -> "20 ج.م", 4550L -> "45.50 ج.م"
     */
    fun formatMinorUnits(
        minorUnits: Long,
        currencySymbol: String = "ج.م",
        showPlusSign: Boolean = false,
        masked: Boolean = false
    ): String {
        if (masked) {
            return "•••• $currencySymbol".trim()
        }
        val isNegative = minorUnits < 0
        val absMinor = kotlin.math.abs(minorUnits)
        val major = absMinor / 100
        val fraction = absMinor % 100

        val symbols = DecimalFormatSymbols(Locale.US)
        val majorFormatter = DecimalFormat("#,##0", symbols)
        val formattedMajor = majorFormatter.format(major)

        val numberPart = if (fraction == 0L) {
            formattedMajor
        } else {
            String.format(Locale.US, "%s.%02d", formattedMajor, fraction)
        }

        val prefix = when {
            isNegative -> "-"
            showPlusSign && minorUnits > 0 -> "+"
            else -> ""
        }
        return "$prefix$numberPart $currencySymbol".trim()
    }

    /**
     * Formats minor units into a plain editable number string (e.g., "45" or "45.50").
     */
    fun formatPlainMajorAmount(minorUnits: Long): String {
        val isNegative = minorUnits < 0
        val absMinor = kotlin.math.abs(minorUnits)
        val major = absMinor / 100
        val fraction = absMinor % 100
        val prefix = if (isNegative) "-" else ""
        return if (fraction == 0L) {
            "$prefix$major"
        } else {
            String.format(Locale.US, "%s%d.%02d", prefix, major, fraction)
        }
    }

    fun todayIsoDate(nowMillis: Long = System.currentTimeMillis()): String {
        return epochMillisToIsoDate(nowMillis)
    }

    fun epochMillisToIsoDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return DateTimeFormatter.ISO_LOCAL_DATE.format(localDate)
    }

    private val arabicMonthNames = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun formatArabicReadableDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        val monthAr = arabicMonthNames[(localDate.monthValue - 1).coerceIn(0, 11)]
        return "${localDate.dayOfMonth} $monthAr ${localDate.year}"
    }

    fun formatShortArabicDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        val monthAr = arabicMonthNames[(localDate.monthValue - 1).coerceIn(0, 11)]
        return "${localDate.dayOfMonth} $monthAr"
    }

    fun shiftIsoDate(baseIsoDate: String, daysOffset: Long): String {
        return try {
            val normalized = normalizeDigits(baseIsoDate.trim())
            val date = LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE)
            DateTimeFormatter.ISO_LOCAL_DATE.format(date.plusDays(daysOffset))
        } catch (_: Exception) {
            baseIsoDate
        }
    }

    fun isoDateToEpochMillis(isoDate: String?, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
        if (isoDate.isNullOrBlank()) return null
        val normalized = normalizeDigits(isoDate.trim())
        if (!isoDateRegex.matches(normalized)) return null
        return try {
            val localDate = LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE)
            localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    fun currentYearMonth(nowMillis: Long = System.currentTimeMillis()): String {
        return yearMonthFromMillis(nowMillis)
    }

    fun yearMonthFromMillis(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val ym = YearMonth.from(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
        return ym.toString() // YYYY-MM
    }

    fun previousYearMonth(yearMonth: String): String {
        return try {
            YearMonth.parse(yearMonth.trim()).minusMonths(1).toString()
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun nextYearMonth(yearMonth: String): String {
        return try {
            YearMonth.parse(yearMonth.trim()).plusMonths(1).toString()
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun daysInYearMonth(yearMonth: String): Int {
        return try {
            YearMonth.parse(yearMonth.trim()).lengthOfMonth()
        } catch (_: Exception) {
            30
        }
    }

    fun startOfDayMillis(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun endOfDayMillis(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return localDate.atTime(LocalTime.of(23, 59, 59, 999_000_000)).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun monthDateRange(yearMonth: String, zoneId: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val ym = try {
            YearMonth.parse(yearMonth.trim())
        } catch (_: Exception) {
            YearMonth.now(zoneId)
        }
        val startMillis = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = ym.atEndOfMonth()
            .atTime(LocalTime.of(23, 59, 59, 999_000_000))
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        return startMillis to endMillis
    }
}
