package com.example.a2.voice

import android.content.Context
import com.example.a2.data.AppDatabase
import com.example.a2.data.CountdownSettings
import com.example.a2.data.DayOffCountdownRepository
import com.example.a2.data.FourthBetterShifts
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.WorkSchedule
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The assistant's view of this phone: the work times Fourth Better shares, the workouts, the events and tasks in the database, and the 👾 countdown's settings. Read-only. */
class AppAssistantSource(context: Context) : AssistantSource {
    private val appContext = context.applicationContext

    override suspend fun workSchedule(): WorkSchedule = withContext(Dispatchers.IO) { FourthBetterShifts.load(appContext) }

    override suspend fun trainedDays(): Set<LocalDate> = withContext(Dispatchers.IO) {
        AppDatabase.getInstance(appContext).gymDao().sessionsFull().first().map { LocalDate.ofEpochDay(it.session.dateEpochDay) }.toSet()
    }

    /** The events on [date], and the tasks due that day — or, for today, every task due by today (an overdue one is marked so). */
    override suspend fun agenda(date: LocalDate): AgendaDay = withContext(Dispatchers.IO) {
        val db = AppDatabase.getInstance(appContext)
        val day = date.toEpochDay()
        val today = LocalDate.now().toEpochDay()
        val events = db.eventDao().activeEvents().first()
            .filter { it.dateEpochDay == day }
            .map { event ->
                AgendaItem(event.title, event.startMinuteOfDay.takeIf { it != NO_TIME_MINUTE }?.let { LocalTime.of(it / 60, it % 60) })
            }
        val tasks = db.recurringTaskDao().activeTasks().first()
            .filter { if (day == today) it.nextDueDateEpochDay <= day else it.nextDueDateEpochDay == day }
            .map { AgendaItem(it.name, overdue = it.nextDueDateEpochDay < today) }
        AgendaDay(events, tasks)
    }

    override fun countdownSettings(): CountdownSettings = DayOffCountdownRepository.getInstance(appContext).settings.value
}
