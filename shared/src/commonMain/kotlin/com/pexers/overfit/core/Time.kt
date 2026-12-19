package com.pexers.overfit.core

import kotlin.time.Clock
import kotlin.time.Instant

const val MAX_HISTORY_YEARS = 10
const val MAX_HISTORY_QUARTERS = MAX_HISTORY_YEARS * 4

private val DATE_RE = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
private val QUARTER_RE = Regex("""^(\d{4})-Q([1-4])$""")
private val QUARTER_FILE_RE = Regex("""^overfit-history-(\d{4}-Q[1-4])\.json$""")

fun isoTime(millis: Long): String =
    Instant.fromEpochMilliseconds(millis).toString().let { if ('.' in it) it else it.dropLast(1) + ".000Z" }

fun parseTime(text: String?): Long =
    text?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: 0L

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

internal fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

internal fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 0
}

fun isValidDate(date: String): Boolean {
    val m = DATE_RE.matchEntire(date) ?: return false
    val year = m.groupValues[1].toInt()
    val month = m.groupValues[2].toInt()
    val day = m.groupValues[3].toInt()
    return year in 1970..2199 && month in 1..12 && day in 1..daysInMonth(year, month)
}

/** Converts YYYY-MM-DD into its calendar quarter key (e.g. "2026-12-18" -> "2026-Q4"). */
fun quarterOfDate(date: String): String {
    require(isValidDate(date)) { "Invalid date: $date" }
    val year = date.substring(0, 4)
    val month = date.substring(5, 7).toInt()
    val q = ((month - 1) / 3) + 1
    return "$year-Q$q"
}

fun isValidQuarter(quarter: String): Boolean = QUARTER_RE.matches(quarter)

fun quarterIndex(quarter: String): Int {
    val m = QUARTER_RE.matchEntire(quarter) ?: throw IllegalArgumentException("Invalid quarter: $quarter")
    return m.groupValues[1].toInt() * 4 + (m.groupValues[2].toInt() - 1)
}

fun quarterFromIndex(index: Int): String {
    val year = index / 4
    val q = (index % 4) + 1
    return "${year.toString().padStart(4, '0')}-Q$q"
}

/** Returns the rolling 10-year window of quarters (40 quarters ending at [currentQuarter]). */
fun retentionRange(currentQuarter: String, maxQuarters: Int = MAX_HISTORY_QUARTERS): IntRange {
    val end = quarterIndex(currentQuarter)
    return (end - maxQuarters + 1)..end
}

fun isQuarterWithinRetention(quarter: String, currentQuarter: String, maxQuarters: Int = MAX_HISTORY_QUARTERS): Boolean {
    if (!isValidQuarter(quarter) || !isValidQuarter(currentQuarter)) return false
    val idx = quarterIndex(quarter)
    val end = quarterIndex(currentQuarter)
    return idx in (end - maxQuarters + 1)..(end + 1)
}

fun quarterFileName(quarter: String): String {
    require(isValidQuarter(quarter)) { "Invalid quarter: $quarter" }
    return "overfit-history-$quarter.json"
}

fun quarterFromFileName(name: String): String? = QUARTER_FILE_RE.matchEntire(name)?.groupValues?.get(1)

/** Shifts a valid YYYY-MM-DD date backward by [months] calendar months, clamping the day. */
fun subtractMonths(date: String, months: Int): String {
    require(isValidDate(date)) { "Invalid date: $date" }
    val year = date.substring(0, 4).toInt()
    val month = date.substring(5, 7).toInt()
    val day = date.substring(8, 10).toInt()
    val total = year * 12 + (month - 1) - months
    val ny = total / 12
    val nm = (total % 12) + 1
    val nd = minOf(day, daysInMonth(ny, nm))
    return "${ny.toString().padStart(4, '0')}-${nm.toString().padStart(2, '0')}-${nd.toString().padStart(2, '0')}"
}

/** Days since 1970-01-01 using Howard Hinnant's civil-to-days algorithm. */
fun epochDay(date: String): Long {
    require(isValidDate(date)) { "Invalid date: $date" }
    var y = date.substring(0, 4).toLong()
    val m = date.substring(5, 7).toLong()
    val d = date.substring(8, 10).toLong()
    if (m <= 2) y -= 1
    val era = if (y >= 0) y / 400 else (y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}

/** ISO week index (Monday-aligned) used for weekly consistency streaks. */
fun weekIndex(date: String): Long = (epochDay(date) + 3) / 7
