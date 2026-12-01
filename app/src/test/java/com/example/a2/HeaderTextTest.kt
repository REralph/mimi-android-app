package com.example.a2

import com.example.a2.ui.calendar.calendarHeaderText
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The words of the phone Calendar's top row (2026-11-29): today's month says "SU 29 NOV", its number and the year's last two digits; another month says its name and year. */
class HeaderTextTest {
    private val english = Locale.UK

    @Test fun theCurrentMonthSaysTwoLettersOfTheDayTheDateAShortMonthItsNumberAndTheYearsLastTwoDigits() {
        val text = calendarHeaderText(YearMonth.of(2026, 11), LocalDate.of(2026, 11, 29), english)
        assertEquals("SU 29 NOV", text.title)
        assertEquals("11", text.number)
        assertEquals("26", text.year)
    }

    @Test fun everyDayOfTheWeekIsItsFirstTwoLettersInCapitals() {
        val names = (2..8).map { calendarHeaderText(YearMonth.of(2026, 11), LocalDate.of(2026, 11, it), english).title.substringBefore(' ') }
        assertEquals(listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU"), names)
    }

    @Test fun theDateHasNoEndingAndTheMonthIsThreeLettersEvenWhereTheLocaleWritesFour() {
        // September is "Sept" in the short form of British English: the row always uses the first three letters.
        assertEquals("WE 2 SEP", calendarHeaderText(YearMonth.of(2026, 9), LocalDate.of(2026, 9, 2), english).title)
        assertEquals("FR 1 JAN", calendarHeaderText(YearMonth.of(2027, 1), LocalDate.of(2027, 1, 1), english).title)
        assertEquals("the number is not padded", "1", calendarHeaderText(YearMonth.of(2027, 1), LocalDate.of(2027, 1, 1), english).number)
        assertEquals("the year keeps its leading zero", "05", calendarHeaderText(YearMonth.of(2105, 3), LocalDate.of(2105, 3, 3), english).year)
    }

    @Test fun anotherMonthKeepsItsFullNameAndYear() {
        val today = LocalDate.of(2026, 11, 29)
        val december = calendarHeaderText(YearMonth.of(2026, 12), today, english)
        assertEquals("DECEMBER 2026", december.title)
        assertEquals("12", december.number)
        assertEquals("the year is already in the title", "", december.year)
        assertEquals("NOVEMBER 2027", calendarHeaderText(YearMonth.of(2027, 11), today, english).title)
    }
}
