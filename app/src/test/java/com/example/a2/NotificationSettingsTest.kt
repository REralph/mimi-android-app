package com.example.a2

import com.example.a2.data.NotificationKind
import com.example.a2.data.NotificationSettings
import com.example.a2.data.settingsAfterOneTimeOff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings → Notifications: what may be shown (nothing, until a kind is switched on), and the one-time switch-off. */
class NotificationSettingsTest {
    @Test fun nothingIsShownUntilTheUserTurnsAKindOn() {
        val defaults = NotificationSettings()
        NotificationKind.entries.forEach { assertFalse("$it", defaults.allows(it)) }
    }

    @Test fun theOneTimeSwitchOffTurnsEverythingOffTheFirstTimeAndNeverAgain() {
        val allOn = NotificationSettings(eventReminders = true, taskReminders = true, restTimer = true)
        val off = settingsAfterOneTimeOff(allOn, alreadyDone = false)
        assertNotNull("the first time it changes the settings", off)
        NotificationKind.entries.forEach { assertFalse("$it", off!!.allows(it)) }
        // Afterwards the user may switch one back on in Settings; the switch-off must never undo that.
        val oneBackOn = off!!.copy(taskReminders = true)
        assertNull("done already: no change", settingsAfterOneTimeOff(oneBackOn, alreadyDone = true))
        assertTrue(oneBackOn.allows(NotificationKind.TASK_REMINDER))
    }

    @Test fun theOneTimeSwitchOffKeepsAnythingAlreadyOffOff() {
        val partlyOn = NotificationSettings(eventReminders = true)
        val off = settingsAfterOneTimeOff(partlyOn, alreadyDone = false)!!
        assertEquals(NotificationSettings(), off)
    }
    @Test fun eachSwitchTurnsOnOnlyItsOwnKind() {
        val onlyEvents = NotificationSettings(eventReminders = true)
        assertTrue(onlyEvents.allows(NotificationKind.EVENT_REMINDER))
        assertFalse(onlyEvents.allows(NotificationKind.TASK_REMINDER))
        assertFalse(onlyEvents.allows(NotificationKind.REST_TIMER))

        val onlyTasks = NotificationSettings(taskReminders = true)
        assertFalse(onlyTasks.allows(NotificationKind.EVENT_REMINDER))
        assertTrue(onlyTasks.allows(NotificationKind.TASK_REMINDER))
        assertFalse(onlyTasks.allows(NotificationKind.REST_TIMER))

        val onlyRest = NotificationSettings(restTimer = true)
        assertFalse(onlyRest.allows(NotificationKind.EVENT_REMINDER))
        assertFalse(onlyRest.allows(NotificationKind.TASK_REMINDER))
        assertTrue(onlyRest.allows(NotificationKind.REST_TIMER))
    }
    @Test fun allOffMeansNothingIsShown() {
        val off = NotificationSettings(eventReminders = false, taskReminders = false, restTimer = false)
        NotificationKind.entries.forEach { assertFalse("$it", off.allows(it)) }
    }
}
