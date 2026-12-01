package com.example.a2

import com.example.a2.care.AddedContent
import com.example.a2.care.AddedSupplement
import com.example.a2.care.CareRepository
import com.example.a2.care.CareState
import com.example.a2.care.CareStorage
import com.example.a2.care.VitaminState
import com.example.a2.care.nextPhoneAddedId
import com.example.a2.care.toWire
import com.example.a2.link.LINK_FEATURE_ADDED_SUPPLEMENTS
import com.example.a2.link.LinkCareCommand
import com.example.a2.link.LinkCareRequest
import com.example.a2.link.LinkChangeLog
import com.example.a2.link.LinkChangeStorage
import com.example.a2.link.handleCareRequest
import com.example.a2.vitality.vitalityRecord
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The supplements the user adds with the + button, as the phone holds them (2026-12-01): one list with the desktop's. The desktop's requests add, replace, tick and remove them in the record the phone keeps; the phone's own
 * changes to them are stamped like every other change, so the later of two changes wins; and the Vitality card counts their doses like any other.
 */
class AddedSupplementsPhoneTest {
    private class Memory(var text: String? = null) : CareStorage {
        override fun read() = text
        override fun write(text: String) {
            this.text = text
        }
    }

    private class MemoryLog : LinkChangeStorage {
        private val longs = HashMap<String, Long>()
        private val texts = HashMap<String, String>()
        override fun getLong(key: String) = longs[key] ?: 0L
        override fun putLong(key: String, value: Long) { longs[key] = value }
        override fun getText(key: String) = texts[key]
        override fun putText(key: String, value: String) { texts[key] = value }
    }

    private val day = LocalDate.of(2026, 12, 1)
    private val wellman = AddedSupplement("c1", "Vitabiotics Wellman Original", listOf("MORNING"), day.minusDays(10), "WELLMAN_ORIGINAL", listOf(AddedContent("ZINC", "Zinc", 15.0)))
    private val cod = AddedSupplement("p1", "Cod liver oil", listOf("MORNING", "EVENING"), day.minusDays(3))

    private fun repositoryAt(storage: CareStorage = Memory(), now: () -> Long = { 10_000L }) = CareRepository(storage, LinkChangeLog(MemoryLog()), now)
    private fun set(item: AddedSupplement) = LinkCareCommand("vit.addedSet", added = item.toWire())
    private fun take(key: String, on: LocalDate, taken: Boolean) = LinkCareCommand("vit.addedTake", on.toEpochDay(), name = key, flag = taken)
    private fun remove(id: String) = LinkCareCommand("vit.addedRemove", name = id)

    @Test fun thePhoneSaysItKeepsTheAddedSupplements() {
        assertEquals("supplements.added", LINK_FEATURE_ADDED_SUPPLEMENTS)
    }

    // ---- what the desktop asks ----

    @Test fun aSupplementTheDesktopAddsIsHeldTickedAndRemovedOnThePhoneAndEveryAnswerSaysSo() {
        val repository = repositoryAt()
        val added = handleCareRequest(repository, LinkCareRequest(listOf(set(wellman), set(cod))))
        assertTrue(added.ok)
        assertEquals(listOf("c1", "p1"), added.care!!.vitamins.added.map { it.id })
        assertEquals(listOf("c1", "p1"), repository.state.value.vitamins.added.map { it.id })
        val ticked = handleCareRequest(repository, LinkCareRequest(listOf(take("c1#0", day, true), take("p1#1", day, true))))
        assertEquals(mapOf(day.toEpochDay() to listOf("c1#0", "p1#1")), ticked.care!!.vitamins.addedTaken)
        val taken = handleCareRequest(repository, LinkCareRequest(listOf(take("p1#1", day, false))))
        assertEquals(mapOf(day.toEpochDay() to listOf("c1#0")), taken.care!!.vitamins.addedTaken)
        val removed = handleCareRequest(repository, LinkCareRequest(listOf(remove("c1"))))
        assertEquals(listOf("p1"), removed.care!!.vitamins.added.map { it.id })
        assertTrue("its ticks went with it", removed.care.vitamins.addedTaken.isEmpty())
    }

    @Test fun whatTheyAreMadeOfTravelsAndComesBackUntouched() {
        val repository = repositoryAt()
        handleCareRequest(repository, LinkCareRequest(listOf(set(wellman))))
        val back = repository.state.value.vitamins.added.single()
        assertEquals(wellman, back)
        assertEquals(listOf(AddedContent("ZINC", "Zinc", 15.0)), back.contents)
    }

    @Test fun theSameRequestTwiceDoesNoHarm() {
        val repository = repositoryAt()
        val request = LinkCareRequest(listOf(set(wellman), take("c1#0", day, true)))
        handleCareRequest(repository, request)
        val once = repository.state.value
        handleCareRequest(repository, request)
        assertEquals(once, repository.state.value)
    }

    @Test fun halfWrittenCommandsChangeNothing() {
        val repository = repositoryAt()
        handleCareRequest(repository, LinkCareRequest(listOf(set(wellman))))
        val before = repository.state.value
        handleCareRequest(
            repository,
            LinkCareRequest(listOf(LinkCareCommand("vit.addedSet"), LinkCareCommand("vit.addedRemove"), LinkCareCommand("vit.addedTake", day.toEpochDay(), name = "c1#0"), LinkCareCommand("vit.addedSet", added = set(cod).added!!.copy(slots = listOf("NEVER"))))),
        )
        assertEquals(before, repository.state.value)
    }

    @Test fun theRecordIsKeptAcrossARestart() {
        val storage = Memory()
        val repository = repositoryAt(storage)
        handleCareRequest(repository, LinkCareRequest(listOf(set(wellman), set(cod), take("p1#0", day, true))))
        val reopened = repositoryAt(storage)
        assertEquals(listOf("c1", "p1"), reopened.state.value.vitamins.added.map { it.id })
        assertEquals(setOf("p1#0"), reopened.state.value.vitamins.addedTaken[day])
    }

    @Test fun anOlderPhoneRecordWithNoAddedSupplementsStillLoads() {
        val storage = Memory("""{"skin":{},"vitamins":{"zincEveryDay":true,"marks":{}}}""")
        val repository = repositoryAt(storage)
        assertTrue(repository.state.value.vitamins.added.isEmpty())
        assertTrue(repository.state.value.vitamins.settings.zincEveryDay)
    }

    // ---- which of two changes wins ----

    @Test fun aChangeTheDesktopMadeBeforeThePhonesOwnChangeToTheSameSupplementIsLeftOut() {
        val repository = repositoryAt(now = { 10_000L })
        handleCareRequest(repository, LinkCareRequest(listOf(set(wellman)), madeAtMillis = 5_000))
        // On the phone the supplement is moved to the evening at 10:00 (10_000) ...
        repository.change { it.copy(vitamins = it.vitamins.setAdded(wellman.copy(slots = listOf("EVENING")))) }
        // ... and the desktop's older request (made at 9_000, while it couldn't reach the phone) to put it back to the morning arrives late.
        val older = handleCareRequest(repository, LinkCareRequest(listOf(set(wellman)), madeAtMillis = 9_000))
        assertEquals(listOf("EVENING"), older.care!!.vitamins.added.single().slots)
        // One made after the phone's own change wins.
        val newer = handleCareRequest(repository, LinkCareRequest(listOf(set(wellman)), madeAtMillis = 12_000))
        assertEquals(listOf("MORNING"), newer.care!!.vitamins.added.single().slots)
    }

    @Test fun aWaitingRemovalOlderThanAChangeMadeOnThePhoneCannotTakeTheSupplementAway() {
        val repository = repositoryAt(now = { 10_000L })
        repository.change { it.copy(vitamins = it.vitamins.setAdded(cod)) } // added on the phone at 10_000
        val answer = handleCareRequest(repository, LinkCareRequest(listOf(remove("p1")), madeAtMillis = 9_000))
        assertEquals(listOf("p1"), answer.care!!.vitamins.added.map { it.id })
        val later = handleCareRequest(repository, LinkCareRequest(listOf(remove("p1")), madeAtMillis = 11_000))
        assertTrue(later.care!!.vitamins.added.isEmpty())
    }

    @Test fun eachTickIsAThingOfItsOwnSoAnOlderTickOnAnotherDoseIsStillMade() {
        val repository = repositoryAt(now = { 10_000L })
        repository.change { it.copy(vitamins = it.vitamins.setAdded(cod).setAddedTaken(day, "p1#0", true)) } // the phone ticked the first dose at 10_000
        val answer = handleCareRequest(
            repository,
            LinkCareRequest(
                listOf(
                    take("p1#0", day, false), // older than the phone's tick: left out
                    take("p1#1", day, true), // a different dose the phone never touched: made
                ),
                madeAtMillis = 9_000,
            ),
        )
        assertEquals(mapOf(day.toEpochDay() to listOf("p1#0", "p1#1")), answer.care!!.vitamins.addedTaken)
    }

    @Test fun whatIsDoneOnThePhoneItselfIsStampedSoAnOlderRequestCannotUndoIt() {
        val repository = repositoryAt(now = { 20_000L })
        repository.change { it.copy(vitamins = it.vitamins.setAdded(cod).setAddedTaken(day, "p1#1", true)) }
        val answer = handleCareRequest(repository, LinkCareRequest(listOf(take("p1#1", day, false), remove("p1")), madeAtMillis = 15_000))
        assertEquals(listOf("p1"), answer.care!!.vitamins.added.map { it.id })
        assertEquals(setOf("p1#1"), repository.state.value.vitamins.addedTaken[day])
    }

    // ---- the ids the phone hands out ----

    @Test fun thePhoneNumbersItsOwnSupplementsFromPOneAndNeverUsesTheDesktopsC() {
        assertEquals("p1", nextPhoneAddedId(emptyList()))
        assertEquals("p1", nextPhoneAddedId(listOf(wellman)))
        assertEquals("p2", nextPhoneAddedId(listOf(wellman, cod)))
        assertEquals("p4", nextPhoneAddedId(listOf(cod.copy(id = "p3"), cod.copy(id = "pX"))))
    }

    // ---- the Vitality card counts them ----

    @Test fun theVitalityRecordCountsAnAddedDoseLikeAnyOther() {
        val today = LocalDate.of(2026, 11, 26)
        val oil = AddedSupplement("p1", "Cod liver oil", listOf("MORNING"), LocalDate.of(2026, 11, 15))
        val care = CareState(vitamins = VitaminState(tickFrom = LocalDate.of(2026, 11, 10), trackedFrom = LocalDate.of(2026, 11, 10)).setAdded(oil).setAddedTaken(LocalDate.of(2026, 11, 20), "p1#0", true))
        val days = vitalityRecord(today, care, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() })
        fun on(date: LocalDate) = days.first { it.date == date }
        assertTrue("Cod liver oil" in on(LocalDate.of(2026, 11, 20)).taken)
        assertTrue("Cod liver oil" in on(LocalDate.of(2026, 11, 21)).missed)
        val before = on(LocalDate.of(2026, 11, 14))
        assertFalse("not on the plan before the day it was added", "Cod liver oil" in before.taken + before.missed + before.pending)
        assertTrue("today, not ticked yet: still to take", "Cod liver oil" in on(today).pending)
    }

    @Test fun aRecordWithoutAddedSupplementsGivesTheSameDaysAsBefore() {
        val today = LocalDate.of(2026, 11, 26)
        val plain = CareState(vitamins = VitaminState(tickFrom = LocalDate.of(2026, 11, 10), trackedFrom = LocalDate.of(2026, 11, 10)))
        val days = vitalityRecord(today, plain, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() })
        assertNull(days.firstOrNull { "Cod liver oil" in it.taken + it.missed + it.pending })
    }
}
