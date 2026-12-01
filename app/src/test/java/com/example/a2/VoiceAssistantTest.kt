package com.example.a2

import com.example.a2.care.CareRepository
import com.example.a2.care.CareStorage
import com.example.a2.care.DoseState
import com.example.a2.care.EveningKind
import com.example.a2.care.Slot
import com.example.a2.care.Supplement
import com.example.a2.data.CountdownSettings
import com.example.a2.data.WorkSchedule
import com.example.a2.data.WorkShift
import com.example.a2.voice.AgendaDay
import com.example.a2.voice.AgendaItem
import com.example.a2.voice.AssistantSource
import com.example.a2.voice.VoiceAssistant
import com.example.a2.voice.VoiceReply
import com.example.a2.voice.spokenTime
import com.example.a2.voice.vitaminEntriesOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mimi's answers and ticks, run against the real planners and the real care record (kept in memory) with a pretend clock and a pretend phone (work times, workouts,
 * the day's list). Wednesday 11 November 2026 is a zinc day in the vitamin D season; the rota in these tests is Mon–Thu at work, Fri–Sun off.
 */
class VoiceAssistantTest {
    private class Memory(var text: String? = null) : CareStorage {
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    private class FakeSource(
        var schedule: WorkSchedule = WorkSchedule.EMPTY,
        var trained: Set<LocalDate> = emptySet(),
        var agenda: AgendaDay = AgendaDay(),
        var countdown: CountdownSettings = CountdownSettings(),
    ) : AssistantSource {
        override suspend fun workSchedule() = schedule
        override suspend fun trainedDays() = trained
        override suspend fun agenda(date: LocalDate) = agenda
        override fun countdownSettings() = countdown
    }

    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    /** Mon 9 – Thu 12 and Mon 16 – Thu 19 at 09:00–17:00; every day from 9 to 22 read. */
    private val rota = WorkSchedule(
        shifts = listOf(9, 10, 11, 12, 16, 17, 18, 19).associate { nov(it) to listOf(WorkShift(nov(it), LocalTime.of(9, 0), LocalTime.of(17, 0), false)) },
        coveredDays = (9..22).map { nov(it) }.toSet(),
    )

    private class Rig(val care: CareRepository, val source: FakeSource, var now: LocalDateTime) {
        val assistant = VoiceAssistant(care, source, { now }, { ZoneId.of("Europe/London") })

        fun ask(sentence: String): VoiceReply = runBlocking { assistant.ask(sentence) }

        fun entries(day: LocalDate = now.toLocalDate()) = vitaminEntriesOn(care.state.value.vitamins, day, now.toLocalDate(), source.trained)
        fun states(slot: Slot, day: LocalDate = now.toLocalDate()) = entries(day).filter { it.supplement.slot == slot }.associate { it.supplement to it.state }
    }

    private fun rig(at: LocalDateTime = LocalDateTime.of(2026, 11, 11, 9, 0), source: FakeSource = FakeSource(schedule = rota)) =
        Rig(CareRepository(Memory()), source, at)

    private fun evening(day: Int = 11, hour: Int = 21) = LocalDateTime.of(2026, 11, day, hour, 0)

    // ---- vitamins: what is to be taken ----

    @Test fun everythingIsStillToTakeAtTheStartOfTheDayAndItIsListedByTimeOfDay() {
        val r = rig()
        val reply = r.ask("what vitamins are to be taken")
        assertEquals("Still to take today.", reply.headline)
        assertTrue(reply.lines.any { it.startsWith("Morning: ") && it.contains("Morning shot") })
        assertTrue(reply.lines.any { it.startsWith("Midday: ") && it.contains("Zinc") })
        assertTrue(reply.lines.any { it.startsWith("Evening: ") && it.contains("Magnesium + B6") })
        assertFalse(reply.undoable)
        assertTrue("it is all said out loud", reply.spoken.contains("Morning shot") && reply.spoken.contains("Zinc"))
    }

    @Test fun theWholeDayShowsHowManyAreTaken() {
        val r = rig()
        val reply = r.ask("what vitamins do I take today")
        assertTrue(reply.headline, reply.headline.startsWith("Your vitamins today — 0 of "))
    }

    @Test fun aPartOfTheDayOnlyListsThatPart() {
        val r = rig()
        val reply = r.ask("what are my evening vitamins")
        assertTrue(reply.headline, reply.headline.startsWith("Your evening vitamins today"))
        assertTrue(reply.lines.all { it.startsWith("Evening: ") })
        assertEquals(1, reply.lines.size)
    }

    @Test fun tomorrowsVitaminsAreListedToo() {
        val r = rig()
        val reply = r.ask("what vitamins do I take tomorrow")
        assertEquals("Your vitamins for tomorrow.", reply.headline)
        assertTrue(reply.lines.any { it.contains("Morning shot") })
        // Thursday is no zinc day (Mon, Wed, Fri are).
        assertFalse(reply.lines.any { it.contains("Zinc") })
    }

    // ---- vitamins: ticking ----

    @Test fun completingMorningVitaminsTicksThemAndLeavesTheEveningAlone() {
        val r = rig()
        val reply = r.ask("complete morning vitamins")
        assertTrue(reply.headline, reply.headline.contains("ticked your morning vitamins"))
        assertTrue(reply.undoable)
        assertTrue(reply.lines.single().contains("Morning shot"))
        assertTrue(r.states(Slot.MORNING).values.all { it == DoseState.TAKEN })
        assertTrue("evening untouched", r.states(Slot.EVENING).values.none { it == DoseState.TAKEN })
        assertTrue("midday untouched", r.states(Slot.MIDDAY).values.none { it == DoseState.TAKEN })
    }

    @Test fun completingEveningVitaminsTicksTheEveningOnes() {
        val r = rig(evening())
        r.ask("complete evening vitamins")
        assertTrue(r.states(Slot.EVENING).values.all { it == DoseState.TAKEN })
        assertTrue(r.states(Slot.MORNING).values.none { it == DoseState.TAKEN })
    }

    @Test fun theTicksAreTheSameOnesTheCardMakes() {
        val r = rig()
        r.ask("complete morning vitamins")
        val marks = r.care.state.value.vitamins.marks[nov(11)].orEmpty()
        assertEquals(true, marks[Supplement.CREATINE])
        assertEquals(true, marks[Supplement.VITAMIN_K2])
        assertEquals("nothing is said about the evening", null, marks[Supplement.OMEGA_3])
    }

    @Test fun withoutAPartOfTheDayItTicksWhatHasBegun() {
        val morning = rig(LocalDateTime.of(2026, 11, 11, 9, 0))
        morning.ask("complete my vitamins")
        assertTrue(morning.states(Slot.MORNING).values.all { it == DoseState.TAKEN })
        assertTrue("at nine the evening hasn't begun", morning.states(Slot.EVENING).values.none { it == DoseState.TAKEN })

        val lateEvening = rig(evening())
        val reply = lateEvening.ask("I've taken my vitamins")
        assertTrue(lateEvening.states(Slot.MORNING).values.all { it == DoseState.TAKEN })
        assertTrue(lateEvening.states(Slot.MIDDAY).values.all { it == DoseState.TAKEN })
        assertTrue(lateEvening.states(Slot.EVENING).values.all { it == DoseState.TAKEN })
        assertTrue(reply.headline, reply.headline.contains("morning, midday and evening vitamins"))
    }

    @Test fun theTrainingVitaminsAreOnlyTickedWhenAskedFor() {
        val source = FakeSource(schedule = rota, trained = setOf(nov(11)))
        val r = rig(evening(), source)
        r.ask("complete my vitamins")
        assertTrue("the amino acids wait to be asked for", r.states(Slot.TRAINING).values.none { it == DoseState.TAKEN })
        r.ask("complete training vitamins")
        assertTrue(r.states(Slot.TRAINING).values.all { it == DoseState.TAKEN })
    }

    @Test fun askingAgainSaysTheyAreAlreadyTickedAndChangesNothing() {
        val r = rig()
        r.ask("complete morning vitamins")
        val before = r.care.state.value
        val reply = r.ask("complete morning vitamins")
        assertEquals("Your morning vitamins are already ticked.", reply.headline)
        assertFalse(reply.undoable)
        assertEquals(before, r.care.state.value)
    }

    @Test fun aPartOfTheDayWithNothingInItSaysSo() {
        val r = rig(LocalDateTime.of(2026, 11, 10, 13, 0)) // Tuesday: no zinc, so nothing at midday
        assertEquals("You have no midday vitamins today.", r.ask("complete midday vitamins").headline)
    }

    @Test fun oneSupplementByName() {
        val r = rig()
        val reply = r.ask("I took my creatine")
        assertTrue(reply.headline, reply.headline.contains("ticked morning shot"))
        assertEquals(DoseState.TAKEN, r.states(Slot.MORNING)[Supplement.CREATINE])
        assertEquals("the others in the morning wait", DoseState.PLANNED, r.states(Slot.MORNING)[Supplement.VITAMIN_K2])
    }

    @Test fun vitaminDIsTheTabletOrTheSoftgelWhicheverIsOnTheDay() {
        val r = rig()
        r.ask("I took my vitamin D")
        val d = r.entries().filter { it.supplement == Supplement.VITAMIN_D3 || it.supplement == Supplement.VITAMIN_D3_4000 }
        assertTrue(d.isNotEmpty())
        assertTrue(d.all { it.state == DoseState.TAKEN })
    }

    @Test fun aSupplementNotOnTodaysListIsSaidSoNotTicked() {
        val r = rig(LocalDateTime.of(2026, 11, 10, 9, 0)) // Tuesday: no zinc
        val reply = r.ask("I took my zinc")
        assertTrue(reply.headline, reply.headline.contains("isn't on today's list"))
        assertFalse(reply.undoable)
        assertTrue(r.care.state.value.vitamins.marks[nov(10)].isNullOrEmpty())
    }

    // ---- vitamins: left, after ticking ----

    @Test fun whatIsLeftShrinksAsThingsAreTicked() {
        val r = rig(evening())
        r.ask("complete morning vitamins")
        val left = r.ask("what vitamins are left")
        assertFalse(left.lines.any { it.startsWith("Morning:") })
        assertTrue(left.lines.any { it.startsWith("Evening:") })
        r.ask("complete evening vitamins")
        r.ask("complete midday vitamins")
        assertEquals("You've taken all your vitamins — nothing left today.", r.ask("what vitamins are left").headline)
    }

    @Test fun theWholeDayListShowsWhatIsTakenAndWhatIsNot() {
        val r = rig()
        r.ask("I took my creatine")
        val reply = r.ask("what are my morning vitamins")
        val morning = reply.lines.single()
        assertTrue(morning, morning.contains("still to take") && morning.contains("taken Morning shot"))
    }

    // ---- undo ----

    @Test fun undoTakesBackWhatWasJustTicked() {
        val r = rig()
        r.ask("complete morning vitamins")
        val reply = r.ask("undo")
        assertEquals("Done — I've taken that back.", reply.headline)
        assertTrue(r.states(Slot.MORNING).values.none { it == DoseState.TAKEN })
        assertTrue("back to nothing said", r.care.state.value.vitamins.marks[nov(11)].isNullOrEmpty())
        assertEquals("only once", "There's nothing to undo.", r.ask("undo").headline)
    }

    @Test fun undoPutsBackWhatWasSaidBefore() {
        val r = rig()
        // "Not taken" had been said for the creatine: ticking it and then undoing goes back to that, not to nothing.
        r.care.change { it.copy(vitamins = it.vitamins.ensureStarted(nov(11)).setMark(nov(11), Supplement.CREATINE, false)) }
        assertEquals(DoseState.NOT_TAKEN, r.states(Slot.MORNING)[Supplement.CREATINE])
        r.ask("complete morning vitamins")
        assertEquals(DoseState.TAKEN, r.states(Slot.MORNING)[Supplement.CREATINE])
        r.ask("undo")
        assertEquals(DoseState.NOT_TAKEN, r.states(Slot.MORNING)[Supplement.CREATINE])
        assertEquals(DoseState.PLANNED, r.states(Slot.MORNING)[Supplement.VITAMIN_K2])
    }

    @Test fun undoTakesBackOnlyTheLastThing() {
        val r = rig(evening())
        r.ask("complete morning vitamins")
        r.ask("complete evening vitamins")
        r.ask("undo")
        assertTrue("the evening is back", r.states(Slot.EVENING).values.none { it == DoseState.TAKEN })
        assertTrue("the morning stays ticked", r.states(Slot.MORNING).values.all { it == DoseState.TAKEN })
    }

    @Test fun aQuestionDoesNotSpoilTheUndo() {
        val r = rig()
        r.ask("complete morning vitamins")
        r.ask("what vitamins are left")
        assertTrue(r.assistant.canUndo)
        r.ask("undo")
        assertTrue(r.states(Slot.MORNING).values.none { it == DoseState.TAKEN })
    }

    // ---- skin care ----

    @Test fun theSkinCareForTodayHasThisMorningAndTonight() {
        val r = rig()
        val reply = r.ask("what's the skin care routine for today")
        assertEquals("Your skin care for today.", reply.headline)
        assertTrue(reply.lines.first().startsWith("This morning: "))
        assertTrue(reply.lines.any { it.startsWith("Tonight: ") })
        assertTrue("the reasons are on the screen", reply.lines.any { it.startsWith("Why: ") })
        assertFalse("but not read out", reply.spoken.contains("Why:"))
        assertTrue(reply.spoken.contains("This morning") && reply.spoken.contains("Tonight"))
    }

    @Test fun aChosenSerumNightIsAnnouncedWithItsProducts() {
        val r = rig()
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.CALM)) }
        val line = r.ask("skin care tonight").lines.first { it.startsWith("Tonight") }
        assertEquals("Tonight: Niacinamide — Niacinamide then Moisturiser.", line)
    }

    @Test fun aRestNightIsSaidToBeOne() {
        val r = rig()
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.REST)) }
        assertTrue(r.ask("skin care tonight").lines.first().contains("a rest night"))
    }

    @Test fun tomorrowsSkinCareIsPlannedAhead() {
        val r = rig()
        val reply = r.ask("skin care tomorrow")
        assertEquals("Your skin care for tomorrow.", reply.headline)
        assertTrue(reply.lines.any { it.startsWith("Tomorrow morning: ") })
        assertTrue(reply.lines.any { it.startsWith("Tomorrow night: ") })
    }

    @Test fun completingTonightsSkinCareTicksTheEveningLikeTheCardsTick() {
        val r = rig(evening())
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.CALM)) }
        val reply = r.ask("complete my skin care")
        assertEquals("Done — I've ticked tonight's skin care.", reply.headline)
        assertTrue(reply.undoable)
        assertTrue(r.care.state.value.skin.log.doneOn(nov(11)))
        assertEquals(EveningKind.CALM, r.care.state.value.skin.log.usedOn(nov(11)))
        assertEquals("already done now", "Tonight's skin care was already ticked.", r.ask("complete my skin care").headline)
        r.ask("undo")
        assertFalse(r.care.state.value.skin.log.doneOn(nov(11)))
    }

    @Test fun completingTheMorningsSkinCare() {
        val r = rig()
        val reply = r.ask("complete my skin care")
        assertEquals("Done — I've ticked this morning's skin care.", reply.headline)
        assertTrue(nov(11) in r.care.state.value.skin.log.morningsDone)
        assertFalse("not the evening yet", r.care.state.value.skin.log.doneOn(nov(11)))
        r.ask("undo")
        assertFalse(nov(11) in r.care.state.value.skin.log.morningsDone)
    }

    @Test fun bothPartsAtOnce() {
        val r = rig(evening())
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.BRIGHTEN)) }
        val reply = r.ask("complete my morning and evening skin care")
        assertEquals("Done — I've ticked this morning's and tonight's skin care.", reply.headline)
        r.ask("undo")
        assertFalse(r.care.state.value.skin.log.doneOn(nov(11)))
        assertFalse(nov(11) in r.care.state.value.skin.log.morningsDone)
    }

    @Test fun aRestNightHasNothingToTick() {
        val r = rig(evening())
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.REST)) }
        val reply = r.ask("complete my evening skin care")
        assertEquals("Tonight is a rest night — there's nothing to tick.", reply.headline)
        assertFalse(reply.undoable)
        assertFalse(r.care.state.value.skin.log.doneOn(nov(11)))
    }

    // ---- work, days off, what's on ----

    @Test fun workTimes() {
        val r = rig()
        assertEquals("You work 9 AM to 5 PM today.", r.ask("am I working today").headline)
        r.now = LocalDateTime.of(2026, 11, 12, 9, 0)
        assertEquals("You work 9 AM to 5 PM today.", r.ask("what's my shift today").headline)
        assertEquals("You're off tomorrow.", r.ask("do I work tomorrow").headline)
    }

    @Test fun aDayTheRotaNeverCoveredIsNotCalledADayOff() {
        val r = rig(LocalDateTime.of(2026, 11, 22, 9, 0))
        assertEquals("You're off today.", r.ask("am I working today").headline)
        val unknown = r.ask("do I work tomorrow")
        assertEquals("I don't have your work times for tomorrow.", unknown.headline)
    }

    @Test fun anOvernightShiftSaysSo() {
        val source = FakeSource(schedule = WorkSchedule(mapOf(nov(11) to listOf(WorkShift(nov(11), LocalTime.of(22, 0), LocalTime.of(6, 30), true))), setOf(nov(11))))
        assertEquals("You work 10 PM to 6:30 AM (past midnight) today.", rig(source = source).ask("am I working today").headline)
    }

    @Test fun theTimeToTheNextDaysOff() {
        val r = rig(LocalDateTime.of(2026, 11, 11, 14, 0))
        val reply = r.ask("when are my days off")
        // Wed 14:00 to Fri 12:00 (the countdown's midday default) is 1 day 22 hours.
        assertEquals("1 day 22 hours until your next days off.", reply.headline)
        assertEquals("That's Friday 13 November at 12 PM.", reply.lines.first())
    }

    @Test fun withNoWorkTimesItCountsToSunday() {
        val r = rig(LocalDateTime.of(2026, 11, 11, 14, 0), FakeSource())
        val reply = r.ask("how long until my day off")
        assertTrue(reply.headline, reply.headline.endsWith("until Sunday."))
        assertTrue(reply.lines.any { it.contains("counts to Sunday") })
    }

    @Test fun whatIsOnPutsTheShiftTheEventsAndTheTasksTogether() {
        val source = FakeSource(
            schedule = rota,
            agenda = AgendaDay(
                events = listOf(AgendaItem("Dentist", LocalTime.of(15, 30)), AgendaItem("Pick up parcel")),
                tasks = listOf(AgendaItem("Water plants", overdue = true), AgendaItem("Change bed sheets")),
            ),
        )
        val reply = rig(source = source).ask("what's on today")
        assertEquals("Here's what's on today.", reply.headline)
        assertEquals(
            listOf(
                "You work 9 AM to 5 PM.",
                "Events: Dentist at 3:30 PM and Pick up parcel.",
                "Tasks: Water plants (overdue) and Change bed sheets.",
            ),
            reply.lines,
        )
    }

    @Test fun anEmptyDaySaysSo() {
        assertEquals("Nothing is planned for tomorrow.", rig(source = FakeSource()).ask("any tasks tomorrow").headline)
    }

    // ---- the care day: it begins at 03:00 (2026-11-28), so a late night is still the evening before ----

    @Test fun halfPastMidnightCompletingTheEveningVitaminsTicksTheEveningBefore() {
        val r = rig(LocalDateTime.of(2026, 11, 12, 0, 30)) // 00:30 on Thursday 12th: still Wednesday's evening
        r.ask("complete evening vitamins")
        val marks = r.care.state.value.vitamins.marks
        assertTrue("ticked on Wednesday, the evening still going", marks[nov(11)].orEmpty().isNotEmpty())
        assertTrue("and nothing on the new date, whose evening has not begun", marks[nov(12)].orEmpty().isEmpty())
    }

    @Test fun fromThreeInTheMorningTheNewDayHasBegunAndTheTicksGoThere() {
        val r = rig(LocalDateTime.of(2026, 11, 12, 3, 0))
        r.ask("complete evening vitamins")
        val marks = r.care.state.value.vitamins.marks
        assertTrue(marks[nov(12)].orEmpty().isNotEmpty())
        assertTrue(marks[nov(11)].orEmpty().isEmpty())
    }

    @Test fun halfPastMidnightWhatIsLeftToTakeIsStillWednesdays() {
        val r = rig(LocalDateTime.of(2026, 11, 12, 0, 30))
        r.ask("complete evening vitamins")
        val reply = r.ask("what vitamins are left")
        // Wednesday's evening is done, its morning and midday are not (they were never ticked): they are still listed as to take on that day — not Thursday's.
        assertTrue(reply.lines.joinToString(), reply.lines.none { it.startsWith("Evening: ") && !it.contains("all taken") })
    }

    @Test fun halfPastMidnightTonightsSkinCareIsTheEveningBefores() {
        val r = rig(LocalDateTime.of(2026, 11, 12, 0, 30))
        r.care.change { it.copy(skin = it.skin.setChosen(nov(11), EveningKind.CALM)) }
        val line = r.ask("skin care tonight").lines.first { it.startsWith("Tonight") }
        assertEquals("Tonight: Niacinamide — Niacinamide then Moisturiser.", line)
        r.ask("complete my evening skin care")
        assertTrue("ticked on Wednesday", r.care.state.value.skin.log.doneOn(nov(11)))
        assertFalse("not on the new date", r.care.state.value.skin.log.doneOn(nov(12)))
    }

    @Test fun workAndTasksStayOnTheCalendarDayWhateverTheTime() {
        // The care day is only for the vitamins and the skin care. At 00:30 on Friday 13th the rota (Mon-Thu at work) says Friday is a day off, though the care day is still Thursday's: work goes by the calendar.
        val r = rig(LocalDateTime.of(2026, 11, 13, 0, 30))
        assertEquals("You're off today.", r.ask("am I working today").headline)
        r.ask("complete evening vitamins")
        assertTrue("while the vitamins went to Thursday's evening", r.care.state.value.vitamins.marks[nov(12)].orEmpty().isNotEmpty())
    }

    // ---- the rest ----

    @Test fun helpListsWhatToSayAndSpeaksAShortVersion() {
        val reply = rig().ask("what can I say")
        assertEquals("Here's what you can ask me.", reply.headline)
        assertTrue(reply.lines.size >= 5)
        assertTrue("the spoken version is short", reply.spoken.length < 300)
    }

    @Test fun whatItCannotDoIsSaidAndNothingChanges() {
        val r = rig()
        val before = r.care.state.value
        val reply = r.ask("tell me a joke")
        assertEquals("Sorry, I didn't understand “tell me a joke”.", reply.headline)
        // Only the "started on" days (which every question notes) may differ; no tick or choice.
        assertEquals(before.vitamins.marks, r.care.state.value.vitamins.marks)
        assertEquals(before.skin.log, r.care.state.value.skin.log)
        assertEquals("I didn't hear anything.", r.ask("").headline)
    }

    @Test fun timesAreSaidTheWayPeopleSayThem() {
        assertEquals("9 AM", spokenTime(LocalTime.of(9, 0)))
        assertEquals("5:30 PM", spokenTime(LocalTime.of(17, 30)))
        assertEquals("12 PM", spokenTime(LocalTime.NOON))
        assertEquals("12 AM", spokenTime(LocalTime.MIDNIGHT))
        assertEquals("12:05 AM", spokenTime(LocalTime.of(0, 5)))
        assertEquals("11:59 PM", spokenTime(LocalTime.of(23, 59)))
    }
}
