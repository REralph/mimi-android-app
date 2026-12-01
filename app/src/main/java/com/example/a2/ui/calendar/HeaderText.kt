package com.example.a2.ui.calendar

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

// The words of the Calendar's top row (2026-11-29: "the first two letters of the day, SU, then the date number 29 with no TH, then November in short form NOV, then 11 beside it, and then the year, maybe the last two
// digits, if it fits"). While the month in view is the current one the row says today — "SU 29 NOV", the month's number "11" (shown in the accent colour) and "26" — so today is never hard to find; any other
// month says its name and year ("DECEMBER 2026") with its number. Plain functions, unit-tested.

/** What the top row shows: the [title], then the month's [number] (in the accent colour), then the [year] (the last two digits; empty when the title already has it). */
internal data class HeaderText(val title: String, val number: String, val year: String)

/** The top row's words for [month] when today is [today]: "SU 29 NOV" + "11" + "26" for the current month, "DECEMBER 2026" + "12" for another. */
internal fun calendarHeaderText(month: YearMonth, today: LocalDate, locale: Locale = Locale.getDefault()): HeaderText {
    val name = month.month.getDisplayName(TextStyle.FULL, locale)
    if (YearMonth.from(today) != month) return HeaderText("${name.uppercase(locale)} ${month.year}", month.monthValue.toString(), "")
    val day = today.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2).uppercase(locale)
    return HeaderText("$day ${today.dayOfMonth} ${name.take(3).uppercase(locale)}", month.monthValue.toString(), "%02d".format(month.year % 100))
}
