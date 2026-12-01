package com.example.a2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.a2.ui.calendar.isTouchOutside
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule behind closing the Calendar's floating panels (the date pop-up and the Log Habit panel): a touch anywhere that is not inside the open
 * panel, or the month grid (where touching another date just moves the panel), closes them. (The pointer handling itself is tested in the desktop
 * project's OutsideTouchDismissTest, which compiles the same file and drives it with real touches.)
 */
class OutsideTouchTest {
    private val panel = Rect(left = 16f, top = 700f, right = 344f, bottom = 784f)
    private val grid = Rect(left = 0f, top = 120f, right = 360f, bottom = 420f)

    @Test fun aTouchInsideThePanelIsNotOutside() {
        assertFalse(isTouchOutside(Offset(100f, 740f), listOf(panel, grid)))
    }

    @Test fun aTouchInsideTheMonthGridIsNotOutside() {
        assertFalse(isTouchOutside(Offset(180f, 300f), listOf(panel, grid)))
    }

    @Test fun aTouchAnywhereElseIsOutside() {
        // The menu button, the month arrows, the Information section, the Tasks list, the Month Overview ...
        listOf(Offset(20f, 40f), Offset(340f, 80f), Offset(180f, 520f), Offset(180f, 650f), Offset(180f, 800f)).forEach {
            assertTrue("$it", isTouchOutside(it, listOf(panel, grid)))
        }
    }

    @Test fun aPanelThatIsNotShowingKeepsNothingOpen() {
        // Its rectangle is empty (zero size), even if it sits where the finger is.
        val hidden = Rect(left = 100f, top = 740f, right = 100f, bottom = 740f)
        assertTrue(isTouchOutside(Offset(100f, 740f), listOf(hidden)))
        assertTrue(isTouchOutside(Offset(100f, 740f), listOf(Rect.Zero, hidden)))
    }

    @Test fun theEdgesCountAsInsideOnTheTopLeftAndOutsideOnTheBottomRight() {
        assertFalse(isTouchOutside(Offset(panel.left, panel.top), listOf(panel)))
        assertTrue(isTouchOutside(Offset(panel.right, panel.bottom), listOf(panel)))
    }

    @Test fun withNothingToKeepInsideEveryTouchIsOutside() {
        assertTrue(isTouchOutside(Offset(1f, 1f), emptyList()))
    }
}
