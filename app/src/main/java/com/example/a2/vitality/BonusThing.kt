package com.example.a2.vitality

import kotlinx.serialization.Serializable

/**
 * A bonus thing: something that isn't required but earns bonus points ([BONUS_POINTS]) on every day it is done. [everyMonths] is how often it is meant to come round (0 = whenever: no schedule, never due, like the gym),
 * [startedOn] the day the schedule began counting when it has never been done, and [doneOn] the days it was done (epoch days).
 */
@Serializable
data class BonusThing(
    val id: String,
    val name: String,
    val emoji: String,
    val everyMonths: Int = 0,
    val startedOn: Long? = null,
    val doneOn: List<Long> = emptyList(),
)

/** The most months a bonus thing can be set to come round every. */
const val MAX_BONUS_MONTHS = 24
