package com.example.a2

import androidx.compose.ui.graphics.Color
import com.example.a2.data.CalendarInformationSettings
import com.example.a2.ui.calendar.DayEmoji
import com.example.a2.ui.calendar.cellEmojiLine
import com.example.a2.ui.calendar.journalDayLabel
import com.example.a2.ui.calendar.skinDayLabel
import com.example.a2.ui.calendar.whiteTodayFrame
import com.example.a2.ui.theme.HABIT_NEON_MAX
import com.example.a2.ui.theme.TODAY_REST_SCALE
import com.example.a2.ui.theme.TODAY_WHITE_CORE_DP
import com.example.a2.ui.theme.TODAY_WHITE_GLOW_BRIGHTNESS
import com.example.a2.ui.theme.TODAY_WHITE_GLOW_LAYERS
import com.example.a2.ui.theme.TODAY_WHITE_TUBE_ALPHA
import com.example.a2.ui.theme.TODAY_WHITE_TUBE_DP
import com.example.a2.ui.theme.habitLineStops
import com.example.a2.ui.vitality.BrowStyle
import com.example.a2.ui.vitality.EyeStyle
import com.example.a2.ui.vitality.MouthStyle
import com.example.a2.ui.vitality.faceFor
import com.example.a2.ui.vitality.moreWord
import com.example.a2.ui.vitality.steps
import com.example.a2.ui.vitality.weekLine
import com.example.a2.vitality.BAD_HABIT_DAMAGE
import com.example.a2.vitality.GOOD_HABIT_POINTS
import com.example.a2.vitality.HabitFacts
import com.example.a2.vitality.VitalityBand
import com.example.a2.vitality.VitalityLevel
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.badIds
import com.example.a2.vitality.defaultBadHabitIds
import com.example.a2.vitality.defaultGoodPoints
import com.example.a2.vitality.habitPoints
import com.example.a2.vitality.looksBad
import com.example.a2.vitality.looksGood
import com.example.a2.vitality.openLevel
import com.example.a2.vitality.withHabitPoints
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Which habits are good and which are bad before the user says (the app's own links and the habit's name), the companion's faces, and the small figures the new Calendar page is drawn from. */
class HabitDefaultsTest {
    // The user's own habits, as the phone holds them: only Doomscrolling is linked to break the Streak streak, the others are just named.
    private val streak = HabitFacts(2, true, null, "Streak")
    private val doomscrolling = HabitFacts(3, false, 2, "Doomscrolling")
    private val sweets = HabitFacts(4, false, null, "Sweets")
    private val junk = HabitFacts(5, false, null, "Junk")
    private val gym = HabitFacts(6, false, null, "Gym")
    private val drink = HabitFacts(7, false, null, "Drink")
    private val all = listOf(streak, doomscrolling, sweets, junk, gym, drink)

    @Test fun theRedGreenAndPurpleHabitsAreBadAndTheGymIsGoodWithoutAnyoneSayingSo() {
        val state = VitalityState()
        assertEquals(setOf(3L, 4L, 5L, 7L), defaultBadHabitIds(all))
        assertEquals(setOf(3L, 4L, 5L, 7L), state.badIds(all))
        listOf(doomscrolling, sweets, junk, drink).forEach { assertEquals(-BAD_HABIT_DAMAGE, state.habitPoints(it, all), it.name) }
        assertEquals(GOOD_HABIT_POINTS, state.habitPoints(gym, all))
    }

    @Test fun theNameDecidesWholeWordsOnly() {
        assertTrue(looksGood("Gym"))
        assertTrue(looksGood("🏋️ Gym session"))
        assertTrue(looksGood("Running"))
        assertTrue(looksGood("Morning walk"))
        assertTrue(looksGood("Reading"))
        assertFalse(looksGood("Drunk"), "'run' inside another word is nothing")
        assertTrue(looksBad("Sweets"))
        assertTrue(looksBad("Late drinks"))
        assertTrue(looksBad("Smoking"))
        assertTrue(looksBad("Takeaways"))
        assertFalse(looksBad("Gym drinks"), "a name that looks good is never bad, whatever else is in it")
    }

    @Test fun aHabitThatLooksGoodIsNeverBadEvenIfItBreaksTheStreak() {
        val running = HabitFacts(9, false, 2, "Running")
        assertFalse(9L in defaultBadHabitIds(all + running))
        assertEquals(GOOD_HABIT_POINTS, defaultGoodPoints(running))
    }

    @Test fun aHabitWithNothingToGoOnIsNotScoredUntilTheUserSaysSo() {
        val photos = HabitFacts(10, false, null, "Photos")
        assertEquals(0, VitalityState().habitPoints(photos, all + photos))
        assertEquals(0, defaultGoodPoints(photos))
    }

    @Test fun theChoiceInTheGearStillWinsAndGoingBackToTheUsualTakesItBack() {
        val withZero = VitalityState().withHabitPoints(gym, 0, all)
        assertEquals(0, withZero.habitPoints(gym, all), "the user can say the gym isn't scored")
        val back = withZero.withHabitPoints(gym, GOOD_HABIT_POINTS, all)
        assertEquals(GOOD_HABIT_POINTS, back.habitPoints(gym, all))
        assertTrue(back.habitSizes.isEmpty(), "the usual value is not stored: ${back.habitSizes}")
        val bigger = VitalityState().withHabitPoints(sweets, -25, all)
        assertEquals(-25, bigger.habitPoints(sweets, all))
    }

    // ---- the companion's faces ----

    @Test fun everyMoodHasItsOwnFaceAndSleepIsClosedEyes() {
        val faces = VitalityBand.entries.map { faceFor(it) } + faceFor(null)
        assertEquals(faces.size, faces.distinct().size, "no two moods look the same")
        assertEquals(MouthStyle.GRIN, faceFor(VitalityBand.RADIANT).mouth)
        assertEquals(EyeStyle.HAPPY, faceFor(VitalityBand.RADIANT).eyes)
        assertEquals(MouthStyle.SMILE, faceFor(VitalityBand.STRONG).mouth)
        assertEquals(MouthStyle.FROWN, faceFor(VitalityBand.DRAINED).mouth)
        assertTrue(faceFor(VitalityBand.DRAINED).sweat)
        assertEquals(EyeStyle.DIZZY, faceFor(VitalityBand.OUT_COLD).eyes)
        val asleep = faceFor(null)
        assertEquals(EyeStyle.CLOSED, asleep.eyes)
        assertTrue(asleep.zzz)
        assertEquals(BrowStyle.WORRIED, faceFor(VitalityBand.DRAINED).brows)
    }

    // ---- the Vitality card's words ----

    @Test fun theFoldButtonSaysWhatItWillDo() {
        assertEquals("More ▾", moreWord(VitalityLevel.SUMMARY))
        assertEquals("Less ▴", moreWord(VitalityLevel.FULL))
        assertEquals("Open", moreWord(VitalityLevel.ONE_ROW))
    }

    @Test fun theCardOpensAsTheSimpleFrontUnlessTheUserChoseOtherwise() {
        assertEquals(VitalityLevel.SUMMARY, VitalityState().openLevel())
        assertEquals(VitalityLevel.FULL, VitalityState(level = "FULL").openLevel())
        assertEquals(VitalityLevel.ONE_ROW, VitalityState(collapsed = true).openLevel())
    }

    @Test fun theWeekLineSaysWhatWasAddedAndWhatWasLostAndLeavesOutNothing() {
        assertEquals("This week: +45 earned on top · −38 from bad habits", weekLine(45, 38))
        assertEquals("This week: +45 earned on top", weekLine(45, 0))
        assertEquals("This week: −38 from bad habits", weekLine(0, 38))
    }

    @Test fun theHelpWindowShowsTheRealFigures() {
        assertEquals("+10 → +20 → +30", steps(10))
        assertEquals("−15 → −30 → −45 → −60", steps(-15))
    }

    // ---- the Calendar page ----

    @Test fun theHabitLinesShareTheLineEquallyBetweenTheColoursAndNeverMoreThanSix() {
        val a = Color.Red
        val b = Color.Green
        val c = Color.Blue
        assertTrue(habitLineStops(emptyList()).isEmpty())
        assertEquals(listOf(0f to a, 1f to a), habitLineStops(listOf(a)), "one habit: a plain line in its colour")
        val three = habitLineStops(listOf(a, b, c))
        assertEquals(listOf(a, a, b, b, c, c), three.map { it.second })
        assertEquals(0f, three.first().first)
        assertEquals(1f, three.last().first)
        assertEquals(HABIT_NEON_MAX * 2, habitLineStops(List(9) { a }).size, "at most six are laid out")
    }

    @Test fun todaysFrameIsWhiteWhenTheDayHasAHabitColourAndRedWhenItHasNone() {
        assertTrue(whiteTodayFrame(isToday = true, habitColors = listOf(Color.Green)))
        assertFalse(whiteTodayFrame(isToday = true, habitColors = emptyList()))
        assertFalse(whiteTodayFrame(isToday = false, habitColors = listOf(Color.Green)))
    }

    @Test fun todaysWhiteLineIsThinAndItsGlowIsGentle() {
        // 2026-11-28: "a more thinner [white neon] going around the edge of the border" — it was 4.5 dp thick (1.5 times the red 3 dp tube) with a wide glow.
        assertTrue(TODAY_WHITE_TUBE_DP in 1.2f..2.4f, "a thin line, about 1.8 dp: $TODAY_WHITE_TUBE_DP")
        assertTrue(TODAY_WHITE_TUBE_DP < 3f, "thinner than the red frame's 3 dp tube")
        assertTrue(TODAY_WHITE_CORE_DP < TODAY_WHITE_TUBE_DP && TODAY_WHITE_CORE_DP > 0f, "with a hotter, thinner core")
        // The glow is built from faint strokes, widest and faintest first, and all of them together are well under the line itself at the edge.
        assertEquals(TODAY_WHITE_GLOW_LAYERS.sortedByDescending { it.first }, TODAY_WHITE_GLOW_LAYERS, "widest first")
        assertEquals(TODAY_WHITE_GLOW_LAYERS.sortedBy { it.second }, TODAY_WHITE_GLOW_LAYERS, "and faintest first")
        val atTheEdge = 1f - TODAY_WHITE_GLOW_LAYERS.fold(1f) { left, (_, strength) -> left * (1f - strength * TODAY_WHITE_GLOW_BRIGHTNESS) }
        assertTrue(atTheEdge in 0.15f..0.45f, "a soft glow at the edge, not a halo: $atTheEdge")
        assertTrue(TODAY_WHITE_GLOW_LAYERS.maxOf { it.first } <= 12f, "that reaches only a few dp either side of the edge")
    }

    @Test fun todaysWhiteLineIsDimmerAndTodayIsAlwaysABitBigger() {
        // 2026-11-28: "the white light brightness down, slightly a bit less" and "it should already be slightly bigger".
        assertTrue(TODAY_WHITE_TUBE_ALPHA <= 0.7f, "the line is about a third less bright than its 0.95: $TODAY_WHITE_TUBE_ALPHA")
        assertTrue(TODAY_WHITE_GLOW_BRIGHTNESS <= 0.7f, "and so is its glow: $TODAY_WHITE_GLOW_BRIGHTNESS")
        assertTrue(TODAY_REST_SCALE in 1.02f..1.08f, "today's cell is a little bigger than the others all the time: $TODAY_REST_SCALE")
        val cell = File("src/main/java/com/example/a2/ui/calendar/MonthCalendarDesign.kt").readText()
        assertTrue(".todayRestSize(isToday)" in cell, "and the cell asks for it")
    }

    @Test fun aCellShowsTwoEmojiOrTheFirstAndHowManyMore() {
        assertEquals(listOf("🧴", "💧"), cellEmojiLine(listOf(DayEmoji("🧴", false), DayEmoji("💧", true))))
        assertEquals(listOf("🧴", "+2"), cellEmojiLine(listOf(DayEmoji("🧴", false), DayEmoji("💧", true), DayEmoji("✂️", false))))
    }

    @Test fun theSectionsNameTheirDay() {
        val today = LocalDate.of(2026, 11, 27)
        assertEquals("TODAY", journalDayLabel(today, today))
        assertEquals("Sat 28 Nov", journalDayLabel(today.plusDays(1), today))
        assertEquals("Today · 27 Nov", skinDayLabel(today, today))
        assertEquals("Yesterday · 26 Nov", skinDayLabel(today.minusDays(1), today))
        assertEquals("Tomorrow · 28 Nov", skinDayLabel(today.plusDays(1), today))
        assertEquals("Mon 30 Nov", skinDayLabel(today.plusDays(3), today))
    }

    @Test fun theJournalAndTheSupplementsStartClosed() {
        val settings = CalendarInformationSettings()
        assertFalse(settings.journalExpanded)
        assertFalse(settings.supplementsExpanded)
        assertNotEquals(settings, settings.copy(journalExpanded = true))
    }
}
