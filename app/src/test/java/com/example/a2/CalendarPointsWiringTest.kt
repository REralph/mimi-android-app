package com.example.a2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How the Calendar page is wired to the Vitality record (2026-11-30). The page cannot be put on a screen in a unit test (the card and the month grid are drawn in the desktop project's tests, PhoneVitalityContentTest and
 * PhoneCalendarSectionsTest), so this reads the source for the wiring that is easy to break without any test noticing: the record is worked out ONCE, by the Calendar, and both the card and the day cells are given it — the
 * card does not build a second copy — and a change of the stretch the score is read over does not make the whole record be worked out again.
 */
class CalendarPointsWiringTest {
    private val screen = File("src/main/java/com/example/a2/ui/calendar/CalendarScreen.kt").readText()
    private val card = File("src/main/java/com/example/a2/ui/calendar/VitalityCard.kt").readText()
    private val cell = File("src/main/java/com/example/a2/ui/calendar/MonthCalendarDesign.kt").readText()
    private val body = File("src/main/java/com/example/a2/ui/calendar/DayCellBody.kt").readText()

    @Test fun theCalendarWorksTheRecordOutOnceAndGivesItToTheCardAndToTheDayCells() {
        assertEquals("the record is worked out in one place", 1, Regex("rememberVitalityRecord\\(").findAll(screen).count())
        assertTrue("the card is given it", "record = vitalityRecord," in screen)
        assertTrue("each day's points come from it", "vitalityRecord.associate { it.date to it.cellPoints() }" in screen)
        assertTrue("the week rows are given the points", "dayPoints = dayPoints," in screen && "dayPoints: Map<LocalDate, CellPoints?>," in screen)
        assertTrue("and each cell gets its own day's", "points = dayPoints[date]," in screen)
        assertTrue("the cell hands them to its body", "points = points" in cell && "points: CellPoints? = null," in cell)
        assertTrue("which draws them", "if (points != null) CellPointsLabel(points, pointsModifier)" in body)
    }

    @Test fun theCardDrawsTheRecordItIsGivenAndDoesNotBuildItsOwn() {
        val function = card.substringAfter("fun VitalityCard(").substringBefore("/** The bonus things for the needed list")
        assertTrue("it takes the record", "record: List<DayVitality>," in function)
        assertTrue("it never builds one", "buildVitalityRecord(" !in function && "vitalityRecord(" !in function && "rememberVitalityRecord(" !in function)
        assertTrue("it hands the whole record, the stretch chosen and what choosing one does to the view", "record = record," in function && "period = settings.openPeriod()," in function && "onPeriod = repository::choosePeriod," in function)
        assertTrue("the squares are the last 60 days of it", "record.takeLast(VITALITY_DAYS)" in function)
    }

    @Test fun choosingAStretchDoesNotWorkTheWholeRecordOutAgain() {
        val keys = card.substringAfter("fun rememberVitalityRecord(").substringAfter("return remember(").substringBefore(") {")
        assertTrue("it is keyed on what it is made from: $keys", "settings.bonus" in keys && "settings.points" in keys && "worth" in keys && "care" in keys && "trained" in keys)
        assertTrue("and not on the whole settings, which the stretch is one of: $keys", !Regex("settings[,)]").containsMatchIn("$keys,"))
    }
}
