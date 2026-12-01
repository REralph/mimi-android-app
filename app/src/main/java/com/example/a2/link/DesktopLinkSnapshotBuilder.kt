package com.example.a2.link

import android.content.Context
import android.os.Build
import com.example.a2.care.CareRepository
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.DreamStatus
import com.example.a2.data.FourthBetterShifts
import com.example.a2.data.LifeSettingsRepository
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.scheduleLabel
import com.example.a2.ui.calendar.visibleUpcomingItems
import com.example.a2.ui.gym.parseSetLog
import java.time.LocalDate
import kotlinx.coroutines.flow.first

private val HISTORY_START: LocalDate = LocalDate.of(2000, 1, 1)
private val HISTORY_END: LocalDate = LocalDate.of(2100, 1, 1)

/**
 * Reads the phone's current data and turns it into the [LinkSnapshot] the desktop receives. Strictly
 * read-only: nothing here writes to the database. Habits come through [CustomHabitRepository] so the
 * Streak designation is the same effective one the phone's own screens use, and the Upcoming list is
 * worked out here with the phone's own [visibleUpcomingItems] — the desktop never re-implements task
 * recurrence.
 */
class DesktopLinkSnapshotBuilder(context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.getInstance(appContext)

    suspend fun build(): LinkSnapshot {
        val today = LocalDate.now()
        val habitRepository = CustomHabitRepository(db.customHabitDao())

        val habits = habitRepository.allHabitsOnce()
        val logs = habitRepository.habitsInRange(HISTORY_START, HISTORY_END).first()

        val events = db.eventDao().eventsInRange(HISTORY_START.toEpochDay(), HISTORY_END.toEpochDay()).first()

        // Items completed today are hidden from Upcoming by the phone itself — mirror that.
        val completedTodayKeys = buildSet {
            db.recurringTaskDao().allCompletionsWithTask().first()
                .filter { it.completion.completedDateEpochDay == today.toEpochDay() }
                .forEach { add("task-${it.task.id}") }
            db.eventDao().allCompletionsWithEvent().first()
                .filter { it.completion.completedDateEpochDay == today.toEpochDay() }
                .forEach { add("event-${it.event.id}") }
        }
        val upcoming = visibleUpcomingItems(
            tasks = db.recurringTaskDao().activeTasks().first(),
            events = db.eventDao().activeEvents().first(),
            today = today,
            completedTodayKeys = completedTodayKeys,
        ).map { item ->
            when (item) {
                is UpcomingItem.TaskItem -> LinkUpcoming(item.id, item.title, item.date.toEpochDay(), "TASK", scheduleLabel(item.task))
                is UpcomingItem.EventItem -> LinkUpcoming(
                    item.id, item.title, item.date.toEpochDay(), "EVENT",
                    item.event.repeatIntervalDays?.let { "Every $it days" },
                )
            }
        }

        val dreamDao = db.dreamDao()
        val dreams = (dreamDao.dreamsByStatus(DreamStatus.SAVED).first() + dreamDao.dreamsByStatus(DreamStatus.DRAFT).first())
            .map(::linkDream)

        val workouts = db.gymDao().sessionsFull().first().map { full ->
            LinkWorkout(
                id = full.session.id,
                dateEpochDay = full.session.dateEpochDay,
                label = full.session.label,
                durationSeconds = full.session.durationSeconds,
                exercises = full.entries.map { entry ->
                    LinkExercise(
                        name = entry.name,
                        plannedWeight = entry.weight,
                        plannedSets = entry.sets,
                        notes = entry.notes,
                        sets = parseSetLog(entry.setLog).map { LinkSet(it.weightKg, it.reps) },
                    )
                },
                runSummary = full.run?.let { run ->
                    listOf(run.distance, run.movingTime, run.avgPace).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { null }
                },
            )
        }

        // When the user works, from their Fourth Better app (empty if it isn't there or hasn't read a rota).
        val work = FourthBetterShifts.load(appContext)

        return LinkSnapshot(
            generatedAtMillis = System.currentTimeMillis(),
            todayEpochDay = today.toEpochDay(),
            deviceName = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.joinToString(" "),
            dateOfBirthEpochDay = LifeSettingsRepository.getInstance(appContext).dateOfBirth.value?.toEpochDay(),
            earliestTrackedEpochDay = habitRepository.earliestTrackedDate().first()?.toEpochDay(),
            habits = linkHabits(habits),
            habitLogs = linkHabitLogs(logs, habits),
            events = events.map { LinkEvent(it.id, it.title, it.dateEpochDay, it.startMinuteOfDay, it.completed) },
            upcoming = upcoming,
            dreams = dreams,
            workouts = workouts,
            workShifts = linkWorkShifts(work),
            workCoveredDays = linkWorkCoveredDays(work),
            care = CareRepository.getInstance(appContext).wire(),
            features = listOf(LINK_FEATURE_CARE_STAMPS, LINK_FEATURE_BEGUN_SUPPLEMENTS, LINK_FEATURE_ADDED_SUPPLEMENTS),
        )
    }
}
