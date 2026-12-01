package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** How many pickings of emoji are remembered (the most recent). */
private const val KEEP_EMOJIS = 300

/**
 * What the phone keeps about its tasks and events beyond what its database has room for, BY TITLE (see [titleKey]), so a thing that
 * comes round again shows the same on every occurrence: the emoji chosen for it, how often each emoji was picked (to offer the favourites
 * first), and which kind of day a repeating one should land on ([DayPick]; a title with no entry falls on its plain date). Plain values,
 * with the changes that can be made to them; [CalendarExtrasRepository] saves it.
 */
@Serializable
data class CalendarExtras(
    /** [titleKey] -> the emoji chosen for that title. */
    val emojis: Map<String, String> = emptyMap(),
    /** Each emoji -> how many times it was picked here, oldest first. */
    val uses: Map<String, Int> = emptyMap(),
    /** [titleKey] -> the [DayPick]'s name. */
    val days: Map<String, String> = emptyMap(),
) {
    /** The emoji chosen for [title], or null if none was. */
    fun emojiFor(title: String): String? = emojis[titleKey(title)]

    /** What to show for [title]: the emoji chosen for it, else the emoji in the title itself, else nothing. */
    fun displayFor(title: String): List<String> = displayEmojis(title, emojiFor(title))

    /** The smart day chosen for [title], or [DayPick.ANY] (its plain date) when none was. */
    fun dayPickFor(title: String): DayPick = DayPick.fromName(days[titleKey(title)])

    /** Chooses [emoji] for everything called [title] (null takes the choice back, so only an emoji typed in the title shows). */
    fun withEmoji(title: String, emoji: String?): CalendarExtras {
        val key = titleKey(title)
        if (key.isEmpty()) return this
        if (emoji == null) return copy(emojis = emojis - key)
        val usesNow = (uses - emoji + (emoji to ((uses[emoji] ?: 0) + 1))).entries.toList().takeLast(KEEP_EMOJIS).associate { it.key to it.value }
        return copy(emojis = emojis + (key to emoji), uses = usesNow)
    }

    /** Chooses [pick] for everything called [title]; [DayPick.ANY] takes the choice back. */
    fun withDayPick(title: String, pick: DayPick): CalendarExtras {
        val key = titleKey(title)
        if (key.isEmpty()) return this
        val next = if (pick == DayPick.ANY) days - key else days + (key to pick.name)
        return if (next == days) this else copy(days = next)
    }

    /** [from] was renamed [to]: its emoji and smart day go with it (and replace anything [to] already had). */
    fun renamed(from: String, to: String): CalendarExtras {
        val old = titleKey(from)
        val new = titleKey(to)
        if (old == new || new.isEmpty()) return this
        var next = this
        emojis[old]?.let { next = next.copy(emojis = next.emojis - old + (new to it)) }
        days[old]?.let { next = next.copy(days = next.days - old + (new to it)) }
        return next
    }
}

/** Where the extras are kept between runs: one piece of text. A fake one keeps it in memory for the unit tests. */
interface CalendarExtrasStorage {
    fun read(): String?
    fun write(text: String)
}

/**
 * The one copy of [CalendarExtras]: the Calendar reads it to draw emoji and place repeating tasks, and the Add/Edit Task and Event forms
 * change it. Every change is saved at once; a file that can't be read back just starts empty — it never stops the app opening.
 */
class CalendarExtrasRepository(private val storage: CalendarExtrasStorage) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _extras = MutableStateFlow(load())

    /** The extras as they are now. */
    val extras: StateFlow<CalendarExtras> = _extras.asStateFlow()

    /** Makes [change] to the extras and saves them (nothing is written when nothing changed). */
    @Synchronized
    fun update(change: (CalendarExtras) -> CalendarExtras) {
        val next = change(_extras.value)
        if (next == _extras.value) return
        _extras.value = next
        runCatching { storage.write(json.encodeToString(next)) }
    }

    private fun load(): CalendarExtras =
        runCatching { storage.read()?.let { json.decodeFromString<CalendarExtras>(it) } }.getOrNull() ?: CalendarExtras()

    companion object {
        @Volatile
        private var instance: CalendarExtrasRepository? = null

        fun getInstance(context: Context): CalendarExtrasRepository =
            instance ?: synchronized(this) {
                instance ?: CalendarExtrasRepository(PrefsCalendarExtrasStorage(context.applicationContext)).also { instance = it }
            }
    }
}

/** The extras in the app's private preferences. */
private class PrefsCalendarExtrasStorage(context: Context) : CalendarExtrasStorage {
    private val prefs = context.getSharedPreferences("calendar_extras", Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("extras", null)
    override fun write(text: String) {
        prefs.edit().putString("extras", text).apply()
    }
}
