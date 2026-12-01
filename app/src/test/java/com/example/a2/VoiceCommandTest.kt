package com.example.a2

import com.example.a2.care.Slot
import com.example.a2.care.Supplement
import com.example.a2.voice.ACTION_ASK_MIMI
import com.example.a2.voice.DayRef
import com.example.a2.voice.SkinPart
import com.example.a2.voice.VoiceCommand
import com.example.a2.voice.isAskMimiLaunch
import com.example.a2.voice.parseVoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a sentence means to Mimi: the phrasings the user is likely to say (the speech recogniser gives plain lower-case-ish text with no punctuation), and that nothing odd is read into the rest. */
class VoiceCommandTest {
    private fun cmd(sentence: String) = parseVoiceCommand(sentence)

    private fun assertAll(expected: VoiceCommand, vararg sentences: String) = sentences.forEach { assertEquals("“$it”", expected, cmd(it)) }

    // ---- skin care ----

    @Test fun theSkinCareRoutineForToday() = assertAll(
        VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.BOTH),
        "what's the skin care routine for today", "what is my skincare routine today", "skin care today", "tell me my skin care routine", "hey Mimi, what's my skin-care routine?",
        "skincare",
    )

    @Test fun theSkinCareForTonightOrThisMorning() {
        assertAll(VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.EVENING), "what's my skin care tonight", "skin care for this evening", "what do I put on my face tonight")
        assertAll(VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.MORNING), "what's my skin care this morning", "morning skin care")
        assertAll(VoiceCommand.SkinRoutine(DayRef.TOMORROW, SkinPart.BOTH), "skin care tomorrow", "what's my skin care routine for tomorrow")
        assertAll(VoiceCommand.SkinRoutine(DayRef.TOMORROW, SkinPart.EVENING), "what's my skin care tomorrow night")
    }

    @Test fun vitaminCIsASkinProductNotATablet() {
        assertAll(VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.EVENING), "vitamin C routine tonight", "is it a vitamin C night tonight skin care")
    }

    @Test fun completingSkinCare() {
        assertAll(VoiceCommand.SkinDone(null), "complete my skin care", "I've done my skin care", "skin care done", "mark my skin care as done", "finished my skincare")
        assertAll(VoiceCommand.SkinDone(SkinPart.EVENING), "I've done my evening skin care", "skin care done for tonight", "complete tonight's skin care")
        assertAll(VoiceCommand.SkinDone(SkinPart.MORNING), "complete my morning skin care", "I did my skin care this morning")
        assertAll(VoiceCommand.SkinDone(SkinPart.BOTH), "complete my morning and evening skin care")
    }

    @Test fun aQuestionAboutSkinCareDoneIsNotACommandToTickIt() {
        // "did I do…" / "have I done…" ask; they must not tick anything.
        assertEquals(VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.BOTH), cmd("did I do my skin care"))
        assertEquals(VoiceCommand.SkinRoutine(DayRef.TODAY, SkinPart.BOTH), cmd("have I done my skin care today"))
    }

    // ---- vitamins ----

    @Test fun completingMorningAndEveningVitamins() {
        assertAll(VoiceCommand.VitaminsDone(setOf(Slot.MORNING)), "complete morning vitamins", "complete my morning vitamins", "Complete Morning Vitamins!", "please complete the morning vitamins", "morning vitamins done", "I've taken my morning vitamins", "tick off my morning vitamins", "mark morning vitamins as complete")
        assertAll(VoiceCommand.VitaminsDone(setOf(Slot.EVENING)), "complete evening vitamins", "evening vitamins done", "I took my evening vitamins", "complete my vitamins for tonight")
        assertAll(VoiceCommand.VitaminsDone(setOf(Slot.MIDDAY)), "complete midday vitamins", "I took my lunch vitamins")
        assertAll(VoiceCommand.VitaminsDone(setOf(Slot.MORNING, Slot.EVENING)), "complete morning and evening vitamins", "I've taken my morning and evening vitamins")
    }

    @Test fun completingVitaminsWithoutSayingWhichMeansWhatIsDueByNow() {
        assertAll(VoiceCommand.VitaminsDone(emptySet()), "complete my vitamins", "I've taken my vitamins", "vitamins done", "I took my supplements")
    }

    @Test fun askingWhichVitaminsAreToBeTaken() {
        assertAll(VoiceCommand.VitaminsList(emptySet(), onlyLeft = true, day = DayRef.TODAY), "what vitamins are to be taken", "what vitamins are left", "which vitamins do I still need to take", "any vitamins left", "what's left to take", "what vitamins have I not taken yet")
    }

    @Test fun askingAboutTheVitaminsOfAPartOfTheDay() {
        assertAll(VoiceCommand.VitaminsList(setOf(Slot.MORNING), onlyLeft = false, day = DayRef.TODAY), "what are my morning vitamins", "what vitamins do I take in the morning", "morning vitamins", "show me my morning vitamins")
        assertAll(VoiceCommand.VitaminsList(setOf(Slot.EVENING), onlyLeft = false, day = DayRef.TODAY), "evening vitamins", "what are my evening vitamins")
        assertAll(VoiceCommand.VitaminsList(emptySet(), onlyLeft = false, day = DayRef.TODAY), "what vitamins do I take today", "what vitamins should I take", "what do I take today", "have I taken my vitamins", "read me my vitamins")
        assertAll(VoiceCommand.VitaminsList(emptySet(), onlyLeft = false, day = DayRef.TOMORROW), "what vitamins do I take tomorrow")
    }

    @Test fun aBareNameOfAPartOfTheDayWithVitaminsIsAQuestionNeverATick() {
        // Ticking needs a word that says so; "evening vitamins" alone only reads them out.
        assertTrue(cmd("evening vitamins") is VoiceCommand.VitaminsList)
        assertTrue(cmd("what are my evening vitamins") is VoiceCommand.VitaminsList)
        assertTrue(cmd("did I take my morning vitamins") is VoiceCommand.VitaminsList)
        assertTrue(cmd("have I taken my evening vitamins") is VoiceCommand.VitaminsList)
    }

    @Test fun ticking_oneSupplementByName() {
        assertEquals(setOf(Supplement.CREATINE), (cmd("I took my creatine") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.ZINC), (cmd("zinc done") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.VITAMIN_D3, Supplement.VITAMIN_D3_4000), (cmd("I've taken my vitamin D") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.VITAMIN_D3, Supplement.VITAMIN_D3_4000), (cmd("took d3") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.VITAMIN_K2), (cmd("I took k2") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.OMEGA_3), (cmd("I've had my omega 3") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.MAGNESIUM_B6), (cmd("magnesium done") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.BEEF_ORGANS), (cmd("I took my beef organs") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.L_THEANINE_LEMON_BALM), (cmd("I took my theanine") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.AMINO_ACIDS), (cmd("I took my amino acids") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.CLOVE), (cmd("I took my clove") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.CLOVE), (cmd("cloves done") as VoiceCommand.VitaminTaken).supplements)
        assertEquals(setOf(Supplement.GARLIC), (cmd("I took my garlic") as VoiceCommand.VitaminTaken).supplements)
        assertEquals("garlic", (cmd("garlic done") as VoiceCommand.VitaminTaken).spoken)
        assertEquals("morning shot", (cmd("I took my creatine") as VoiceCommand.VitaminTaken).spoken)
        assertEquals("the creatine is the morning shot now (2026-11-29)", setOf(Supplement.CREATINE), (cmd("I took my morning shot") as VoiceCommand.VitaminTaken).supplements)
    }

    @Test fun askingAboutOneSupplementIsAQuestion() {
        assertTrue(cmd("do I take creatine today") is VoiceCommand.VitaminsList)
        assertTrue(cmd("is zinc today") is VoiceCommand.VitaminsList)
    }

    // ---- work, days off, what's on ----

    @Test fun workTimes() {
        assertAll(VoiceCommand.Shift(DayRef.TODAY), "am I working today", "what's my shift today", "do I work today", "what time do I finish work", "what time do I start work", "when's my shift")
        assertAll(VoiceCommand.Shift(DayRef.TOMORROW), "do I work tomorrow", "what's my shift tomorrow", "am I working tomorrow")
    }

    @Test fun aWorkoutIsNotWork() {
        // "workout" is a different word from "work": it must not be read as a shift (it is a part of the day for the amino acids).
        assertTrue(cmd("what vitamins before my workout") is VoiceCommand.VitaminsList)
        assertTrue("a sentence about the gym is not a question about work", cmd("what time is my workout") is VoiceCommand.Unknown)
        assertTrue(cmd("did I do my workout") is VoiceCommand.Unknown)
    }

    @Test fun daysOff() {
        assertAll(VoiceCommand.DaysOff, "when are my days off", "when is my next day off", "how long until my days off", "how long until my day off", "days off countdown", "countdown", "when am I off", "how long until I'm free")
    }

    @Test fun whatIsOn() {
        assertAll(VoiceCommand.Agenda(DayRef.TODAY), "what's on today", "what do I have on today", "any tasks today", "what are my tasks", "what's my schedule", "any events", "what's due today", "read my reminders")
        assertAll(VoiceCommand.Agenda(DayRef.TOMORROW), "what's on tomorrow", "any tasks tomorrow", "what's my schedule tomorrow")
    }

    @Test fun workWinsOverWhatIsOnOnlyWhenTasksAreNotMentioned() {
        assertTrue(cmd("what tasks do I have at work today") is VoiceCommand.Agenda)
    }

    // ---- the rest ----

    @Test fun undo() = assertAll(VoiceCommand.Undo, "undo", "undo that", "take that back", "cancel that", "oops", "untick that", "that was a mistake")

    @Test fun help() = assertAll(VoiceCommand.Help, "help", "what can you do", "what can I say", "what can I ask you")

    @Test fun whatItDoesNotUnderstandIsSaidSoAndNothingIsDone() {
        assertEquals(VoiceCommand.Unknown("banana bread recipe"), cmd("banana bread recipe"))
        assertEquals(VoiceCommand.Unknown("tell me a joke"), cmd("tell me a joke"))
        assertEquals(VoiceCommand.Unknown(""), cmd(""))
        assertEquals(VoiceCommand.Unknown("please"), cmd("please"))
        assertTrue(cmd("good morning") is VoiceCommand.Unknown)
        assertTrue(cmd("morning") is VoiceCommand.Unknown)
    }

    @Test fun punctuationAndCapitalsAreIgnored() {
        assertEquals(cmd("complete morning vitamins"), cmd("  Complete, MORNING vitamins!!  "))
        assertEquals(cmd("what's my skin care today"), cmd("What's my skin-care today?"))
    }

    // ---- how the app is opened to talk ----

    @Test fun theAskMimiIconAndShortcutOpenTheAppListening() {
        assertTrue(isAskMimiLaunch(ACTION_ASK_MIMI, "com.example.a2.MainActivity"))
        assertTrue(isAskMimiLaunch("android.intent.action.MAIN", "com.example.a2.AskMimiAlias"))
        assertTrue(isAskMimiLaunch(null, "com.example.a2.AskMimiAlias"))
        assertFalse(isAskMimiLaunch("android.intent.action.MAIN", "com.example.a2.MainActivity"))
        assertFalse(isAskMimiLaunch(null, null))
    }
}
