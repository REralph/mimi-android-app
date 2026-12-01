package com.example.a2

import com.example.a2.data.SharedShiftRow
import com.example.a2.data.buildWorkSchedule
import com.example.a2.link.LinkSnapshot
import com.example.a2.link.LinkWorkShift
import com.example.a2.link.linkWorkCoveredDays
import com.example.a2.link.linkWorkShifts
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The work times Mimi passes to the desktop: what is sent, and that an older desktop can still read it. */
class LinkWorkShiftsTest {
    private val london = ZoneId.of("Europe/London")
    private val oct20 = LocalDate.of(2026, 10, 20)

    private fun row(date: LocalDate, from: String, to: String, toDate: LocalDate = date) = SharedShiftRow(
        ZonedDateTime.of(date, LocalTime.parse(from), london).toInstant().toEpochMilli(),
        ZonedDateTime.of(toDate, LocalTime.parse(to), london).toInstant().toEpochMilli(),
        london.id,
    )

    @Test fun shiftsAreSentAsStartAndEndMinutesOldestFirst() {
        val schedule = buildWorkSchedule(
            listOf(row(oct20.plusDays(1), "08:00", "16:30"), row(oct20, "12:30", "21:00")),
            emptyList(),
        )
        assertEquals(
            listOf(
                LinkWorkShift(oct20.toEpochDay(), 12 * 60 + 30, 21 * 60, false),
                LinkWorkShift(oct20.plusDays(1).toEpochDay(), 8 * 60, 16 * 60 + 30, false),
            ),
            linkWorkShifts(schedule),
        )
    }

    @Test fun anOvernightShiftSaysItEndsTheNextDay() {
        val schedule = buildWorkSchedule(listOf(row(oct20, "22:00", "06:00", toDate = oct20.plusDays(1))), emptyList())
        val sent = linkWorkShifts(schedule).single()
        assertEquals(22 * 60, sent.startMinuteOfDay)
        assertEquals(6 * 60, sent.endMinuteOfDay)
        assertTrue(sent.endsNextDay)
    }

    @Test fun coveredDaysAreSentSorted() {
        val schedule = buildWorkSchedule(emptyList(), listOf(oct20.plusDays(2).toEpochDay(), oct20.toEpochDay()))
        assertEquals(listOf(oct20.toEpochDay(), oct20.plusDays(2).toEpochDay()), linkWorkCoveredDays(schedule))
    }

    @Test fun nothingSharedMeansEmptyListsNotAnError() {
        val schedule = buildWorkSchedule(emptyList(), emptyList())
        assertTrue(linkWorkShifts(schedule).isEmpty())
        assertTrue(linkWorkCoveredDays(schedule).isEmpty())
    }

    @Test fun anOlderSnapshotWithoutWorkTimesStillReadsAndAnOlderReaderIgnoresTheNewFields() {
        val reader = Json { ignoreUnknownKeys = true }
        val oldSnapshot = """{"protocol":1,"generatedAtMillis":1,"todayEpochDay":20000,"deviceName":"Old Phone"}"""
        val parsed = reader.decodeFromString<LinkSnapshot>(oldSnapshot)
        assertTrue(parsed.workShifts.isEmpty() && parsed.workCoveredDays.isEmpty())

        val withWork = Json { encodeDefaults = true }.encodeToString(
            LinkSnapshot(generatedAtMillis = 1, todayEpochDay = 20000, deviceName = "New Phone", workShifts = listOf(LinkWorkShift(20000, 750, 1260))),
        )
        assertEquals(1, reader.decodeFromString<LinkSnapshot>(withWork).workShifts.size)
    }
}
