package com.example.a2.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.care.CareRepository
import com.example.a2.care.addedDosesOn
import com.example.a2.care.cardName
import com.example.a2.care.supplementState
import com.example.a2.care.EveningKind
import com.example.a2.care.RetiredProductsRepository
import com.example.a2.care.SeasonalUv
import com.example.a2.care.Supplement
import com.example.a2.care.availableKinds
import com.example.a2.care.buildWorkSchedule
import com.example.a2.care.mix
import com.example.a2.care.planRoutine
import com.example.a2.care.planZinc
import com.example.a2.care.skinNoteFor
import com.example.a2.care.vitaminEntries
import com.example.a2.care.withoutProducts
import com.example.a2.data.AppDatabase
import com.example.a2.data.WorkSchedule
import com.example.a2.link.linkWorkCoveredDays
import com.example.a2.link.linkWorkShifts
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.dosePointsOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.map

// The phone's copies of the desktop Calendar's Skin care card (PC1.5) and Supplements card (PC1.8), as they are drawn since 2026-11-27: the Skin care is the right half of the row under the month (one evening at a
// time, with arrows to the evenings before and after), the Supplements a drop-down under the Journal. Both are drawn from the SAME record ([CareRepository], which the desktop reads and changes through Desktop link)
// with the SAME planners (the care/ package is an identical copy of the desktop's), so what they show is always the same; only the layout is fitted to the smaller screen. What is drawn is in SectionsContent.kt.

private val careDayFmt = DateTimeFormatter.ofPattern("EEE d MMM")

private fun EveningKind.color(): Color = when (this) {
    EveningKind.GLYCOLIC -> Color(0xFFEF8FA8)
    EveningKind.TONER -> Color(0xFFB993F5)
    EveningKind.CALM -> Color(0xFF63C7C1)
    EveningKind.BRIGHTEN -> Color(0xFFF2B866)
    EveningKind.BOTH -> Color(0xFFA3C77B)
    EveningKind.REST -> Color(0xFF9AA0B4)
}

/** G(lycolic treatment), T(oner), N(iacinamide), C (Vitamin C), NC (both serums), R(est) — the same codes as on the desktop. */
private fun EveningKind.letter(): String = when (this) {
    EveningKind.GLYCOLIC -> "G"
    EveningKind.TONER -> "T"
    EveningKind.CALM -> "N"
    EveningKind.BRIGHTEN -> "C"
    EveningKind.BOTH -> "NC"
    EveningKind.REST -> "R"
}

/** The Fourth Better work times in the planner's own type (it plans around the shifts and the sun). */
internal fun WorkSchedule.forCare() = buildWorkSchedule(linkWorkShifts(this), linkWorkCoveredDays(this))

/** The days a workout was recorded — when the amino acids are taken. */
@Composable
internal fun trainedDays(): Set<LocalDate> {
    val context = LocalContext.current
    val days by produceState(emptySet<LocalDate>(), context) {
        AppDatabase.getInstance(context).gymDao().sessionsFull()
            .map { sessions -> sessions.map { LocalDate.ofEpochDay(it.session.dateEpochDay) }.toSet() }
            .collect { value = it }
    }
    return days
}

/** How many evenings after tonight the arrow can go on to (the plan is worked out that far ahead when it is asked to). */
internal const val SKIN_MAX_AHEAD_DAYS = 120

/** How far ahead the plan is worked out at the least: tonight and the next two nights (the nights after a change are planned again at once). */
internal const val SKIN_DAYS_AFTER = 2

/** The date beside "Today", "Yesterday" and "Tomorrow" at the top of the Skin care half: "28 Nov". */
private val careShortDateFmt = DateTimeFormatter.ofPattern("d MMM")

/**
 * What the evening is called at the top of the Skin care half (2026-11-28: the date is shown beside the word): "Today · 28 Nov", "Yesterday · 27 Nov", "Tomorrow · 29 Nov", else "Mon 30 Nov". [today] is the care day (it
 * begins at 03:00), so "Today" is still the evening before from midnight until then.
 */
internal fun skinDayLabel(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, date)) {
    0L -> "Today · ${date.format(careShortDateFmt)}"
    -1L -> "Yesterday · ${date.format(careShortDateFmt)}"
    1L -> "Tomorrow · ${date.format(careShortDateFmt)}"
    else -> date.format(careDayFmt)
}

/**
 * The Skin care, the right half of the row under the month (DevId 0.23): ONE evening — the day picked on the Calendar to begin with, today when none is — what it puts on (its short code and name), a tick when it can have
 * been done (today and earlier), and arrows each side of its day that walk to the evening before and after. HOLD the product's name to choose another for that evening (the nights after it are planned again at once, so the
 * routine stays even); a tick is given, and taken back, by pressing it. A night with no tick was not done, and the plan moves on without it (see [planRoutine]).
 */
@Composable
fun SkinCareHalf(today: LocalDate, selected: LocalDate, workSchedule: WorkSchedule, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember { CareRepository.getInstance(context) }
    val care by repository.state.collectAsState()
    val work = remember(workSchedule) { workSchedule.forCare() }
    LaunchedEffect(today) {
        repository.change { it.copy(skin = it.skin.ensureStarted(today), vitamins = it.vitamins.ensureStarted(today)) }
    }
    val skin = care.skin
    // The products the user has taken off their list (the phone's own choice): the plan is worked out and then leaves them out.
    val retired by remember { RetiredProductsRepository.getInstance(context) }.retired.collectAsState()
    // The evening shown: the day picked on the Calendar, moved a day at a time by the arrows (picking another day on the Calendar starts it again from that day).
    var shown by remember(selected) { mutableStateOf(selected) }
    val ahead = ChronoUnit.DAYS.between(today, shown).toInt().coerceIn(SKIN_DAYS_AFTER, SKIN_MAX_AHEAD_DAYS)
    val routine = remember(today, skin, work, retired, ahead) { planRoutine(today, skin.startedOn, ahead, skin.log, work, SeasonalUv, skin.confirmFrom).withoutProducts(retired) }
    val day = routine.firstOrNull { it.date == shown }
    val log = skin.log

    DevId("0.23", "Skin care")
    val view = if (day == null) {
        SkinHalfView(skinDayLabel(shown, today), shown == today, "", "No plan for this day", EveningKind.REST.color(), rest = true, skipped = false, done = false, tickable = false, choices = emptyList(), picked = false, note = "")
    } else {
        val kind = log.usedOn(day.date) ?: day.eveningKind
        val rest = kind == EveningKind.REST
        // An evening nobody ticked counts as a rest night (2026-11-29): it reads "Rest night" like one, but its tick stays, so a forgotten evening can still be given late.
        val restLook = rest || day.missed
        SkinHalfView(
            dayLabel = skinDayLabel(day.date, today),
            isToday = day.date == today,
            letter = kind.letter(),
            label = if (restLook) EveningKind.REST.label else kind.label,
            color = kind.color(),
            rest = restLook,
            skipped = false,
            done = log.doneOn(day.date),
            tickable = !rest && !day.date.isAfter(today),
            choices = availableKinds(retired).map { choice -> SkinChoiceView(choice.name, choice.letter(), choice.label, choice.color(), choice == kind) },
            picked = day.date in log.chosenKinds,
            // Under the day, in small type: whether it is a rest day, and what was used (or is planned for) the evening before it.
            note = skinNoteFor(day, routine, log),
        )
    }
    SkinHalf(
        view = view,
        onPrevious = { if (routine.firstOrNull()?.date?.isBefore(shown) == true) shown = shown.minusDays(1) },
        onNext = { if (ChronoUnit.DAYS.between(today, shown) < SKIN_MAX_AHEAD_DAYS) shown = shown.plusDays(1) },
        onTick = { day?.let { d -> repository.change { it.copy(skin = it.skin.setEvening(d.date, d.eveningKind, !log.doneOn(d.date))) } } },
        onChoose = { key -> day?.let { d -> repository.change { it.copy(skin = it.skin.chooseEvening(d.date, EveningKind.valueOf(key), today)) } } },
        onFollowPlan = { day?.let { d -> repository.change { it.copy(skin = it.skin.setChosen(d.date, null)) } } },
        onSettings = onSettings,
        modifier = modifier,
    )
}

/**
 * The Supplements drop-down (DevId 0.24): what to take and when, for the day selected — by the time of day (Morning, Midday, Evening, and Training for the amino acids), by name only, close together — with a tick for each
 * as it is taken, today or late for an earlier day (a day still to come has no ticks). A tick means taken; from the day ticking began a supplement with no tick counts as not taken once its day has passed, and zinc is
 * planned again around a missed dose. Closed, it is one thin row ("3 of 6"). The ⚙ (0.24.11) opens the settings window (0.34): the choices (zinc every day, magnesium tablets, how many days a week the 4,000 IU vitamin D
 * softgel, how many beef organ capsules) — the same ones as on the desktop.
 */
@Composable
fun SupplementsDropdown(today: LocalDate, selected: LocalDate, open: Boolean, onToggle: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null) {
    val context = LocalContext.current
    val repository = remember { CareRepository.getInstance(context) }
    val care by repository.state.collectAsState()
    // The points the user changed (the Vitality card keeps them): shown as a muted "+5" beside each name.
    val pointsState by remember { VitalityRepository.getInstance(context) }.state.collectAsState()
    val trained = trainedDays()
    val vit = care.vitamins
    val settings = vit.settings
    val zincTaken = vit.marks.filterValues { it[Supplement.ZINC] == true }.keys
    val zincSkipped = vit.marks.filterValues { it[Supplement.ZINC] == false }.keys
    val zinc = remember(today, vit) { planZinc(today, vit.trackedFrom, zincTaken, settings, skipped = zincSkipped, tickFrom = vit.tickFrom) }
    val trainedToday: Boolean? = if (selected <= today) selected in trained else null
    val entries = remember(selected, today, vit, trainedToday) {
        vitaminEntries(selected, today, settings, trainedToday, zinc, vit.marks[selected].orEmpty(), vit.tickFrom)
    }
    // The supplements added with the + button (the same list as on the desktop): one dose, one tick each, kept under "added:" and the dose's key.
    val addedDoses = remember(selected, today, vit) {
        addedDosesOn(vit.added, selected).map { dose ->
            val ticked = dose.key in vit.addedTaken[selected].orEmpty()
            dose to supplementState(selected, today, scheduled = dose.supplement.scheduledOn(selected), mark = if (ticked) true else null, tickFrom = dose.supplement.addedOn)
        }
    }
    val doses = entries.filter { it.state.isOnTheDay }.map { entry ->
        DoseView(entry.supplement.name, entry.supplement.short, entry.supplement.slot, entry.state, dosePointsOf(entry.supplement.short, pointsState.points), mix = entry.supplement.mix)
    } + addedDoses.filter { it.second.isOnTheDay }.map { (dose, state) ->
        DoseView("added:${dose.key}", dose.rowText, dose.slot, state, dosePointsOf(cardName(dose.supplement.name), pointsState.points))
    }

    DevId("0.24", "Supplements")
    SupplementsSection(
        open = open,
        onToggle = onToggle,
        dayLabel = if (selected == today) "TODAY" else selected.format(careDayFmt),
        isToday = selected == today,
        doses = doses,
        tickable = !selected.isAfter(today),
        onDose = { key ->
            if (key.startsWith("added:")) {
                val doseKey = key.removePrefix("added:")
                val ticked = doseKey in vit.addedTaken[selected].orEmpty()
                repository.change { it.copy(vitamins = it.vitamins.setAddedTaken(selected, doseKey, !ticked)) }
                return@SupplementsSection
            }
            entries.firstOrNull { it.supplement.name == key }?.let { entry ->
                repository.change { it.copy(vitamins = it.vitamins.setMark(selected, entry.supplement, if (entry.state == com.example.a2.care.DoseState.TAKEN) null else true)) }
            }
        },
        onSettings = onSettings,
        modifier = modifier,
        onAdd = onAdd,
    )
}

/** A choice with a − and a + around its number, kept within [range]. */
@Composable
internal fun CareStepper(title: String, value: Int, range: IntRange, ref: String = "", onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        CareStepButton("−", value > range.first, "$ref.1") { onChange(value - 1) }
        Text("$value", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        CareStepButton("+", value < range.last, "$ref.2") { onChange(value + 1) }
    }
}

@Composable
private fun CareStepButton(label: String, enabled: Boolean, ref: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = if (enabled) 0.12f else 0.04f))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier).refId(ref),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
    }
}
