package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val PREFS_NAME = "developer_settings"
private const val KEY_DEVELOPER_MODE = "developer_mode_enabled"
private const val KEY_DEVELOPER_MODE_SINCE = "developer_mode_enabled_at"

/** How long Developer Mode stays on once it has been switched on: two hours, then it switches itself off. */
const val DEVELOPER_MODE_LIFETIME_MS: Long = 2L * 60 * 60 * 1000

/** Where the switch and the moment it was turned on are kept between runs; a fake one keeps them in memory for the unit tests. */
interface DeveloperSettingsStorage {
    fun enabled(): Boolean

    /** When it was switched on (epoch milliseconds), or 0 when it was never stamped. */
    fun enabledAt(): Long
    fun save(enabled: Boolean, enabledAt: Long)
}

/** Singleton (like GymSettingsRepository/PromptSettingsRepository) so the Menu toggle (both
 * Calendar's and Gym's), the Settings screen, and every DevId() call site across the app share
 * the same live, persisted value.
 *
 * Developer Mode switches itself off two hours after it was switched on ([DEVELOPER_MODE_LIFETIME_MS]),
 * by the wall clock: a run that starts after the two hours have passed finds it off, and while the app
 * is running [watch] (and the app coming back to the front, see [expireIfDue]) turns it off the moment
 * the time is up, so the red labels disappear by themselves. */
class DeveloperSettingsRepository internal constructor(
    private val storage: DeveloperSettingsStorage,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _developerModeEnabled = MutableStateFlow(false)
    val developerModeEnabled: StateFlow<Boolean> = _developerModeEnabled

    init {
        if (storage.enabled()) {
            val since = storage.enabledAt()
            when {
                // Switched on before the two-hour rule existed: the two hours start now.
                since <= 0L -> {
                    storage.save(true, clock())
                    _developerModeEnabled.value = true
                }
                isExpired(since, clock()) -> storage.save(false, 0L)
                else -> _developerModeEnabled.value = true
            }
        }
    }

    @Synchronized
    fun setDeveloperModeEnabled(enabled: Boolean) {
        storage.save(enabled, if (enabled) clock() else 0L)
        _developerModeEnabled.value = enabled
    }

    /** Switches Developer Mode off if its two hours are up. Returns true when it did. */
    @Synchronized
    fun expireIfDue(): Boolean {
        if (!_developerModeEnabled.value) return false
        if (!isExpired(storage.enabledAt(), clock())) return false
        storage.save(false, 0L)
        _developerModeEnabled.value = false
        return true
    }

    /** Milliseconds of Developer Mode left, or null when it is off. */
    fun millisLeft(): Long? {
        if (!_developerModeEnabled.value) return null
        return (storage.enabledAt() + DEVELOPER_MODE_LIFETIME_MS - clock()).coerceIn(0L, DEVELOPER_MODE_LIFETIME_MS)
    }

    /**
     * Keeps checking the time while Developer Mode is on, so it goes off by itself when the two hours
     * are up even though the app never closed. Checks at most [pollMs] apart (the wall clock, not the
     * coroutine delay, decides — a phone that slept through the time switches it off on waking).
     */
    fun watch(scope: CoroutineScope, pollMs: Long = 30_000L) {
        scope.launch {
            _developerModeEnabled.collectLatest { on ->
                while (on) {
                    if (expireIfDue()) return@collectLatest
                    val left = millisLeft() ?: return@collectLatest
                    delay(minOf(left.coerceAtLeast(1L), pollMs))
                }
            }
        }
    }

    companion object {
        /** Two hours up, or the clock was set back to before it was switched on (then it can't be trusted to ever run out). */
        internal fun isExpired(enabledAt: Long, now: Long): Boolean =
            enabledAt <= 0L || now < enabledAt || now - enabledAt >= DEVELOPER_MODE_LIFETIME_MS

        @Volatile
        private var instance: DeveloperSettingsRepository? = null

        fun getInstance(context: Context): DeveloperSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: DeveloperSettingsRepository(PrefsDeveloperSettingsStorage(context.applicationContext))
                    .also {
                        instance = it
                        it.watch(CoroutineScope(SupervisorJob() + Dispatchers.Default))
                    }
            }
    }
}

private class PrefsDeveloperSettingsStorage(context: Context) : DeveloperSettingsStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    override fun enabled(): Boolean = prefs.getBoolean(KEY_DEVELOPER_MODE, false)
    override fun enabledAt(): Long = prefs.getLong(KEY_DEVELOPER_MODE_SINCE, 0L)
    override fun save(enabled: Boolean, enabledAt: Long) {
        prefs.edit().putBoolean(KEY_DEVELOPER_MODE, enabled).putLong(KEY_DEVELOPER_MODE_SINCE, enabledAt).apply()
    }
}
