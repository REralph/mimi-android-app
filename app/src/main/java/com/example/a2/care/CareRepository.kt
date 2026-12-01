package com.example.a2.care

import android.content.Context
import com.example.a2.link.LinkCare
import com.example.a2.link.LinkCareCommand
import com.example.a2.link.LinkChangeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Where the record is kept between runs: one piece of text. A fake one keeps it in memory for the unit tests. */
interface CareStorage {
    fun read(): String?
    fun write(text: String)
}

/**
 * The skin-care and supplements record of the app — the one copy of it. The two Calendar cards on the phone read it and make their
 * ticks through it, and the desktop (Desktop link) reads it in the snapshot and asks for changes through it, so both always show the
 * same thing. Every change is made with the shared [CareState] functions and saved at once; a record that can't be read back just
 * starts empty, it never stops the app opening.
 *
 * [changeLog] remembers, for each thing in the record (an evening, a supplement on a day, a setting), when it last changed — see
 * [careKeysOf]. A change the desktop made while the phone was out of reach comes with the moment it was made, and is applied only to the
 * things the phone has not changed since: of two changes to the same thing, the later one is kept, whichever side made it. [clock] is the
 * time in milliseconds (a fake one in tests).
 */
class CareRepository(
    private val storage: CareStorage,
    private val changeLog: LinkChangeLog? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(load())

    /** The record as it is now. */
    val state: StateFlow<CareState> = _state.asStateFlow()

    /** The record in the form that travels to the desktop. */
    fun wire(): LinkCare = _state.value.toWire()

    /**
     * Makes [commands], in order (the desktop's requests), and returns the record afterwards. [madeAtMillis] is when the desktop made them
     * (0 = just now, or not said): a command for a thing this phone changed AFTER that moment is left out — the phone's later change wins —
     * and one that is made is stamped with the moment it was made, so a still-older change that arrives after it loses to it in turn.
     */
    @Synchronized
    fun apply(commands: List<LinkCareCommand>, madeAtMillis: Long = 0L): CareState {
        var state = _state.value
        for (cmd in commands) {
            if (madeAtMillis > 0 && changeLog != null && careKeysOf(cmd).any { changeLog.stampOf(it) > madeAtMillis }) continue
            val next = state.apply(listOf(cmd))
            stamp(state, next, if (madeAtMillis > 0) madeAtMillis else clock())
            state = next
        }
        return commit(state)
    }

    /** Makes one change to the record with [change] — for the phone's own cards — and returns it afterwards. */
    @Synchronized
    fun change(change: (CareState) -> CareState): CareState {
        val before = _state.value
        val after = change(before)
        stamp(before, after, clock())
        return commit(after)
    }

    /** Folds the desktop's earlier record into this one, once (see [CareState.mergedWith]): what this one says wins; nothing is lost. */
    @Synchronized
    fun mergeIn(incoming: LinkCare): CareState {
        val before = _state.value
        val after = before.mergedWith(CareState.fromWire(incoming))
        stamp(before, after, clock())
        return commit(after)
    }

    /** Records that everything that differs between [before] and [after] changed at [atMillis] (never earlier than what is already recorded). */
    private fun stamp(before: CareState, after: CareState, atMillis: Long) {
        val log = changeLog ?: return
        careChangedKeys(before, after).forEach { log.touch(it, maxOf(atMillis, log.stampOf(it))) }
    }

    private fun commit(next: CareState): CareState {
        if (next != _state.value) {
            _state.value = next
            runCatching { storage.write(json.encodeToString(next.toWire())) }
        }
        return next
    }

    private fun load(): CareState =
        runCatching { storage.read()?.let { CareState.fromWire(json.decodeFromString<LinkCare>(it)) } }.getOrNull() ?: CareState()

    companion object {
        @Volatile
        private var instance: CareRepository? = null

        fun getInstance(context: Context): CareRepository =
            instance ?: synchronized(this) {
                instance ?: CareRepository(PrefsCareStorage(context.applicationContext), LinkChangeLog.getInstance(context)).also { instance = it }
            }
    }
}

/** The record in the app's private preferences. */
private class PrefsCareStorage(context: Context) : CareStorage {
    private val prefs = context.getSharedPreferences("care_record", Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("care", null)
    override fun write(text: String) {
        prefs.edit().putString("care", text).apply()
    }
}
