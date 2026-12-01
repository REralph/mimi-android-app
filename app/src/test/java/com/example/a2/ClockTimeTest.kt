package com.example.a2

import com.example.a2.ui.calendar.clockText
import com.example.a2.ui.calendar.formatTypedTime
import com.example.a2.ui.calendar.isCompleteClockText
import com.example.a2.ui.calendar.parseClockTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The time box in the 👾 section: what typing digits shows (the colon goes in by itself), which typed times are whole enough to use at once, and what each means. */
class ClockTimeTest {
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    // ---- what is shown as the digits come ----

    @Test fun theColonGoesInByItselfAsDigitsAreTyped() {
        assertEquals("", formatTypedTime(""))
        assertEquals("8", formatTypedTime("8"))
        assertEquals("08", formatTypedTime("08"))
        assertEquals("8:30", formatTypedTime("830"))
        assertEquals("08:30", formatTypedTime("0830"))
        assertEquals("17:30", formatTypedTime("1730"))
    }

    @Test fun threeDigitsThatCouldBeAnHourWaitForTheFourth() {
        assertEquals("17:3", formatTypedTime("173"))
        assertEquals("08:3", formatTypedTime("083"))
        assertEquals("23:5", formatTypedTime("235"))
        assertEquals("8:59", formatTypedTime("859")) // 85 is no hour, so it is 8:59
    }

    @Test fun onlyDigitsAreKeptAndAtMostFour() {
        assertEquals("08:30", formatTypedTime("08:30"))
        assertEquals("08:30", formatTypedTime("0 8 . 3 0"))
        assertEquals("12:34", formatTypedTime("123456"))
        assertEquals("", formatTypedTime("ab:cd"))
    }

    // ---- which typed times are used at once ----

    @Test fun aWholeTimeIsUsedTheMomentItIsTypedAShortOneWaits() {
        assertTrue(isCompleteClockText("8:30"))
        assertTrue(isCompleteClockText("08:30"))
        assertFalse(isCompleteClockText("17"))
        assertFalse(isCompleteClockText("17:3"))
        assertFalse(isCompleteClockText("8"))
        assertFalse(isCompleteClockText(""))
    }

    // ---- what a typed time means ----

    @Test fun theWaysToWriteATime() {
        assertEquals(t(8, 30), parseClockTime("8:30"))
        assertEquals(t(8, 30), parseClockTime("08:30"))
        assertEquals(t(8, 30), parseClockTime("830"))
        assertEquals(t(8, 30), parseClockTime("0830"))
        assertEquals(t(8, 30), parseClockTime("8.30"))
        assertEquals(t(8, 30), parseClockTime("8 30"))
        assertEquals(t(17, 45), parseClockTime("17:45"))
        assertEquals(t(0, 0), parseClockTime("00:00"))
        assertEquals(t(23, 59), parseClockTime("2359"))
    }

    @Test fun anHourAloneIsOnTheHour() {
        assertEquals(t(17, 0), parseClockTime("17"))
        assertEquals(t(8, 0), parseClockTime("8"))
        assertEquals(t(0, 0), parseClockTime("0"))
        assertEquals(t(8, 5), parseClockTime("8:5"))
    }

    @Test fun whatIsNotATimeIsNull() {
        assertNull(parseClockTime(""))
        assertNull(parseClockTime("24:00"))
        assertNull(parseClockTime("12:60"))
        assertNull(parseClockTime("25"))
        assertNull(parseClockTime("abc"))
        assertNull(parseClockTime("12:345"))
        assertNull(parseClockTime("1:2:3"))
        assertNull(parseClockTime("12345"))
        assertNull(parseClockTime("-8:30"))
    }

    @Test fun whatIsShownCanAlwaysBeReadBack() {
        for (h in 0..23) for (m in listOf(0, 5, 30, 59)) {
            val time = t(h, m)
            assertEquals(time, parseClockTime(clockText(time)))
            assertEquals(clockText(time), formatTypedTime(clockText(time)).let { if (it.length == 4) "0$it" else it })
        }
    }

    @Test fun aTimeIsWrittenWithTwoDigitsEach() {
        assertEquals("08:05", clockText(t(8, 5)))
        assertEquals("00:00", clockText(t(0, 0)))
        assertEquals("23:59", clockText(t(23, 59)))
    }
}
