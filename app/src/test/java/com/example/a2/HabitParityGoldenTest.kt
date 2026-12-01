package com.example.a2

import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitCheckIn
import com.example.a2.data.CustomHabitDao
import com.example.a2.data.CustomHabitLastLogged
import com.example.a2.data.CustomHabitLog
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.CustomHabitTotalCount
import com.example.a2.data.GoalStartMode
import com.example.a2.data.HabitDisplayValue
import com.example.a2.link.LinkSnapshot
import com.example.a2.link.linkHabitLogs
import com.example.a2.link.linkHabits
import com.example.a2.ui.calendar.HabitStatsTracker
import com.example.a2.ui.calendar.habitDisplayLine
import com.example.a2.ui.calendar.habitOverviewNumbers
import com.example.a2.ui.calendar.totalForPeriod
import com.example.a2.ui.calendar.withStreakBackfill
import java.io.File
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "What does the phone show?", written down. Runs the phone's REAL habit code — CustomHabitRepository,
 * HabitStatsTracker, habitDisplayLine, withStreakBackfill, exactly as the Calendar screens combine them —
 * over a fake in-memory database, for several awkward scenarios, and records for each: the Information
 * lines and the Calendar's dots. It writes them to build/parity/habit-parity.json together with the
 * snapshot the phone would send for the same data. The desktop project's parity test loads that file,
 * feeds the snapshot to the desktop app and requires it to produce the same lines and dots — so the
 * two apps can't quietly disagree about a habit.
 */
class HabitParityGoldenTest {
    @Serializable
    data class Scenario(
        val name: String,
        val todayEpochDay: Long,
        val snapshot: LinkSnapshot,
        /** The Information card, one line per shown habit, in the phone's order. */
        val infoLines: List<String>,
        /** Per date: the habit ids whose dots the phone paints, in order. Dates with none are omitted. */
        val dots: Map<Long, List<Long>>,
        /** First and last date the dots were captured over (inclusive), as epoch days. */
        val dotsFrom: Long,
        val dotsTo: Long,
        /** Month Overview's small numbers (see habitOverviewNumbers) for every year the dots cover: per date, habit id -> the number printed in that habit's square. Dates with none are omitted. */
        val numbers: Map<Long, Map<Long, Int>> = emptyMap(),
    )

    @Serializable
    data class ParityFile(val scenarios: List<Scenario>)

    private val today = LocalDate.of(2026, 10, 15)
    private fun day(offset: Int) = today.plusDays(offset.toLong())

    // ---- A fake database behind the real repository ----

    private class FakeDao(
        habits: List<CustomHabit>,
        private val logs: List<CustomHabitLog>,
        private val checkIns: List<Long>,
    ) : CustomHabitDao {
        private val habits = habits.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        override fun allHabits(): Flow<List<CustomHabit>> = flowOf(habits)
        override suspend fun allHabitsOnce(): List<CustomHabit> = habits
        override suspend fun insertHabit(habit: CustomHabit): Long = error("read-only fake")
        override suspend fun updateHabit(habit: CustomHabit) = error("read-only fake")
        override suspend fun deleteHabit(habit: CustomHabit) = error("read-only fake")
        override fun logsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<CustomHabitLog>> =
            flowOf(logs.filter { it.dateEpochDay in startEpochDay..endEpochDay })
        override fun logsForDateFlow(epochDay: Long): Flow<List<CustomHabitLog>> = flowOf(logs.filter { it.dateEpochDay == epochDay })
        override suspend fun deleteLog(epochDay: Long, habitId: Long) = error("read-only fake")
        override suspend fun insertLog(log: CustomHabitLog) = error("read-only fake")
        override fun lastLoggedPerHabit(): Flow<List<CustomHabitLastLogged>> =
            flowOf(logs.groupBy { it.habitId }.map { (id, l) -> CustomHabitLastLogged(id, l.maxOf { it.dateEpochDay }) })
        override fun totalCountPerHabit(): Flow<List<CustomHabitTotalCount>> =
            flowOf(logs.groupBy { it.habitId }.map { (id, l) -> CustomHabitTotalCount(id, l.size) })
        override suspend fun markCheckedIn(checkIn: CustomHabitCheckIn) = error("read-only fake")
        override fun checkedInCountFlow(epochDay: Long): Flow<Int> = flowOf(checkIns.count { it == epochDay })
        override suspend fun checkedInCount(epochDay: Long): Int = checkIns.count { it == epochDay }
        override fun earliestTrackedDateFlow(): Flow<Long?> = flowOf((logs.map { it.dateEpochDay } + checkIns).minOrNull())
    }

    private fun habit(
        id: Long,
        name: String,
        streak: Boolean = false,
        breaks: Long? = null,
        linked: Boolean = true,
        show: Boolean = true,
        values: Set<HabitDisplayValue> = setOf(HabitDisplayValue.LAST_TIME),
        months: Int? = null,
        goalDays: Int = 90,
        mode: GoalStartMode = GoalStartMode.LAST_RECORDED,
        goalStart: LocalDate? = null,
        goalEnd: LocalDate? = null,
    ) = CustomHabit(
        id = id, emoji = "E$id", name = name, nickname = name, colorArgb = (0xFF000000L + id * 4321).toInt(),
        showInInformation = show, sortOrder = id.toInt(), isStreakHabit = streak, breaksStreakOfHabitId = breaks,
        displayValues = values, linkedToCalendar = linked, totalPeriodMonths = months, goalDurationDays = goalDays,
        goalStartMode = mode, goalStartDateEpochDay = goalStart?.toEpochDay(), goalCompletionDateEpochDay = goalEnd?.toEpochDay(),
    )

    /** Habits shaped like a real setup: a Streak habit with Streak/Total/CURRENT_STREAK goal, a habit
     * linked to it, goal habits in every start mode, hidden and unlinked ones, retired display values. */
    private fun realisticHabits(streakDesignated: Boolean = true, doomscrollingLinks: Boolean = true) = listOf(
        habit(1, "Streak", streak = streakDesignated, values = setOf(HabitDisplayValue.STREAK, HabitDisplayValue.TOTAL), months = 2,
            goalDays = 90, mode = GoalStartMode.CURRENT_STREAK, goalEnd = day(40)),
        habit(2, "Doomscrolling", breaks = if (doomscrollingLinks) 1 else null, values = setOf(HabitDisplayValue.LAST_TIME, HabitDisplayValue.TOTAL)),
        habit(3, "Sweets", values = setOf(HabitDisplayValue.GOAL_PROGRESS, HabitDisplayValue.MONTHLY_TOTAL, HabitDisplayValue.TWO_MONTH_TOTAL),
            goalDays = 60, goalEnd = day(20)),
        habit(4, "Junk", values = setOf(HabitDisplayValue.GOAL_PROGRESS), goalDays = 60, mode = GoalStartMode.CHOSEN_DATE,
            goalStart = day(-45), goalEnd = day(-5)), // overdue
        habit(5, "Gym", values = setOf(HabitDisplayValue.LAST_TIME, HabitDisplayValue.TOTAL), months = 3),
        habit(6, "Drink", show = false, values = emptySet()),
        habit(7, "Running", linked = false, values = setOf(
            HabitDisplayValue.LAST_DATE, HabitDisplayValue.TWO_WEEK_PROGRESS, HabitDisplayValue.NINETY_DAY_PROGRESS, HabitDisplayValue.LAST_TIME)),
        habit(8, "Reading", linked = false, values = setOf(HabitDisplayValue.GOAL_PROGRESS, HabitDisplayValue.TOTAL), months = 1,
            goalDays = 30, mode = GoalStartMode.TODAY, goalStart = day(-12)),
        habit(9, "Empty line", values = emptySet()), // shown, but nothing selected: just its emoji
    )

    private fun realisticLogs(seed: Int, spanDays: Int = 260): Pair<List<CustomHabitLog>, List<Long>> {
        val rng = Random(seed)
        val logs = mutableSetOf<Pair<Long, Long>>() // (epochDay, habitId)
        for (offset in spanDays downTo 0) {
            val d = day(-offset).toEpochDay()
            if (rng.nextDouble() < 0.10) logs += d to 2
            if (rng.nextDouble() < 0.40) logs += d to 3
            if (rng.nextDouble() < 0.05) logs += d to 4
            if (rng.nextDouble() < 0.30) logs += d to 5
            if (rng.nextDouble() < 0.04) logs += d to 6
            if (rng.nextDouble() < 0.35) logs += d to 7
            if (rng.nextDouble() < 0.30) logs += d to 8
            if (rng.nextDouble() < 0.04) logs += d to 1 // an explicit Streak record, sometimes beside another habit
        }
        logs += day(0).toEpochDay() to 3 // a conflicting habit TODAY
        logs += day(3).toEpochDay() to 5 // a record dated in the future
        val checkIns = listOf(day(-spanDays - 20).toEpochDay(), day(-spanDays - 5).toEpochDay(), day(-100).toEpochDay())
        return logs.map { CustomHabitLog(it.first, it.second) } to checkIns
    }

    // ---- Run the phone's own code ----

    private fun runPhone(name: String, habits: List<CustomHabit>, logs: List<CustomHabitLog>, checkIns: List<Long>): Scenario = runBlocking {
        val repository = CustomHabitRepository(FakeDao(habits, logs, checkIns))
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        try {
            val customHabits = repository.allHabits().stateIn(scope, SharingStarted.Eagerly, emptyList())
            val tracker = HabitStatsTracker(repository, scope, customHabits, MutableStateFlow(today))

            var lastLogged = emptyMap<Long, LocalDate>()
            var recorded = emptyMap<Long, List<LocalDate>>()
            var streaks = emptyMap<Long, Int>()
            var streakId: Long? = null
            var conflicting = emptySet<Long>()
            var earliest: LocalDate? = null
            val jobs = listOf(
                scope.launch { tracker.lastLoggedPerHabit.collect { lastLogged = it } },
                scope.launch { tracker.recordedDatesPerHabit.collect { recorded = it } },
                scope.launch { tracker.habitStreaks.collect { streaks = it } },
                scope.launch { tracker.streakHabitId.collect { streakId = it } },
                scope.launch { tracker.streakConflictingIds.collect { conflicting = it } },
                scope.launch { tracker.earliestTrackedDate.collect { earliest = it } },
            )
            delay(150) // let every flow settle

            // The Information card — the same loop InformationBox runs.
            val infoLines = customHabits.value.filter { it.showInInformation }.map { habit ->
                habitDisplayLine(
                    emoji = habit.emoji,
                    displayValues = habit.displayValues,
                    goalDurationDays = habit.goalDurationDays,
                    goalStartMode = habit.goalStartMode,
                    goalStartDateEpochDay = habit.goalStartDateEpochDay,
                    goalCompletionDateEpochDay = habit.goalCompletionDateEpochDay,
                    streakDays = streaks[habit.id] ?: 0,
                    lastDate = lastLogged[habit.id],
                    total = totalForPeriod(recorded[habit.id] ?: emptyList(), today, habit.totalPeriodMonths),
                    totalPeriodMonths = habit.totalPeriodMonths,
                    today = today,
                )
            }

            // The Calendar's dots — CalendarViewModel's month flow over one long range, then the
            // screen's "linked habits recorded that day, in habit order" filter.
            val raw = repository.habitsInRange(LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)).first()
            val from = ((logs.map { it.dateEpochDay } + checkIns).minOrNull()?.let(LocalDate::ofEpochDay) ?: today).minusDays(3)
            val to = ((logs.map { it.dateEpochDay }).maxOrNull()?.let(LocalDate::ofEpochDay)?.takeIf { it.isAfter(today) } ?: today).plusDays(5)
            val painted = withStreakBackfill(raw, streakId, conflicting, earliest, from, to, today)
            val dots = HashMap<Long, List<Long>>()
            var d = from
            while (!d.isAfter(to)) {
                val ids = painted[d].orEmpty()
                val shown = customHabits.value.filter { it.linkedToCalendar && it.id in ids }.map { it.id }
                if (shown.isNotEmpty()) dots[d.toEpochDay()] = shown
                d = d.plusDays(1)
            }

            // Month Overview's small numbers — what CalendarViewModel.overviewNumbers works out for each year in turn.
            val numbers = HashMap<Long, Map<Long, Int>>()
            for (year in from.year..to.year) {
                habitOverviewNumbers(recorded, streakId, year, today).forEach { (date, byHabit) -> numbers[date.toEpochDay()] = byHabit }
            }

            jobs.forEach { it.cancel() }
            val effectiveHabits = repository.allHabitsOnce()
            Scenario(
                name = name,
                todayEpochDay = today.toEpochDay(),
                snapshot = LinkSnapshot(
                    generatedAtMillis = 0,
                    todayEpochDay = today.toEpochDay(),
                    deviceName = "parity",
                    earliestTrackedEpochDay = earliest?.toEpochDay(),
                    habits = linkHabits(effectiveHabits),
                    habitLogs = linkHabitLogs(raw, effectiveHabits),
                ),
                infoLines = infoLines,
                dots = dots,
                dotsFrom = from.toEpochDay(),
                dotsTo = to.toEpochDay(),
                numbers = numbers,
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun writeTheGoldenFileForTheDesktopParityTest() {
        val (logs, checkIns) = realisticLogs(seed = 11)
        val (moreLogs, _) = realisticLogs(seed = 29, spanDays = 120)
        val scenarios = listOf(
            runPhone("typical setup", realisticHabits(), logs, checkIns),
            runPhone("another history", realisticHabits(), moreLogs, emptyList()),
            // Streak's designation flag lost AND nothing links to it: no Streak habit at all.
            runPhone("no Streak habit", realisticHabits(streakDesignated = false, doomscrollingLinks = false), logs, checkIns),
            // Flag lost, but Doomscrolling is linked to it: the phone recovers the designation in memory.
            runPhone("designation recovered from a linked habit", realisticHabits(streakDesignated = false, doomscrollingLinks = true), logs, checkIns),
            runPhone("no habits at all", emptyList(), emptyList(), emptyList()),
            runPhone("habits but nothing ever recorded", realisticHabits(), emptyList(), emptyList()),
            runPhone("only check-ins", realisticHabits(), emptyList(), listOf(day(-40).toEpochDay(), day(-3).toEpochDay())),
        )

        // The golden must not be vacuous.
        val typical = scenarios.first()
        assertTrue(typical.infoLines.size >= 7)
        assertTrue(typical.infoLines.any { it.contains("Streak: ") })
        assertTrue(typical.infoLines.any { it.contains("Overdue") })
        assertTrue(typical.dots.values.any { it.contains(1L) })
        assertEquals(emptyList<String>(), scenarios.first { it.name == "no habits at all" }.infoLines)
        // Without a designated Streak habit only the days Streak was actually RECORDED show its dot; with
        // one, every other conflict-free day gets it too.
        val explicitStreakDays = logs.filter { it.habitId == 1L }.map { it.dateEpochDay }.toSet().size
        assertEquals(explicitStreakDays, scenarios.first { it.name == "no Streak habit" }.dots.values.count { it.contains(1L) })
        assertTrue(typical.dots.values.count { it.contains(1L) } > explicitStreakDays)
        // ...and so must the numbers: Streak's run lengths AND the days-since-previous of the other habits.
        assertTrue("no Streak run length among the numbers", typical.numbers.values.any { it.containsKey(1L) })
        assertTrue("no days-since-previous number for the other habits", typical.numbers.values.any { it.keys.any { id -> id != 1L } })

        val out = File("build/parity").apply { mkdirs() }.resolve("habit-parity.json")
        out.writeText(Json { encodeDefaults = true }.encodeToString(ParityFile(scenarios)))
        println("Wrote ${scenarios.size} parity scenarios to ${out.absolutePath}")
    }
}
