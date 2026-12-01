package com.example.a2.vitality

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// What the Vitality card keeps between runs (2026-11-26), on the phone only — the desktop has its own copy of these settings and the two are not synced: whether the card is folded down, which habits the user said are
// bad, and the bonus things (a massage, the sauna) with the days each was done.

/** What is saved: the habits chosen as bad (null until the user chooses: then the habits that break the streak are the bad ones), the fold, the bonus things, and whether the starters were put in. */
@Serializable
data class VitalityState(
    val bad: List<Long>? = null,
    /** Older files only said whether the card was folded to one row; still written (true for one row). */
    val collapsed: Boolean = false,
    /** How much of the card opens showing ([VitalityLevel] by name); absent in older files, where [collapsed] says it. */
    val level: String? = null,
    val bonus: List<BonusThing> = emptyList(),
    val bonusSeeded: Boolean = false,
    /** The points the user gave to supplements, by the name the card shows; a name that isn't here has its usual points. */
    val points: Map<String, Int> = emptyMap(),
    /** What the user set for a habit, by habit id: how many points it costs (a bad habit) or earns (a good one) — the size only; the sign follows whether it is bad. A habit that isn't here has its usual value. */
    val habitSizes: Map<Long, Int> = emptyMap(),
    /** Which stretch the score is read over ([VitalityPeriod] by name); absent in older files, where it is the week. */
    val period: String? = null,
)

/** Where the settings are kept between runs: one piece of text (a fake one in memory for the tests). */
interface VitalityStorage {
    fun read(): String?
    fun write(text: String)
}

/** The starter bonus things, put in once: a **massage** every 2 months (counted from [today], as nothing says when the last one was) and the **sauna**, which has no schedule and was last done on 20 November 2026. */
fun starterBonus(today: LocalDate): List<BonusThing> = listOf(
    BonusThing("massage", "Massage", "💆", everyMonths = 2, startedOn = today.toEpochDay()),
    BonusThing("sauna", "Sauna", "🧖", everyMonths = 0, doneOn = listOf(LocalDate.of(2026, 11, 20).toEpochDay())),
)

/** Whether [thing] was done on [date]. */
fun BonusThing.isDone(date: LocalDate): Boolean = date.toEpochDay() in doneOn

/** The latest day [thing] was done, or null if it never was. */
fun BonusThing.lastDone(): LocalDate? = doneOn.maxOrNull()?.let(LocalDate::ofEpochDay)

/** The names (with their emoji) of the bonus things done on [date]: "🧖 Sauna". */
fun VitalityState.doneNames(date: LocalDate): List<String> = bonus.filter { it.isDone(date) }.map { "${it.emoji} ${it.name}" }

/** How much of the card opens showing: the user's choice, else (older files) one row if it was folded, else the simple front (2026-11-27: it opened as everything before; "More" opens the rest). */
fun VitalityState.openLevel(): VitalityLevel = level?.let { name -> VitalityLevel.entries.firstOrNull { it.name == name } } ?: if (collapsed) VitalityLevel.ONE_ROW else VitalityLevel.SUMMARY

/** The stretch the score is read over: what the user chose under the number, else the week. */
fun VitalityState.openPeriod(): VitalityPeriod = period?.let { name -> VitalityPeriod.entries.firstOrNull { it.name == name } } ?: VitalityPeriod.DEFAULT

/** The settings with the score read over [value]. */
fun VitalityState.withPeriod(value: VitalityPeriod): VitalityState = copy(period = value.name)

/** The settings with the card opening as [value] (and the old fold flag kept in step). */
fun VitalityState.withLevel(value: VitalityLevel): VitalityState = copy(level = value.name, collapsed = value == VitalityLevel.ONE_ROW)

/** The ids of the bad habits among [habits]: the user's list if they made one, else the habits that break the streak (never the streak habit itself). */
fun VitalityState.badIds(habits: List<HabitFacts>): Set<Long> = (bad?.toSet() ?: defaultBadHabitIds(habits)).filter { id -> habits.any { it.id == id && !it.isStreak } }.toSet()

/** The settings with [id] marked done on [date] — or, when it already was, taken back. */
fun VitalityState.toggled(id: String, date: LocalDate): VitalityState {
    val day = date.toEpochDay()
    return copy(bonus = bonus.map { if (it.id == id) it.copy(doneOn = if (day in it.doneOn) it.doneOn - day else (it.doneOn + day).sorted()) else it })
}

/** With [id] set to come round every [months] months, 0 (whenever) to [MAX_BONUS_MONTHS]; a schedule begun now counts from [today]. */
fun VitalityState.withEvery(id: String, months: Int, today: LocalDate): VitalityState {
    val every = months.coerceIn(0, MAX_BONUS_MONTHS)
    return copy(bonus = bonus.map { if (it.id == id) it.copy(everyMonths = every, startedOn = it.startedOn ?: if (every > 0) today.toEpochDay() else null) else it })
}

/** With a bonus thing called [name] added (whenever, no schedule); null when the name is blank or already there, whatever the capitals. */
fun VitalityState.withBonus(name: String, emoji: String): VitalityState? {
    val clean = name.trim()
    if (clean.isEmpty() || bonus.any { it.name.equals(clean, ignoreCase = true) }) return null
    val id = generateSequence(1) { it + 1 }.map { "bonus-$it" }.first { candidate -> bonus.none { it.id == candidate } }
    return copy(bonus = bonus + BonusThing(id, clean, emoji.trim().ifEmpty { "⭐" }))
}

/** What [habit] is worth when it is logged: negative for a bad habit (what it costs), positive for a good one (what it earns), 0 when it isn't scored. */
fun VitalityState.habitPoints(habit: HabitFacts, habits: List<HabitFacts>): Int = habitPointsOf(habit.id in badIds(habits), habitSizes[habit.id], defaultGoodPoints(habit))

/**
 * The settings with [habit] given [signed] points: negative makes it a bad habit that costs that many, positive a good one that earns that many, 0 leaves it not scored. Kept within ±[MAX_HABIT_POINTS]; the usual
 * value for its kind takes the choice back.
 */
fun VitalityState.withHabitPoints(habit: HabitFacts, signed: Int, habits: List<HabitFacts>): VitalityState {
    val v = signed.coerceIn(-MAX_HABIT_POINTS, MAX_HABIT_POINTS)
    val wasBad = habit.id in badIds(habits)
    val bad = if (v < 0) true else if (v > 0) false else wasBad
    val ids = badIds(habits)
    val next = if (bad == wasBad) this else withBad(if (bad) ids + habit.id else ids - habit.id)
    val usual = if (bad) BAD_HABIT_DAMAGE else defaultGoodPoints(habit)
    return next.copy(habitSizes = if (kotlin.math.abs(v) == usual) next.habitSizes - habit.id else next.habitSizes + (habit.id to kotlin.math.abs(v)))
}

/** The settings with the bad habits set to [ids] (the list the user chose). */
fun VitalityState.withBad(ids: Set<Long>): VitalityState = copy(bad = ids.sorted())

/**
 * The Vitality card's settings, kept in the app's private preferences: one copy for the phone. Every change is saved at once; a record that can't be read back just starts empty. [storage] is the preferences (a
 * fake one in the unit tests).
 */
class VitalityRepository(private val storage: VitalityStorage) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(load())

    /** The settings as they are now. */
    val state: StateFlow<VitalityState> = _state.asStateFlow()

    private fun load(): VitalityState = storage.read()?.let { runCatching { json.decodeFromString<VitalityState>(it) }.getOrNull() } ?: VitalityState()

    /** Makes one change with [change] and keeps it. */
    @Synchronized
    fun change(change: (VitalityState) -> VitalityState) {
        val after = change(_state.value)
        if (after == _state.value) return
        _state.value = after
        storage.write(json.encodeToString(after))
    }

    /** Puts the starter bonus things in, once (so taking one away doesn't bring it back). */
    fun seedStarters(today: LocalDate) = change { s ->
        if (s.bonusSeeded) s else s.copy(bonusSeeded = true, bonus = s.bonus + starterBonus(today).filter { starter -> s.bonus.none { it.id == starter.id } })
    }

    fun toggleCollapsed() = change { it.withLevel(if (it.openLevel() == VitalityLevel.ONE_ROW) VitalityLevel.FULL else VitalityLevel.ONE_ROW) }

    /** Makes the card open as [value] from now on. */
    fun chooseLevel(value: VitalityLevel) = change { it.withLevel(value) }

    /** Reads the score over [value] from now on. */
    fun choosePeriod(value: VitalityPeriod) = change { it.withPeriod(value) }

    /** Gives the supplement called [name] [value] points (0 to [MAX_DOSE_POINTS]); the usual value takes the choice back. */
    fun setPoints(name: String, value: Int) = change { s ->
        val v = value.coerceIn(0, MAX_DOSE_POINTS)
        s.copy(points = if (v == (DEFAULT_DOSE_POINTS[name] ?: FALLBACK_DOSE_POINTS)) s.points - name else s.points + (name to v))
    }

    /** Puts every supplement back to its usual points. */
    fun useUsualPoints() = change { it.copy(points = emptyMap()) }

    /** Goes back to the default bad habits (the ones that break the streak). */
    fun useDefaultBad() = change { it.copy(bad = null, habitSizes = emptyMap()) }

    companion object {
        @Volatile
        private var instance: VitalityRepository? = null

        fun getInstance(context: Context): VitalityRepository =
            instance ?: synchronized(this) {
                instance ?: VitalityRepository(PrefsVitalityStorage(context.applicationContext)).also {
                    instance = it
                    it.seedStarters(LocalDate.now())
                }
            }
    }
}

/** The settings in the app's private preferences. */
private class PrefsVitalityStorage(context: Context) : VitalityStorage {
    private val prefs = context.getSharedPreferences("vitality_card", Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("state", null)
    override fun write(text: String) { prefs.edit().putString("state", text).apply() }
}
