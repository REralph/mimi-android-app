package com.example.a2.ui.calendar

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarExtras
import com.example.a2.data.CalendarExtrasRepository
import com.example.a2.data.CalendarInformationSettings
import com.example.a2.data.CalendarInformationSettingsRepository
import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.EventRepository
import com.example.a2.data.FourthBetterShifts
import com.example.a2.data.GoalStartMode
import com.example.a2.data.HabitDisplayValue
import com.example.a2.data.RecurringTask
import com.example.a2.data.RecurringTaskRepository
import com.example.a2.care.careDayOf
import com.example.a2.care.followCareDay
import com.example.a2.data.WorkSchedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val MORNING_PROMPT_HOUR = 6
private const val DATE_CHECK_INTERVAL_MS = 60_000L

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = EventRepository(application, AppDatabase.getInstance(application).eventDao())
    private val customHabitRepository = CustomHabitRepository(AppDatabase.getInstance(application).customHabitDao())
    private val taskRepository = RecurringTaskRepository(application, AppDatabase.getInstance(application).recurringTaskDao())
    private val informationSettingsRepository = CalendarInformationSettingsRepository.getInstance(application)
    private val extrasRepository = CalendarExtrasRepository.getInstance(application)

    /** Habits/Events/Tasks cards' independent expand/collapse state (page 0.3) — persisted, so
     * reopening Calendar preserves whatever the user last chose for each. */
    val informationSettings: StateFlow<CalendarInformationSettings> = informationSettingsRepository.settings

    /** The month in view: the one the grid's weeks mostly belong to as it scrolls (see [monthShownAt]), or the one an arrow or Today has just asked it to scroll to. It is the month named above the grid. */
    private val _displayedMonth = MutableStateFlow(YearMonth.now())
    val displayedMonth: StateFlow<YearMonth> = _displayedMonth

    /**
     * The day the Supplements and the Skin care count as today (2026-11-28): the same as [today] except from midnight to 03:00, when the evening still going is the day before's (see [careDayOf]) — so what is ticked
     * then lands on that day instead of on a new date whose evening has not begun. It moves on by itself at 03:00, and the day selected moves with it if it is the one that was selected.
     */
    private val _careToday = MutableStateFlow(careDayOf(LocalDateTime.now()))
    val careToday: StateFlow<LocalDate> = _careToday

    /** The day picked on the Calendar: the care day to begin with (a late night is still the day before until 03:00). */
    private val _selectedDate = MutableStateFlow(_careToday.value)
    val selectedDate: StateFlow<LocalDate> = _selectedDate

    private val _showMorningPrompt = MutableStateFlow(false)
    val showMorningPrompt: StateFlow<Boolean> = _showMorningPrompt

    // Ticks forward whenever the real-world date rolls over, so "today"-relative flows (today's
    // events, the Information section) advance on their own in a long-lived session instead of
    // staying pinned to whatever date the ViewModel happened to be created on.
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today

    val datesWithEventsInMonth: StateFlow<Set<LocalDate>> = _displayedMonth
        .flatMapLatest { month ->
            repository.eventDatesInMonth(month.atDay(1), month.atEndOfMonth())
        }
        .combine(_displayedMonth) { epochDays, _ -> epochDays.map { LocalDate.ofEpochDay(it) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val customHabits: StateFlow<List<CustomHabit>> = customHabitRepository.allHabits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Current streak/last-logged/total for every habit, shared with ManageHabitsViewModel's Edit
     * Habit live preview so the two screens can never compute a habit's numbers differently — see
     * HabitStatsTracker.kt. */
    private val habitStats = HabitStatsTracker(customHabitRepository, viewModelScope, customHabits, _today)
    private val streakHabitId: StateFlow<Long?> = habitStats.streakHabitId
    private val streakConflictingHabitIds: StateFlow<Set<Long>> = habitStats.streakConflictingIds
    private val earliestTrackedDate: StateFlow<LocalDate?> = habitStats.earliestTrackedDate

    /** Which habits were done on each day of the weeks on show. The grid scrolls through the weeks, so what is on show reaches well into the months beside the one in view: the days asked for are [gridDataRange] of it. */
    val habitsInView: StateFlow<Map<LocalDate, Set<Long>>> = _displayedMonth
        .flatMapLatest { month ->
            val (rangeStart, rangeEnd) = gridDataRange(month)
            combine(
                customHabitRepository.habitsInRange(rangeStart, rangeEnd),
                streakHabitId,
                streakConflictingHabitIds,
                earliestTrackedDate,
                _today,
            ) { raw, streakId, conflictingIds, trackedStart, today ->
                withStreakBackfill(raw, streakId, conflictingIds, trackedStart, rangeStart, rangeEnd, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val selectedDateHabits: StateFlow<Set<Long>> = _selectedDate
        .flatMapLatest { date -> customHabitRepository.habitsForDateFlow(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // When the user works, as shared by their Fourth Better app (read-only; empty if it isn't there).
    private val _workSchedule = MutableStateFlow(WorkSchedule.EMPTY)
    val workSchedule: StateFlow<WorkSchedule> = _workSchedule

    /** What places repeating things on their smart days: the day chosen per title and when the user works. */
    private val smartDayContext: StateFlow<SmartDayContext> =
        combine(extrasRepository.extras, _workSchedule) { extras, schedule -> SmartDayContext(extras, schedule) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SmartDayContext(extrasRepository.extras.value, WorkSchedule.EMPTY))

    /** Every not-yet-completed event, regardless of date (see EventDao.activeEvents — an overdue
     * one-time event must keep showing, not silently vanish). Feeds [upcomingItems] below; nothing
     * else needs the raw list on its own any more now that Events and Tasks share one combined
     * section (see UpcomingSection.kt). */
    private val activeEvents: StateFlow<List<CalendarEvent>> = repository.activeEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Every active task — due, overdue and upcoming alike (see RecurringTaskDao.activeTasks).
     * Completed tasks never appear here: completing one immediately advances
     * [RecurringTask.nextDueDateEpochDay] to its next occurrence, or — for a one-time task —
     * deactivates it. Recomputes on every write to the tasks table (Room's Flow), so this needs no
     * separate manual refresh. */
    private val visibleTasks: StateFlow<List<RecurringTask>> = taskRepository.activeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The combined Upcoming section's History (page 0.3) — every logged task and event
     * completion, merged and sorted newest first (see [upcomingHistory]). */
    val upcomingHistoryEntries: StateFlow<List<UpcomingHistoryEntry>> =
        combine(taskRepository.completionHistory(), repository.completionHistory()) { taskCompletions, eventCompletions ->
            upcomingHistory(taskCompletions, eventCompletions)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The combined Upcoming section's active list (page 0.3, DevId 0.14) — every visible task and
     * event occurrence merged into one chronological stream, each item's own visibility window
     * applied (see [visibleUpcomingItems]). This is the one place Tasks and Events are actually
     * merged; both keep their own separate tables/repositories underneath. Anything completed
     * today is passed in so it disappears the instant it's checked off, next occurrence included. */
    val upcomingItems: StateFlow<List<UpcomingItem>> =
        combine(visibleTasks, activeEvents, _today, upcomingHistoryEntries, smartDayContext) { tasks, events, today, history, smart ->
            val completedTodayKeys = history.filter { it.completedDate == today }.map { it.itemKey }.toSet()
            visibleUpcomingItems(tasks, events, today, completedTodayKeys, smart, leadStyle = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Every repeating task and event, each title once, the soonest first — the Journal's "Repeating" row (see [recurringThings]); unlike [upcomingItems] it is not held back by a lead window. */
    val recurringItems: StateFlow<List<UpcomingItem>> =
        combine(visibleTasks, activeEvents, _today, smartDayContext) { tasks, events, today, smart ->
            recurringThings(tasks, events, today, smart)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The emoji on each day of the weeks on show (the days of [gridDataRange] of the month in view) — shaded for what is still to do, in full colour on the day it was done (see
     * [emojisInRange]); worked out from the phone's own tasks, events and history on every change, never stored. It covers a few months, so it is worked out off the main thread (a scroll must not wait for it). */
    val dayEmojis: StateFlow<Map<LocalDate, List<DayEmoji>>> =
        combine(_displayedMonth, _today, visibleTasks, activeEvents, combine(upcomingHistoryEntries, smartDayContext) { h, s -> h to s }) { month, today, tasks, events, (history, smart) ->
            val (first, last) = gridDataRange(month)
            emojisInRange(first, last, today, tasks, events, history, smart.extras, smart.schedule)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** The emoji (and smart day) kept per title — the Tasks list shows the emoji before each title. */
    val extras: StateFlow<CalendarExtras> = extrasRepository.extras

    val lastLoggedPerHabit: StateFlow<Map<Long, LocalDate>> = habitStats.lastLoggedPerHabit

    val totalCountPerHabit: StateFlow<Map<Long, Int>> = habitStats.totalCountPerHabit

    val recordedDatesPerHabit: StateFlow<Map<Long, List<LocalDate>>> = habitStats.recordedDatesPerHabit

    val habitStreaks: StateFlow<Map<Long, Int>> = habitStats.habitStreaks

    private val _overviewYear = MutableStateFlow(YearMonth.now().year)
    val overviewYear: StateFlow<Int> = _overviewYear

    /** Padded a week/fortnight past the year's edges so leading/trailing mini-calendar days resolve correctly. */
    val habitsForOverviewYear: StateFlow<Map<LocalDate, Set<Long>>> = _overviewYear
        .flatMapLatest { year ->
            val rangeStart = LocalDate.of(year, 1, 1).minusDays(7)
            val rangeEnd = LocalDate.of(year, 12, 31).plusDays(13)
            combine(
                customHabitRepository.habitsInRange(rangeStart, rangeEnd),
                streakHabitId,
                streakConflictingHabitIds,
                earliestTrackedDate,
                _today,
            ) { raw, streakId, conflictingIds, trackedStart, today ->
                withStreakBackfill(raw, streakId, conflictingIds, trackedStart, rangeStart, rangeEnd, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Month Overview's small numbers (Streak's streak on its run's last day, days-since-previous for the other
     * habits) — worked out from the full habit history on every change, never stored. See [habitOverviewNumbers]. */
    val overviewNumbers: StateFlow<Map<LocalDate, Map<Long, Int>>> =
        combine(_overviewYear, recordedDatesPerHabit, streakHabitId, _today) { year, recorded, streakId, today ->
            habitOverviewNumbers(recorded, streakId, year, today)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val eventsForOverviewYear: StateFlow<Map<LocalDate, List<CalendarEvent>>> = _overviewYear
        .flatMapLatest { year -> repository.eventsInYear(year) }
        .map { events -> events.groupBy { LocalDate.ofEpochDay(it.dateEpochDay) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Re-reads the shared schedule off the main thread. Cheap; called on start, when the Calendar is
     * shown again, and whenever Fourth Better says a new schedule has landed. */
    fun refreshWorkSchedule() {
        viewModelScope.launch(Dispatchers.IO) { _workSchedule.value = FourthBetterShifts.load(getApplication()) }
    }

    private val workScheduleObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refreshWorkSchedule()
    }

    init {
        refreshWorkSchedule()
        runCatching {
            getApplication<Application>().contentResolver.registerContentObserver(FourthBetterShifts.ROOT_URI, true, workScheduleObserver)
        }
        viewModelScope.launch { repository.seedIfEmpty() }
        viewModelScope.launch { taskRepository.removeBrokenBedSheetsTaskOnce() }
        viewModelScope.launch { repository.rollForwardRecurringEvents(_today.value) }
        viewModelScope.launch {
            if (LocalDateTime.now().hour >= MORNING_PROMPT_HOUR) {
                if (!customHabitRepository.hasLoggedDate(_today.value.minusDays(1))) _showMorningPrompt.value = true
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(DATE_CHECK_INTERVAL_MS)
                val clock = LocalDateTime.now()
                val now = clock.toLocalDate()
                if (now != _today.value) {
                    _today.value = now
                    repository.rollForwardRecurringEvents(now)
                }
                // At 03:00 the care day moves on, and the day selected goes with it if it was the care day (a day picked by hand stays where it is).
                val care = careDayOf(clock)
                if (care != _careToday.value) {
                    _selectedDate.value = followCareDay(_selectedDate.value, _careToday.value, care)
                    _careToday.value = care
                }
            }
        }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(workScheduleObserver) }
        super.onCleared()
    }

    /** Selecting a date is purely a view change — it must never write anything. A habit is only
     * ever recorded when the user explicitly taps a habit button in the Log Habit panel; the
     * automatic 🔥 Streak default some dates appear to have (today, and any other unrecorded date
     * within the tracked period) is display-only, computed on read by StreakBackfill.kt, and is
     * never written to the database just from selecting/viewing a date. */
    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _showMorningPrompt.value = false
    }

    /** Names [month] as the month in view: the grid reports it as it scrolls, and the buttons that ask it to scroll to a month name it at once (the arrows used to step the month; now they scroll the grid). */
    fun goToMonth(month: YearMonth) {
        _displayedMonth.value = month
        _showMorningPrompt.value = false
    }

    fun setOverviewYear(year: Int) {
        _overviewYear.value = year
    }

    fun dismissMorningPrompt() {
        _showMorningPrompt.value = false
    }

    fun saveEvent(event: CalendarEvent) {
        viewModelScope.launch { repository.save(event) }
    }

    fun deleteEvent(event: CalendarEvent) {
        viewModelScope.launch { repository.delete(event) }
    }

    /**
     * Toggles [habit] for [date] — see [CustomHabitRepository.toggleHabitExclusive] for the full
     * exclusivity rule (also used by the daily notification's quick-log action, so a habit recorded
     * from a system notification behaves identically to one tapped here).
     */
    fun toggleHabitExclusive(date: LocalDate, habit: CustomHabit, currentHabits: Set<Long>) {
        viewModelScope.launch {
            customHabitRepository.toggleHabitExclusive(date, habit, customHabits.value, currentHabits)
        }
    }

    fun createCustomHabit(
        emoji: String,
        name: String,
        nickname: String,
        colorArgb: Int,
        showInInformation: Boolean,
        isStreakHabit: Boolean,
        breaksStreakOfHabitId: Long?,
        displayValues: Set<HabitDisplayValue>,
        totalPeriodMonths: Int?,
        goalDurationDays: Int,
        goalStartMode: GoalStartMode,
        goalStartDateEpochDay: Long?,
        goalCompletionDateEpochDay: Long?,
        linkedToCalendar: Boolean,
    ) {
        viewModelScope.launch {
            val sortOrder = customHabits.value.size
            customHabitRepository.createHabit(
                emoji, name, nickname, colorArgb, showInInformation, sortOrder,
                isStreakHabit, breaksStreakOfHabitId, displayValues,
                totalPeriodMonths, goalDurationDays, goalStartMode, goalStartDateEpochDay, goalCompletionDateEpochDay, linkedToCalendar,
            )
        }
    }

    fun updateCustomHabit(habit: CustomHabit) {
        viewModelScope.launch { customHabitRepository.updateHabit(habit) }
    }

    fun deleteCustomHabit(habit: CustomHabit) {
        viewModelScope.launch { customHabitRepository.deleteHabit(habit) }
    }

    fun saveTask(task: RecurringTask) {
        viewModelScope.launch { taskRepository.save(task) }
    }

    /** Completes [task]'s current occurrence as of today — see RecurringTaskRepository.complete. */
    fun completeTask(task: RecurringTask) {
        viewModelScope.launch { taskRepository.complete(task, _today.value) }
    }

    fun deleteTask(task: RecurringTask) {
        viewModelScope.launch { taskRepository.setActive(task, false) }
    }

    /** Completes whichever kind of [UpcomingItem] was tapped — dispatches to
     * [RecurringTaskRepository.complete] or [EventRepository.complete] as appropriate. The combined
     * Upcoming section never needs to know which repository actually handles it. [on] is the day it was
     * really done (today unless it was forgotten): a repeating one's next date is counted from THAT day. */
    fun completeUpcomingItem(item: UpcomingItem, on: LocalDate = _today.value) {
        viewModelScope.launch {
            when (item) {
                is UpcomingItem.TaskItem -> taskRepository.complete(item.task, on)
                is UpcomingItem.EventItem -> repository.complete(item.event, on)
            }
        }
    }

    fun toggleHabitsExpanded() {
        informationSettingsRepository.update { it.copy(habitsExpanded = !it.habitsExpanded) }
    }

    fun toggleUpcomingExpanded() {
        informationSettingsRepository.update { it.copy(upcomingExpanded = !it.upcomingExpanded) }
    }

    /** Whether the Journal drop-down is open (kept, so it stays as it was when the app is opened again). */
    fun toggleJournalExpanded() {
        informationSettingsRepository.update { it.copy(journalExpanded = !it.journalExpanded) }
    }

    /** Whether the Supplements drop-down is open. */
    fun toggleSupplementsExpanded() {
        informationSettingsRepository.update { it.copy(supplementsExpanded = !it.supplementsExpanded) }
    }
}
