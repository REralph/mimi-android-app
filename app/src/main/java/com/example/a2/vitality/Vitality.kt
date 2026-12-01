package com.example.a2.vitality

import com.example.a2.care.AddedDose
import com.example.a2.care.DoseState
import com.example.a2.care.cardName
import com.example.a2.care.VitaminEntry
import java.time.LocalDate
import kotlin.math.roundToInt

// The Vitality card (2026-11-25): a companion emoji whose mood follows how many of the day's vitamins were taken, hurt by bad habits and charged up by a gym
// session, and a 60-day record of it — one square a day, blue when the day was (nearly) complete. Everything here is a plain function of plain values, so the
// rules can be read, and tested, without any screen. It is a personal motivator, not a medical measure: the numbers are Mimi's own scoring, not a health score.

/** How many days of squares the record shows, ending today. */
const val VITALITY_DAYS = 60

/** How many of the latest days the companion's mood is averaged over. */
const val VITALITY_RECENT_DAYS = 7

/** What one bad habit logged on a day takes off that day's score. */
const val BAD_HABIT_DAMAGE = 15

/** The most points one habit can be given, either way (a bad habit's cost or a good habit's reward). */
const val MAX_HABIT_POINTS = 30

/**
 * What a habit logged on a day is worth: a bad habit costs [override] points (the usual [BAD_HABIT_DAMAGE] until the user changes it) so its value is negative; a good habit earns [override] points (its [goodDefault] —
 * [GOOD_HABIT_POINTS] for one that looks healthy, nothing for any other — until the user gives it some). 0 means the habit isn't scored. These are the USUAL points: how often it was done lately makes them bigger (see Consistency.kt).
 */
fun habitPointsOf(bad: Boolean, override: Int?, goodDefault: Int = 0): Int =
    if (bad) -(override ?: BAD_HABIT_DAMAGE).coerceIn(0, MAX_HABIT_POINTS) else (override ?: goodDefault).coerceIn(0, MAX_HABIT_POINTS)

/** What a gym session on a day gives back to that day's score (never above 100): the "power-up" — to start with; each one within the week after another is worth more (see Consistency.kt). */
const val GYM_POWER_UP = 10

/** What a habit that looks healthy (the gym, a run, reading ...) earns each time, until the user gives it points of its own. */
const val GOOD_HABIT_POINTS = 10

/** A day scoring at least this is a "blue day" — the thing to get as many of as possible in the 60. */
const val BLUE_DAY_SCORE = 90

/** One dose of the day (a built-in tablet or something added with +) and where it stands — [DoseState] says whether it was taken, missed, is still to take or has no record. */
data class DoseOutcome(val name: String, val state: DoseState)

/**
 * One day of the record. [taken] and [missed] are what the ticks say; [pending] are the doses of a day still in progress (today) that can still be taken. A day with
 * no real record — before ticking began, or still to come — has [hasRecord] false and no score. [badHabits] are the names of the bad habits logged that day and
 * [gym] says a workout was recorded. Since 2026-11-25 the day is worth 100 points shared out between what was on it: the vitamins, the evening's skin care ([skin]) and the
 * recurring things settled that day ([chores]) — see [parts] and [pointShares]. A miss the allowance forgives is in [excused] (its name, and which free miss it is).
 */
data class DayVitality(
    val date: LocalDate,
    val taken: List<String>,
    val missed: List<String>,
    val pending: List<String>,
    val badHabits: List<String>,
    val gym: Boolean,
    val hasRecord: Boolean,
    /** The evening's skin care: TAKEN (done), NOT_TAKEN (not done) or PLANNED (tonight, still to do); null when nothing was on that evening to confirm (a rest night, or before confirming began). */
    val skin: DoseState? = null,
    /** The recurring things (bed sheets, water change, haircut ...) that were done or went overdue on this day, and how well. */
    val chores: List<ChoreOutcome> = emptyList(),
    /** The misses this day that the allowance forgives (name to 1 or 2: which of the free misses it is). */
    val excused: Map<String, Int> = emptyMap(),
    /** The bonus things done this day ("🧖 Sauna"): each adds [BONUS_POINTS]. */
    val bonus: List<String> = emptyList(),
    /** What each dose of the day is worth, by the name the card shows (a name that isn't here is worth 1: every dose counts the same). */
    val dosePoints: Map<String, Int> = emptyMap(),
    /** The good habits logged this day (each earns its points, see [habitPoints]). */
    val goodHabits: List<String> = emptyList(),
    /** What each habit logged is worth, by name, as a signed number (a bad habit's cost is negative); a bad habit that isn't here costs [BAD_HABIT_DAMAGE], a good one that isn't here earns nothing. */
    val habitPoints: Map<String, Int> = emptyMap(),
    /** What the gym day was worth (it climbs with the gym days of the week before): only used when [gym]. */
    val gymPoints: Int = GYM_POWER_UP,
    /** What the repeating things done this day earned (each is worth more the more times running it was done on time). */
    val choreBonus: Int = 0,
) {
    /** The habits' total effect on the day's score: what the good ones earned less what the bad ones cost. */
    val habitDelta: Int get() = badHabits.sumOf { habitPoints[it] ?: -BAD_HABIT_DAMAGE } + goodHabits.sumOf { habitPoints[it] ?: 0 }

    /** What the bad habits took off this day, as a positive number. */
    val habitCost: Int get() = badHabits.sumOf { -(habitPoints[it] ?: -BAD_HABIT_DAMAGE) }.coerceAtLeast(0)

    /** What was earned on top of the day's 100 shares: the good habits, a gym day, the repeating things done and the bonus things. */
    val extrasEarned: Int get() = goodHabits.sumOf { habitPoints[it] ?: 0 } + (if (gym) gymPoints else 0) + choreBonus + BONUS_POINTS * bonus.size

    /** How many doses were on the plan that day. */
    val due: Int get() = taken.size + missed.size + pending.size

    /** How many of the missed doses the allowance forgave. */
    val excusedDoses: Int get() = missed.count { it in excused }

    /**
     * The share of the day's doses taken — or still to take, for a day in progress: today starts at 100% and only a dose whose day has ended counts against it, so
     * the companion isn't sad at breakfast. A missed dose the allowance forgave counts as taken. 100 when nothing was on the plan.
     */
    val vitaminPercent: Int get() = if (due == 0) 100 else (100.0 * vitaminFraction).roundToInt()

    /** What a dose is worth (see [dosePoints]). */
    private fun pointsOf(name: String): Int = (dosePoints[name] ?: 1).coerceAtLeast(0)

    /** The share of the day's dose POINTS that were taken, or still can be (today's pending ones), or were forgiven: every dose counts the same unless the card gave them different points. */
    val vitaminFraction: Double
        get() {
            val total = (taken + missed + pending).sumOf(::pointsOf)
            if (total == 0) return if (due == 0) 1.0 else (taken.size + pending.size + excusedDoses).toDouble() / due
            return (taken + pending + missed.filter { it in excused }).sumOf(::pointsOf).toDouble() / total
        }

    /** What a dose is worth in sharing its part of the day out (see [dosePoints]). */
    internal fun doseWeight(name: String): Int = pointsOf(name)

    /** Like [vitaminFraction], but a dose still to take (today's) earns nothing yet: only what has really been taken, or forgiven, counts (see [bankedPoints]). */
    val vitaminFractionSoFar: Double
        get() {
            val total = (taken + missed + pending).sumOf(::pointsOf)
            if (total == 0) return if (due == 0) 1.0 else (taken.size + excusedDoses).toDouble() / due
            return (taken + missed.filter { it in excused }).sumOf(::pointsOf).toDouble() / total
        }

    /** The day's score, 0 to 100: the points earned (see [pointShares]), less what each bad habit cost, plus what the good ones, a gym day, the repeating things done and the bonus things earned. Null for a day with no record. */
    val score: Int?
        get() = if (!hasRecord) null else (earnedOptimistic + habitDelta + (if (gym) gymPoints else 0) + choreBonus + BONUS_POINTS * bonus.size).coerceIn(0, 100)

    /** Whether it is a blue day ([BLUE_DAY_SCORE] or more). */
    val isBlue: Boolean get() = (score ?: -1) >= BLUE_DAY_SCORE

    /** How far through the day's doses it is, 0..1: what has really been taken (for the ring round the companion). */
    val progress: Float get() = if (due == 0) 1f else taken.size.toFloat() / due
}

/**
 * One day, worked out from [doses] (what is on the plan that day, with each one's state), [badHabits] (their names), whether it was a [gym] day, and [today]. Doses that
 * are only presumed taken (before ticking began) carry no record, so a day made of nothing else has none; a dose still planned counts as still to take only on
 * [today] itself. [skin] is that evening's skin care and [chores] the recurring things settled that day (see [DayVitality]).
 */
fun dayVitality(
    date: LocalDate,
    today: LocalDate,
    doses: List<DoseOutcome>,
    badHabits: List<String>,
    gym: Boolean,
    skin: DoseState? = null,
    chores: List<ChoreOutcome> = emptyList(),
    bonus: List<String> = emptyList(),
    dosePoints: Map<String, Int> = emptyMap(),
    goodHabits: List<String> = emptyList(),
    habitPoints: Map<String, Int> = emptyMap(),
    gymPoints: Int = GYM_POWER_UP,
    choreBonus: Int = 0,
): DayVitality {
    val taken = doses.filter { it.state == DoseState.TAKEN }.map { it.name }
    val missed = doses.filter { it.state == DoseState.NOT_TAKEN }.map { it.name }
    val pending = if (date == today) doses.filter { it.state == DoseState.PLANNED }.map { it.name } else emptyList()
    val skinState = skin?.takeIf { date <= today && (it == DoseState.TAKEN || it == DoseState.NOT_TAKEN || (it == DoseState.PLANNED && date == today)) }
    val choresOfDay = if (date <= today) chores else emptyList()
    val hasRecord = date <= today && (taken.isNotEmpty() || missed.isNotEmpty() || pending.isNotEmpty() || skinState != null || choresOfDay.isNotEmpty())
    return DayVitality(
        date, taken, missed, pending, if (date <= today) badHabits else emptyList(), gym && date <= today, hasRecord, skinState, choresOfDay,
        bonus = if (date <= today) bonus else emptyList(), dosePoints = dosePoints, goodHabits = if (date <= today) goodHabits else emptyList(), habitPoints = habitPoints,
        gymPoints = gymPoints, choreBonus = if (date <= today) choreBonus else 0,
    )
}

/** The companion's mood for a score. */
enum class VitalityBand(val emoji: String, val label: String, val min: Int) {
    RADIANT("😁", "Radiant", 90),
    STRONG("🙂", "Strong", 75),
    STEADY("😐", "Steady", 55),
    RUN_DOWN("😕", "Run down", 35),
    DRAINED("🥴", "Drained", 15),
    OUT_COLD("😵", "Out cold", 0),
    ;

    companion object {
        fun of(score: Int): VitalityBand = entries.first { score >= it.min }
    }
}

/** The shade of one square of the record. */
enum class SquareTone { BLUE, SOFT, VIOLET, RED, NONE }

/** The shade for a day's score: blue for 90 and over, then softer blue, violet, red; none for a day with no record. */
fun toneOf(score: Int?): SquareTone = when {
    score == null -> SquareTone.NONE
    score >= BLUE_DAY_SCORE -> SquareTone.BLUE
    score >= 70 -> SquareTone.SOFT
    score >= 40 -> SquareTone.VIOLET
    else -> SquareTone.RED
}

/** The companion's overall score: the average score of the last [VITALITY_RECENT_DAYS] days that have one, or null when none of them does. */
fun vitalityScore(days: List<DayVitality>): Int? =
    days.takeLast(VITALITY_RECENT_DAYS).mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.let { it.average().roundToInt() }

/** How many of the days are blue days. */
fun blueDays(days: List<DayVitality>): Int = days.count { it.isBlue }

/** How many blue days in a row there are up to the latest day. */
fun blueRun(days: List<DayVitality>): Int = days.asReversed().takeWhile { it.isBlue }.size

/** How many of the last [VITALITY_RECENT_DAYS] days had a gym session — the power-ups. */
fun powerUps(days: List<DayVitality>): Int = days.takeLast(VITALITY_RECENT_DAYS).count { it.gym }

/** How many bad habits were logged in the last [VITALITY_RECENT_DAYS] days — the damage. */
fun damage(days: List<DayVitality>): Int = days.takeLast(VITALITY_RECENT_DAYS).sumOf { it.badHabits.size }

/** The doses missed most often over [days], most first (ties by name): "Zinc" 6 times, ... — at most [limit] of them. */
fun mostSkipped(days: List<DayVitality>, limit: Int = 3): List<Pair<String, Int>> =
    days.flatMap { it.missed }.groupingBy { it }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(limit).map { it.key to it.value }

/** What the Vitality card needs to know about a habit (so this file has no database class in it): its id, whether it is the streak habit, which streak habit recording it breaks, and its name. */
data class HabitFacts(val id: Long, val isStreak: Boolean, val breaksStreakOfHabitId: Long?, val name: String = "")

/** The first letters of the words a habit's name starts with when it is plainly a bad one (a drink, junk food, doomscrolling ...) or a good one (the gym, a run, reading ...). Whole words only: "drunk" is not a run. */
private val BAD_NAME_STARTS = listOf("drink", "alcohol", "smok", "vape", "cigar", "gambl", "junk", "sweet", "takeaway", "doom")
private val GOOD_NAME_STARTS = listOf("gym", "workout", "exercis", "run", "walk", "swim", "yoga", "stretch", "meditat", "read", "cycl", "hik")

private fun nameWords(name: String): List<String> = name.lowercase(java.util.Locale.ROOT).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

/** Whether the habit's name says it is a good one — the gym, a run, a walk, reading. */
fun looksGood(name: String): Boolean = nameWords(name).any { word -> GOOD_NAME_STARTS.any { word.startsWith(it) } }

/** Whether the habit's name says it is a bad one — a drink, junk food, doomscrolling — unless it also says it is a good one. */
fun looksBad(name: String): Boolean = !looksGood(name) && nameWords(name).any { word -> BAD_NAME_STARTS.any { word.startsWith(it) } }

/**
 * The habits that count as bad when the user hasn't chosen: the ones that break the streak habit's streak (the app's own "this breaks it" link) and the ones whose name says so (a first guess; the ⚙ on the card
 * changes any of them). A habit that looks good is never one.
 */
fun defaultBadHabitIds(habits: List<HabitFacts>): Set<Long> =
    habits.filter { !it.isStreak && !looksGood(it.name) && (it.breaksStreakOfHabitId != null || looksBad(it.name)) }.map { it.id }.toSet()

/** What a good habit earns before the user gives it points of its own: [GOOD_HABIT_POINTS] when its name says it is a healthy one (the gym ...), nothing for any other. */
fun defaultGoodPoints(habit: HabitFacts): Int = if (looksGood(habit.name)) GOOD_HABIT_POINTS else 0

/** The doses of a day as [DoseOutcome]s: the tablets that are on the plan that day, then the supplements added with + (the same list on both apps since 2026-12-01). */
fun outcomesOf(entries: List<VitaminEntry>, added: List<Pair<AddedDose, DoseState>> = emptyList()): List<DoseOutcome> =
    entries.filter { it.state.isOnTheDay }.map { DoseOutcome(it.supplement.short, it.state) } +
        added.filter { it.second.isOnTheDay }.map { (dose, state) -> DoseOutcome(cardName(dose.supplement.name), state) }

/**
 * What the companion says about how it feels: a short line for its mood, with a word about the gym power-up or the bad habits when there are some, and — when it is
 * running low — the dose that keeps getting missed ([mostMissed]). Asleep (no [band]) it asks for the first tick.
 */
fun companionSays(band: VitalityBand?, charged: Boolean, hurt: Int, mostMissed: String?): String {
    if (band == null) return "Zzz… tick your vitamins and I'll wake up."
    val mood = when (band) {
        VitalityBand.RADIANT -> "I feel unstoppable!"
        VitalityBand.STRONG -> "Feeling good — keep the blue days coming."
        VitalityBand.STEADY -> "Steady. A full day would perk me right up."
        VitalityBand.RUN_DOWN -> if (mostMissed != null) "I'm running low… $mostMissed keeps getting missed." else "I'm running low…"
        VitalityBand.DRAINED -> "I'm fading — please take what's left of today's."
        VitalityBand.OUT_COLD -> "I'm out cold… a full day of vitamins would wake me."
    }
    return when {
        charged -> "$mood ⚡ The gym charged me up!"
        hurt > 0 -> "$mood Those bad habits hurt."
        else -> mood
    }
}

private val dayFmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.UK)

/**
 * What the card says about one day, line by line: its date and score, then what earned points — the vitamins, the evening's skin care, the recurring things settled that day —
 * each with the points it gave out of what it could, what was missed (and what the allowance forgave), the bad habits and the gym power-up. A day with no record says so (and a day
 * still to come says that), rather than a score of nothing.
 */
fun describeDay(day: DayVitality, today: LocalDate): List<String> {
    // The day's points as a plain number (no percentage): what it has banked — for today, so far, with what is still to earn.
    val banked = day.bankedPoints()
    val head = day.date.format(dayFmt) + (if (day.date == today) " · today" else "") +
        (banked?.let { " · $it point${if (it == 1) "" else "s"}" + (if (day.date == today) " so far" + day.toEarn().let { more -> if (more > 0) " · $more still to earn" else "" } else "") } ?: "")
    if (day.date.isAfter(today)) return listOf(head, "Still to come.")
    if (!day.hasRecord) return listOf(head, "No record for this day.") + day.bonus.map { "⭐ $it done" }
    val lines = mutableListOf(head)
    val shares = day.pointSharesSoFar().associateBy { it.kind }
    fun points(kind: PartKind): String = shares[kind]?.let { " · +${it.earned} of ${it.possible}" } ?: ""
    if (day.due > 0) {
        lines += (if (day.date == today) {
            "💊 ${day.taken.size} of ${day.due} taken so far" + if (day.pending.isNotEmpty()) " · ${day.pending.size} to go" else ""
        } else {
            "💊 ${day.taken.size} of ${day.due} taken"
        }) + points(PartKind.VITAMINS)
    }
    when (day.skin) {
        DoseState.TAKEN -> lines += "🧴 Skin care done" + points(PartKind.SKIN)
        DoseState.PLANNED -> lines += "🧴 Skin care still to do tonight" + points(PartKind.SKIN)
        DoseState.NOT_TAKEN -> lines += (if (SKIN_KEY in day.excused) "🧴 Skin care not done (forgiven)" else "🧴 Skin care not done") + points(PartKind.SKIN)
        else -> {}
    }
    val choreEarned = day.choreSharesSoFar()
    day.chores.forEachIndexed { i, chore ->
        val state = when (chore.state) {
            ChoreState.ON_TIME -> "done on time"
            ChoreState.LATE -> "done ${chore.daysLate} day${if (chore.daysLate == 1) "" else "s"} late"
            ChoreState.MISSED -> if (chore.name in day.excused) "not done (forgiven)" else "not done in time"
        }
        lines += "🔁 ${chore.name} $state · +${choreEarned[i].first} of ${choreEarned[i].second}"
    }
    val lost = day.missed.filter { it !in day.excused } + (if (day.skin == DoseState.NOT_TAKEN && SKIN_KEY !in day.excused) listOf(SKIN_KEY) else emptyList()) +
        day.chores.filter { it.state == ChoreState.MISSED && it.name !in day.excused }.map { it.name }
    if (lost.isNotEmpty()) lines += "Missed: " + lost.joinToString(", ")
    if (day.excused.isNotEmpty()) lines += "Excused: " + day.excused.entries.joinToString(", ") { (name, n) -> "$name (free miss $n of $FREE_MISSES)" }
    if (day.badHabits.isNotEmpty()) {
        val costs = day.badHabits.map { -(day.habitPoints[it] ?: -BAD_HABIT_DAMAGE) }
        lines += "Bad habits: " + if (costs.all { it == BAD_HABIT_DAMAGE }) day.badHabits.joinToString(", ") + " (−$BAD_HABIT_DAMAGE each)" else day.badHabits.indices.joinToString(", ") { "${day.badHabits[it]} (−${costs[it]})" }
    }
    if (day.goodHabits.isNotEmpty()) lines += "Good habits: " + day.goodHabits.joinToString(", ") { "$it (+${day.habitPoints[it] ?: 0})" }
    if (day.gym) lines += "⚡ Power-up: gym (+${day.gymPoints})"
    if (day.choreBonus > 0) lines += "🔁 Repeating things done: +${day.choreBonus}"
    day.bonus.forEach { lines += "⭐ $it · bonus +$BONUS_POINTS" }
    return lines
}
