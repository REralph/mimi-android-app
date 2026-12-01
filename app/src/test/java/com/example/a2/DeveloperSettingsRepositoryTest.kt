package com.example.a2

import com.example.a2.data.DEVELOPER_MODE_LIFETIME_MS
import com.example.a2.data.DeveloperSettingsRepository
import com.example.a2.data.DeveloperSettingsStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Developer Mode switches itself off two hours after it was switched on. */
class DeveloperSettingsRepositoryTest {
    private class MemoryStorage(var on: Boolean = false, var at: Long = 0L) : DeveloperSettingsStorage {
        override fun enabled() = on
        override fun enabledAt() = at
        override fun save(enabled: Boolean, enabledAt: Long) {
            on = enabled
            at = enabledAt
        }
    }

    private class Clock(var now: Long) : () -> Long {
        override fun invoke() = now
    }

    private val hour = 60L * 60 * 1000
    private val minute = 60L * 1000

    @Test fun theLifetimeIsTwoHours() {
        assertEquals(2 * hour, DEVELOPER_MODE_LIFETIME_MS)
    }

    @Test fun itStartsOffAndStaysOff() {
        val clock = Clock(1_000_000L)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        assertFalse(repo.developerModeEnabled.value)
        clock.now += 10 * hour
        assertFalse(repo.expireIfDue())
        assertNull(repo.millisLeft())
    }

    @Test fun itStaysOnUntilTheTwoHoursAreUpThenSwitchesOffAndForgetsTheStamp() {
        val clock = Clock(5_000_000L)
        val storage = MemoryStorage()
        val repo = DeveloperSettingsRepository(storage, clock)
        repo.setDeveloperModeEnabled(true)
        assertTrue(repo.developerModeEnabled.value)
        assertEquals(5_000_000L, storage.at)

        clock.now += 2 * hour - 1
        assertFalse("one millisecond early", repo.expireIfDue())
        assertTrue(repo.developerModeEnabled.value)
        assertEquals(1L, repo.millisLeft())

        clock.now += 1
        assertTrue("exactly two hours", repo.expireIfDue())
        assertFalse(repo.developerModeEnabled.value)
        assertFalse("and it is saved as off", storage.on)
        assertEquals(0L, storage.at)
        assertFalse("nothing more to switch off", repo.expireIfDue())
    }

    @Test fun millisLeftCountsDown() {
        val clock = Clock(1L * hour)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        repo.setDeveloperModeEnabled(true)
        assertEquals(2 * hour, repo.millisLeft())
        clock.now += 30 * minute
        assertEquals(90 * minute, repo.millisLeft())
    }

    @Test fun anAppStartedAfterTheTwoHoursFindsItOff() {
        val storage = MemoryStorage(on = true, at = 1_000L)
        val repo = DeveloperSettingsRepository(storage, Clock(1_000L + 2 * hour))
        assertFalse(repo.developerModeEnabled.value)
        assertFalse(storage.on)
    }

    @Test fun anAppStartedWithinTheTwoHoursFindsItStillOn() {
        val storage = MemoryStorage(on = true, at = 1_000L)
        val repo = DeveloperSettingsRepository(storage, Clock(1_000L + 2 * hour - 1))
        assertTrue(repo.developerModeEnabled.value)
        assertTrue(storage.on)
    }

    @Test fun aSwitchLeftOnBeforeTheRuleExistedGetsTwoHoursFromNow() {
        val clock = Clock(9_000_000L)
        val storage = MemoryStorage(on = true, at = 0L)
        val repo = DeveloperSettingsRepository(storage, clock)
        assertTrue(repo.developerModeEnabled.value)
        assertEquals(9_000_000L, storage.at)
        clock.now += 2 * hour
        assertTrue(repo.expireIfDue())
    }

    @Test fun switchingItOffAndOnAgainStartsTheTwoHoursAgain() {
        val clock = Clock(1_000L)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        repo.setDeveloperModeEnabled(true)
        clock.now += 90 * minute
        repo.setDeveloperModeEnabled(false)
        clock.now += 10 * minute
        repo.setDeveloperModeEnabled(true)
        clock.now += 90 * minute // 3 hours since the first switch-on, 90 minutes since the second
        assertFalse(repo.expireIfDue())
        assertTrue(repo.developerModeEnabled.value)
    }

    @Test fun aClockSetBackBeforeTheSwitchOnTimeSwitchesItOffRatherThanLettingItRunForever() {
        val clock = Clock(10 * hour)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        repo.setDeveloperModeEnabled(true)
        clock.now = 5 * hour
        assertTrue(repo.expireIfDue())
        assertFalse(repo.developerModeEnabled.value)
    }

    @Test fun theWatcherSwitchesItOffByItselfWhenTheTimeIsUp() = runBlocking {
        val clock = Clock(1_000L)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        repo.setDeveloperModeEnabled(true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            repo.watch(scope, pollMs = 5L)
            Thread.sleep(60)
            assertTrue("still on with time left", repo.developerModeEnabled.value)
            clock.now += 2 * hour
            var waited = 0
            while (repo.developerModeEnabled.value && waited < 100) {
                Thread.sleep(20)
                waited++
            }
            assertFalse("switched itself off", repo.developerModeEnabled.value)
        } finally {
            scope.cancel()
        }
    }

    @Test fun theWatcherKeepsWatchingAfterItIsSwitchedOnAgain() = runBlocking {
        val clock = Clock(1_000L)
        val repo = DeveloperSettingsRepository(MemoryStorage(), clock)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            repo.watch(scope, pollMs = 5L)
            repo.setDeveloperModeEnabled(true)
            Thread.sleep(40)
            repo.setDeveloperModeEnabled(false)
            Thread.sleep(40)
            repo.setDeveloperModeEnabled(true)
            Thread.sleep(40)
            clock.now += 3 * hour
            var waited = 0
            while (repo.developerModeEnabled.value && waited < 100) {
                Thread.sleep(20)
                waited++
            }
            assertFalse(repo.developerModeEnabled.value)
        } finally {
            scope.cancel()
        }
    }
}
