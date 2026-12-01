package com.example.a2

import com.example.a2.ui.theme.SELECT_FILL_ALPHA
import com.example.a2.ui.theme.SELECT_GLOW_LAYERS
import com.example.a2.ui.theme.SELECT_LIGHT_ALPHA
import com.example.a2.ui.theme.SELECT_LIFT_SHARE
import com.example.a2.ui.theme.SELECT_MS
import com.example.a2.ui.theme.SELECT_REACH_OF_GAP
import com.example.a2.ui.theme.glowInwardFraction
import com.example.a2.ui.theme.glowRiseFraction
import com.example.a2.ui.theme.selectGrowDp
import com.example.a2.ui.theme.selectLiftDp
import com.example.a2.ui.theme.selectReachDp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The selected day of the month grid (2026-11-28, reworked 2026-11-29): the box RISES a very little and a white light comes up INSIDE it, instead of the blue fill. The first version lifted 4 dp, grew 7%, took a second and lit
 * the space round the box; the user asked for it faster ("a normal speed"), not so large that it overlaps the other boxes or the white line between the months ("just large enough to notice") and with the light "inwards, not
 * outwards". The drawing itself is checked on the desktop (SelectedDayUiTest and SelectedDayParityTest, which draw this very file); here are its numbers, and that the cell no longer asks for the accent colour.
 */
class SelectedDayTest {
    @Test fun theLightStartsLowInsideTheBoxAndRisesAndComesFurtherInAsTheBoxRises() {
        val rise = (0..10).map { glowRiseFraction(it / 10f) }
        val inward = (0..10).map { glowInwardFraction(it / 10f) }
        assertEquals(rise.sorted(), rise, "the band of light from the bottom edge only ever gets higher")
        assertEquals(inward.sorted(), inward, "and the light only ever comes further in")
        assertTrue(rise.first() < 0.25f && rise.last() in 0.4f..0.7f, "from a low band to about half the box: $rise")
        assertTrue(inward.first() in 0.3f..0.7f && inward.last() == 1f, "the edge light is half way in at the start and all the way in at the end: $inward")
        assertEquals(glowRiseFraction(0f), glowRiseFraction(-3f), "before the start it is as at the start")
        assertEquals(glowInwardFraction(1f), glowInwardFraction(9f), "and after the end as at the end")
    }

    @Test fun theBoxReachesOutOnlyAThirdOfTheSpaceBetweenTheCellsSoItTouchesNothing() {
        assertTrue(SELECT_REACH_OF_GAP in 0.2f..0.4f, "about a third of the gap: $SELECT_REACH_OF_GAP")
        // The phone's cells are 3 dp apart (1.5 dp of padding each), the desktop's 6 dp; the white line between the months runs down the middle of that space.
        listOf(3f, 6f).forEach { gap ->
            val reach = selectReachDp(gap)
            assertTrue(reach <= gap / 3f + 0.05f, "the most the box reaches ($reach dp) is a third of the $gap dp gap, well short of the line in the middle of it (${gap / 2f} dp from the box)")
            assertEquals(reach, selectLiftDp(gap) + selectGrowDp(gap), 0.0001f, "the top reaches out the lift and the growth together")
            assertTrue(selectLiftDp(gap) > 0f && selectGrowDp(gap) > 0f, "it both lifts and grows")
        }
        assertEquals(SELECT_LIFT_SHARE * selectReachDp(6f), selectLiftDp(6f), 0.0001f)
        assertTrue(selectReachDp(6f) < 4f * 1.07f * 0.5f, "far less than the first version reached (4 dp of lift and 7% growth)")
    }

    @Test fun theRiseIsQuickNotSlow() {
        assertTrue(SELECT_MS in 150..400, "a normal speed, about a quarter of a second (2026-11-29: it was a second, which was too slow): $SELECT_MS ms")
    }

    @Test fun theGlowIsMadeOfFaintStrokesWidestAndFaintestFirstAndNotTooBright() {
        assertEquals(SELECT_GLOW_LAYERS.sortedByDescending { it.first }, SELECT_GLOW_LAYERS, "widest first")
        assertEquals(SELECT_GLOW_LAYERS.sortedBy { it.second }, SELECT_GLOW_LAYERS, "and faintest first")
        val atTheEdge = 1f - SELECT_GLOW_LAYERS.fold(1f) { left, (_, strength) -> left * (1f - strength) }
        assertTrue(atTheEdge in 0.25f..0.6f, "a soft glow at the edge, not a solid frame (today's line is the frame): $atTheEdge")
        assertTrue(SELECT_GLOW_LAYERS.first().first < 0.4f, "reaching a third of the box's side at most")
        assertTrue(SELECT_LIGHT_ALPHA in 0.1f..0.4f, "the light from the bottom edge is soft: $SELECT_LIGHT_ALPHA")
    }

    @Test fun theSelectedFillIsFaintAndWhiteNotTheBlueOfTheAccentColour() {
        assertTrue(SELECT_FILL_ALPHA in 0.03f..0.15f, "a faint white card: $SELECT_FILL_ALPHA")
        val cell = File("src/main/java/com/example/a2/ui/calendar/MonthCalendarDesign.kt").readText()
        assertTrue("isSelected -> Color.White.copy(alpha = SELECT_FILL_ALPHA)" in cell, "the cell fills the selected day with the faint white")
        assertTrue("isSelected -> colors.primary" !in cell, "and no longer with the accent colour (it looked blue)")
        assertTrue("Modifier.border(1.5.dp, outline" !in cell, "or outlines it")
        assertTrue(".selectedDay(isSelected" in cell, "the cell rises when it is selected")
        assertTrue("gap = 3.dp" in cell, "and says how close its neighbours are (1.5 dp of padding each way: 3 dp), so it never reaches them")
    }

    @Test fun theWeekWithTheSelectedDayIsDrawnAboveTheOthersSoTheLightIsNeverCovered() {
        val grid = File("src/main/java/com/example/a2/ui/calendar/CalendarScreen.kt").readText()
        assertTrue("zIndex(if (hasSelected) 1f else 0f)" in grid, "the row with the selected day is raised above the rows under it")
    }
}
