package com.example.a2

import androidx.compose.ui.graphics.Color
import com.example.a2.ui.theme.HABIT_CORE_DP
import com.example.a2.ui.theme.HABIT_CORE_WHITENESS
import com.example.a2.ui.theme.HABIT_NEON_BRIGHTNESS
import com.example.a2.ui.theme.habitCoreStops
import com.example.a2.ui.theme.habitLineStops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The hot core down the middle of each habit line on the Calendar's days (2026-11-28: "a thin line, ever so thin, in the middle of the neon, where the light is really bright, and around it the faded neon colour"): how thin it is,
 * and that its colours are the habits' own brightened toward white, laid along the line exactly as the line's colours are.
 */
class HabitCoreTest {
    private val green = Color(0xFF3DDC84)
    private val purple = Color(0xFF8E44AD)
    private val orange = Color(0xFFFF8A00)

    @Test fun theCoreIsAHairlineThinnerThanTheLineItSitsIn() {
        assertTrue("ever so thin: $HABIT_CORE_DP dp", HABIT_CORE_DP in 0.4f..1.2f)
        assertTrue("the line is 1.5 dp, so the core is about half of it", HABIT_CORE_DP < 1.5f)
    }

    @Test fun theCoreIsBrightenedTowardsWhiteButKeepsAHintOfTheHabitsColour() {
        assertTrue("well on the way to white, not all of it: $HABIT_CORE_WHITENESS", HABIT_CORE_WHITENESS in 0.4f..0.8f)
        val core = habitCoreStops(listOf(green)).first().second
        assertTrue("every channel is at least what the habit had", core.red >= green.red && core.green >= green.green && core.blue >= green.blue)
        assertTrue("and it is clearly brighter overall", core.red + core.green + core.blue > green.red + green.green + green.blue + 0.6f)
        assertTrue("still greenish: green is its strongest channel", core.green >= core.red && core.green >= core.blue)
        assertEquals("fully opaque", 1f, core.alpha, 0f)
    }

    @Test fun aDarkColourIsLiftedToo() {
        val core = habitCoreStops(listOf(purple)).first().second
        val before = purple.red + purple.green + purple.blue
        val after = core.red + core.green + core.blue
        assertTrue("a deep purple's core is a pale lilac: $before -> $after", after > before + 0.9f)
    }

    @Test fun theCoreFollowsTheSharesTheLineGivesEachHabit() {
        val line = habitLineStops(listOf(green, purple, orange))
        val core = habitCoreStops(listOf(green, purple, orange))
        assertEquals("the same places along the line", line.map { it.first }, core.map { it.first })
        // Each stop is its habit's colour, brightened by the same amount, so green stays above, purple in the middle, orange below.
        assertEquals(listOf(green, green, purple, purple, orange, orange).map { habitCoreStops(listOf(it)).first().second }, core.map { it.second })
    }

    @Test fun noHabitsNoCore() {
        assertTrue(habitCoreStops(emptyList()).isEmpty())
    }

    @Test fun theLineAroundTheCoreStaysFadedWhileTheCoreIsFull() {
        // The line and its haze are drawn at half strength (it is the faded neon colour) and the core on top of them at full strength — that difference is what makes the middle look lit.
        assertEquals(0.5f, HABIT_NEON_BRIGHTNESS, 0f)
    }
}
