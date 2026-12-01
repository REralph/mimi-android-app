package com.example.a2

import com.example.a2.data.SharedShiftRow
import com.example.a2.data.WorkSchedule
import com.example.a2.data.buildWorkSchedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Work times as shared by Fourth Better, turned into what the Calendar cell shows. */
class WorkShiftsTest {
    private val london = ZoneId.of("Europe/London")

    private fun row(date: LocalDate, from: LocalTime, to: LocalTime, toDate: LocalDate = date, zone: ZoneId = london) =
        SharedShiftRow(
            ZonedDateTime.of(date, from, zone).toInstant().toEpochMilli(),
            ZonedDateTime.of(toDate, to, zone).toInstant().toEpochMilli(),
            zone.id,
        )

    private val oct20 = LocalDate.of(2026, 10, 20)

    @Test fun aShiftShowsOnTheDayItStartsWithItsWallClockTimes() {
        val schedule = buildWorkSchedule(listOf(row(oct20, LocalTime.of(12, 30), LocalTime.of(21, 0))), emptyList())
        val shift = schedule.shiftOn(oct20)
        assertNotNull(shift)
        assertEquals(LocalTime.of(12, 30), shift!!.start)
        assertEquals(LocalTime.of(21, 0), shift.end)
        assertFalse(shift.endsNextDay)
        assertNull(schedule.shiftOn(oct20.plusDays(1)))
    }

    @Test fun anOvernightShiftBelongsToTheDayItStartsAndSaysItEndsTheNextDay() {
        val schedule = buildWorkSchedule(listOf(row(oct20, LocalTime.of(22, 0), LocalTime.of(6, 0), toDate = oct20.plusDays(1))), emptyList())
        val shift = schedule.shiftOn(oct20)!!
        assertEquals(LocalTime.of(22, 0), shift.start)
        assertEquals(LocalTime.of(6, 0), shift.end)
        assertTrue(shift.endsNextDay)
        assertNull(schedule.shiftOn(oct20.plusDays(1)))
    }

    @Test fun timesAreInTheZoneTheShiftWasReadInNotTheZoneOfTheReader() {
        // 12:30 in London in summer is 11:30 UTC; it must come back as 12:30, not 11:30.
        val summer = LocalDate.of(2026, 7, 1)
        val schedule = buildWorkSchedule(listOf(row(summer, LocalTime.of(12, 30), LocalTime.of(21, 0))), emptyList())
        assertEquals(LocalTime.of(12, 30), schedule.shiftOn(summer)!!.start)
    }

    @Test fun twoShiftsOnOneDayAreKeptInOrderAndTheCellShowsTheFirst() {
        val schedule = buildWorkSchedule(
            listOf(row(oct20, LocalTime.of(17, 0), LocalTime.of(23, 0)), row(oct20, LocalTime.of(7, 0), LocalTime.of(11, 0))),
            emptyList(),
        )
        assertEquals(2, schedule.shifts[oct20]!!.size)
        assertEquals(LocalTime.of(7, 0), schedule.shiftOn(oct20)!!.start)
    }

    @Test fun aReadDayWithNoShiftIsOffButADayNobodyReadIsNot() {
        val schedule = buildWorkSchedule(
            listOf(row(oct20, LocalTime.of(12, 30), LocalTime.of(21, 0))),
            listOf(oct20.toEpochDay(), oct20.plusDays(1).toEpochDay()),
        )
        assertFalse("a day with a shift is not off", schedule.isOff(oct20))
        assertTrue("read, no shift: off", schedule.isOff(oct20.plusDays(1)))
        assertFalse("never read: show nothing, not a wrong OFF", schedule.isOff(oct20.plusDays(2)))
    }

    @Test fun rowsThatMakeNoSenseAreSkippedNotGuessedAt() {
        val good = row(oct20, LocalTime.of(12, 30), LocalTime.of(21, 0))
        val backwards = good.copy(startUtc = good.endUtc, endUtc = good.startUtc)
        val badZone = good.copy(zone = "Not/AZone")
        val schedule = buildWorkSchedule(listOf(backwards, badZone, good), emptyList())
        assertEquals(1, schedule.shifts.values.sumOf { it.size })
    }

    @Test fun nothingSharedMeansAnEmptyCalendarNotAnError() {
        val schedule = buildWorkSchedule(emptyList(), emptyList())
        assertEquals(WorkSchedule.EMPTY, schedule)
        assertNull(schedule.shiftOn(oct20))
        assertFalse(schedule.isOff(oct20))
    }
}
