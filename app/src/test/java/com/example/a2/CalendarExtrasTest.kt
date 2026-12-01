package com.example.a2

import com.example.a2.data.CalendarExtras
import com.example.a2.data.CalendarExtrasRepository
import com.example.a2.data.CalendarExtrasStorage
import com.example.a2.data.DayPick
import com.example.a2.data.displayEmojis
import com.example.a2.data.emojiCounts
import com.example.a2.data.emojisIn
import com.example.a2.data.firstEmoji
import com.example.a2.data.frequentEmojis
import com.example.a2.data.titleKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The emoji and the smart day kept for each task and event title: found whatever the capitals, carried along by a rename, saved at once. */
class CalendarExtrasTest {
    private class Memory(var text: String? = null, var writes: Int = 0) : CalendarExtrasStorage {
        override fun read() = text
        override fun write(text: String) { this.text = text; writes++ }
    }

    @Test fun anEmojiBelongsToATitleWhateverTheCapitalsAndSpacing() {
        val extras = CalendarExtras().withEmoji("Haircut", "✂️")
        assertEquals("✂️", extras.emojiFor("haircut"))
        assertEquals("✂️", extras.emojiFor("  HAIRCUT "))
        assertNull(extras.emojiFor("Haircut 2"))
        assertEquals(titleKey("Haircut"), titleKey("  haircut "))
    }

    @Test fun theLastEmojiChosenForATitleWinsAndNullTakesItBack() {
        val extras = CalendarExtras().withEmoji("Haircut", "✂️").withEmoji("haircut", "💇")
        assertEquals("💇", extras.emojiFor("Haircut"))
        assertNull(extras.withEmoji("Haircut", null).emojiFor("Haircut"))
    }

    @Test fun whatIsShownIsTheChosenEmojiElseTheOneTypedIntoTheTitle() {
        val extras = CalendarExtras().withEmoji("Haircut", "✂️")
        assertEquals(listOf("✂️"), extras.displayFor("Haircut"))
        assertEquals("typed into the title", listOf("🐠", "🚰"), extras.displayFor("Water, 🐠🚰"))
        assertEquals(emptyList<String>(), extras.displayFor("Dentist"))
        assertEquals(listOf("✂️"), displayEmojis("Dentist ✂️", null))
        assertEquals("one picture, however many characters", listOf("🏳️‍🌈"), emojisIn("Pride 🏳️‍🌈"))
        assertEquals("🐠", firstEmoji("🐠🚰"))
        assertNull(firstEmoji("no emoji"))
    }

    @Test fun theMostUsedEmojiAreOfferedFirstAndTheMostRecentWinsATie() {
        val fromTitles = emojiCounts(listOf("Fish 🐠", "Fish 🐠 again", "Dig 🪏"))
        assertEquals(mapOf("🐠" to 2, "🪏" to 1), fromTitles)
        val picked = CalendarExtras().withEmoji("A", "✂️").withEmoji("B", "🛏️").uses
        assertEquals("fish 2; then the recent pick; then the older; then the rest", listOf("🐠", "🛏️", "✂️", "🪏"), frequentEmojis(fromTitles, picked))
    }

    @Test fun aSmartDayIsKeptPerTitleAndThePlainDateIsNotStored() {
        val extras = CalendarExtras().withDayPick("Bins out", DayPick.LAST_WORK_DAY)
        assertEquals(DayPick.LAST_WORK_DAY, extras.dayPickFor("  BINS  out"))
        val cleared = extras.withDayPick("bins out", DayPick.ANY)
        assertEquals(DayPick.ANY, cleared.dayPickFor("Bins out"))
        assertTrue("the plain date is the default and is not written down", cleared.days.isEmpty())
        assertTrue(CalendarExtras().withDayPick("", DayPick.DAY_OFF).days.isEmpty())
    }

    @Test fun renamingCarriesTheEmojiAndTheSmartDay() {
        val extras = CalendarExtras().withEmoji("Bins out", "🗑️").withDayPick("Bins out", DayPick.FIRST_DAY_OFF).renamed("Bins out", "Bins and recycling")
        assertEquals("🗑️", extras.emojiFor("Bins and recycling"))
        assertEquals(DayPick.FIRST_DAY_OFF, extras.dayPickFor("Bins and recycling"))
        assertNull(extras.emojiFor("Bins out"))
        assertEquals(DayPick.ANY, extras.dayPickFor("Bins out"))
        assertEquals("only the capitals changed: nothing to move", extras, extras.renamed("bins and recycling", "BINS AND RECYCLING"))
        assertEquals("nothing to carry", CalendarExtras(), CalendarExtras().renamed("Nothing", "Something"))
    }

    @Test fun everythingIsSavedAtOnceAndComesBackAfterARestart() {
        val storage = Memory()
        val repository = CalendarExtrasRepository(storage)
        repository.update { it.withEmoji("Haircut", "✂️").withDayPick("Haircut", DayPick.DAY_OFF) }
        val back = CalendarExtrasRepository(storage).extras.value
        assertEquals("✂️", back.emojiFor("Haircut"))
        assertEquals(DayPick.DAY_OFF, back.dayPickFor("Haircut"))
        assertEquals(1, storage.writes)
        repository.update { it } // nothing changed
        assertEquals("nothing is written when nothing changed", 1, storage.writes)
    }

    @Test fun aFileThatCannotBeReadJustMeansNothingChosenYet() {
        assertEquals(CalendarExtras(), CalendarExtrasRepository(Memory("not json")).extras.value)
        assertEquals(CalendarExtras(), CalendarExtrasRepository(Memory(null)).extras.value)
        // A file from an earlier version that knew fewer things still loads.
        assertEquals("✂️", CalendarExtrasRepository(Memory("""{"emojis":{"haircut":"✂️"}}""")).extras.value.emojiFor("Haircut"))
        assertEquals(DayPick.ANY, DayPick.fromName("SOMETHING_NEW"))
    }
}
