package com.example.a2

import com.example.a2.data.CountdownBreakdown
import com.example.a2.data.CountdownKind
import com.example.a2.data.CountdownSettings
import com.example.a2.data.DEFAULT_COUNTDOWN_TIME
import com.example.a2.data.WorkShift
import com.example.a2.data.WorkSchedule
import com.example.a2.data.countdownBreakdown
import com.example.a2.data.countdownSettingsOf
import com.example.a2.data.countdownTarget
import com.example.a2.data.countdownText
import com.example.a2.data.countdownTotalText
import com.example.a2.data.dayOffChipText
import com.example.a2.data.minutesOfDay
import com.example.a2.ui.calendar.CellWork
import com.example.a2.ui.calendar.cellFor
import com.example.a2.ui.calendar.dayOffCountdownUi
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The countdown behind the 👾 button: which moment it counts to (the first day of the next run of days off at 12:00 unless changed; the next Sunday
 * when there is none; a date the user picked), how the time left is worded, and what is kept. The test rota is Mon–Thu at work and Fri–Sun off, two
 * weeks of it (Mon 9 – Sun 22 November 2026), all of it read.
 */
class DayOffCountdownTest {
    // JUnit 4 wants the failure message FIRST; these take it last, like the rest of the checks read.
    private fun <T> eq(expected: T, actual: T, message: String? = null) = if (message == null) assertEquals(expected, actual) else assertEquals(message, expected, actual)
    private fun isTrue(condition: Boolean, message: String? = null) = if (message == null) assertTrue(condition) else assertTrue(message, condition)
    private fun isFalse(condition: Boolean, message: String? = null) = if (message == null) assertFalse(condition) else assertFalse(message, condition)
    private fun isNull(value: Any?, message: String? = null) = if (message == null) assertNull(value) else assertNull(message, value)

    private val london = ZoneId.of("Europe/London")
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)
    private fun at(day: Int, hour: Int, minute: Int = 0, second: Int = 0) = ZonedDateTime.of(2026, 11, day, hour, minute, second, 0, london)
    private fun shift(day: LocalDate) = WorkShift(day, LocalTime.of(9, 0), LocalTime.of(17, 0), endsNextDay = false)

    private val rota = WorkSchedule(
        shifts = listOf(9, 10, 11, 12, 16, 17, 18, 19).map { nov(it) }.associateWith { listOf(shift(it)) },
        coveredDays = (9..22).map { nov(it) }.toSet(),
    )
    private val auto = CountdownSettings()

    // ---- the next days off ----

    @Test fun theDefaultTimeIsMidday() {
        eq(LocalTime.NOON, DEFAULT_COUNTDOWN_TIME)
        eq(LocalTime.NOON, CountdownSettings().time)
        isNull(CountdownSettings().pickedDate)
    }

    @Test fun midWeekItCountsToMiddayOnTheFirstDayOff() {
        val target = countdownTarget(auto, rota, at(11, 14))
        eq(CountdownKind.NEXT_DAYS_OFF, target.kind)
        eq(at(13, 12), target.moment)
        val left = countdownBreakdown(at(11, 14), target.moment) // Wed 14:00 to Fri 12:00 = 46 h
        eq(1L, left.days)
        eq(22L, left.hours)
        eq(0L, left.minutes)
        eq(46L, left.totalHours)
        eq("1 day 22 hours", countdownText(left))
        eq("46 hours", countdownTotalText(left))
    }

    @Test fun onTheFirstDayOffBeforeMiddayItCountsToToday() {
        val target = countdownTarget(auto, rota, at(13, 9))
        eq(at(13, 12), target.moment)
        eq("3 hours", countdownText(countdownBreakdown(at(13, 9), target.moment)))
        isNull(countdownTotalText(countdownBreakdown(at(13, 9), target.moment)), "under a day: the main line says it all")
    }

    @Test fun afterMiddayOnTheFirstDayOffItGoesOnToTheNextDaysOff() {
        eq(at(20, 12), countdownTarget(auto, rota, at(13, 12, 1)).moment)
        eq(at(20, 12), countdownTarget(auto, rota, at(13, 12)).moment, "exactly midday is no longer ahead")
    }

    @Test fun inTheMiddleOfDaysOffItCountsToTheNextRunNotTomorrow() {
        eq(at(20, 12), countdownTarget(auto, rota, at(14, 3)).moment)
        eq(at(20, 12), countdownTarget(auto, rota, at(15, 23)).moment)
    }

    @Test fun aDifferentTimeOfDayMovesTheTarget() {
        val seven = CountdownSettings(time = LocalTime.of(7, 30))
        eq(at(13, 7, 30), countdownTarget(seven, rota, at(11, 14)).moment)
        eq(at(13, 22), countdownTarget(CountdownSettings(time = LocalTime.of(22, 0)), rota, at(13, 12, 1)).moment, "22:00 on the 13th is still ahead")
    }

    @Test fun aDayThePhoneNeverReadIsNotADayOff() {
        // Only Mon 9 – Thu 12 are read: Friday isn't known to be off, so it doesn't count to it — it falls back to Sunday.
        val partial = WorkSchedule(listOf(9, 10, 11, 12).map { nov(it) }.associateWith { listOf(shift(it)) }, (9..12).map { nov(it) }.toSet())
        val target = countdownTarget(auto, partial, at(10, 9))
        eq(CountdownKind.UNTIL_SUNDAY, target.kind)
        eq(at(15, 12), target.moment)
    }

    // ---- no day off to be found: Sunday ----

    @Test fun withNoWorkTimesItCountsToSundayAtMidday() {
        val target = countdownTarget(auto, WorkSchedule.EMPTY, at(11, 14)) // Wednesday
        eq(CountdownKind.UNTIL_SUNDAY, target.kind)
        eq(at(15, 12), target.moment)
        val left = countdownBreakdown(at(11, 14), target.moment) // Wed 14:00 to Sun 12:00 = 3 days 22 hours
        eq("3 days 22 hours", countdownText(left))
        eq("94 hours", countdownTotalText(left))
    }

    @Test fun onASundayBeforeMiddayItCountsToTodayAndAfterItToNextSunday() {
        eq(at(15, 12), countdownTarget(auto, WorkSchedule.EMPTY, at(15, 9)).moment)
        eq(at(22, 12), countdownTarget(auto, WorkSchedule.EMPTY, at(15, 12, 1)).moment)
        eq(at(22, 12), countdownTarget(auto, WorkSchedule.EMPTY, at(15, 12)).moment)
    }

    @Test fun whenTheRotaHasNoDayOffAheadItCountsToSundayToo() {
        // Sat 21 Nov at noon: the 20th's run has begun and the rota ends on the 22nd.
        val target = countdownTarget(auto, rota, at(21, 12))
        eq(CountdownKind.UNTIL_SUNDAY, target.kind)
        eq(at(22, 12), target.moment)
    }

    @Test fun sundayUsesTheChosenTime() {
        eq(at(15, 18, 45), countdownTarget(CountdownSettings(time = LocalTime.of(18, 45)), WorkSchedule.EMPTY, at(11, 14)).moment)
    }

    // ---- a date the user picked ----

    @Test fun aPickedDateWinsOverTheRota() {
        val picked = CountdownSettings(time = LocalTime.of(7, 30), pickedDate = nov(21))
        val target = countdownTarget(picked, rota, at(11, 14))
        eq(CountdownKind.PICKED_DATE, target.kind)
        eq(at(21, 7, 30), target.moment)
    }

    @Test fun aPickedDateThatHasPassedStaysPickedAndSaysSo() {
        val picked = CountdownSettings(pickedDate = nov(10))
        val target = countdownTarget(picked, rota, at(11, 14))
        eq(CountdownKind.PICKED_DATE, target.kind, "not thrown away: it stays until the user changes it")
        isTrue(countdownBreakdown(at(11, 14), target.moment).reached)
        val ui = dayOffCountdownUi(picked, rota, at(11, 14), Locale.ENGLISH)
        eq("That time has passed", ui.headline)
        isNull(ui.total)
        isTrue(ui.until.contains("Tuesday 10 November at 12:00") && ui.until.contains("pick another date or use automatic"), ui.until)
    }

    // ---- the words ----

    @Test fun theTimeLeftIsRoundedUpAndWordedWithoutZeroUnits() {
        fun text(now: ZonedDateTime, moment: ZonedDateTime) = countdownText(countdownBreakdown(now, moment))
        eq("1 minute", text(at(13, 11, 59, 30), at(13, 12)))
        eq("1 minute", text(at(13, 11, 59, 59), at(13, 12)), "one second left still reads a minute")
        eq("2 minutes", text(at(13, 11, 58, 30), at(13, 12)), "1 min 30 s reads 2")
        eq("1 hour", text(at(13, 11), at(13, 12)))
        eq("1 hour 1 minute", text(at(13, 10, 59), at(13, 12)))
        eq("2 days", text(at(11, 12), at(13, 12)))
        eq("2 days 5 minutes", text(at(11, 11, 55), at(13, 12)))
        eq("Now", text(at(13, 12), at(13, 12)))
        eq("Now", text(at(13, 12, 5), at(13, 12)), "past")
    }

    @Test fun theClockChangeIsAccountedFor() {
        // Clocks go forward on Sunday 28 March 2027: Sat 12:00 to Mon 12:00 is 47 real hours, not 48.
        fun day(d: Int) = LocalDate.of(2027, 3, d)
        val schedule = WorkSchedule(
            shifts = listOf(27, 28).map { day(it) }.associateWith { listOf(WorkShift(it, LocalTime.of(9, 0), LocalTime.of(17, 0), false)) },
            coveredDays = (27..30).map { day(it) }.toSet(),
        )
        val now = ZonedDateTime.of(2027, 3, 27, 12, 0, 0, 0, london)
        val target = countdownTarget(auto, schedule, now)
        eq(ZonedDateTime.of(2027, 3, 29, 12, 0, 0, 0, london), target.moment)
        val left = countdownBreakdown(now, target.moment)
        eq(47L, left.totalHours)
        eq("1 day 23 hours", countdownText(left))
    }

    @Test fun thePageSaysWhatItCountsToAndWhereThatCameFrom() {
        val ui = dayOffCountdownUi(auto, rota, at(11, 14), Locale.ENGLISH)
        eq("1 day 22 hours", ui.headline)
        eq("46 hours", ui.total)
        eq("until Friday 13 November at 12:00", ui.until)
        eq("Your next days off, from your work times", ui.source)

        val sunday = dayOffCountdownUi(auto, WorkSchedule.EMPTY, at(11, 14), Locale.ENGLISH)
        eq("until Sunday 15 November at 12:00", sunday.until)
        isTrue(sunday.source.contains("counting to Sunday"), sunday.source)

        val pickedSettings = CountdownSettings(time = LocalTime.of(7, 5), pickedDate = nov(21))
        val picked = dayOffCountdownUi(pickedSettings, rota, at(11, 14), Locale.ENGLISH)
        eq("The date you picked", picked.source)
        eq("until Saturday 21 November at 07:05", picked.until)
    }

    // ---- what the calendar and the wheels sit on ----

    @Test fun theCalendarAndWheelsSitOnTheDayItCountsToAndItsTimeUntilADateIsPicked() {
        val ui = dayOffCountdownUi(auto, rota, at(11, 14), Locale.ENGLISH)
        eq(nov(13), ui.pickerDate, "Friday 13: the first day off")
        eq(nov(13), ui.automaticDate, "nothing picked: the 👾 and the day it counts to are the same")
        eq(LocalTime.NOON, ui.pickerTime)
        eq(nov(11), ui.today)
        isFalse(ui.isPicked)
        val pickedSettings = CountdownSettings(time = LocalTime.of(7, 5), pickedDate = nov(21))
        val picked = dayOffCountdownUi(pickedSettings, rota, at(11, 14), Locale.ENGLISH)
        eq(nov(21), picked.pickerDate)
        eq(LocalTime.of(7, 5), picked.pickerTime)
        isTrue(picked.isPicked)
    }

    @Test fun theEmojiStaysOnTheNextDaysOffWhileAnotherDayIsPicked() {
        val picked = dayOffCountdownUi(CountdownSettings(time = LocalTime.of(7, 5), pickedDate = nov(21)), rota, at(11, 14), Locale.ENGLISH)
        eq(nov(21), picked.pickerDate, "it counts to the picked day")
        eq(nov(13), picked.automaticDate, "but the 👾 is still where it would go off by itself, at the picked time of day too")
        // The automatic day is worked out as if nothing were picked: after Friday's 12:00 has gone it is the next run, Friday 20th.
        val later = dayOffCountdownUi(CountdownSettings(pickedDate = nov(21)), rota, at(13, 13), Locale.ENGLISH)
        eq(nov(20), later.automaticDate)
        val sunday = dayOffCountdownUi(CountdownSettings(pickedDate = nov(21)), WorkSchedule.EMPTY, at(11, 14), Locale.ENGLISH)
        eq(nov(15), sunday.automaticDate, "no days off found: the Sunday it falls back to")
    }

    @Test fun aDayShowsItsShiftTimesOffOrNothingFromTheWorkTimes() {
        eq(CellWork(start = "09:00", end = "17:00"), rota.cellFor(nov(9)))
        eq(CellWork(start = "09:00", end = "17:00"), rota.cellFor(nov(19)))
        eq(CellWork(off = true), rota.cellFor(nov(13)), "read, no shift")
        eq(CellWork(off = true), rota.cellFor(nov(22)))
        isNull(rota.cellFor(nov(23)), "never read: nothing")
        isNull(WorkSchedule.EMPTY.cellFor(nov(13)), "no work times at all")
    }

    // ---- what is kept ----

    @Test fun whatIsKeptComesBackAsItWasPicked() {
        eq(CountdownSettings(LocalTime.of(7, 5), nov(21)), countdownSettingsOf(minutesOfDay(LocalTime.of(7, 5)), nov(21).toEpochDay()))
        eq(CountdownSettings(LocalTime.NOON, null), countdownSettingsOf(null, null), "nothing kept: midday, automatic")
        eq(LocalTime.of(23, 59), countdownSettingsOf(23 * 60 + 59, null).time)
        eq(LocalTime.MIDNIGHT, countdownSettingsOf(0, null).time)
    }

    @Test fun aKeptValueThatIsNotATimeOfDayMeansTheDefault() {
        listOf(-1, 1440, 5000, Int.MAX_VALUE).forEach { eq(LocalTime.NOON, countdownSettingsOf(it, null).time, "$it") }
        isFalse(countdownSettingsOf(720, Long.MAX_VALUE).pickedDate != null, "an impossible date is dropped, not a crash")
    }

    @Test fun aTimeIsKeptToTheMinute() {
        eq(7 * 60 + 5, minutesOfDay(LocalTime.of(7, 5, 59)))
        eq(0, minutesOfDay(LocalTime.MIDNIGHT))
    }

    // ---- the chip on the Habits section (2026-11-29) ----

    private fun left(hours: Long, minutes: Long) = CountdownBreakdown(days = hours / 24, hours = hours % 24, minutes = minutes, totalHours = hours, reached = false)

    @Test fun theChipSaysWholeHoursAndMinutesAndOnlyMinutesUnderAnHour() {
        eq("17h 05m", dayOffChipText(left(17, 5)))
        eq("52h 12m", dayOffChipText(left(52, 12)), "past a day it is still hours, not days")
        eq("1h 00m", dayOffChipText(left(1, 0)))
        eq("42m", dayOffChipText(left(0, 42)))
        eq("1m", dayOffChipText(left(0, 1)))
    }

    @Test fun theChipSaysNowWhenTheMomentComesAndPassedForAPickedDateThatHasGone() {
        val reached = countdownBreakdown(at(11, 14), at(11, 13, 55))
        eq("now", dayOffChipText(reached))
        eq("passed", dayOffChipText(reached, picked = true))
        eq("1m", dayOffChipText(countdownBreakdown(at(11, 14), at(11, 14, 0, 1))), "a second left is a whole minute (rounded up), never 0m")
    }

    @Test fun theChipWordsMatchTheRealCountdown() {
        val target = countdownTarget(auto, rota, at(11, 14)) // Fri 13 at 12:00
        eq("46h 00m", dayOffChipText(countdownBreakdown(at(11, 14), target.moment)))
        eq("46h 00m", dayOffChipText(countdownBreakdown(at(11, 14, 0, 30), target.moment)), "half a minute later: 45 h 59 m 30 s left, rounded UP to 46 h 00 m")
        eq("45h 59m", dayOffChipText(countdownBreakdown(at(11, 14, 1), target.moment)), "a whole minute later: 45 h 59 m")
    }
}
