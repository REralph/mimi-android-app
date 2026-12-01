package com.example.a2.ui.insights

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.DailyRoutineLog
import com.example.a2.data.DailyRoutineWithExercises
import com.example.a2.data.HabitDisplayValue
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.PromptFormat
import com.example.a2.data.PromptSettings
import com.example.a2.data.RunSession
import com.example.a2.data.WorkoutEntry
import com.example.a2.data.WorkoutSession
import com.example.a2.data.WorkoutSessionFull
import com.example.a2.data.streakConflictingHabitIds
import com.example.a2.ui.calendar.computeHabitStreaks
import com.example.a2.ui.calendar.currentHabitStreakLength
import com.example.a2.ui.calendar.goalDisplaySegment
import com.example.a2.ui.calendar.goalElapsedDays
import com.example.a2.ui.calendar.goalProgress
import com.example.a2.ui.calendar.totalForPeriod
import com.example.a2.ui.gym.CompletedSet
import com.example.a2.ui.gym.formatWeight
import com.example.a2.ui.gym.legacySetsFrom
import com.example.a2.ui.gym.parseSetLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val GENERAL_INSTRUCTIONS = """
You are analysing my personal habit and workout tracking data. Follow these rules for the whole response:
- Give direct answers — do not hedge or pad with disclaimers.
- Keep the response concise and focused on useful information.
- Analyse the numbers and dates in the Calendar Habit Data, Habit Summary and Gym Workout Data sections rather than simply repeating them back to me.
- Compare the current week with previous weeks wherever the data allows it.
- Identify concrete improvements and negative trends, not just current totals.
- Consider all of my habits together, not in isolation — a change in one often relates to another.
- Explain relevant evidence-based effects on the body and mind, distinguishing established evidence from speculation.
- Give practical next steps.
- Never invent dates, amounts, frequency or effects that aren't in the data below — if there isn't enough information for a meaningful assessment, say exactly: "Not enough data to determine."

A habit's day only counts for its streak if it was explicitly recorded — an unrecorded day breaks the streak exactly the same as a day where one of that habit's configured "breaking" habits was recorded, and the streak isn't assumed to continue just because time has passed with nothing logged. Use the Habit Summary's streak figures as the source of truth rather than estimating them. You have been given the actual recorded dates for everything, not just pre-calculated "days ago" figures — recalculate any day-count yourself from today's date and the actual dates so it can't go stale.
"""

private const val WORKOUT_ANALYSIS_INSTRUCTIONS = """
Workout Analysis
Compare workouts across dates rather than simply listing them. Analyse: weight progression; rep progression; set progression; training frequency; training volume; rest periods; exercise frequency; whether performance is improving or declining; possible plateaus; changes in workout structure; whether an exercise should be replaced or modified; whether more or less volume may be appropriate; and whether recovery appears sufficient based on the recorded training pattern.
For example, if Bench Press was previously 24 kg × 8 and is now 30 kg × 8, identify this as an increase in training load and assess the progression in context with the rest of the workout history. Do not assume an increase in weight automatically means better progress — also consider reps, sets, technique/notes if recorded, rest periods and consistency.
"""

private const val CORRELATION_INSTRUCTIONS = """
Habit + Workout Correlation
Compare the habit dates against the workout dates and identify patterns such as: how a habit's use relates to the workout performance that follows it; whether a longer streak on the Streak habit relates to training consistency; whether a streak on a habit that breaks it relates to workout frequency or performance; or whether a habit's use relates to training on the days after it. Present these strictly as correlations or patterns, never as proven cause-and-effect. If there isn't enough data to identify a meaningful relationship, say exactly: "Not enough data to determine."
"""

private const val WEEKLY_STATUS_INSTRUCTIONS = """
Overall Weekly Status
After analysing everything above, close with a very short overall summary in exactly this format:

This Week
Improving: [what is improving]
Concern: [most important negative pattern, if any]
Body / Mind: [brief evidence-based summary]
Next: [most important action]

Combine the different habits when judging the overall week — recognise, where the data supports it, things like: streaks getting longer, a habit becoming less frequent, breaks becoming longer, multiple habits improving at once, a negative habit becoming more frequent, or training/gym consistency changing alongside the habits.

Then give me: direct answers; important trends; progression; problems; improvements; habit/workout relationships; and what I should do next. Be quick and direct — do not repeat the entire dataset back to me and do not give a long generic health lecture. Use the actual recorded dates and data above, never invented or estimated information.
"""

private fun matchesAny(habit: CustomHabit, vararg keywords: String): Boolean {
    val haystack = "${habit.name} ${habit.nickname}".lowercase()
    return keywords.any { haystack.contains(it) }
}

/**
 * The ready-to-paste "Copy Prompt with Data" text: "1. AI Prompt" (analysis instructions, when
 * enabled, followed by the user's own editable request) followed by [buildDataSections] — assembled
 * fresh from the database on every call. No network calls, no API key; this is purely text
 * assembly for the Calendar menu's Copy Prompt panel.
 */
fun buildPromptWithData(
    customHabits: List<CustomHabit>,
    habitsByDate: Map<LocalDate, Set<Long>>,
    events: List<CalendarEvent>,
    sessions: List<WorkoutSessionFull>,
    dailyRoutines: List<DailyRoutineWithExercises>,
    routineLogs: List<DailyRoutineLog>,
    habitNotesByHabitId: Map<Long, String>,
    today: LocalDate,
    settings: PromptSettings,
): String = buildString {
    appendLine("1. AI Prompt")
    if (settings.includeAiInstructions) {
        append(buildAnalysisInstructions(customHabits).trim())
        appendLine()
        appendLine()
    }
    if (settings.customPrompt.isNotBlank()) {
        appendLine("My specific request: ${settings.customPrompt.trim()}")
    }
    append(buildDataSections(customHabits, habitsByDate, events, sessions, dailyRoutines, routineLogs, habitNotesByHabitId, today, settings))
}

/**
 * "Copy Data" — exactly [buildDataSections], the same numbered sections and format
 * [buildPromptWithData] uses, just without "1. AI Prompt" prepended. The two share this one
 * function so they can never drift apart into two different data formats.
 */
fun buildDataOnly(
    customHabits: List<CustomHabit>,
    habitsByDate: Map<LocalDate, Set<Long>>,
    events: List<CalendarEvent>,
    sessions: List<WorkoutSessionFull>,
    dailyRoutines: List<DailyRoutineWithExercises>,
    routineLogs: List<DailyRoutineLog>,
    habitNotesByHabitId: Map<Long, String>,
    today: LocalDate,
    settings: PromptSettings,
): String = buildDataSections(customHabits, habitsByDate, events, sessions, dailyRoutines, routineLogs, habitNotesByHabitId, today, settings).trim()

private fun buildDataSections(
    customHabits: List<CustomHabit>,
    habitsByDate: Map<LocalDate, Set<Long>>,
    events: List<CalendarEvent>,
    sessions: List<WorkoutSessionFull>,
    dailyRoutines: List<DailyRoutineWithExercises>,
    routineLogs: List<DailyRoutineLog>,
    habitNotesByHabitId: Map<Long, String>,
    today: LocalDate,
    settings: PromptSettings,
): String = buildString {
    if (settings.includeCustomHabits) {
        appendLine()
        appendLine("2. Calendar Habit Data")
        append(buildCalendarHabitDataSection(customHabits, habitsByDate, settings))

        appendLine()
        appendLine("3. Habit Summary")
        append(buildHabitSummarySection(customHabits, habitsByDate, today))
    }

    // Personal guidance the user wrote for themselves — kept out of the default prompt entirely
    // (not merely a section that renders empty) unless explicitly opted in.
    if (settings.includeHabitNotes) {
        appendLine()
        appendLine("4. Habit Notes")
        append(buildHabitNotesSection(customHabits, habitNotesByHabitId))
    }

    if (settings.includeEvents) {
        appendLine()
        appendLine("5. Events")
        append(buildEventsSection(events, settings))
    }

    if (settings.includeWorkoutData) {
        appendLine()
        appendLine("6. Gym Workout Data")
        append(buildGymWorkoutDataSection(sessions, settings))

        appendLine()
        appendLine("7. Mobility")
        append(buildMobilitySection(dailyRoutines, routineLogs, settings))
    }
}

/** Every habit's personal note (see HabitNote.kt), skipping habits with nothing written — only
 * ever included when [PromptSettings.includeHabitNotes] is explicitly on. */
private fun buildHabitNotesSection(customHabits: List<CustomHabit>, habitNotesByHabitId: Map<Long, String>): String = buildString {
    val withNotes = customHabits.filter { !habitNotesByHabitId[it.id].isNullOrBlank() }
    if (withNotes.isEmpty()) {
        appendLine("No habit notes written yet.")
        return@buildString
    }
    withNotes.forEach { habit ->
        appendLine()
        appendLine("${habit.emoji} ${habit.name}")
        appendLine(habitNotesByHabitId.getValue(habit.id).trim())
    }
}

/** Every habit, with every exact date it was recorded on (not a calculated "days ago" figure) —
 * the raw data the Habit Summary and any AI analysis are calculated from. */
private fun buildCalendarHabitDataSection(
    customHabits: List<CustomHabit>,
    habitsByDate: Map<LocalDate, Set<Long>>,
    settings: PromptSettings,
): String = buildString {
    if (customHabits.isEmpty()) {
        appendLine("No habits configured yet.")
        return@buildString
    }
    customHabits.forEach { habit ->
        appendLine()
        appendLine("${habit.emoji} ${habit.name}")
        val dates = habitsByDate.filterValues { habit.id in it }.keys.sorted()
        when {
            dates.isEmpty() -> appendLine("Never recorded.")
            settings.format == PromptFormat.COMPACT -> appendLine(dates.joinToString(", "))
            else -> dates.forEach { appendLine("* $it") }
        }
    }
}

/** One compact line per habit — current streak or last-time, Total (respecting its configured
 * period, see [totalForPeriod]), and (where that habit has the corresponding display value
 * enabled) 2 Week/90 Day Progress and Goal Progress — all calculated directly from the dates in the
 * Calendar Habit Data section above (not stored separately), reusing [totalForPeriod]/
 * [goalElapsedDays]/[goalProgress] so these figures can never drift from what the Calendar's own
 * Information section and Edit Habit preview show for the same habit — one calculation source, per
 * page 0.10's own rule. */
private fun buildHabitSummarySection(
    customHabits: List<CustomHabit>,
    habitsByDate: Map<LocalDate, Set<Long>>,
    today: LocalDate,
): String = buildString {
    if (customHabits.isEmpty()) {
        appendLine("No habits configured yet.")
        return@buildString
    }
    customHabits.forEach { habit ->
        val dates = habitsByDate.filterValues { habit.id in it }.keys.sorted()
        val total = totalForPeriod(dates, today, habit.totalPeriodMonths)
        val lastDate = dates.maxOrNull()
        val streakDays = if (habit.isStreakHabit) {
            val breakingIds = customHabits.streakConflictingHabitIds(habit.id)
            val streaks = computeHabitStreaks(habitsByDate, habit.id, breakingIds)
            currentHabitStreakLength(streaks, habitsByDate, habit.id, breakingIds)
        } else {
            null
        }

        val summary = if (habit.isStreakHabit) {
            "Current streak: $streakDays day(s) • Total: $total"
        } else {
            val lastText = if (lastDate == null) {
                "Never recorded"
            } else {
                val daysAgo = ChronoUnit.DAYS.between(lastDate, today)
                "Last time: " + if (daysAgo == 1L) "1 day ago" else "$daysAgo days ago"
            }
            "$lastText • Total: $total"
        }

        val extras = mutableListOf<String>()
        if (HabitDisplayValue.TWO_WEEK_PROGRESS in habit.displayValues) extras += goalProgress("2 Week", 14, streakDays ?: 0)
        if (HabitDisplayValue.NINETY_DAY_PROGRESS in habit.displayValues) extras += goalProgress("90 Day", 90, streakDays ?: 0)
        if (HabitDisplayValue.GOAL_PROGRESS in habit.displayValues) {
            val elapsed = goalElapsedDays(habit.goalStartMode, habit.goalStartDateEpochDay, streakDays ?: 0, lastDate, today)
            val completionDate = habit.goalCompletionDateEpochDay?.let(LocalDate::ofEpochDay)
            extras += if (elapsed == null) "Goal: Not started" else goalDisplaySegment(elapsed, habit.goalDurationDays, completionDate, today)
        }

        val extraText = if (extras.isEmpty()) "" else " • " + extras.joinToString(" • ")
        appendLine("${habit.emoji} ${habit.name} — $summary$extraText")
    }
}

/** Every recorded event/reminder, soonest/most-recent first: date, time range where set, title,
 * and description when present. */
private fun buildEventsSection(events: List<CalendarEvent>, settings: PromptSettings): String = buildString {
    var sorted = events.sortedWith(compareByDescending<CalendarEvent> { it.dateEpochDay }.thenByDescending { it.startMinuteOfDay })
    if (!settings.includeHistoricalData) sorted = sorted.take(10)
    if (sorted.isEmpty()) {
        appendLine("No events recorded.")
        return@buildString
    }
    sorted.forEach { event ->
        val date = LocalDate.ofEpochDay(event.dateEpochDay)
        val time = eventTimeLabel(event)
        appendLine("$date" + (time?.let { " $it" } ?: "") + " — ${event.title}")
        if (event.description.isNotBlank()) appendLine("  ${event.description}")
    }
}

private fun eventTimeLabel(event: CalendarEvent): String? {
    if (event.startMinuteOfDay == NO_TIME_MINUTE) return null
    val start = "%02d:%02d".format(event.startMinuteOfDay / 60, event.startMinuteOfDay % 60)
    if (event.endMinuteOfDay == NO_TIME_MINUTE) return start
    val end = "%02d:%02d".format(event.endMinuteOfDay / 60, event.endMinuteOfDay % 60)
    return "$start–$end"
}

/**
 * Every recorded workout, most recent first. A strength day lists each exercise's full per-set
 * weight breakdown (the same setLog data the Expanded Workout table itself reads, not just the
 * older single-value weight field), sets/reps, rest, New Weight and Previous Weight — the last
 * looked up from this same already-loaded [sessions] list via [previousEntryFor] rather than a
 * fresh query, so the AI doesn't have to reconstruct it by scanning the rest of the history
 * itself. A Run day lists its distance/pace/splits instead.
 */
private fun buildGymWorkoutDataSection(sessions: List<WorkoutSessionFull>, settings: PromptSettings): String = buildString {
    var sorted = sessions.sortedByDescending { it.session.dateEpochDay }
    if (!settings.includeHistoricalData) sorted = sorted.take(5)
    if (sorted.isEmpty()) {
        appendLine("No workout sessions recorded yet.")
        return@buildString
    }
    sorted.forEach { full ->
        appendLine()
        val date = LocalDate.ofEpochDay(full.session.dateEpochDay)
        appendLine("$date" + (full.session.label?.let { " — $it" } ?: ""))
        val run = full.run
        when {
            run != null -> appendLine(runSummaryText(run))
            full.entries.isEmpty() -> appendLine("(no exercises logged)")
            else -> full.entries.forEach { e ->
                val sets = parseSetLog(e.setLog).ifEmpty { legacySetsFrom(e.weight, e.sets) }
                val weightText = if (sets.isNotEmpty()) formatSetsSeries(sets) else e.weight.ifBlank { "?" }
                val previous = previousEntryFor(sessions, e.name, full.session)
                val previousText = previous?.let { p ->
                    val pSets = parseSetLog(p.setLog).ifEmpty { legacySetsFrom(p.weight, p.sets) }
                    (if (pSets.isNotEmpty()) formatSetsSeries(pSets) else p.weight.ifBlank { null })
                }

                val parts = mutableListOf("Weight $weightText")
                if (e.sets.isNotBlank()) parts += e.sets
                if (e.rest.isNotBlank()) parts += "Rest ${e.rest}"
                if (e.newWeight.isNotBlank()) parts += "New Weight ${e.newWeight}"
                parts += "Previous Weight " + (previousText ?: "—")
                appendLine("${e.name} — ${parts.joinToString(" — ")}")
                if (e.notes.isNotBlank()) appendLine("  Notes: ${e.notes}")
            }
        }
    }
}

private fun formatSetsSeries(sets: List<CompletedSet>): String =
    sets.joinToString(" × ") { it.weightKg?.let(::formatWeight) ?: "?" }

private fun runSummaryText(run: RunSession): String {
    val parts = listOfNotNull(
        run.distance.takeIf { it.isNotBlank() }?.let { "Distance $it" },
        run.movingTime.takeIf { it.isNotBlank() }?.let { "Moving time $it" },
        run.elapsedTime.takeIf { it.isNotBlank() }?.let { "Elapsed time $it" },
        run.avgPace.takeIf { it.isNotBlank() }?.let { "Avg pace $it" },
        run.split400m.takeIf { it.isNotBlank() }?.let { "400m split $it" },
        run.splitHalfMile.takeIf { it.isNotBlank() }?.let { "½ mile split $it" },
        run.split1km.takeIf { it.isNotBlank() }?.let { "1km split $it" },
        run.split1Mile.takeIf { it.isNotBlank() }?.let { "1 mile split $it" },
        run.elevationGain.takeIf { it.isNotBlank() }?.let { "Elevation gain $it" },
        run.maxSpeed.takeIf { it.isNotBlank() }?.let { "Max speed $it" },
    )
    val text = if (parts.isEmpty()) "Run (no stats recorded)" else "Run — " + parts.joinToString(" • ")
    return if (run.notes.isNotBlank()) "$text\n  Notes: ${run.notes}" else text
}

/** Same lookup as [com.example.a2.data.GymRepository.previousEntryForExercise] (same exercise
 * name, excluding this session, dated on-or-before it, most recent first) — recomputed in-memory
 * over the already-loaded [sessions] list rather than issuing a fresh query for every entry. */
private fun previousEntryFor(sessions: List<WorkoutSessionFull>, exerciseName: String, currentSession: WorkoutSession): WorkoutEntry? =
    sessions
        .filter { it.session.id != currentSession.id && it.session.dateEpochDay <= currentSession.dateEpochDay }
        .sortedWith(compareByDescending<WorkoutSessionFull> { it.session.dateEpochDay }.thenByDescending { it.session.id })
        .firstNotNullOfOrNull { s -> s.entries.firstOrNull { e -> e.name == exerciseName } }

/** Every day each Daily Mobility routine was logged as done, most recent first — the routine
 * itself is defined once (see DailyRoutine) and logged per date, not duplicated per session like a
 * strength/run workout. */
private fun buildMobilitySection(
    dailyRoutines: List<DailyRoutineWithExercises>,
    routineLogs: List<DailyRoutineLog>,
    settings: PromptSettings,
): String = buildString {
    if (dailyRoutines.isEmpty()) {
        appendLine("No mobility routine configured.")
        return@buildString
    }
    dailyRoutines.forEach { routine ->
        appendLine()
        appendLine(routine.routine.name)
        var dates = routineLogs.filter { it.routineId == routine.routine.id }
            .map { LocalDate.ofEpochDay(it.dateEpochDay) }
            .sortedDescending()
        if (!settings.includeHistoricalData) dates = dates.take(10)
        if (dates.isEmpty()) {
            appendLine("Never recorded.")
        } else {
            appendLine("${dates.size} session(s) logged. Dates: " + dates.joinToString(", "))
        }
    }
}

/**
 * Builds the analysis-instructions half of "1. AI Prompt": the streak habit gets its own paragraph and
 * every other habit a short generic instruction, so a renamed or extra habit doesn't fall through unnoticed.
 */
private fun buildAnalysisInstructions(customHabits: List<CustomHabit>): String = buildString {
    append(GENERAL_INSTRUCTIONS.trim())
    appendLine()

    val streakHabit = customHabits.firstOrNull { it.isStreakHabit }
    val genericHabits = customHabits.filterNot { it == streakHabit }

    if (streakHabit != null) {
        appendLine()
        appendLine("${streakHabit.emoji} ${streakHabit.name} (Streak habit)")
        appendLine(
            "Using its Habit Summary streak figure, quickly explain: the current streak; whether the current " +
                "pattern is improving; how this week compares with previous periods; what the combination of my other " +
                "habits suggests; possible improvements in focus, energy, sleep, mood and general wellbeing; and what " +
                "I should do next. Focus on the overall pattern, not just the current number — do not claim that a " +
                "specific number of days guarantees a particular physical or mental outcome.",
        )
    }

    if (genericHabits.isNotEmpty()) {
        appendLine()
        appendLine("Every other habit (" + genericHabits.joinToString(", ") { "${it.emoji} ${it.name}" } + ")")
        appendLine(
            "For each, briefly note how many times it was recorded, when it was last recorded, and whether frequency " +
                "is increasing, decreasing or steady — keep this short.",
        )
    }

    appendLine()
    append(WORKOUT_ANALYSIS_INSTRUCTIONS.trim())
    appendLine()
    appendLine()
    append(CORRELATION_INSTRUCTIONS.trim())
    appendLine()
    appendLine()
    append(WEEKLY_STATUS_INSTRUCTIONS.trim())
}
