package com.example.a2.ui.gym

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.DailyRoutineWithExercises
import com.example.a2.data.DayKind
import com.example.a2.data.GymRepository
import com.example.a2.data.ProgrammeDay
import com.example.a2.data.ProgrammeWithDays
import com.example.a2.data.RunSession
import com.example.a2.data.ScheduledWorkoutWithDay
import com.example.a2.data.WorkoutEntry
import com.example.a2.data.WorkoutSession
import com.example.a2.data.WorkoutSessionFull
import com.example.a2.data.importJuly2026HistoryIfNeeded
import com.example.a2.reminder.RestTimerScheduler
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ScheduledStatus { TODAY, FUTURE, SKIPPED_PAST }

/** One row on the Gym timeline. Built by [buildTimeline] from two independent streams — the
 * active programme's generated schedule and the raw session history — rather than being its own
 * persisted concept. */
sealed class TimelineCard {
    abstract val date: LocalDate

    data class Session(override val date: LocalDate, val full: WorkoutSessionFull, val isToday: Boolean) : TimelineCard()
    data class Scheduled(override val date: LocalDate, val entry: ScheduledWorkoutWithDay, val status: ScheduledStatus) : TimelineCard()
    data class RestPlaceholder(override val date: LocalDate) : TimelineCard()
}

fun TimelineCard.timelineKey(): String = when (this) {
    is TimelineCard.Session -> "s-${full.session.id}"
    is TimelineCard.Scheduled -> "sc-${entry.scheduled.id}"
    is TimelineCard.RestPlaceholder -> "rest-$date"
}

/**
 * Merges the active programme's materialised schedule with actual session history into one
 * list, newest date first. A scheduled slot that's been fulfilled (sessionId set) renders as its
 * real session instead of a placeholder; today falls back to a synthesized Rest card only when
 * nothing at all is scheduled for it — no manual "log a rest day" action needed. Sessions on dates
 * outside any schedule (imported/ad-hoc history) render as-is; gap days with neither a session nor
 * a schedule entry are simply not shown (never synthesized), since nothing ever assigned them a plan.
 */
fun buildTimeline(scheduled: List<ScheduledWorkoutWithDay>, sessions: List<WorkoutSessionFull>): List<TimelineCard> {
    val today = LocalDate.now()
    val sessionsByDate = sessions.groupBy { LocalDate.ofEpochDay(it.session.dateEpochDay) }
    val scheduledByDate = scheduled.associateBy { LocalDate.ofEpochDay(it.scheduled.dateEpochDay) }

    val cards = mutableListOf<TimelineCard>()

    for ((date, sessList) in sessionsByDate) {
        if (scheduledByDate.containsKey(date)) continue
        sessList.forEach { cards += TimelineCard.Session(date, it, isToday = date == today) }
    }

    for ((date, entry) in scheduledByDate) {
        val sessionId = entry.scheduled.sessionId
        val full = sessionId?.let { id -> sessions.find { it.session.id == id } }
        if (full != null) {
            cards += TimelineCard.Session(date, full, isToday = date == today)
        } else {
            val status = when {
                date == today -> ScheduledStatus.TODAY
                date > today -> ScheduledStatus.FUTURE
                else -> ScheduledStatus.SKIPPED_PAST
            }
            cards += TimelineCard.Scheduled(date, entry, status)
        }
    }

    if (cards.none { it.date == today }) cards += TimelineCard.RestPlaceholder(today)

    return cards.sortedByDescending { it.date }
}

data class ExerciseRow(
    val name: String = "",
    val setsReps: String = "",
    val rest: String = "",
    /** What was actually used this session — saved into WorkoutEntry.weight, which is exactly
     * what [com.example.a2.data.GymRepository]'s previous-entry lookup reads. Derived from [sets]
     * on save (see [lastWeightText]) rather than hand-typed; kept only as a legacy-data fallback. */
    val weight: String = "",
    val notes: String = "",
    /** Exact rest duration for this exercise (from the programme's ProgrammeExercise.restSeconds,
     * or best-effort parsed from [rest] for ad-hoc/legacy rows) — what the rest timer actually
     * counts down from when a set is logged. */
    val restSeconds: Int = 90,
    /** One entry per target set, in order; a set with both fields null renders as the "? kg × ?"
     * placeholder until logged via the tap-to-log sheet. Persisted as WorkoutEntry.setLog. */
    val sets: List<CompletedSet> = emptyList(),
    /** The prior session's per-set performance for this exercise — the expanded row's "Previous
     * Weight" line, and the basis [suggestNextWeightSeries] uses to compute [newWeightText]'s
     * default. Empty when this exercise has never been logged before. */
    val previousSets: List<CompletedSet> = emptyList(),
    /** New Weight — directly user-editable, in the same "22×24×26" per-set format as [sets]/
     * [previousSets]. Defaults to [suggestNextWeightSeries] when the row loads (see loadEdit),
     * but the user can freely retype it; saved verbatim into
     * [com.example.a2.data.WorkoutEntry.newWeight]. */
    val newWeightText: String = "",
)

data class WorkoutSummary(
    val durationSeconds: Int,
    val exerciseCount: Int,
    val setCount: Int,
    val volumeKg: Double,
    val incompleteSetCount: Int,
)

data class RunFormState(
    val distance: String = "",
    val movingTime: String = "",
    val elapsedTime: String = "",
    val avgPace: String = "",
    val split400m: String = "",
    val splitHalfMile: String = "",
    val split1km: String = "",
    val split1Mile: String = "",
    val elevationGain: String = "",
    val maxSpeed: String = "",
    val notes: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
class GymHomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GymRepository(application, AppDatabase.getInstance(application).gymDao())
    private val habitRepository = CustomHabitRepository(AppDatabase.getInstance(application).customHabitDao())

    init {
        viewModelScope.launch {
            importJuly2026HistoryIfNeeded(application, repository)
            repository.seedDailyRoutineIfNeeded()
        }
    }

    val activeProgramme: StateFlow<ProgrammeWithDays?> = repository.activeProgrammeWithDays()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val scheduled: StateFlow<List<ScheduledWorkoutWithDay>> = activeProgramme
        .flatMapLatest { programme ->
            if (programme == null) flowOf(emptyList()) else repository.scheduledForProgramme(programme.programme.id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val sessions: StateFlow<List<WorkoutSessionFull>> = repository.sessionsFull()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val timeline: StateFlow<List<TimelineCard>> = combine(scheduled, sessions) { sched, sess -> buildTimeline(sched, sess) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Dates with a real recorded session — drives the calendar widget's trained-day dots. A date
     * with no session (and nothing scheduled) is simply absent here, same "rest = absence" rule
     * as the timeline itself. A Rest-kind day can never appear here: [saveExpanded] never creates
     * a session for [DayKind.REST] (it has no Finish/Save action at all — see ExpandedContent), so
     * "explicitly recorded rest day" isn't a case this set can accidentally include. */
    val trainedDates: StateFlow<Set<LocalDate>> = sessions
        .map { list -> list.map { LocalDate.ofEpochDay(it.session.dateEpochDay) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** The Gym habit's own colour (see CustomHabitEditorDialog) — the source of truth for the
     * calendar widget's trained-day dots, rather than a hardcoded colour, so re-colouring the Gym
     * habit re-colours the calendar too. Null if no habit named "Gym" exists yet. */
    val gymHabitColor: StateFlow<Color?> = habitRepository.allHabits()
        .map { habits -> habits.firstOrNull { it.name.contains("gym", ignoreCase = true) }?.colorArgb?.let { Color(it) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The next workout in the rotation. Prefers the active programme's own materialised schedule
     * (see [GymRepository.continueProgramme]): the most recent still-unfulfilled slot on or before
     * today. That's what lets an explicit Rest day advance the rotation on its own date instead of
     * stalling forever — a Rest slot never gets a session (see [trainedDates]'s note), so
     * completion-tracking alone can never move past one. Falls back to the older purely
     * completion-driven walk (most recent session tied to one of this programme's days, +1) for
     * when the schedule horizon hasn't caught up yet — e.g. a long gap since "Continue Programme"
     * was last tapped — so a big real-life gap in training still resolves to something sensible
     * rather than resetting to day one.
     */
    val recommendedDay: StateFlow<ProgrammeDay?> = combine(activeProgramme, sessions, scheduled) { programme, sess, sched ->
        val days = programme?.days?.sortedBy { it.orderIndex } ?: return@combine null
        if (days.isEmpty()) return@combine null

        val todayEpoch = LocalDate.now().toEpochDay()
        val dueScheduled = sched
            .filter { it.scheduled.sessionId == null && it.scheduled.dateEpochDay <= todayEpoch }
            .maxByOrNull { it.scheduled.dateEpochDay }
        if (dueScheduled != null) return@combine dueScheduled.day

        val dayIds = days.map { it.id }.toSet()
        val lastFulfilled = sess
            .filter { it.session.programmeDayId != null && it.session.programmeDayId in dayIds }
            .maxWithOrNull(compareBy({ it.session.dateEpochDay }, { it.session.id }))
        val lastIndex = lastFulfilled?.let { f -> days.indexOfFirst { it.id == f.session.programmeDayId } } ?: -1
        if (lastIndex == -1) days.first() else days[(lastIndex + 1) % days.size]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val dailyRoutines: StateFlow<List<DailyRoutineWithExercises>> = repository.allRoutinesWithExercises()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val todayMobilityDone: StateFlow<Boolean> = dailyRoutines
        .flatMapLatest { routines ->
            val routine = routines.firstOrNull()
            if (routine == null) flowOf(false) else repository.isRoutineLoggedFlow(LocalDate.now(), routine.routine.id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleTodayMobility() {
        val routine = dailyRoutines.value.firstOrNull() ?: return
        viewModelScope.launch { repository.setRoutineLogged(LocalDate.now(), routine.routine.id, !todayMobilityDone.value) }
    }

    fun continueProgramme() {
        val id = activeProgramme.value?.programme?.id ?: return
        viewModelScope.launch { repository.continueProgramme(id) }
    }

    // ---- Inline expand/collapse editing (replaces the old separate workout-detail screen) ----

    var expandedKey by mutableStateOf<String?>(null)
        private set
    var editLoading by mutableStateOf(false)
        private set
    var editKind by mutableStateOf(DayKind.STRENGTH)
        private set
    var editDayLabel by mutableStateOf("")
        private set
    var editDate by mutableStateOf(LocalDate.now())
        private set
    var editRows by mutableStateOf(listOf<ExerciseRow>())
        private set
    var editRunForm by mutableStateOf(RunFormState())
        private set

    var elapsedSeconds by mutableStateOf(0)
        private set
    var stopwatchRunning by mutableStateOf(false)
        private set
    private var stopwatchJob: Job? = null

    var restSecondsRemaining by mutableStateOf<Int?>(null)
        private set
    var restExerciseName by mutableStateOf<String?>(null)
        private set
    /** The duration the current rest countdown started from — the circular timer's ring needs
     * this as its 100% reference, and it grows if a quick-adjust button pushes the remaining time
     * past the original duration. */
    var restTotalSeconds by mutableStateOf(0)
        private set
    /** Whether the countdown is actively ticking — false while paused (which keeps
     * [restSecondsRemaining] where it was, unlike [cancelRestTimer]) or once it's finished. */
    var restRunning by mutableStateOf(false)
        private set
    /** Bumped every time a rest timer reaches zero, so the UI can key a one-shot LaunchedEffect
     * off it (vibrate + brief card highlight) without the ViewModel needing to know about
     * vibration/animation APIs itself. [restJustFinishedFor] names which exercise it was for. */
    var restJustFinishedNonce by mutableStateOf(0)
        private set
    var restJustFinishedFor by mutableStateOf<String?>(null)
        private set
    private var restJob: Job? = null

    /** Which exercise the bottom rest-timer bar (see 1.5 Rest Timer) should reference — whatever
     * is currently resting (running or paused), else the first real exercise row, so there's
     * always something sensible for its Start button to act on even before any set is logged. */
    val timerTargetRow: ExerciseRow?
        get() = editRows.firstOrNull { it.name == restExerciseName } ?: editRows.firstOrNull { it.name.isNotBlank() }

    private var editSessionId: Long = 0
    private var editProgrammeDayId: Long = 0

    fun toggleExpand(card: TimelineCard) {
        val key = card.timelineKey()
        if (expandedKey == key) {
            collapseCurrent()
        } else {
            collapseCurrent()
            expandedKey = key
            loadEdit(card)
        }
    }

    /** Ensures [card] is the expanded one — unlike [toggleExpand], never collapses it if it's
     * already open. Used by the calendar widget: tapping a date should always land you on that
     * day's workout, not toggle it away if you happen to tap the same date twice. */
    fun openCard(card: TimelineCard) {
        if (expandedKey != card.timelineKey()) toggleExpand(card)
    }

    fun collapseCurrent() {
        pauseStopwatch()
        cancelRestTimer()
        expandedKey = null
    }

    private fun loadEdit(card: TimelineCard) {
        editLoading = true
        elapsedSeconds = 0
        editRunForm = RunFormState()
        editRows = emptyList()

        when (card) {
            is TimelineCard.Session -> {
                editSessionId = card.full.session.id
                editProgrammeDayId = 0
                editDate = card.date
                editDayLabel = card.full.session.label ?: "Workout"
                val run = card.full.run
                if (run != null) {
                    editKind = DayKind.RUN
                    editRunForm = RunFormState(
                        distance = run.distance, movingTime = run.movingTime, elapsedTime = run.elapsedTime,
                        avgPace = run.avgPace, split400m = run.split400m, splitHalfMile = run.splitHalfMile,
                        split1km = run.split1km, split1Mile = run.split1Mile, elevationGain = run.elevationGain,
                        maxSpeed = run.maxSpeed, notes = run.notes,
                    )
                    editLoading = false
                } else {
                    editKind = DayKind.STRENGTH
                    elapsedSeconds = card.full.session.durationSeconds ?: 0
                    viewModelScope.launch {
                        editRows = card.full.entries.map { e ->
                            val previous = repository.previousEntryForExercise(e.name, editDate, editSessionId)
                            val existingSets = parseSetLog(e.setLog).ifEmpty { legacySetsFrom(e.weight, e.sets) }
                            val setCount = if (existingSets.isNotEmpty()) existingSets.size else targetSetCountFrom(e.sets)
                            val previousSets = previous?.let { p -> parseSetLog(p.setLog).ifEmpty { legacySetsFrom(p.weight, p.sets) } } ?: emptyList()
                            val targetReps = targetRepsFrom(e.sets) ?: 8
                            ExerciseRow(
                                name = e.name, setsReps = e.sets, rest = e.rest, weight = e.weight, notes = e.notes,
                                restSeconds = parseRestSeconds(e.rest),
                                sets = List(setCount) { i -> existingSets.getOrNull(i) ?: CompletedSet(null, null) },
                                previousSets = previousSets,
                                // Re-opening an existing session keeps whatever New Weight was already
                                // saved for it rather than recomputing a fresh suggestion over it.
                                newWeightText = e.newWeight.ifBlank { suggestNextWeightSeries(previousSets, targetReps) },
                            )
                        }
                        editLoading = false
                        startStopwatch()
                    }
                }
            }
            is TimelineCard.Scheduled -> {
                editSessionId = 0
                editProgrammeDayId = card.entry.day.id
                editDate = card.date
                editDayLabel = card.entry.day.label
                editKind = card.entry.day.kind
                when (card.entry.day.kind) {
                    DayKind.RUN -> {
                        editRunForm = RunFormState()
                        editLoading = false
                    }
                    DayKind.REST -> editLoading = false
                    DayKind.STRENGTH -> {
                        viewModelScope.launch {
                            editRows = repository.exercisesForDayOnce(card.entry.day.id).map { ex ->
                                val previous = repository.previousEntryForExercise(ex.name, editDate, -1)
                                val previousSets = previous?.let { p -> parseSetLog(p.setLog).ifEmpty { legacySetsFrom(p.weight, p.sets) } } ?: emptyList()
                                ExerciseRow(
                                    name = ex.name,
                                    setsReps = "${ex.targetSets}×${ex.targetReps}",
                                    rest = formatRestSeconds(ex.restSeconds),
                                    restSeconds = ex.restSeconds,
                                    sets = List(ex.targetSets) { CompletedSet(null, null) },
                                    previousSets = previousSets,
                                    newWeightText = suggestNextWeightSeries(previousSets, ex.targetReps),
                                )
                            }
                            editLoading = false
                            startStopwatch()
                        }
                    }
                }
            }
            is TimelineCard.RestPlaceholder -> editLoading = false
        }
    }

    fun updateEditRow(index: Int, transform: (ExerciseRow) -> ExerciseRow) {
        editRows = editRows.mapIndexed { i, r -> if (i == index) transform(r) else r }
    }

    /** The New Weight field's direct-text-edit — see [ExerciseRow.newWeightText]. */
    fun updateNewWeightText(index: Int, text: String) {
        updateEditRow(index) { it.copy(newWeightText = text) }
    }

    /** Logs one set's result — the tap-to-log bottom sheet's Save action. Deliberately also
     * starts that exercise's rest timer (see section 3/13 of the workout redesign spec: saving a
     * set *is* "Done", there's no separate control for it) and reports whether every set on this
     * exercise is now logged, so the caller can decide whether to auto-advance to the next
     * exercise instead of the next set. */
    fun logSet(rowIndex: Int, setIndex: Int, weightText: String, repsText: String): Boolean {
        val weight = weightText.trim().toDoubleOrNull()
        val reps = repsText.trim().toIntOrNull()
        updateEditRow(rowIndex) { row ->
            row.copy(sets = row.sets.mapIndexed { si, s -> if (si == setIndex) CompletedSet(weight, reps) else s })
        }
        startRestForExercise(rowIndex)
        return editRows.getOrNull(rowIndex)?.sets?.all { it.isLogged() } == true
    }

    var exercisePickerCandidates by mutableStateOf<List<String>>(emptyList())
        private set
    private var exercisePickerLoaded = false

    /** Loads the search picker's candidate list once, the first time it's opened — the app has no
     * live-updating need for this (new exercises typed into the picker are added immediately by
     * name, not round-tripped through the database first), so a cached one-shot list is enough. */
    fun loadExercisePickerCandidatesIfNeeded() {
        if (exercisePickerLoaded) return
        exercisePickerLoaded = true
        viewModelScope.launch { exercisePickerCandidates = repository.distinctExerciseNames() }
    }

    fun addExerciseFromPicker(name: String) {
        viewModelScope.launch {
            val excludeId = if (editSessionId != 0L) editSessionId else -1L
            val previous = repository.previousEntryForExercise(name, editDate, excludeId)
            val previousSets = previous?.let { p -> parseSetLog(p.setLog).ifEmpty { legacySetsFrom(p.weight, p.sets) } } ?: emptyList()
            editRows = editRows + ExerciseRow(
                name = name,
                setsReps = "3×8",
                rest = "1:30",
                restSeconds = 90,
                sets = List(3) { CompletedSet(null, null) },
                previousSets = previousSets,
                newWeightText = suggestNextWeightSeries(previousSets, 8),
            )
        }
    }

    fun removeExerciseRow(index: Int) {
        editRows = editRows.filterIndexed { i, _ -> i != index }
    }

    /** Duration/exercises/sets/volume for the "Finish Workout" confirmation — computed on demand
     * rather than kept as live state since it's only ever read once, right before saving. */
    fun buildWorkoutSummary(): WorkoutSummary {
        val rows = editRows.filter { it.name.isNotBlank() }
        val allSets = rows.flatMap { it.sets }
        return WorkoutSummary(
            durationSeconds = elapsedSeconds,
            exerciseCount = rows.size,
            setCount = allSets.size,
            volumeKg = estimatedVolumeKg(allSets),
            incompleteSetCount = allSets.count { !it.isLogged() },
        )
    }

    fun updateEditRunForm(transform: (RunFormState) -> RunFormState) {
        editRunForm = transform(editRunForm)
    }

    fun startStopwatch() {
        if (stopwatchRunning) return
        stopwatchRunning = true
        stopwatchJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                elapsedSeconds++
            }
        }
    }

    fun pauseStopwatch() {
        stopwatchRunning = false
        stopwatchJob?.cancel()
        stopwatchJob = null
    }

    fun resetStopwatch() {
        pauseStopwatch()
        elapsedSeconds = 0
    }

    /** Starts (or restarts) the rest timer for the exercise at [rowIndex], using its own configured
     * [ExerciseRow.restSeconds] — both as a locally ticking display and a background WorkManager
     * job (RestTimerScheduler) so the "Next Set" alert still arrives if the screen isn't in the
     * foreground. */
    fun startRestForExercise(rowIndex: Int) {
        val row = editRows.getOrNull(rowIndex) ?: return
        restExerciseName = row.name
        restTotalSeconds = row.restSeconds
        restSecondsRemaining = row.restSeconds
        RestTimerScheduler.schedule(getApplication(), row.name, row.restSeconds)
        restRunning = false
        resumeRest()
    }

    /** Resumes ticking from wherever [restSecondsRemaining] currently sits — the bottom timer
     * bar's Start (nothing active yet, [restExerciseName] already points at [timerTargetRow]) and
     * Resume (paused mid-countdown) buttons both just call this. */
    fun resumeRest() {
        if (restExerciseName == null || restRunning) return
        restRunning = true
        restJob?.cancel()
        restJob = viewModelScope.launch {
            while (restRunning && (restSecondsRemaining ?: 0) > 0) {
                delay(1000)
                restSecondsRemaining = (restSecondsRemaining ?: 1) - 1
            }
            if (restRunning && (restSecondsRemaining ?: 0) <= 0) {
                restJustFinishedFor = restExerciseName
                restJustFinishedNonce++
                restRunning = false
            }
        }
    }

    /** Stops ticking without losing the countdown's position — unlike [cancelRestTimer], [resumeRest]
     * can pick back up exactly where this left off. */
    fun pauseRest() {
        restRunning = false
        restJob?.cancel()
        restJob = null
    }

    /** Returns the countdown to its full configured duration without changing whether it's
     * running — resetting a paused timer stays paused, resetting a running one keeps counting
     * down from the top. */
    fun resetRest() {
        restSecondsRemaining = restTotalSeconds
    }

    /** Nudges the live countdown by [deltaSeconds] (the -15s/-5s/+5s/+15s quick-adjust buttons) —
     * reads/writes [restSecondsRemaining] directly, which [resumeRest]'s running coroutine
     * re-reads every tick, so the adjustment takes effect immediately. */
    fun adjustRestTimer(deltaSeconds: Int) {
        val current = restSecondsRemaining ?: return
        val next = (current + deltaSeconds).coerceAtLeast(0)
        restSecondsRemaining = next
        if (next > restTotalSeconds) restTotalSeconds = next
    }

    /** Fully clears the timer (the row's "Skip Rest" action) — unlike [pauseRest], there's nothing
     * left for Resume to pick back up; [timerTargetRow] falls back to the first exercise again. */
    fun cancelRestTimer() {
        restJob?.cancel()
        restJob = null
        restRunning = false
        restSecondsRemaining = null
        restExerciseName = null
        RestTimerScheduler.cancel(getApplication())
    }

    fun saveExpanded() {
        pauseStopwatch()
        cancelRestTimer()
        val kind = editKind
        val date = editDate
        val label = editDayLabel
        val duration = elapsedSeconds
        val programmeDayId = editProgrammeDayId
        val sessionId = editSessionId
        val rows = editRows
        val runForm = editRunForm

        viewModelScope.launch {
            val newSessionId = when (kind) {
                DayKind.STRENGTH -> {
                    val entries = rows.filter { it.name.isNotBlank() }.map { r ->
                        WorkoutEntry(
                            sessionId = 0, name = r.name, weight = lastWeightText(r.sets).ifBlank { r.weight },
                            sets = r.setsReps, rest = r.rest, newWeight = r.newWeightText, notes = r.notes,
                            setLog = formatSetLog(r.sets),
                        )
                    }
                    val session = WorkoutSession(
                        id = sessionId, dateEpochDay = date.toEpochDay(), label = label.ifBlank { null },
                        durationSeconds = duration, programmeDayId = programmeDayId.takeIf { it != 0L },
                    )
                    val id = repository.saveSession(session, entries)
                    markGymHabit(date)
                    id
                }
                DayKind.RUN -> {
                    val session = WorkoutSession(
                        id = sessionId, dateEpochDay = date.toEpochDay(), label = label.ifBlank { "Run" },
                        programmeDayId = programmeDayId.takeIf { it != 0L },
                    )
                    val run = RunSession(
                        sessionId = 0,
                        distance = runForm.distance, movingTime = runForm.movingTime, elapsedTime = runForm.elapsedTime,
                        avgPace = runForm.avgPace, split400m = runForm.split400m, splitHalfMile = runForm.splitHalfMile,
                        split1km = runForm.split1km, split1Mile = runForm.split1Mile, elevationGain = runForm.elevationGain,
                        maxSpeed = runForm.maxSpeed, notes = runForm.notes,
                    )
                    repository.saveRunSession(session, run)
                }
                DayKind.REST -> sessionId
            }

            if (programmeDayId != 0L) repository.fulfillScheduledWorkout(programmeDayId, date, newSessionId)
            expandedKey = null
        }
    }

    private suspend fun markGymHabit(date: LocalDate) {
        val gymHabit = habitRepository.allHabitsOnce().firstOrNull { it.name.contains("gym", ignoreCase = true) }
        if (gymHabit != null) habitRepository.setActive(date, gymHabit.id, true)
    }
}

private fun formatRestSeconds(seconds: Int): String =
    if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds sec"

/** Best-effort free-text → seconds for the rest timer button; the Rest column is free text (e.g.
 * "2–3 min", "1.3 min", "90 sec") so this is a starting point, not exact — defaults to 90 when
 * nothing recognisable is found. */
private fun parseRestSeconds(rest: String): Int {
    val lower = rest.lowercase()
    Regex("(\\d+(?:\\.\\d+)?)\\s*min").find(lower)?.let { return (it.groupValues[1].toDouble() * 60).toInt() }
    Regex("(\\d+)\\s*sec").find(lower)?.let { return it.groupValues[1].toInt() }
    return 90
}
