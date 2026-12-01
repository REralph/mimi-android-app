package com.example.a2.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** @deprecated Superseded by [HabitDisplayValue]/[CustomHabit.displayValues] — a habit can now
 * show several values at once instead of picking exactly one. Kept only so the column this maps
 * to still exists for schema compatibility; nothing reads it any more. */
enum class HabitDisplayType { STREAK, LAST_TIME, TOTAL, LAST_DATE, LAST_TIME_AND_TOTAL }

/** One piece of information a habit's Information-section line can include. A habit combines any
 * number of these into a single line — see HabitDisplayLine.kt. STREAK only makes sense for the
 * habit configured as [CustomHabit.isStreakHabit]. Selecting it designates a habit as that habit
 * from the Edit Habit screen; deselecting it later never un-designates it (see
 * CustomHabitEditorDialog), so a display change can't switch off the Calendar's automatic Streak.
 *
 * [TOTAL] is period-configurable ([CustomHabit.totalPeriodMonths] — null means All Time, otherwise
 * a rolling N-calendar-months window ending today) but always just renders as "Total: N" — the
 * period is a hidden setting, not part of the displayed text (page 0.10's "simplify Total" spec).
 *
 * [GOAL_PROGRESS] is a single configurable goal — [CustomHabit.goalDurationDays] days, measured
 * from [CustomHabit.goalStartMode] — never a list of several durations any more (superseded
 * [goalDurationsDays]). Goal Progress's calculation is completely independent of whether [STREAK]
 * is also selected — see [GoalStartMode] and [goalElapsedDays] in HabitDisplayLine.kt.
 *
 * TWO_WEEK_PROGRESS/NINETY_DAY_PROGRESS are fixed-duration shorthands for exactly the Streak-Goal
 * half of GOAL_PROGRESS — always measured against the current consecutive streak (never
 * days-since-last-recorded, and never a count of records in the window), at a fixed 14/90 days
 * rather than a configurable one.
 *
 * @deprecated MONTHLY_TOTAL/TWO_MONTH_TOTAL/CUSTOM_PERIOD_TOTAL — superseded by configurable
 * [TOTAL] ([CustomHabit.totalPeriodMonths]). Kept only so a habit that still has one of these
 * stored in [CustomHabit.displayValues] doesn't fail to parse; the Edit Habit checklist no longer
 * offers them and habitDisplayLine no longer renders them — the underlying period-counting math
 * they used ([periodTotals] in HabitDisplayLine.kt) is kept callable, just unused by anything now. */
enum class HabitDisplayValue {
    STREAK, LAST_TIME, TOTAL,
    @Deprecated("Superseded by configurable TOTAL (CustomHabit.totalPeriodMonths)") MONTHLY_TOTAL,
    @Deprecated("Superseded by configurable TOTAL (CustomHabit.totalPeriodMonths)") TWO_MONTH_TOTAL,
    @Deprecated("Superseded by configurable TOTAL (CustomHabit.totalPeriodMonths)") CUSTOM_PERIOD_TOTAL,
    TWO_WEEK_PROGRESS, NINETY_DAY_PROGRESS, LAST_DATE, GOAL_PROGRESS,
}

/** How [CustomHabit.goalStartMode] anchors Goal Progress's elapsed-day count — a habit-level
 * setting, completely independent of [HabitDisplayValue.STREAK]/[CustomHabit.isStreakHabit] (page
 * 0.10's "Goal must work independently from Streak" rule). Toggling the Streak display checkbox
 * on/off never changes this and never changes what Goal Progress computes.
 *  - [CURRENT_STREAK]: elapsed = this habit's actual current consecutive streak (see
 *    HabitStreak.kt) — the natural choice for a genuinely streak-tracked habit (e.g. Streak), and
 *    what every pre-existing streak habit is migrated to, since it's exactly what the old
 *    isStreakHabit-gated behaviour already computed.
 *  - [LAST_RECORDED]: elapsed = days since this habit was last recorded — the original, always-on
 *    Break-Goal behaviour, now an explicit, visible choice instead of the only option.
 *  - [TODAY]/[CHOSEN_DATE]: elapsed = days since a fixed calendar date stored in
 *    [CustomHabit.goalStartDateEpochDay] — the only difference between the two is how that date got
 *    set (the moment "Start Today" was picked, vs. an explicitly chosen date) — so a habit's
 *    progress can be defined by pure elapsed time rather than only ever by its recording history. */
enum class GoalStartMode { CURRENT_STREAK, TODAY, LAST_RECORDED, CHOSEN_DATE }

@Entity(tableName = "custom_habits")
data class CustomHabit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val emoji: String,
    val name: String,
    val nickname: String,
    val colorArgb: Int,
    val showInInformation: Boolean = true,
    val sortOrder: Int = 0,
    /** Designates THE Streak/streak habit (🔥 Streak): past/present days with no conflicting habit
     * (one whose [breaksStreakOfHabitId] points here) are automatically Streak on the Calendar and
     * in streaks/AI data — see StreakBackfill.kt. Set by ticking Streak in Edit Habit and sticky
     * from then on; see [withEffectiveStreakDesignation] for how a lost designation is recovered
     * (in memory only) from the habits linked to it. */
    val isStreakHabit: Boolean = false,
    /** Non-null only for non-streak habits: recording this habit "breaks" the streak of the
     * [CustomHabit] with this id. Null means this habit has no effect on any streak. */
    val breaksStreakOfHabitId: Long? = null,
    @Deprecated("Superseded by displayValues")
    val displayType: HabitDisplayType = HabitDisplayType.LAST_TIME,
    /** Which value(s) this habit's Information line combines, in a fixed canonical order
     * (Streak, Last time, Total, Last date, Goal progress) regardless of selection order — see
     * HabitDisplayLine.kt. */
    val displayValues: Set<HabitDisplayValue> = setOf(HabitDisplayValue.LAST_TIME),
    @Deprecated("Superseded by the single goalDurationDays")
    val goalDurationsDays: List<Int> = emptyList(),
    @Deprecated("Superseded by totalPeriodMonths (months, not days) — see HabitDisplayValue.TOTAL")
    val customPeriodDays: Int = 30,
    /** Whether recording this habit paints its colour onto the Calendar's own date grids (month
     * view, annual overview, mini-month overview) — see the "Calendar Linking" setting on Edit
     * Habit. Recording, streaks, totals and every other stat work identically either way; this
     * only ever controls calendar-dot *rendering*, so a "Do Not Link" habit (e.g. Running,
     * deliberately never a Streak-breaking colour) can be tracked without adding a dot that would
     * visually compete with the habits that are meant to represent the day's dot(s). Defaults to
     * true so every pre-existing habit keeps rendering exactly as it did before this setting
     * existed — nothing to migrate. */
    val linkedToCalendar: Boolean = true,
    /** [HabitDisplayValue.TOTAL]'s configured period — null means All Time (every record since the
     * beginning), otherwise a rolling window of this many calendar months ending today. Ignored
     * unless TOTAL is in [displayValues]. See [totalForPeriod] in HabitDisplayLine.kt. */
    val totalPeriodMonths: Int? = null,
    /** [HabitDisplayValue.GOAL_PROGRESS]'s single configured goal length, in days — e.g. `90`.
     * Ignored unless GOAL_PROGRESS is in [displayValues]. See [goalElapsedDays] in
     * HabitDisplayLine.kt for how elapsed-toward-this-many-days is measured. */
    val goalDurationDays: Int = 90,
    /** See [GoalStartMode]. */
    val goalStartMode: GoalStartMode = GoalStartMode.LAST_RECORDED,
    /** The fixed calendar date [goalStartMode] TODAY/CHOSEN_DATE anchors to — set the moment that
     * mode is picked (to "now" for TODAY, to whatever was picked for CHOSEN_DATE) and never
     * re-evaluated afterwards. Unused/ignored for CURRENT_STREAK/LAST_RECORDED, which are always
     * derived live from this habit's actual streak/last-recorded date instead. */
    val goalStartDateEpochDay: Long? = null,
    /** The Goal's target completion date — shown as "Until d MMMM yyyy" and used for the
     * overdue check (today past this date but not yet Complete). Deliberately a real, independently
     * stored value rather than something purely re-derived from start+duration every time: it's
     * recomputed automatically whenever Duration or Start changes in Edit Habit (so it starts in
     * sync), and directly editable via its own date picker (which recomputes [goalDurationDays]
     * instead) — but once set it stays fixed as a genuine target/deadline, so it can actually fall
     * behind and go overdue rather than silently sliding forward if elapsed progress resets (e.g. a
     * Break-Goal habit relapsing). Null only when there's never been an effective start to compute
     * one from (e.g. LAST_RECORDED and never recorded). See [goalDisplaySegment] in
     * HabitDisplayLine.kt. */
    val goalCompletionDateEpochDay: Long? = null,
)
