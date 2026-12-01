package com.example.a2.voice

import com.example.a2.care.CareRepository
import com.example.a2.care.DayRoutine
import com.example.a2.care.DoseState
import com.example.a2.care.EveningKind
import com.example.a2.care.Product
import com.example.a2.care.SeasonalUv
import com.example.a2.care.Slot
import com.example.a2.care.Supplement
import com.example.a2.care.VitaminEntry
import com.example.a2.care.VitaminState
import com.example.a2.care.eveningProducts
import com.example.a2.care.planRoutine
import com.example.a2.care.planZinc
import com.example.a2.care.sunscreenReason
import com.example.a2.care.buildWorkSchedule
import com.example.a2.care.careDayOf
import com.example.a2.care.vitaminEntries
import com.example.a2.data.CountdownKind
import com.example.a2.data.CountdownSettings
import com.example.a2.data.WorkSchedule
import com.example.a2.data.countdownBreakdown
import com.example.a2.data.countdownTarget
import com.example.a2.data.countdownText
import com.example.a2.link.linkWorkCoveredDays
import com.example.a2.link.linkWorkShifts
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// What Mimi does with a [VoiceCommand]: answers from the same records the Calendar shows — the skin-care plan, the supplements card, the work times from Fourth
// Better, the 👾 countdown, the tasks and events — and ticks things off through the SAME repository the cards use ([CareRepository]), so a "complete morning
// vitamins" is exactly the ticks you would have made by hand (and syncs to the PC the same way). Everything it ticks can be taken back with "undo".

/** What Mimi says back: a [headline], optional [lines] under it, and [spoken] — the whole answer as one piece of speech. [undoable] = something was ticked. */
data class VoiceReply(
    val headline: String,
    val lines: List<String> = emptyList(),
    val undoable: Boolean = false,
    val spoken: String = (listOf(headline) + lines).joinToString(" "),
)

/** One thing on a day's list: its [title], when ([time], null = all day) and whether it is overdue. */
data class AgendaItem(val title: String, val time: LocalTime? = null, val overdue: Boolean = false)

/** The events and the tasks of one day. */
data class AgendaDay(val events: List<AgendaItem> = emptyList(), val tasks: List<AgendaItem> = emptyList())

/** Where the assistant reads what is not in the care record: the work times, the workouts, the day's list and the countdown's settings. */
interface AssistantSource {
    suspend fun workSchedule(): WorkSchedule

    /** The days a workout was recorded (when the amino acids are taken). */
    suspend fun trainedDays(): Set<LocalDate>

    suspend fun agenda(date: LocalDate): AgendaDay

    fun countdownSettings(): CountdownSettings
}

/** "9 AM", "5:30 PM" — how a time is said (and shown) in an answer. */
fun spokenTime(time: LocalTime): String {
    val hour = if (time.hour % 12 == 0) 12 else time.hour % 12
    val suffix = if (time.hour < 12) "AM" else "PM"
    return if (time.minute == 0) "$hour $suffix" else "$hour:${"%02d".format(time.minute)} $suffix"
}

/** "A, B and C" (or with [last] — "then" — between the last two, comma-less when [separator] says so). */
internal fun joinNames(names: List<String>, separator: String = ", ", last: String = " and "): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    else -> names.dropLast(1).joinToString(separator) + last + names.last()
}

private fun slotWord(slot: Slot): String = when (slot) {
    Slot.MORNING -> "morning"
    Slot.MIDDAY -> "midday"
    Slot.EVENING -> "evening"
    Slot.TRAINING -> "training"
}

private fun slotWords(slots: Collection<Slot>): String = joinNames(Slot.entries.filter { it in slots }.map(::slotWord))

private fun slotTitle(slot: Slot): String = slot.label.substringBefore(',').replaceFirstChar { it.uppercase(Locale.ROOT) }

/** Today's (or [date]'s) supplements as the Supplements card works them out — the same planners — and only the ones on that day's plan. */
internal fun vitaminEntriesOn(vitamins: VitaminState, date: LocalDate, today: LocalDate, trainedDays: Set<LocalDate>): List<VitaminEntry> {
    val settings = vitamins.settings
    val zincTaken = vitamins.marks.filterValues { it[Supplement.ZINC] == true }.keys
    val zincSkipped = vitamins.marks.filterValues { it[Supplement.ZINC] == false }.keys
    val zinc = planZinc(today, vitamins.trackedFrom, zincTaken, settings, skipped = zincSkipped, tickFrom = vitamins.tickFrom)
    val trained: Boolean? = if (date <= today) date in trainedDays else null
    return vitaminEntries(date, today, settings, trained, zinc, vitamins.marks[date].orEmpty(), vitamins.tickFrom).filter { it.state.isOnTheDay }
}

/**
 * Answers and acts on what the user asks. [now] is the moment (a fake one in tests). Not thread-safe: ask one thing at a time, which a person talking does anyway.
 * The last thing ticked can be taken back with [VoiceCommand.Undo]; only that one.
 */
class VoiceAssistant(
    private val care: CareRepository,
    private val source: AssistantSource,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private class UndoStep(val run: () -> Unit)

    private var undo: UndoStep? = null

    /** Whether there is something ticked that "undo" would take back. */
    val canUndo: Boolean get() = undo != null

    /** Understands [heard] and does it. */
    suspend fun ask(heard: String): VoiceReply = run(parseVoiceCommand(heard))

    suspend fun run(command: VoiceCommand): VoiceReply = when (command) {
        is VoiceCommand.SkinRoutine -> skinRoutine(command.day, command.part)
        is VoiceCommand.SkinDone -> skinDone(command.part)
        is VoiceCommand.VitaminsList -> vitaminsList(command.slots, command.onlyLeft, command.day)
        is VoiceCommand.VitaminsDone -> vitaminsDone(command.slots)
        is VoiceCommand.VitaminTaken -> vitaminTaken(command.supplements, command.spoken)
        is VoiceCommand.Shift -> shift(command.day)
        VoiceCommand.DaysOff -> daysOff()
        is VoiceCommand.Agenda -> agenda(command.day)
        VoiceCommand.Undo -> takeBack()
        VoiceCommand.Help -> help()
        is VoiceCommand.Unknown -> unknown(command.heard)
    }

    /** The calendar day: what work and the tasks go by. */
    private fun today(): LocalDate = now().toLocalDate()

    private fun dateOf(day: DayRef): LocalDate = if (day == DayRef.TOMORROW) today().plusDays(1) else today()

    /** The day the vitamins and the skin care go by (2026-11-28): the care day, which begins at 03:00 — so "tonight" at 00:30 is still the evening before, as on the Calendar's cards. */
    private fun careToday(): LocalDate = careDayOf(now())

    private fun careDateOf(day: DayRef): LocalDate = if (day == DayRef.TOMORROW) careToday().plusDays(1) else careToday()

    private fun dayWord(day: DayRef): String = if (day == DayRef.TOMORROW) "tomorrow" else "today"

    /** Notes today as the day the routine and the ticking began, the first time (the Calendar's cards do the same when they are opened) — idempotent. */
    private fun started() {
        val t = careToday()
        care.change { it.copy(skin = it.skin.ensureStarted(t), vitamins = it.vitamins.ensureStarted(t)) }
    }

    private suspend fun entriesOn(date: LocalDate): List<VitaminEntry> = vitaminEntriesOn(care.state.value.vitamins, date, careToday(), source.trainedDays())

    // ---- vitamins ----

    private suspend fun vitaminsList(slots: Set<Slot>, onlyLeft: Boolean, day: DayRef): VoiceReply {
        started()
        val word = dayWord(day)
        val all = entriesOn(careDateOf(day)).filter { slots.isEmpty() || it.supplement.slot in slots }
        val scope = if (slots.isEmpty()) "vitamins" else "${slotWords(slots)} vitamins"
        if (all.isEmpty()) return VoiceReply("You have no $scope planned for $word.")
        val isToday = day == DayRef.TODAY
        val left = all.filter { !(isToday && it.state.countsAsTaken) }
        if (onlyLeft && left.isEmpty()) return VoiceReply("You've taken all your $scope — nothing left $word.")
        val shown = if (onlyLeft) left else all
        val lines = Slot.entries.mapNotNull { slot ->
            val inSlot = shown.filter { it.supplement.slot == slot }
            if (inSlot.isEmpty()) return@mapNotNull null
            val toTake = inSlot.filter { !(isToday && it.state.countsAsTaken) }.map { it.supplement.short }
            val taken = inSlot.filter { isToday && it.state.countsAsTaken }.map { it.supplement.short }
            slotTitle(slot) + ": " + when {
                toTake.isEmpty() -> "all taken — ${joinNames(taken)}."
                taken.isEmpty() -> "${joinNames(toTake)}."
                else -> "still to take ${joinNames(toTake)}; taken ${joinNames(taken)}."
            }
        }
        val headline = when {
            !isToday -> "Your $scope for tomorrow."
            onlyLeft -> "Still to take today."
            else -> "Your $scope today — ${all.size - left.size} of ${all.size} taken."
        }
        return VoiceReply(headline, lines)
    }

    private suspend fun vitaminsDone(slots: Set<Slot>): VoiceReply {
        started()
        val hour = now().hour
        // Without a time of day named: every part of the day that has begun (morning always, midday from noon, evening from five).
        val target = slots.ifEmpty { buildSet { add(Slot.MORNING); if (hour >= 12) add(Slot.MIDDAY); if (hour >= 17) add(Slot.EVENING) } }
        val entries = entriesOn(careToday()).filter { it.supplement.slot in target }
        val scope = "${slotWords(target)} vitamins"
        if (entries.isEmpty()) return VoiceReply("You have no $scope today.")
        return tick(entries, "your $scope", "Your $scope are already ticked.")
    }

    private suspend fun vitaminTaken(supplements: Set<Supplement>, spoken: String): VoiceReply {
        started()
        val entries = entriesOn(careToday()).filter { it.supplement in supplements }
        if (entries.isEmpty()) return VoiceReply("$spoken isn't on today's list.", listOf("Say “what vitamins are left?” to hear what is."))
        return tick(entries, spoken, "$spoken is already ticked.")
    }

    /** Ticks every one of [entries] not ticked yet, remembers how to take it back, and says what was done. */
    private fun tick(entries: List<VitaminEntry>, what: String, alreadyDone: String): VoiceReply {
        val t = careToday()
        val toTick = entries.filter { it.state != DoseState.TAKEN }
        if (toTick.isEmpty()) return VoiceReply(alreadyDone)
        val before = care.state.value.vitamins.marks[t].orEmpty()
        care.change { s -> s.copy(vitamins = toTick.fold(s.vitamins) { v, e -> v.setMark(t, e.supplement, true) }) }
        undo = UndoStep { care.change { s -> s.copy(vitamins = toTick.fold(s.vitamins) { v, e -> v.setMark(t, e.supplement, before[e.supplement]) }) } }
        return VoiceReply("Done — I've ticked $what.", listOf("${joinNames(toTick.map { it.supplement.short })}."), undoable = true)
    }

    // ---- skin care ----

    private suspend fun routineFor(date: LocalDate): DayRoutine? {
        val skin = care.state.value.skin
        val schedule = source.workSchedule()
        // The planner takes the work times in its own type (it plans around the shifts and the sun), as the Skin care card gives them.
        val work = buildWorkSchedule(linkWorkShifts(schedule), linkWorkCoveredDays(schedule))
        return planRoutine(careToday(), skin.startedOn, 2, skin.log, work, SeasonalUv, skin.confirmFrom).firstOrNull { it.date == date }
    }

    private suspend fun skinRoutine(day: DayRef, part: SkinPart): VoiceReply {
        started()
        val date = careDateOf(day)
        val routine = routineFor(date) ?: return VoiceReply("I can't work out the skin-care plan for ${dayWord(day)} yet.")
        val log = care.state.value.skin.log
        val isToday = day == DayRef.TODAY
        val spoken = mutableListOf<String>()
        val shown = mutableListOf<String>()
        if (part != SkinPart.EVENING) {
            val morning = routine.morning.map { it.short }.toMutableList()
            if (routine.sunscreenAdvised && Product.SUNSCREEN.short !in morning) morning += Product.SUNSCREEN.short
            val line = "${if (isToday) "This morning" else "Tomorrow morning"}: ${joinNames(morning, " then ", " then ")}${if (date in log.morningsDone) " — already done" else ""}."
            spoken += line
            shown += line
            sunscreenReason(routine)?.let { shown += "Sunscreen: $it."; spoken += "Sunscreen is worth it: $it." }
        }
        if (part != SkinPart.MORNING) {
            val kind = log.usedOn(date) ?: routine.eveningKind
            val label = if (isToday) "Tonight" else "Tomorrow night"
            val line = if (kind == EveningKind.REST) {
                "$label: a rest night — nothing active, let your skin rest."
            } else {
                val status = when {
                    log.doneOn(date) -> " — already done"
                    routine.missed -> " — skipped"
                    else -> ""
                }
                "$label: ${kind.label} — ${joinNames(eveningProducts(kind).map { it.short }, " then ", " then ")}$status."
            }
            spoken += line
            shown += line
            if (routine.why.isNotBlank()) shown += "Why: ${routine.why}"
        }
        val headline = when {
            part == SkinPart.MORNING -> "Skin care for ${if (isToday) "this morning" else "tomorrow morning"}."
            part == SkinPart.EVENING -> "Skin care for ${if (isToday) "tonight" else "tomorrow night"}."
            else -> "Your skin care for ${dayWord(day)}."
        }
        return VoiceReply(headline, shown, spoken = (listOf(headline) + spoken).joinToString(" "))
    }

    private suspend fun skinDone(part: SkinPart?): VoiceReply {
        started()
        val t = careToday()
        val target = part ?: if (now().hour < 14) SkinPart.MORNING else SkinPart.EVENING
        val ticked = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val undos = mutableListOf<() -> Unit>()
        if (target != SkinPart.EVENING) {
            if (t in care.state.value.skin.log.morningsDone) {
                notes += "This morning's skin care was already ticked."
            } else {
                care.change { it.copy(skin = it.skin.setMorning(t, true)) }
                undos += { care.change { it.copy(skin = it.skin.setMorning(t, false)) } }
                ticked += "this morning's"
            }
        }
        if (target != SkinPart.MORNING) {
            val routine = routineFor(t)
            val log = care.state.value.skin.log
            val kind = routine?.let { log.usedOn(t) ?: it.eveningKind }
            when {
                routine == null -> notes += "I can't work out tonight's skin care yet."
                kind == EveningKind.REST -> notes += "Tonight is a rest night — there's nothing to tick."
                log.doneOn(t) -> notes += "Tonight's skin care was already ticked."
                else -> {
                    // Ticked as the Calendar's tick does it: as the evening the plan has.
                    care.change { it.copy(skin = it.skin.setEvening(t, routine.eveningKind, true)) }
                    undos += { care.change { it.copy(skin = it.skin.setEvening(t, routine.eveningKind, false)) } }
                    ticked += "tonight's"
                }
            }
        }
        if (ticked.isEmpty()) return VoiceReply(notes.firstOrNull() ?: "Nothing to tick.", notes.drop(1))
        undo = UndoStep { undos.forEach { it() } }
        return VoiceReply("Done — I've ticked ${joinNames(ticked)} skin care.", notes, undoable = true)
    }

    // ---- work, days off, what's on ----

    private suspend fun shift(day: DayRef): VoiceReply {
        val date = dateOf(day)
        val word = dayWord(day)
        val schedule = source.workSchedule()
        val shifts = schedule.shifts[date].orEmpty()
        return when {
            shifts.isNotEmpty() -> {
                val times = joinNames(shifts.map { "${spokenTime(it.start)} to ${spokenTime(it.end)}${if (it.endsNextDay) " (past midnight)" else ""}" })
                VoiceReply("You work $times $word.")
            }
            schedule.isOff(date) -> VoiceReply("You're off $word.")
            else -> VoiceReply("I don't have your work times for $word.", listOf("Fourth Better hasn't read that day yet — open it to read your rota."))
        }
    }

    private suspend fun daysOff(): VoiceReply {
        val zdt = ZonedDateTime.of(now(), zone())
        val target = countdownTarget(source.countdownSettings(), source.workSchedule(), zdt)
        val breakdown = countdownBreakdown(zdt, target.moment)
        val whenText = "${target.moment.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH))} at ${spokenTime(target.moment.toLocalTime())}"
        val what = when (target.kind) {
            CountdownKind.NEXT_DAYS_OFF -> "your next days off"
            CountdownKind.UNTIL_SUNDAY -> "Sunday"
            CountdownKind.PICKED_DATE -> "the date you picked"
        }
        val lines = if (target.kind == CountdownKind.UNTIL_SUNDAY) listOf("I couldn't find a day off in your work times, so this counts to Sunday.") else emptyList()
        return if (breakdown.reached) {
            VoiceReply("It's time — $what ${if (target.kind == CountdownKind.NEXT_DAYS_OFF) "start" else "is"} now.", lines)
        } else {
            VoiceReply("${countdownText(breakdown)} until $what.", listOf("That's $whenText.") + lines)
        }
    }

    private suspend fun agenda(day: DayRef): VoiceReply {
        val date = dateOf(day)
        val word = dayWord(day)
        val schedule = source.workSchedule()
        val list = source.agenda(date)
        val lines = mutableListOf<String>()
        val shifts = schedule.shifts[date].orEmpty()
        when {
            shifts.isNotEmpty() -> lines += "You work ${joinNames(shifts.map { "${spokenTime(it.start)} to ${spokenTime(it.end)}" })}."
            schedule.isOff(date) -> lines += "You're off $word."
        }
        if (list.events.isNotEmpty()) {
            lines += "Events: ${joinNames(list.events.map { e -> e.time?.let { "${e.title} at ${spokenTime(it)}" } ?: e.title })}."
        }
        if (list.tasks.isNotEmpty()) {
            lines += "Tasks: ${joinNames(list.tasks.map { if (it.overdue) "${it.title} (overdue)" else it.title })}."
        }
        return if (list.events.isEmpty() && list.tasks.isEmpty()) {
            VoiceReply("Nothing is planned for $word.", lines)
        } else {
            VoiceReply("Here's what's on $word.", lines)
        }
    }

    // ---- the rest ----

    private fun takeBack(): VoiceReply {
        val step = undo ?: return VoiceReply("There's nothing to undo.")
        step.run()
        undo = null
        return VoiceReply("Done — I've taken that back.")
    }

    private fun help(): VoiceReply = VoiceReply(
        "Here's what you can ask me.",
        listOf(
            "“Skin care today”, “skin care tonight”, “skin care tomorrow”.",
            "“Complete my skin care”.",
            "“What vitamins are left?”, “what are my morning vitamins?”.",
            "“Complete morning vitamins”, “complete evening vitamins”, “I took my creatine”.",
            "“Am I working today?”, “when are my days off?”, “what's on today?”.",
            "“Undo” takes back the last thing I ticked.",
        ),
        spoken = "You can ask about your skin care, your vitamins, your work times, your days off or what's on. " +
            "You can also tell me to complete your morning or evening vitamins, or your skin care.",
    )

    private fun unknown(heard: String): VoiceReply =
        if (heard.isBlank()) {
            VoiceReply("I didn't hear anything.", listOf("Tap the microphone and try again, or type it."))
        } else {
            VoiceReply("Sorry, I didn't understand “$heard”.", listOf("Try “skin care today”, “complete morning vitamins” or “what vitamins are left?”. Say “help” for more."))
        }
}
