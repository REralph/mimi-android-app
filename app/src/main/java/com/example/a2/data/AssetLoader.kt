package com.example.a2.data

import android.content.Context
import kotlinx.serialization.json.Json

@PublishedApi
internal val json = Json { ignoreUnknownKeys = true }

inline fun <reified T> Context.loadSeedAsset(fileName: String): T {
    val text = assets.open(fileName).bufferedReader().use { it.readText() }
    return json.decodeFromString(text)
}
