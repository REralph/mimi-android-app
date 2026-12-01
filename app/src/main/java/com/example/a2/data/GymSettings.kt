package com.example.a2.data

/** User-configurable Gym behaviour — see GymSettingsScreen, RestTimerWorker (vibration) and
 * GymHomeScreen (keep-screen-on, applied while a workout card is expanded) for where each field
 * takes effect. */
data class GymSettings(
    val vibrateOnRestTimerFinish: Boolean = true,
    val keepScreenOnDuringWorkout: Boolean = true,
)
