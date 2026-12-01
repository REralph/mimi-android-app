package com.example.a2.ui.calendar

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.a2.care.CareRepository
import com.example.a2.care.CareState
import com.example.a2.care.SeasonalUv
import com.example.a2.care.planRoutine
import com.example.a2.data.CustomHabit
import com.example.a2.data.WorkSchedule
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import com.example.a2.ui.theme.refId
import com.example.a2.ui.vitality.BonusView
import com.example.a2.ui.vitality.HabitChoice
import com.example.a2.ui.vitality.LocalPoseLibrary
import com.example.a2.ui.vitality.LocalVitalityRef
import com.example.a2.ui.vitality.PoseLibrary
import com.example.a2.ui.vitality.PoseSource
import com.example.a2.ui.vitality.MoreInfo
import com.example.a2.ui.vitality.SafetyLine
import com.example.a2.ui.vitality.SupplementLine
import com.example.a2.ui.vitality.VitalityBonusDialog
import com.example.a2.ui.vitality.VitalityHabitsDialog
import com.example.a2.ui.vitality.VitalityPointsDialog
import com.example.a2.ui.vitality.VitalityView
import com.example.a2.vitality.BONUS_POINTS
import com.example.a2.vitality.BonusNeed
import com.example.a2.vitality.DayVitality
import com.example.a2.vitality.SCORE_MAX_DAYS
import com.example.a2.vitality.VITALITY_DAYS
import com.example.a2.vitality.openPeriod
import com.example.a2.vitality.VitalityLevel
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.openLevel
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.badHabitDays
import com.example.a2.vitality.badIds
import com.example.a2.vitality.habitPoints
import com.example.a2.vitality.withHabitPoints
import com.example.a2.vitality.bonusNextDue
import com.example.a2.vitality.bonusWhenIn
import com.example.a2.vitality.choresRecord
import com.example.a2.vitality.doneNames
import com.example.a2.vitality.dosePointsOf
import com.example.a2.vitality.facts
import com.example.a2.vitality.insightsOf
import com.example.a2.vitality.isDone
import com.example.a2.vitality.lastDone
import com.example.a2.vitality.lowSections
import com.example.a2.vitality.neededNow
import com.example.a2.vitality.recommendationsOf
import com.example.a2.vitality.recurringNeeds
import com.example.a2.vitality.skinStateOn
import com.example.a2.vitality.supplementNote
import com.example.a2.vitality.ChoreDone
import com.example.a2.vitality.ScoredHabit
import com.example.a2.vitality.choreBonusByDay
import com.example.a2.vitality.gymPointsOn
import com.example.a2.vitality.habitPointsByDay
import com.example.a2.vitality.streakPointsByDay
import com.example.a2.vitality.isRecurring
import com.example.a2.vitality.toggled
import com.example.a2.vitality.vitalityRecord
import com.example.a2.vitality.withBad
import com.example.a2.vitality.withBonus
import com.example.a2.vitality.withEvery
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What each habit is worth (signed: a bad habit's cost is negative): the points the user gave it in the ⚙, else the usual. A habit worth 0 isn't scored. The Vitality card's window of habits and the record both read this.
 */
internal fun habitWorth(habits: List<CustomHabit>, settings: VitalityState): Map<Long, Int> {
    val facts = habits.facts()
    return habits.filter { !it.isStreakHabit }.associate { it.id to settings.habitPoints(facts.first { f -> f.id == it.id }, facts) }
}

/**
 * How many days back the record goes: from the day ticking began (the vitamins', or the skin care's confirming) — at least the [VITALITY_DAYS] of the squares and at most [SCORE_MAX_DAYS] — because the score counts every day
 * since the record began (the squares, the rank and "where I'm low" still use only the last 60).
 */
internal fun recordWindowDays(today: LocalDate, care: CareState): Int {
    val first = listOfNotNull(care.vitamins.tickFrom, care.skin.confirmFrom).minOrNull()
    return first?.let { (ChronoUnit.DAYS.between(it, today).toInt() + 1).coerceIn(VITALITY_DAYS, SCORE_MAX_DAYS) } ?: VITALITY_DAYS
}

/**
 * The whole record the card and the Calendar's day cells are drawn from: the days since ticking began (at least the last 60), oldest first, ending [today] — the vitamin ticks, the evening's skin care, the repeating things
 * settled each day, the habits and the gym sessions, each worth what it was worth that day (more the more often it was done in the week before), with the allowance forgiving each thing's first free misses. Not composable,
 * so a test can call it.
 */
internal fun buildVitalityRecord(
    today: LocalDate,
    workSchedule: WorkSchedule,
    care: CareState,
    trained: Set<LocalDate>,
    habits: List<CustomHabit>,
    recordedDates: Map<Long, List<LocalDate>>,
    upcoming: List<UpcomingItem>,
    history: List<UpcomingHistoryEntry>,
    settings: VitalityState,
    worth: Map<Long, Int>,
): List<DayVitality> {
    val skin = care.skin
    val windowDays = recordWindowDays(today, care)
    val work = workSchedule.forCare()
    val skinPlan = planRoutine(today, skin.startedOn, 0, skin.log, work, SeasonalUv, skin.confirmFrom).associateBy { it.date }
    val badIds = worth.filterValues { it < 0 }.keys
    val goodIds = worth.filterValues { it > 0 }.keys
    val badDays = badHabitDays(habits, recordedDates, badIds, today, windowDays)
    val goodDays = badHabitDays(habits, recordedDates, goodIds, today, windowDays)
    val worthByName = habits.filter { (worth[it.id] ?: 0) != 0 }.associate { "${it.emoji} ${it.name}" to worth.getValue(it.id) }
    val chores = choresRecord(today, upcoming, history, windowDays)
    // Consistency (2026-11-27): what each habit logged on a day was worth THAT day — more the more often it was done in the week before — and the same for a gym day and for the repeating things done on time.
    val scored = habits.filter { !it.isStreakHabit }.map { ScoredHabit(it.id, "${it.emoji} ${it.name}", worth[it.id] ?: 0) }
    val perDayPoints = habitPointsByDay(scored, recordedDates, today, windowDays)
    // Streak (2026-12-01): the streak habit's days earn more the longer the run goes on (2, 4, 6, 8, then 10 a day); a day with a bad habit on it isn't Streak, so it starts again.
    val streakHabit = habits.firstOrNull { it.isStreakHabit }
    val streakLabel = streakHabit?.let { "${it.emoji} ${it.name}" }
    val streakPoints = if (streakHabit != null) streakPointsByDay(recordedDates[streakHabit.id].orEmpty(), today, windowDays) else emptyMap()
    val choreBonus = choreBonusByDay(history.filter { it.isRecurring() }.map { ChoreDone(it.title, it.dueDate, it.completedDate) })
    return vitalityRecord(
        today, care, trained, badDays,
        skinOn = { date -> skinStateOn(date, today, skin.confirmFrom, skinPlan, skin.log.eveningsDone) },
        chores = chores,
        bonusOn = { date -> settings.doneNames(date) },
        pointsOf = { name -> dosePointsOf(name, settings.points) },
        goodHabits = if (streakLabel == null) goodDays else goodDays + streakPoints.keys.associateWith { day -> goodDays[day].orEmpty() + streakLabel },
        habitPoints = worthByName,
        habitPointsOn = { date -> (perDayPoints[date].orEmpty() + (streakLabel?.let { l -> streakPoints[date]?.let { mapOf(l to it) } }.orEmpty())) },
        gymPointsOn = { date -> gymPointsOn(date, trained) },
        choreBonusOn = { date -> choreBonus[date] ?: 0 },
        windowDays = windowDays,
    )
}

/**
 * [buildVitalityRecord] with the phone's own data (the care record, the settings, the gym sessions), worked out again only when something it reads changes — a tick, a habit, a gym session, a point value — and not when only
 * the stretch the score is read over is changed. The Calendar asks for it once and hands it to the card and to the day cells.
 */
@Composable
internal fun rememberVitalityRecord(
    today: LocalDate,
    workSchedule: WorkSchedule,
    habits: List<CustomHabit>,
    recordedDates: Map<Long, List<LocalDate>>,
    upcoming: List<UpcomingItem>,
    history: List<UpcomingHistoryEntry>,
): List<DayVitality> {
    val context = LocalContext.current
    val careRepository = remember { CareRepository.getInstance(context) }
    val repository = remember { VitalityRepository.getInstance(context) }
    val care by careRepository.state.collectAsState()
    val settings by repository.state.collectAsState()
    val trained = trainedDays()
    val worth = remember(settings, habits) { habitWorth(habits, settings) }
    // The keys are what the record is made from: choosing a stretch under the score changes the settings too, and must not work the whole record out again.
    return remember(today, workSchedule, habits, recordedDates, upcoming, history, care, trained, worth, settings.bonus, settings.points) {
        buildVitalityRecord(today, workSchedule, care, trained, habits, recordedDates, upcoming, history, settings, worth)
    }
}

/**
 * The Vitality card (DevId 0.33): the desktop's card on the phone — a companion emoji whose mood shows how the last week of vitamins, skin care and upkeep went (hurt by bad habits, charged by the gym), the score as points
 * gathered out of what the stretch chosen under it could have given (a day, 3 days, a week, a month, 3 months, or everything since the record began: every day is worth up to 100), where the points went, what is needed
 * now, the bonus things (a massage, the sauna: +10 a day they are done) and a 60-day record of one square a day, with where the user is running low and how that could be affecting them. It is drawn from the care record the
 * Skin care and Supplements cards use, the gym sessions, the habits that were logged, and the history of the repeating tasks and events that were ticked off, with the same rules as the desktop (the vitality/ package).
 * Tapping a square shows that day on the Calendar. The settings (which habits are bad, the bonus things, whether the card is folded, the stretch the score is read over) are kept on the phone only — the desktop has its own.
 */
@Composable
fun VitalityCard(
    today: LocalDate,
    selected: LocalDate,
    habits: List<CustomHabit>,
    upcoming: List<UpcomingItem>,
    // The record, worked out by the Calendar (see [rememberVitalityRecord]): the card draws the last 60 days of it as squares and reads the score over the whole of it.
    record: List<DayVitality>,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val careRepository = remember { CareRepository.getInstance(context) }
    val repository = remember { VitalityRepository.getInstance(context) }
    val care by careRepository.state.collectAsState()
    val settings by repository.state.collectAsState()
    val trained = trainedDays()
    val facts = remember(habits) { habits.facts() }
    // What each habit is worth (signed: a bad habit's cost is negative): a habit worth 0 isn't scored.
    val worth = remember(settings, habits) { habitWorth(habits, settings) }
    val days = remember(record) { record.takeLast(VITALITY_DAYS) }
    var moreOpen by remember { mutableStateOf(false) } // "More information" is closed until it is opened
    // The level the card shows this visit: it opens as the user chose in its settings, and the arrow steps through the three (not kept: the choice in the settings is).
    val openLevel = settings.openLevel()
    var live by remember(openLevel) { mutableStateOf(openLevel) }
    val more = remember(days, settings.points, care, selected, trained) {
        MoreInfo(
            supplements = days.takeLast(30).flatMap { it.taken + it.missed }.distinct().map { SupplementLine(it, dosePointsOf(it, settings.points), supplementNote(it)) },
            // The phone is where the gym and the habits are recorded, so they are always up to date here.
            insights = insightsOf(days, gymKnown = true),
            suggestions = recommendationsOf(days),
            // The safety check for the day selected (it used to be under the Supplements card as a red "over the limit" line).
            checks = safetyLines(care, selected, today, trained),
            checkDay = selected.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")),
        )
    }
    val recurring = remember(upcoming, today) { recurringNeeds(upcoming, today) }
    val needs = remember(days, recurring, settings.bonus, today) { neededNow(days.lastOrNull(), recurring, bonusNeeds(settings, today)) }
    // The phone is where the gym and the habits are recorded, so they are always up to date here.
    val low = remember(days, recurring) { lowSections(days, recurring, gymKnown = true) }
    val tickDay = completionDay(selected, today)
    val bonus = remember(settings.bonus, tickDay, today) { bonusViews(settings, tickDay, today) }

    var explaining by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }

    DevId("0.33", "Vitality card")
    // The saved poses of the companion (the mini animated character): the library in the app's assets/poses folder, read once.
    val poseLibrary = remember { PoseLibrary.load(AssetPoseSource(context.assets)) }
    CompositionLocalProvider(LocalVitalityRef provides { id -> Modifier.refId(id) }, LocalPoseLibrary provides poseLibrary) {
        // No box round it (2026-11-27): the page is one stack with a line of neon between the sections.
        Column(modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            VitalityView(
                days = days,
                today = today,
                selected = selected,
                onPick = onPick,
                onSettings = { choosing = true },
                animate = true,
                level = live,
                onToggle = { live = live.next() },
                onHelp = { explaining = true },
                needs = needs,
                low = low,
                lowNote = null,
                more = more,
                moreOpen = moreOpen,
                onToggleMore = { moreOpen = !moreOpen },
                onPoints = { name, value -> repository.setPoints(name, value) },
                onUsualPoints = repository::useUsualPoints,
                bonus = bonus,
                onBonusTick = { id -> repository.change { it.toggled(id, tickDay) } },
                onBonusManage = { managing = true },
                record = record,
                period = settings.openPeriod(),
                onPeriod = repository::choosePeriod,
            )
        }
        if (explaining) VitalityPointsDialog(onClose = { explaining = false })
        if (choosing) {
            VitalityHabitsDialog(
                habits = habits.filter { !it.isStreakHabit }.map { HabitChoice(it.id, it.emoji, it.name, worth[it.id] ?: 0) },
                onPoints = { id, signed -> repository.change { s -> s.withHabitPoints(facts.first { it.id == id }, signed, facts) } },
                onUseDefault = repository::useDefaultBad,
                onClose = { choosing = false },
                level = openLevel,
                onLevel = repository::chooseLevel,
            )
        }
        if (managing) {
            VitalityBonusDialog(
                bonus = settings.bonus,
                onSetEvery = { id, months -> repository.change { it.withEvery(id, months, today) } },
                onRemove = { id -> repository.change { s -> s.copy(bonus = s.bonus.filterNot { it.id == id }) } },
                onAdd = { name, emoji ->
                    var added = false
                    repository.change { s -> s.withBonus(name, emoji)?.also { added = true } ?: s }
                    added
                },
                onClose = { managing = false },
            )
        }
    }
}

/** The saved poses in the app's assets (assets/poses: manifest.json and the sprite sheets, see tools/poses/README.md in the desktop project). */
private class AssetPoseSource(private val assets: AssetManager) : PoseSource {
    override fun manifest(): String? = runCatching { assets.open("poses/manifest.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()

    override fun sheet(name: String): ImageBitmap? = runCatching { assets.open("poses/$name").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
}

/** The bonus things for the needed list: how many days to each one's next date (null for one with no schedule) and whether it was done today. */
internal fun bonusNeeds(settings: VitalityState, today: LocalDate): List<BonusNeed> = settings.bonus.map { thing ->
    val next = bonusNextDue(thing.everyMonths, thing.lastDone(), thing.startedOn?.let(LocalDate::ofEpochDay), today)
    BonusNeed(thing.emoji, thing.name, next?.let { ChronoUnit.DAYS.between(today, it) }, thing.isDone(today))
}

/** The bonus buttons as of the day ticks go to ([doneDay]): what was done then and when each is next due. */
internal fun bonusViews(settings: VitalityState, doneDay: LocalDate, today: LocalDate): List<BonusView> = settings.bonus.map { thing ->
    val next = bonusNextDue(thing.everyMonths, thing.lastDone(), thing.startedOn?.let(LocalDate::ofEpochDay), today)
    val last = thing.lastDone()?.let { "last done " + if (it == today) "today" else if (it == today.minusDays(1)) "yesterday" else "${ChronoUnit.DAYS.between(it, today)} days ago" } ?: "not done yet"
    BonusView(thing.id, thing.emoji, thing.name, thing.isDone(doneDay), "${thing.name} — $last · next ${bonusWhenIn(next?.let { ChronoUnit.DAYS.between(today, it) })} · +$BONUS_POINTS")
}

/** The day's amounts from the supplements against their limits, as lines for the "More information" safety check: the tablets on the plan for [selected], as the Supplements card works them out. */
private fun safetyLines(care: com.example.a2.care.CareState, selected: LocalDate, today: LocalDate, trained: Set<LocalDate>): List<SafetyLine> {
    val vit = care.vitamins
    val settings = vit.settings
    val zincTaken = vit.marks.filterValues { it[com.example.a2.care.Supplement.ZINC] == true }.keys
    val zincSkipped = vit.marks.filterValues { it[com.example.a2.care.Supplement.ZINC] == false }.keys
    val zinc = com.example.a2.care.planZinc(today, vit.trackedFrom, zincTaken, settings, skipped = zincSkipped, tickFrom = vit.tickFrom)
    val trainedOn: Boolean? = if (selected <= today) selected in trained else null
    val entries = com.example.a2.care.vitaminEntries(selected, today, settings, trainedOn, zinc, vit.marks[selected].orEmpty(), vit.tickFrom)
    fun amount(value: Double, unit: String) = (if (value == Math.rint(value)) value.toLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", value)) + " " + unit
    return com.example.a2.care.checkDay(entries.map { it.line }).map { c ->
        SafetyLine(c.nutrient.label, amount(c.amount, c.nutrient.unit), c.nutrient.limit?.let { amount(it, c.nutrient.unit) }, c.verdict.severity)
    }
}
