package com.example.a2.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.RecurringTask
import com.example.a2.data.WorkSchedule
import com.example.a2.ui.insights.AiInsightsViewModel
import com.example.a2.ui.insights.EditPromptDialog
import com.example.a2.ui.menu.AppMenuDrawerContent
import com.example.a2.ui.vitality.LocalVitalityRef
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.NeonDivider
import com.example.a2.ui.theme.refId
import com.example.a2.link.DesktopLinkHost
import com.example.a2.link.linkConnected
import com.example.a2.vitality.CellPoints
import com.example.a2.vitality.cellPoints
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.a2.data.countdownBreakdown
import com.example.a2.data.countdownTarget
import com.example.a2.data.CountdownKind
import com.example.a2.data.dayOffChipText

private enum class CalendarView { MONTH, ANNUAL_TABLE, LIFE_IN_MONTHS }


private sealed class EventDialogTarget {
    data object Hidden : EventDialogTarget()
    data object Creating : EventDialogTarget()
    data class Editing(val event: CalendarEvent) : EventDialogTarget()
}

private sealed class TaskDialogTarget {
    data object Hidden : TaskDialogTarget()
    data object Creating : TaskDialogTarget()
    data class Editing(val task: RecurringTask) : TaskDialogTarget()
}

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel = viewModel(),
    openLogHabitSignal: Int = 0,
    onFullScreenChange: (Boolean) -> Unit = {},
    onNavigateToManageHabits: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToGym: () -> Unit = {},
    onNavigateToHabitNotes: () -> Unit = {},
    onNavigateToDesktopLink: () -> Unit = {},
) {
    val displayedMonth by viewModel.displayedMonth.collectAsState()
    val today by viewModel.today.collectAsState()
    // The day the Supplements and the Skin care are on (2026-11-28): it begins at 03:00, so from midnight to 03:00 they are still on the evening of the day before.
    val careToday by viewModel.careToday.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val habitsInView by viewModel.habitsInView.collectAsState()
    val selectedDateHabits by viewModel.selectedDateHabits.collectAsState()
    val lastLoggedPerHabit by viewModel.lastLoggedPerHabit.collectAsState()
    val recordedDatesPerHabit by viewModel.recordedDatesPerHabit.collectAsState()
    val habitStreaks by viewModel.habitStreaks.collectAsState()
    val customHabits by viewModel.customHabits.collectAsState()
    val upcomingItems by viewModel.upcomingItems.collectAsState()
    val recurringItems by viewModel.recurringItems.collectAsState()
    val upcomingHistoryEntries by viewModel.upcomingHistoryEntries.collectAsState()
    val dayEmojis by viewModel.dayEmojis.collectAsState()
    val extras by viewModel.extras.collectAsState()
    val informationSettings by viewModel.informationSettings.collectAsState()
    val workSchedule by viewModel.workSchedule.collectAsState()
    // The Vitality record (2026-11-30), worked out once here: the Vitality card reads its score from it, and each day's cell on the month grid shows the points that day banked and fell short of.
    val vitalityRecord = rememberVitalityRecord(today, workSchedule, customHabits, recordedDatesPerHabit, upcomingItems, upcomingHistoryEntries)
    val dayPoints = remember(vitalityRecord) { vitalityRecord.associate { it.date to it.cellPoints() } }
    // Work times shared by Fourth Better: re-read whenever the Calendar comes back into view.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshWorkSchedule() }

    // Whether the phone is connected to the PC (the jelly phone on the top row glows while it is): the link's own state, looked at again every 10 seconds because "heard from lately" ages with the clock.
    val linkState by DesktopLinkHost.state.collectAsState()
    var linkNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            linkNowMillis = System.currentTimeMillis()
        }
    }
    val phoneConnected = linkConnected(linkState.running, linkState.lastSync?.atMillis, linkNowMillis)

    // The 👾 section drops down under the top row (and its calendar and time box under that): kept while the phone is turned or the app is put away for a moment.
    var dayOffOpen by rememberSaveable { mutableStateOf(false) }
    var dayOffPickerOpen by rememberSaveable { mutableStateOf(false) }
    // The 👾 countdown (2026-11-29): the day it goes to gets the 👾 on the month grid, and the time left is on the chip on the Habits section. The state is the page's own (the same ViewModel the section uses).
    val dayOffViewModel: DayOffCountdownViewModel = viewModel()
    val dayOffSettings by dayOffViewModel.settings.collectAsState()
    val dayOffSchedule by dayOffViewModel.schedule.collectAsState()
    var calendarView by remember { mutableStateOf(CalendarView.MONTH) }
    // What the 👾 counts to now (looked at again every 10 seconds, like the phone link above): the moment, the day, and the time left in the chip's words.
    val dayOffNow = remember(linkNowMillis) { java.time.ZonedDateTime.now() }
    val dayOffMoment = remember(dayOffSettings, dayOffSchedule, dayOffNow) { countdownTarget(dayOffSettings, dayOffSchedule, dayOffNow) }
    // A date that has already gone has neither the green ring nor the 👾 (2026-12-01: the ring stayed round the 30th long after it).
    val dayOffTarget: LocalDate? = if (dayOffOpen) dayOffMoment.moment.toLocalDate().takeUnless { it.isBefore(today) } else null
    val dayOffChipLabel = dayOffChipText(countdownBreakdown(dayOffNow, dayOffMoment.moment), picked = dayOffMoment.kind == CountdownKind.PICKED_DATE)
    var flashToday by remember { mutableStateOf(false) }
    // The month grid scrolls (2026-11-28), a finger moving it smoothly through the months. Scrolling it by hand just changes the month named above it; the arrows, Today and the other things that name a month
    // ask it to scroll to that month's first week ([jump]). Today also has today's cell flash once the grid has got there.
    var jump by remember { mutableStateOf(MonthJump(displayedMonth, 0)) }
    var flashWhenThere by remember { mutableStateOf(false) }
    fun requestMonth(target: YearMonth, flash: Boolean = false) {
        viewModel.goToMonth(target)
        flashWhenThere = flash
        jump = MonthJump(target, jump.nonce + 1)
    }
    // The ⚙ of the Skin care and of the Supplements opens the same settings window, on the part for the one that was pressed.
    var cardSettingsTab by remember { mutableStateOf<CardSettingsTab?>(null) }
    var showEditPromptDialog by remember { mutableStateOf(false) }
    var eventDialogTarget by remember { mutableStateOf<EventDialogTarget>(EventDialogTarget.Hidden) }
    var taskDialogTarget by remember { mutableStateOf<TaskDialogTarget>(TaskDialogTarget.Hidden) }
    // The pencil of the To do box: which repeating things keep reminding, and from how many days.
    var remindersOpen by remember { mutableStateOf(false) }
    // The repeating things as emoji buttons for the To do box's bottom row (what the Journal used to show as its "Repeating" part).
    val choreViews = remember(today, selectedDate, recurringItems, upcomingHistoryEntries, extras) { choreViewsFor(today, selectedDate, recurringItems, upcomingHistoryEntries, extras) }
    val coroutineScope = rememberCoroutineScope()

    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val aiInsightsViewModel: AiInsightsViewModel = viewModel()
    val promptSettings by aiInsightsViewModel.settings.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(calendarView) {
        onFullScreenChange(calendarView != CalendarView.MONTH)
    }

    // The daily notification's "+" quick-add action landed here (see MainActivity/AppRoot) — jump straight to today in the Journal, open, so a habit can be logged at once
    // (it used to open the Log Habit panel; the Journal drop-down has taken that panel's place).
    LaunchedEffect(openLogHabitSignal) {
        if (openLogHabitSignal > 0) {
            viewModel.selectDate(careToday)
            requestMonth(YearMonth.from(today))
            if (!informationSettings.journalExpanded) viewModel.toggleJournalExpanded()
        }
    }

    // The grid goes to the day the 👾 counts to when it changes (Automatic, a date picked in the section, the section opening), so it is plain where it is. The first look (the page coming back with the
    // section already down, after the phone was turned) leaves the grid on the month it was on, like the desktop's.
    var dayOffSeen by remember { mutableStateOf(false) }
    // The 👾 flies from its chip to the day (DayOffFlight.kt) each time the day changes after that first look; closing the section calls it back.
    val dayOffFlight = remember { DayOffFlightState() }
    LaunchedEffect(dayOffTarget) {
        if (dayOffSeen) dayOffTarget?.let { requestMonth(YearMonth.from(it)) }
        if (dayOffTarget == null) dayOffFlight.stop() else if (dayOffSeen) dayOffFlight.launch()
        dayOffSeen = true
    }

    LaunchedEffect(flashToday) {
        if (flashToday) {
            delay(900)
            flashToday = false
        }
    }

    // The flow is a chain, one tap deeper each time: Main Calendar → (tap the month/year) Month
    // Overview → (tap anywhere) Life in Months. Tapping anywhere on Life in Months EXITS straight
    // back to the Main Calendar (not to Month Overview). The system back gesture retraces the chain
    // one step at a time: Life in Months → Month Overview → Main Calendar.
    androidx.activity.compose.BackHandler(enabled = calendarView != CalendarView.MONTH) {
        calendarView = if (calendarView == CalendarView.LIFE_IN_MONTHS) CalendarView.ANNUAL_TABLE else CalendarView.MONTH
    }

    // The page and, over it, the 👾 on its way from the chip to the day (nothing in the overlay takes a touch).
    CompositionLocalProvider(LocalDayOffFlight provides dayOffFlight) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (calendarView == CalendarView.ANNUAL_TABLE) {
                AnnualTableScreen(viewModel = viewModel, onTap = { calendarView = CalendarView.LIFE_IN_MONTHS })
            } else if (calendarView == CalendarView.LIFE_IN_MONTHS) {
                LifeInMonthsScreen(onBack = { calendarView = CalendarView.MONTH })
            } else {
                val mainScrollState = rememberScrollState()
                // The menu opens with its ☰ button only: a sideways swipe no longer pulls it out (2026-11-26) — a finger on the month grid scrolls the weeks (up or down) instead.
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = false,
                    drawerContent = {
                        AppMenuDrawerContent(
                            onEditPrompt = { showEditPromptDialog = true },
                            onCopyPromptWithData = {
                                clipboardManager.setText(AnnotatedString(aiInsightsViewModel.promptWithData()))
                                Toast.makeText(context, "Prompt with data copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            onCopyData = {
                                clipboardManager.setText(AnnotatedString(aiInsightsViewModel.dataOnly()))
                                Toast.makeText(context, "Data copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            onManageHabits = {
                                coroutineScope.launch { drawerState.close() }
                                onNavigateToManageHabits()
                            },
                            onSettings = {
                                coroutineScope.launch { drawerState.close() }
                                onNavigateToSettings()
                            },
                            onGym = {
                                coroutineScope.launch { drawerState.close() }
                                onNavigateToGym()
                            },
                            onDesktopLink = {
                                coroutineScope.launch { drawerState.close() }
                                onNavigateToDesktopLink()
                            },
                        )
                    },
                ) {
                    // contentWindowInsets = 0: the outer Scaffold in Navigation.kt already applies the
                    // status-bar/safe-area inset via innerPadding, so applying it again here would double it.
                    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
                        Column(
                            modifier = Modifier
                                .padding(padding)
                                .fillMaxSize()
                                .verticalScroll(mainScrollState),
                        ) {
                            DevId("0.1", "Main Calendar")
                            // The one top row: menu, previous, the month and year with the month's number after it, next — and, beside the next arrow, the jelly phone (glowing while the phone is connected to the PC; it opens
                            // the Desktop link page) and the 👾, which drops the days-off section (0.28) down under this row, pushing the month below it down.
                            CalendarHeader(
                                displayedMonth = displayedMonth,
                                today = today,
                                isCurrentMonth = displayedMonth == YearMonth.from(today),
                                phoneConnected = phoneConnected,
                                onPhoneLink = onNavigateToDesktopLink,
                                onMenuClick = { coroutineScope.launch { drawerState.open() } },
                                // The arrows scroll the grid to the first week of the month before or after the one in view.
                                onPrevious = { requestMonth(displayedMonth.minusMonths(1)) },
                                onNext = { requestMonth(displayedMonth.plusMonths(1)) },
                                onHeaderClick = {
                                    viewModel.setOverviewYear(displayedMonth.year)
                                    calendarView = CalendarView.ANNUAL_TABLE
                                },
                                // Today: the page goes back to the top, the grid scrolls to this month (a short way smoothly, a long way at once) and today's cell flashes when it is there.
                                onToday = {
                                    coroutineScope.launch {
                                        mainScrollState.animateScrollTo(0)
                                        requestMonth(YearMonth.from(today), flash = true)
                                    }
                                },
                            )
                            DayOffPanelHost(open = dayOffOpen, pickerOpen = dayOffPickerOpen, onTogglePicker = { dayOffPickerOpen = !dayOffPickerOpen })
                            CalendarWeekdayRow()
                            // The month grid is one scrolling list of weeks (see MonthScroll.kt): a finger moves it smoothly through the months, a little at a time, with the end of one month and the start of the next on show
                            // together and a line of white neon where a month begins. It is six weeks tall, always, so nothing under it moves as the months go by.
                            ScrollingWeeks(
                                today = today,
                                month = displayedMonth,
                                jump = jump,
                                onMonthShown = viewModel::goToMonth,
                                onJumpDone = {
                                    if (flashWhenThere) {
                                        flashWhenThere = false
                                        flashToday = true
                                    }
                                },
                            ) { monday, rowModifier ->
                                WeekRow(
                                    monday = monday,
                                    modifier = rowModifier,
                                    today = today,
                                    selectedDate = selectedDate,
                                    customHabits = customHabits,
                                    habitsInView = habitsInView,
                                    workSchedule = workSchedule,
                                    dayEmojis = dayEmojis,
                                    dayPoints = dayPoints,
                                    flashToday = flashToday,
                                    dayOffTarget = dayOffTarget,
                                    // Pressing a day only picks it: the Journal, the Supplements and the Skin care below show that day (the little Log Habit / Add Event pop-up is gone).
                                    onDayClick = viewModel::selectDate,
                                )
                            }
                            // Under the month the page is one stack with no gaps and no boxes (2026-11-27), a line of white neon cutting between one section and the next. Since 2026-12-01 the order is: the To do box and, under
                            // it, the Skin care (each the whole width of the page), then the Journal, the Habits, the Supplements and the Vitality.
                            CompositionLocalProvider(LocalSectionRef provides { id -> Modifier.refId(id) }, LocalVitalityRef provides { id -> Modifier.refId(id) }) {
                                NeonDivider()
                                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                                    UpcomingSection(
                                        items = upcomingItems,
                                        today = today,
                                        expanded = informationSettings.upcomingExpanded,
                                        onToggleExpanded = viewModel::toggleUpcomingExpanded,
                                        onAddEvent = { eventDialogTarget = EventDialogTarget.Creating },
                                        onAddTask = { taskDialogTarget = TaskDialogTarget.Creating },
                                        onItemClick = { item ->
                                            when (item) {
                                                is UpcomingItem.TaskItem -> taskDialogTarget = TaskDialogTarget.Editing(item.task)
                                                is UpcomingItem.EventItem -> eventDialogTarget = EventDialogTarget.Editing(item.event)
                                            }
                                        },
                                        // A tick says it was done on the day selected above (today if that day is still to come).
                                        onComplete = { item -> viewModel.completeUpcomingItem(item, completionDay(selectedDate, today)) },
                                        extras = extras,
                                        doneDay = completionDay(selectedDate, today),
                                        // The pencil: which things keep reminding, and from how many days; the bottom row: the repeating things as emoji, and a + for an event.
                                        onEditReminders = { remindersOpen = true },
                                        chores = choreViews,
                                        onChore = { key -> recurringItems.firstOrNull { it.id == key }?.let { viewModel.completeUpcomingItem(it, completionDay(selectedDate, today)) } },
                                        onAddEventBottom = { eventDialogTarget = EventDialogTarget.Creating },
                                    )
                                }
                                NeonDivider()
                                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                                    SkinCareHalf(today = careToday, selected = selectedDate, workSchedule = workSchedule, onSettings = { cardSettingsTab = CardSettingsTab.SKIN_CARE })
                                }
                                NeonDivider()
                                JournalDropdown(
                                    today = today,
                                    selected = selectedDate,
                                    open = informationSettings.journalExpanded,
                                    onToggle = viewModel::toggleJournalExpanded,
                                    habits = customHabits,
                                    loggedOnSelected = selectedDateHabits,
                                    recordedDates = recordedDatesPerHabit,
                                    onHabit = { habit -> viewModel.toggleHabitExclusive(selectedDate, habit, selectedDateHabits) },
                                )
                                NeonDivider()
                                // The Habits, directly under the Journal (2026-12-01): a row of emoji, and the one pressed says its figures under it.
                                InformationBox(
                                    today = today,
                                    habits = customHabits,
                                    lastLoggedPerHabit = lastLoggedPerHabit,
                                    recordedDatesPerHabit = recordedDatesPerHabit,
                                    habitStreaks = habitStreaks,
                                    onOpenHabitNotes = onNavigateToHabitNotes,
                                    sectionSettings = informationSettings,
                                    onToggleHabitsExpanded = viewModel::toggleHabitsExpanded,
                                    dayOffChip = {
                                        DayOffChip(
                                            text = dayOffChipLabel,
                                            open = dayOffOpen,
                                            onClick = {
                                                dayOffOpen = !dayOffOpen
                                                if (!dayOffOpen) dayOffPickerOpen = false
                                            },
                                            modifier = Modifier.refId("0.3.4"),
                                        )
                                    },
                                )
                                NeonDivider()
                                SupplementsDropdown(
                                    today = careToday,
                                    selected = selectedDate,
                                    open = informationSettings.supplementsExpanded,
                                    onToggle = viewModel::toggleSupplementsExpanded,
                                    onSettings = { cardSettingsTab = CardSettingsTab.SUPPLEMENTS },
                                    onAdd = { cardSettingsTab = CardSettingsTab.SUPPLEMENTS },
                                )
                                NeonDivider()
                                // The Vitality card (0.33), the desktop's: how the last week of vitamins, skin care and upkeep went, what is needed, the bonus things and where I'm low.
                                VitalityCard(
                                    today = today,
                                    selected = selectedDate,
                                    habits = customHabits,
                                    upcoming = upcomingItems,
                                    record = vitalityRecord,
                                    onPick = { date ->
                                        requestMonth(YearMonth.from(date))
                                        viewModel.selectDate(date)
                                    },
                                )
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
            DayOffFlight(dayOffFlight, glow = CountdownGreen, ref = Modifier.refId("0.1.11"))
        }
    }

    if (remindersOpen) {
        TodoRemindersDialog(
            items = recurringItems,
            extras = extras,
            onSetDays = { item, days ->
                when (item) {
                    is UpcomingItem.TaskItem -> viewModel.saveTask(item.task.copy(showDaysBefore = days))
                    is UpcomingItem.EventItem -> viewModel.saveEvent(item.event.copy(showDaysBefore = days))
                }
            },
            onDismiss = { remindersOpen = false },
        )
    }

    if (showEditPromptDialog) {
        EditPromptDialog(
            value = promptSettings.customPrompt,
            onValueChange = { text -> aiInsightsViewModel.updateSettings { it.copy(customPrompt = text) } },
            onDismiss = { showEditPromptDialog = false },
        )
    }

    when (val target = eventDialogTarget) {
        is EventDialogTarget.Creating -> {
            EventDialog(
                initialEvent = null,
                defaultDate = selectedDate,
                onDismiss = { eventDialogTarget = EventDialogTarget.Hidden },
                onSave = { event ->
                    viewModel.saveEvent(event)
                    eventDialogTarget = EventDialogTarget.Hidden
                },
                onDelete = null,
            )
        }
        is EventDialogTarget.Editing -> {
            EventDialog(
                initialEvent = target.event,
                defaultDate = LocalDate.ofEpochDay(target.event.dateEpochDay),
                onDismiss = { eventDialogTarget = EventDialogTarget.Hidden },
                onSave = { event ->
                    viewModel.saveEvent(event)
                    eventDialogTarget = EventDialogTarget.Hidden
                },
                onDelete = {
                    viewModel.deleteEvent(target.event)
                    eventDialogTarget = EventDialogTarget.Hidden
                },
                onMarkDone = { day ->
                    viewModel.completeUpcomingItem(UpcomingItem.EventItem(target.event), day)
                    eventDialogTarget = EventDialogTarget.Hidden
                },
            )
        }
        EventDialogTarget.Hidden -> Unit
    }

    when (val target = taskDialogTarget) {
        is TaskDialogTarget.Creating -> {
            TaskDialog(
                initialTask = null,
                onDismiss = { taskDialogTarget = TaskDialogTarget.Hidden },
                onSave = { task ->
                    viewModel.saveTask(task)
                    taskDialogTarget = TaskDialogTarget.Hidden
                },
                onDelete = null,
            )
        }
        is TaskDialogTarget.Editing -> {
            TaskDialog(
                initialTask = target.task,
                onDismiss = { taskDialogTarget = TaskDialogTarget.Hidden },
                onSave = { task ->
                    viewModel.saveTask(task)
                    taskDialogTarget = TaskDialogTarget.Hidden
                },
                onDelete = {
                    viewModel.deleteTask(target.task)
                    taskDialogTarget = TaskDialogTarget.Hidden
                },
                onMarkDone = { day ->
                    viewModel.completeUpcomingItem(UpcomingItem.TaskItem(target.task), day)
                    taskDialogTarget = TaskDialogTarget.Hidden
                },
            )
        }
        TaskDialogTarget.Hidden -> Unit
    }

    // The settings window of the Supplements and the Skin care (the ⚙ of either opens it on its own part).
    cardSettingsTab?.let { tab -> CardSettingsDialog(tab, onClose = { cardSettingsTab = null }) }
}

/** How tall the Calendar's top row is, and how big its arrow and menu buttons are (2026-11-27: 48 and 40 dp before — a thinner row, to leave room for what is under the month). */
internal const val CALENDAR_HEADER_HEIGHT_DP = 40
internal const val CALENDAR_HEADER_ICON_DP = 36

/**
 * The Calendar's one top row, in Fourth Better's style: menu and previous on the left, the month in capitals and the year (tap them for the Month Overview, 0.7) with the month's
 * number after them (11 for November), a "Today" link when another month is showing, then next — and beside next the jelly phone (it glows neon green while the phone is connected to the PC, and opens the
 * Desktop link page) and the 👾 (the days-off countdown, lit while its section is down). (The 🎙 that was here is in Settings now.) The controls are a little smaller than usual and a long name like SEPTEMBER 2026 shrinks to fit, so it all stays on this one row. Each control has its
 * Reference-mode number, 0.1.1 to 0.1.8, in the order they are listed here.
 */
@Composable
private fun CalendarHeader(
    displayedMonth: YearMonth,
    today: LocalDate,
    isCurrentMonth: Boolean,
    phoneConnected: Boolean,
    onPhoneLink: () -> Unit,
    onMenuClick: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onHeaderClick: () -> Unit,
    onToday: () -> Unit,
) {
    val header = calendarHeaderText(displayedMonth, today)
    Row(
        modifier = Modifier.fillMaxWidth().height(CALENDAR_HEADER_HEIGHT_DP.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenuClick, modifier = Modifier.size(CALENDAR_HEADER_ICON_DP.dp).refId("0.1.1")) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
        IconButton(onClick = onPrevious, modifier = Modifier.size(CALENDAR_HEADER_ICON_DP.dp).refId("0.1.2")) { Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month") }
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            FitText(
                text = header.title,
                maxSp = 16f,
                minSp = 10f,
                modifier = Modifier.weight(1f, fill = false).clickable(onClick = onHeaderClick).refId("0.1.3"),
            )
            Text(
                text = header.number,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp).refId("0.1.4"),
            )
            // The year's last two digits, after the number ("SU 29 NOV 11 26"); another month has its whole year in its name.
            if (header.year.isNotEmpty()) {
                Text(
                    text = header.year,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 5.dp).refId("0.1.10"),
                )
            }
            if (!isCurrentMonth) {
                Text(
                    text = "Today",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 2.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onToday).padding(horizontal = 6.dp, vertical = 4.dp).refId("0.1.5"),
                )
            }
        }
        IconButton(onClick = onNext, modifier = Modifier.size(CALENDAR_HEADER_ICON_DP.dp).refId("0.1.6")) { Icon(Icons.Filled.ChevronRight, contentDescription = "Next month") }
        PhoneLinkButton(connected = phoneConnected, onClick = onPhoneLink, modifier = Modifier.padding(start = 2.dp, end = 6.dp).refId("0.1.7"))
    }
}

/** [text] on one line at the biggest size from [maxSp] down to [minSp] (1 sp at a time) that fits the width it is given. */
@Composable
private fun FitText(text: String, maxSp: Float, minSp: Float, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        var size = maxSp
        while (size > minSp && measurer.measure(text, androidx.compose.ui.text.TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false).size.width > constraints.maxWidth) size -= 1f
        Text(text = text, fontSize = size.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
    }
}

private val workTimeFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

/** What a day's cell shows about work: the first shift's times, or OFF on a day that has been read and
 * has no shift, or nothing at all. (The 👾 page's calendar shows the same.) */
internal fun WorkSchedule.cellFor(date: LocalDate): CellWork? {
    val shift = shiftOn(date)
    return when {
        shift != null -> CellWork(start = shift.start.format(workTimeFmt), end = shift.end.format(workTimeFmt))
        isOff(date) -> CellWork(off = true)
        else -> null
    }
}

/**
 * One week of the month grid, Monday to Sunday: seven day cells ([modifier] is what the scrolling list sizes the row with). Every day is a real day of its own month, with its own habits, work times and emoji — the white
 * neon line says where a month begins, so nothing is left blank or dimmed (the weeks at the edges of a month hold days of the month beside it). The week with the selected day is drawn above the others, so the selected
 * day's box and the light round it are never covered by the row under it.
 */
@Composable
private fun WeekRow(
    monday: LocalDate,
    modifier: Modifier,
    today: LocalDate,
    selectedDate: LocalDate,
    customHabits: List<CustomHabit>,
    habitsInView: Map<LocalDate, Set<Long>>,
    workSchedule: WorkSchedule,
    dayEmojis: Map<LocalDate, List<DayEmoji>>,
    dayPoints: Map<LocalDate, CellPoints?>,
    flashToday: Boolean,
    dayOffTarget: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
    val hasSelected = selectedDate.toEpochDay() - monday.toEpochDay() in 0..6
    Row(modifier = modifier.zIndex(if (hasSelected) 1f else 0f)) {
        repeat(7) { column ->
            val date = monday.plusDays(column.toLong())
            val isToday = date == today
            val activeHabitIds = habitsInView[date] ?: emptySet()
            CalendarDayCell(
                day = date.dayOfMonth,
                isSelected = date == selectedDate,
                isToday = isToday,
                flash = isToday && flashToday,
                habitColors = customHabits
                    .filter { it.id in activeHabitIds && it.linkedToCalendar }
                    .map { Color(it.colorArgb) },
                work = workSchedule.cellFor(date),
                onClick = { onDayClick(date) },
                modifier = Modifier.weight(1f),
                emojis = dayEmojis[date].orEmpty(),
                dayOffMarker = date == dayOffTarget,
                // What the day banked and fell short of: at the top right, away from the 👾 in the bottom corner.
                points = dayPoints[date],
                monthLine = monthLineEdges(date),
            )
        }
    }
}
