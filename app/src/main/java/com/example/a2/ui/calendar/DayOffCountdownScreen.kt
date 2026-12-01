package com.example.a2.ui.calendar

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.CountdownKind
import com.example.a2.data.CountdownSettings
import com.example.a2.data.DayOffCountdownRepository
import com.example.a2.data.FourthBetterShifts
import com.example.a2.data.WorkSchedule
import com.example.a2.data.countdownBreakdown
import com.example.a2.data.countdownTarget
import com.example.a2.data.countdownText
import com.example.a2.data.countdownTotalText
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The state of the 👾 countdown page: what the user chose (kept in [DayOffCountdownRepository]) and when they work (read from Fourth Better,
 * read-only, and read again whenever Fourth Better says a new schedule has landed).
 */
class DayOffCountdownViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DayOffCountdownRepository.getInstance(application)
    val settings: StateFlow<CountdownSettings> = repository.settings

    private val _schedule = MutableStateFlow(WorkSchedule.EMPTY)
    val schedule: StateFlow<WorkSchedule> = _schedule

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    init {
        refresh()
        runCatching { application.contentResolver.registerContentObserver(FourthBetterShifts.ROOT_URI, true, observer) }
    }

    /** Re-reads the shared work times, off the main thread. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) { _schedule.value = FourthBetterShifts.load(getApplication()) }
    }

    fun setTime(time: LocalTime) = repository.setTime(time)
    fun pick(date: LocalDate, time: LocalTime) = repository.pick(date, time)
    fun useAutomatic() = repository.useAutomatic()

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(observer) }
        super.onCleared()
    }
}

/**
 * What the page says at [now]: the time left to what [settings] and the work times [schedule] say it counts to, what that is and where it came from,
 * and the day the next days off fall on (for the calendar's 👾, even while the user has picked another day). A date the user picked that has already
 * passed says so (and how to carry on) rather than showing zero. Pure, so the wording is unit-tested.
 */
fun dayOffCountdownUi(settings: CountdownSettings, schedule: WorkSchedule, now: ZonedDateTime, locale: Locale = Locale.getDefault()): DayOffCountdownUi {
    val target = countdownTarget(settings, schedule, now)
    val automatic = if (settings.pickedDate == null) target else countdownTarget(settings.copy(pickedDate = null), schedule, now)
    val left = countdownBreakdown(now, target.moment)
    val clock = DateTimeFormatter.ofPattern("HH:mm", locale)
    val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", locale)
    val source = when (target.kind) {
        CountdownKind.NEXT_DAYS_OFF -> "Your next days off, from your work times"
        CountdownKind.UNTIL_SUNDAY -> "No days off found in your work times, so counting to Sunday"
        CountdownKind.PICKED_DATE -> "The date you picked"
    }
    val passedPick = target.kind == CountdownKind.PICKED_DATE && left.reached
    return DayOffCountdownUi(
        headline = if (passedPick) "That time has passed" else countdownText(left),
        total = if (passedPick) null else countdownTotalText(left),
        until = if (passedPick) "${target.moment.format(longDay)} at ${target.moment.format(clock)} — pick another date or use automatic."
        else "until ${target.moment.format(longDay)} at ${target.moment.format(clock)}",
        source = source,
        pickerDate = settings.pickedDate ?: target.moment.toLocalDate(),
        pickerTime = settings.time,
        automaticDate = automatic.moment.toLocalDate(),
        today = now.toLocalDate(),
        isPicked = settings.pickedDate != null,
    )
}

/**
 * The 👾 section of the Calendar (DevId 0.28): drops down under the top row when the 👾 is pressed ([open]) and pushes everything below it down; its Pick date button
 * ([pickerOpen], [onTogglePicker]) drops down the calendar to choose a day on and the box to type the time in. It looks at the clock every second while it is down (only the
 * minute shown changes), and reads the work times again whenever the Calendar comes back into view.
 */
@Composable
fun DayOffPanelHost(open: Boolean, pickerOpen: Boolean, onTogglePicker: () -> Unit, viewModel: DayOffCountdownViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsState()
    val schedule by viewModel.schedule.collectAsState()
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    LaunchedEffect(open) {
        now = ZonedDateTime.now()
        while (open) {
            delay(1_000)
            now = ZonedDateTime.now()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        now = ZonedDateTime.now()
    }

    val work = remember(schedule) { { date: LocalDate -> schedule.cellFor(date) } }
    AnimatedVisibility(visible = open, enter = expandVertically(), exit = shrinkVertically()) {
        Column {
            DevId("0.28", "Days off", modifier = Modifier.padding(start = 12.dp))
            DayOffPanel(
                ui = dayOffCountdownUi(settings, schedule, now),
                pickerOpen = pickerOpen,
                onTogglePicker = onTogglePicker,
                work = work,
                // A tap on a day picks that date (at the time shown); a time typed in the box changes the time of day — on the picked date if there is one, else the time it
                // counts to on the next days off.
                onPickDate = { date -> viewModel.pick(date, settings.time) },
                onChangeTime = { time -> settings.pickedDate?.let { viewModel.pick(it, time) } ?: viewModel.setTime(time) },
                onUseAutomatic = viewModel::useAutomatic,
                ref = { id, _ -> Modifier.refId(id) },
            )
        }
    }
}
