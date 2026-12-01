package com.example.a2.data

import kotlinx.serialization.Serializable

@Serializable
data class SeedCalendarEvent(val date: String, val title: String)

@Serializable
data class SeedGymEntry(
    val name: String,
    val weight: String = "",
    val sets: String = "",
    val rest: String = "",
    val newWeight: String = "",
    val notes: String = "",
)

@Serializable
data class SeedGymSession(val date: String, val label: String? = null, val entries: List<SeedGymEntry> = emptyList())

@Serializable
data class SeedOldGymRow(val name: String, val detail: String)
