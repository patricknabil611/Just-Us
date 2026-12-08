package com.example.data.importing

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class DetectedItemDate(
    val epochMillis: Long,
    val matchedText: String,
)

/**
 * On-device natural-language and numeric date detector supporting English & Arabic dates:
 * - Relative English: today, tomorrow, next week, in N days
 * - Relative Arabic: اليوم, غداً / غدا, بكرة / بكرا, بعد غد / بعد بكرة
 * - Numeric dates: 12/12, 12/12/2026, 2026-12-12, 15-03-2026, ١٢/١٢, ٣/١/٢٠٢٧
 * - Named English months: 3 Jan, Jan 3, 15 January 2027, March 5th
 * - Named Arabic months (Gregorian & Levantine): ٣ يناير, 15 ديسمبر, ٥ آذار ٢٠٢٧
 */
object ImportDateDetector {

    private val EN_MONTHS: Map<String, Int> = mapOf(
        "jan" to Calendar.JANUARY, "january" to Calendar.JANUARY,
        "feb" to Calendar.FEBRUARY, "february" to Calendar.FEBRUARY,
        "mar" to Calendar.MARCH, "march" to Calendar.MARCH,
        "apr" to Calendar.APRIL, "april" to Calendar.APRIL,
        "may" to Calendar.MAY,
        "jun" to Calendar.JUNE, "june" to Calendar.JUNE,
        "jul" to Calendar.JULY, "july" to Calendar.JULY,
        "aug" to Calendar.AUGUST, "august" to Calendar.AUGUST,
        "sep" to Calendar.SEPTEMBER, "sept" to Calendar.SEPTEMBER, "september" to Calendar.SEPTEMBER,
        "oct" to Calendar.OCTOBER, "october" to Calendar.OCTOBER,
        "nov" to Calendar.NOVEMBER, "november" to Calendar.NOVEMBER,
        "dec" to Calendar.DECEMBER, "december" to Calendar.DECEMBER,
    )

    private val AR_MONTHS: Map<String, Int> = mapOf(
        "يناير" to Calendar.JANUARY, "كانون الثاني" to Calendar.JANUARY,
        "فبراير" to Calendar.FEBRUARY, "شباط" to Calendar.FEBRUARY,
        "مارس" to Calendar.MARCH, "آذار" to Calendar.MARCH, "اذار" to Calendar.MARCH,
        "أبريل" to Calendar.APRIL, "ابريل" to Calendar.APRIL, "أفريل" to Calendar.APRIL, "نيسان" to Calendar.APRIL,
        "مايو" to Calendar.MAY, "أيار" to Calendar.MAY, "ايار" to Calendar.MAY,
        "يونيو" to Calendar.JUNE, "حزيران" to Calendar.JUNE,
        "يوليو" to Calendar.JULY, "تموز" to Calendar.JULY,
        "أغسطس" to Calendar.AUGUST, "اغسطس" to Calendar.AUGUST, "آب" to Calendar.AUGUST, "اب" to Calendar.AUGUST,
        "سبتمبر" to Calendar.SEPTEMBER, "أيلول" to Calendar.SEPTEMBER, "ايلول" to Calendar.SEPTEMBER,
        "أكتوبر" to Calendar.OCTOBER, "اكتوبر" to Calendar.OCTOBER, "تشرين الأول" to Calendar.OCTOBER, "تشرين الاول" to Calendar.OCTOBER,
        "نوفمبر" to Calendar.NOVEMBER, "تشرين الثاني" to Calendar.NOVEMBER,
        "ديسمبر" to Calendar.DECEMBER, "كانون الأول" to Calendar.DECEMBER, "كانون الاول" to Calendar.DECEMBER,
    )

    private val EN_MONTH_PATTERN = EN_MONTHS.keys
        .sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }

    private val AR_MONTH_PATTERN = AR_MONTHS.keys
        .sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }

    // ISO: 2026-12-25 or 2026/12/25
    private val ISO_DATE_REGEX = Regex(
        """(?<!\d)(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?!\d)""",
    )

    // Day/Month[/Year]: 12/12, 3/1/2027, 15-03-26
    private val NUMERIC_DM_REGEX = Regex(
        """(?<!\d)(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{2,4}))?(?!\d)""",
    )

    // English Day + Month [+ Year]: 3 Jan, 15th January 2027
    private val EN_DAY_MONTH_REGEX = Regex(
        """(?i)(?<!\w)(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?($EN_MONTH_PATTERN)(?:[,\s]+(\d{4}))?(?!\w)""",
    )

    // English Month + Day [+ Year]: Jan 3, March 5th, 2027
    private val EN_MONTH_DAY_REGEX = Regex(
        """(?i)(?<!\w)($EN_MONTH_PATTERN)\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:[,\s]+(\d{4}))?(?!\w)""",
    )

    // Arabic Day + Month [+ Year]: ٣ يناير, 15 ديسمبر 2026
    private val AR_DAY_MONTH_REGEX = Regex(
        """(?<!\d)(\d{1,2})\s+($AR_MONTH_PATTERN)(?:\s+(\d{4}))?""",
    )

    // Relative English
    private val EN_AFTER_TOMORROW_REGEX = Regex("""(?i)\bday\s+after\s+tomorrow\b""")
    private val EN_TOMORROW_REGEX = Regex("""(?i)\b(tomorrow|tmrw|tmr)\b""")
    private val EN_TODAY_REGEX = Regex("""(?i)\b(today|tonight)\b""")
    private val EN_NEXT_WEEK_REGEX = Regex("""(?i)\bnext\s+week\b""")
    private val EN_IN_DAYS_REGEX = Regex("""(?i)\bin\s+(\d{1,2})\s+days?\b""")

    // Relative Arabic (diacritic-tolerant)
    private val AR_AFTER_TOMORROW_REGEX = Regex("""بعد\s+(?:غدٍ?|غداً|غدا|بكرة|بكرا)""")
    private val AR_TOMORROW_REGEX = Regex("""(?:^|[\s،,.\-:])(غداً|غدا|غدٍ|غد|بكرة|بكرا|بكره)(?=$|[\s،,.\-:])""")
    private val AR_TODAY_REGEX = Regex("""(?:^|[\s،,.\-:])(اليوم|النهاردة|النهارده)(?=$|[\s،,.\-:])""")
    private val AR_NEXT_WEEK_REGEX = Regex("""الأسبوع\s+القادم|الاسبوع\s+القادم|الأسبوع\s+الجاي|الاسبوع\s+الجاي""")

    /**
     * Scans [rawText] for a date mention and returns a suggested date (at 09:00 local time)
     * plus the matched substring, or `null` if no date was detected.
     */
    fun detectDate(
        rawText: String,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DetectedItemDate? {
        if (rawText.isBlank()) return null
        val normalized = ImportTextUtils.normalizeDigits(rawText)

        // 1. ISO date (YYYY-MM-DD)
        ISO_DATE_REGEX.find(normalized)?.let { m ->
            val year = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            val day = m.groupValues[3].toIntOrNull()
            buildValidatedDate(year, month, day, referenceNowMillis, timeZone)?.let { millis ->
                return DetectedItemDate(millis, sliceOriginal(rawText, m.range))
            }
        }

        // 2. Arabic Day + Month [+ Year] (e.g., ٣ يناير, 15 ديسمبر 2026)
        AR_DAY_MONTH_REGEX.find(normalized)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val monthZeroBased = AR_MONTHS[m.groupValues[2]]
            val year = m.groupValues[3].toIntOrNull()
            if (day != null && monthZeroBased != null) {
                buildValidatedDate(year, monthZeroBased + 1, day, referenceNowMillis, timeZone)?.let { millis ->
                    return DetectedItemDate(millis, sliceOriginal(rawText, m.range))
                }
            }
        }

        // 3. English Day + Month [+ Year] (e.g., 3 Jan, 15th December)
        EN_DAY_MONTH_REGEX.find(normalized)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val monthZeroBased = EN_MONTHS[m.groupValues[2].lowercase(Locale.US)]
            val year = m.groupValues[3].toIntOrNull()
            if (day != null && monthZeroBased != null) {
                buildValidatedDate(year, monthZeroBased + 1, day, referenceNowMillis, timeZone)?.let { millis ->
                    return DetectedItemDate(millis, sliceOriginal(rawText, m.range))
                }
            }
        }

        // 4. English Month + Day [+ Year] (e.g., Jan 3, March 5th)
        EN_MONTH_DAY_REGEX.find(normalized)?.let { m ->
            val monthZeroBased = EN_MONTHS[m.groupValues[1].lowercase(Locale.US)]
            val day = m.groupValues[2].toIntOrNull()
            val year = m.groupValues[3].toIntOrNull()
            if (day != null && monthZeroBased != null) {
                buildValidatedDate(year, monthZeroBased + 1, day, referenceNowMillis, timeZone)?.let { millis ->
                    return DetectedItemDate(millis, sliceOriginal(rawText, m.range))
                }
            }
        }

        // 5. Numeric DD/MM[/YYYY] or MM/DD[/YYYY] (e.g., 12/12, 25/01, 03-14-2026)
        for (m in NUMERIC_DM_REGEX.findAll(normalized)) {
            val first = m.groupValues[1].toIntOrNull() ?: continue
            val second = m.groupValues[2].toIntOrNull() ?: continue
            val rawYear = m.groupValues[3].toIntOrNull()
            // Avoid false positives like "2.5" (decimal numbers) unless a 3rd year component is present
            val separator = normalized[m.range.first + m.groupValues[1].length]
            if (separator == '.' && rawYear == null) continue

            val year = when {
                rawYear == null -> null
                rawYear < 100 -> 2000 + rawYear
                else -> rawYear
            }
            val (day, month) = when {
                first in 13..31 && second in 1..12 -> first to second
                second in 13..31 && first in 1..12 -> second to first
                first in 1..31 && second in 1..12 -> first to second
                else -> continue
            }
            buildValidatedDate(year, month, day, referenceNowMillis, timeZone)?.let { millis ->
                return DetectedItemDate(millis, sliceOriginal(rawText, m.range))
            }
        }

        // 6. Relative Arabic keywords
        AR_AFTER_TOMORROW_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 2, timeZone), sliceOriginal(rawText, m.range))
        }
        AR_TOMORROW_REGEX.find(normalized)?.let { m ->
            val g = m.groups[1] ?: return@let
            return DetectedItemDate(offsetDays(referenceNowMillis, 1, timeZone), sliceOriginal(rawText, g.range))
        }
        AR_TODAY_REGEX.find(normalized)?.let { m ->
            val g = m.groups[1] ?: return@let
            return DetectedItemDate(offsetDays(referenceNowMillis, 0, timeZone), sliceOriginal(rawText, g.range))
        }
        AR_NEXT_WEEK_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 7, timeZone), sliceOriginal(rawText, m.range))
        }

        // 7. Relative English keywords
        EN_AFTER_TOMORROW_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 2, timeZone), sliceOriginal(rawText, m.range))
        }
        EN_TOMORROW_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 1, timeZone), sliceOriginal(rawText, m.range))
        }
        EN_TODAY_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 0, timeZone), sliceOriginal(rawText, m.range))
        }
        EN_NEXT_WEEK_REGEX.find(normalized)?.let { m ->
            return DetectedItemDate(offsetDays(referenceNowMillis, 7, timeZone), sliceOriginal(rawText, m.range))
        }
        EN_IN_DAYS_REGEX.find(normalized)?.let { m ->
            val days = m.groupValues[1].toIntOrNull()?.coerceIn(0, 365) ?: return@let
            return DetectedItemDate(offsetDays(referenceNowMillis, days, timeZone), sliceOriginal(rawText, m.range))
        }

        return null
    }

    private fun sliceOriginal(raw: String, range: IntRange): String {
        val start = range.first.coerceIn(0, raw.length)
        val end = (range.last + 1).coerceIn(start, raw.length)
        return raw.substring(start, end).trim()
    }

    private fun offsetDays(referenceNowMillis: Long, days: Int, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceNowMillis
            add(Calendar.DAY_OF_YEAR, days)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun buildValidatedDate(
        explicitYear: Int?,
        monthOneBased: Int?,
        day: Int?,
        referenceNowMillis: Long,
        timeZone: TimeZone,
    ): Long? {
        if (monthOneBased == null || day == null) return null
        if (monthOneBased !in 1..12 || day !in 1..31) return null
        if (explicitYear != null && explicitYear !in 1970..2100) return null

        val refCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceNowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetYear = explicitYear ?: refCal.get(Calendar.YEAR)

        fun tryYear(y: Int): Long? {
            val cal = Calendar.getInstance(timeZone).apply {
                isLenient = false
                clear()
                set(y, monthOneBased - 1, day, 9, 0, 0)
            }
            return runCatching { cal.timeInMillis }.getOrNull()
        }

        val initialMillis = tryYear(targetYear) ?: return null
        // When no explicit year was written and the date already passed earlier this year,
        // suggest the upcoming occurrence next year (e.g. "3 Jan" when today is December).
        if (explicitYear == null && initialMillis < refCal.timeInMillis) {
            return tryYear(targetYear + 1) ?: initialMillis
        }
        return initialMillis
    }
}
