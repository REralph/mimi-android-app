package com.example.a2.ui.calendar

import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val LIFE_YEARS = 80
const val MONTHS_PER_YEAR = 12
const val LIFE_MONTHS = LIFE_YEARS * MONTHS_PER_YEAR

/**
 * Month-counting rules for the Life in Months page (0.21). Everything is anchored on the date of
 * birth, never on the calendar year, and uses real calendar-month arithmetic ([LocalDate.plusMonths])
 * — no 30-day approximation, so month lengths and leap years take care of themselves.
 *
 *  - **Month k** (k = 0 is the month of birth) runs from `dob + k months` up to, but not including,
 *    `dob + (k + 1) months`. A month therefore starts on the monthly anniversary of the birth day
 *    (born on the 12th → every month runs 12th … 11th) and each one is always measured from the
 *    original birth date rather than chained from the previous month, so nothing drifts.
 *  - **Short months:** if the birth day doesn't exist in a month it clamps to that month's last day
 *    (born 31 Jan → months start 31 Jan, 28/29 Feb, 31 Mar, 30 Apr …; born 29 Feb → 28 Feb in
 *    non-leap years).
 *  - **Completed months** = how many month starts after birth have been reached — a month is
 *    completed on its closing anniversary itself (born on the 12th, month 0 completes on the 12th
 *    of the next month, the same day month 1 begins).
 *  - **Current month** = the one in progress today, i.e. index == completed months; today always
 *    lies inside it. It is null once the 80-year mark (960 completed months) has been reached.
 *  - **Remaining** = 960 − completed (the in-progress month still counts as remaining), never
 *    negative. Lived is capped at 960, so someone older than 80 sees every circle filled, 0
 *    remaining and 100% — while the age shown stays their real age.
 *  - **Age** is derived from the same count (completed / 12 years, completed % 12 months), so the
 *    summary and the grid can never disagree.
 *  - A date of birth after today is treated as "just born" (0 completed) rather than producing
 *    negative values; the picker doesn't allow one anyway.
 */
data class LifeProgress(
    /** Completed months, 0..[LIFE_MONTHS] — the filled circles. */
    val monthsLived: Int,
    /** [LIFE_MONTHS] − [monthsLived], never negative. */
    val monthsRemaining: Int,
    /** Index (0-based) of the month in progress, or null once the 80-year mark has passed. */
    val currentMonthIndex: Int?,
    /** Real age in whole years + leftover months (not capped at 80 years). */
    val ageYears: Int,
    val ageMonths: Int,
    /** [monthsLived] as a percentage of [LIFE_MONTHS]. */
    val percent: Double,
)

enum class LifeMonthState { COMPLETED, CURRENT, FUTURE }

const val FIVE_YEARS = 5

/**
 * Whether the row for age [year] opens a five-year mark: ages 5, 10, 15 … 75. Age 0 is only the
 * start of life and 80 is the end of the grid (there is no row for it), so neither is marked. The
 * mark sits on the line between the row above and this one — the moment [year] full years are done.
 */
fun isFiveYearMark(year: Int): Boolean = year in FIVE_YEARS until LIFE_YEARS && year % FIVE_YEARS == 0

/** Whether the five-year mark at age [year] has been reached: that many whole years (12 months
 * each) are completed — the same count the filled circles come from, so the two can't disagree. */
fun fiveYearMarkPassed(year: Int, progress: LifeProgress): Boolean = progress.monthsLived >= year * MONTHS_PER_YEAR

/** How many five-year marks have been reached so far, 0..15 (5 years old → 1, 28 → 5, 80+ → 15). */
fun fiveYearMarksPassed(progress: LifeProgress): Int =
    (FIVE_YEARS until LIFE_YEARS step FIVE_YEARS).count { fiveYearMarkPassed(it, progress) }

/** Whole months lived as of [today]: the highest k with `dob + k months <= today`. Starts from
 * [ChronoUnit.MONTHS] and then corrects against [LocalDate.plusMonths] itself, so the count agrees
 * exactly with [lifeMonthStart] even on clamped short-month anniversaries. */
fun wholeMonthsLived(dateOfBirth: LocalDate, today: LocalDate): Int {
    if (today.isBefore(dateOfBirth)) return 0
    var k = ChronoUnit.MONTHS.between(dateOfBirth, today).toInt()
    while (!dateOfBirth.plusMonths(k + 1L).isAfter(today)) k++
    while (k > 0 && dateOfBirth.plusMonths(k.toLong()).isAfter(today)) k--
    return k
}

fun lifeProgress(dateOfBirth: LocalDate, today: LocalDate): LifeProgress {
    val completed = wholeMonthsLived(dateOfBirth, today)
    val lived = completed.coerceAtMost(LIFE_MONTHS)
    return LifeProgress(
        monthsLived = lived,
        monthsRemaining = (LIFE_MONTHS - lived).coerceAtLeast(0),
        currentMonthIndex = if (completed < LIFE_MONTHS) completed else null,
        ageYears = completed / MONTHS_PER_YEAR,
        ageMonths = completed % MONTHS_PER_YEAR,
        percent = lived * 100.0 / LIFE_MONTHS,
    )
}

/** First day of month [index]. */
fun lifeMonthStart(dateOfBirth: LocalDate, index: Int): LocalDate = dateOfBirth.plusMonths(index.toLong())

/** Last day (inclusive) of month [index] — the day before the next month starts. */
fun lifeMonthEnd(dateOfBirth: LocalDate, index: Int): LocalDate =
    dateOfBirth.plusMonths(index + 1L).minusDays(1)

fun lifeMonthState(index: Int, progress: LifeProgress): LifeMonthState = when {
    index < progress.monthsLived -> LifeMonthState.COMPLETED
    index == progress.currentMonthIndex -> LifeMonthState.CURRENT
    else -> LifeMonthState.FUTURE
}

/** "28 years and 4 months" (with singular forms). */
fun lifeAgeText(years: Int, months: Int): String =
    "$years ${if (years == 1) "year" else "years"} and $months ${if (months == 1) "month" else "months"}"

/**
 * Row height (dp) that makes all [LIFE_YEARS] rows fit exactly in [availableHeightDp], so on a normal
 * phone the whole life is visible at once with no scrolling. Never below [minRowDp]: on a screen too
 * short for that, the rows stop shrinking and the grid scrolls instead.
 */
fun lifeRowHeightDp(availableHeightDp: Float, minRowDp: Float = 9f): Float =
    (availableHeightDp / LIFE_YEARS).coerceAtLeast(minRowDp)

/**
 * Which month column (0 until [MONTHS_PER_YEAR]) a press at [x] falls on within a row whose full
 * width is [rowWidth], the first [labelWidth] of which is the "Age N" label (all in the same unit,
 * e.g. pixels). Null when the press is on the label or outside the row — those aren't months.
 */
fun lifeColumnAt(x: Float, labelWidth: Float, rowWidth: Float): Int? {
    val gridWidth = rowWidth - labelWidth
    if (gridWidth <= 0f || x < labelWidth || x >= rowWidth) return null
    return (((x - labelWidth) / gridWidth) * MONTHS_PER_YEAR).toInt().coerceIn(0, MONTHS_PER_YEAR - 1)
}

private val monthRangeFmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")

/** One compact line for a long-pressed circle: "Year 28, Month 4 · 12 Mar 2026 – 11 Apr 2026". */
fun lifeMonthLine(dateOfBirth: LocalDate, index: Int): String =
    "Year ${index / MONTHS_PER_YEAR}, Month ${index % MONTHS_PER_YEAR} · " +
        "${lifeMonthStart(dateOfBirth, index).format(monthRangeFmt)} – ${lifeMonthEnd(dateOfBirth, index).format(monthRangeFmt)}"
