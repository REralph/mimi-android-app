package com.example.a2

import com.example.a2.care.CareRepository
import com.example.a2.care.CareState
import com.example.a2.care.CareStorage
import com.example.a2.care.EveningKind
import com.example.a2.care.Supplement
import com.example.a2.link.LinkCare
import com.example.a2.link.LinkCareCommand
import com.example.a2.link.LinkCareRequest
import com.example.a2.link.LinkChangeLog
import com.example.a2.link.handleCareRequest
import com.example.a2.link.LinkChangeStorage
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The record the phone keeps: it is changed by the desktop's requests and the phone's own ticks, and survives a restart. */
class CareRepositoryTest {
    private class Memory(var text: String? = null, var writes: Int = 0) : CareStorage {
        override fun read() = text
        override fun write(text: String) {
            this.text = text
            writes++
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

    private val nov6 = LocalDate.of(2026, 11, 6)
    private val day = nov6.toEpochDay()

    // ---- the later of two changes wins, whichever side made it ----

    private val tick = LinkCareCommand("skin.setEvening", day, kind = "CALM", flag = true)
    private val untick = LinkCareCommand("skin.setEvening", day, kind = "CALM", flag = false)

    private fun repositoryAt(now: () -> Long): CareRepository = CareRepository(Memory(), LinkChangeLog(MemoryLog()), now)

    @Test fun aWaitingDesktopChangeOlderThanThePhonesOwnChangeToTheSameThingIsIgnored() {
        var now = 10_000L
        val repository = repositoryAt { now }
        // On the phone the evening is ticked at 10:00 (10_000); the desktop un-ticked it at 9_000, while it could not reach the phone.
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) }
        val after = repository.apply(listOf(untick), madeAtMillis = 9_000)
        assertTrue("the phone's later tick stays", after.skin.log.doneOn(nov6))
    }

    @Test fun aWaitingDesktopChangeNewerThanThePhonesOwnChangeIsMade() {
        var now = 10_000L
        val repository = repositoryAt { now }
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) }
        // The desktop un-ticked it at 12_000, after the phone ticked it: the desktop's later change wins.
        val after = repository.apply(listOf(untick), madeAtMillis = 12_000)
        assertFalse(after.skin.log.doneOn(nov6))
    }

    @Test fun aChangeTheDesktopMakesIsStampedWithWhenItWasMadeSoAnOlderOneArrivingAfterItLoses() {
        val repository = repositoryAt { 50_000L }
        repository.apply(listOf(tick), madeAtMillis = 20_000) // delivered late, but made at 20_000
        val after = repository.apply(listOf(untick), madeAtMillis = 15_000) // an older change, delivered later still
        assertTrue("the 20_000 tick beats the 15_000 un-tick", after.skin.log.doneOn(nov6))
        val newer = repository.apply(listOf(untick), madeAtMillis = 25_000)
        assertFalse("but a change made at 25_000 beats it", newer.skin.log.doneOn(nov6))
    }

    @Test fun onlyTheThingsThePhoneChangedLaterAreLeftOut() {
        val repository = repositoryAt { 10_000L }
        repository.change { it.copy(vitamins = it.vitamins.setMark(nov6, Supplement.ZINC, true)) } // the phone ticked zinc at 10_000
        val after = repository.apply(
            listOf(
                LinkCareCommand("vit.setMark", day, supplement = "ZINC", flag = null), // the desktop took zinc off at 9_000: older, so left out
                LinkCareCommand("vit.setMark", day, supplement = "CREATINE", flag = true), // a different thing the phone never touched: made
            ),
            madeAtMillis = 9_000,
        )
        assertEquals(true, after.vitamins.marks[nov6]?.get(Supplement.ZINC))
        assertEquals(true, after.vitamins.marks[nov6]?.get(Supplement.CREATINE))
    }

    @Test fun clearingADayIsOlderThanAnyTickMadeOnItLaterAndTheOtherWayRound() {
        val repository = repositoryAt { 10_000L }
        repository.change { it.copy(vitamins = it.vitamins.setMark(nov6, Supplement.CREATINE, true)) } // the phone ticked at 10_000
        val after = repository.apply(listOf(LinkCareCommand("vit.resetDay", day)), madeAtMillis = 9_000) // cleared at 9_000: older
        assertEquals(true, after.vitamins.marks[nov6]?.get(Supplement.CREATINE))
        val cleared = repository.apply(listOf(LinkCareCommand("vit.resetDay", day)), madeAtMillis = 11_000)
        assertNull(cleared.vitamins.marks[nov6]?.get(Supplement.CREATINE))
        // A tick the desktop made at 10_500 (before the clearing at 11_000) now loses to the clearing.
        val late = repository.apply(listOf(LinkCareCommand("vit.setMark", day, supplement = "CREATINE", flag = true)), madeAtMillis = 10_500)
        assertNull(late.vitamins.marks[nov6]?.get(Supplement.CREATINE))
    }

    @Test fun theHandlerPassesTheMomentTheDesktopMadeTheChangeOnAndAnswersWithTheRecord() {
        val repository = repositoryAt { 10_000L }
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) } // the phone ticked at 10_000
        // A waiting desktop un-tick made at 9_000 reaches the phone later: the phone's own later tick stays, and the answer says so.
        val older = handleCareRequest(repository, LinkCareRequest(listOf(untick), madeAtMillis = 9_000))
        assertTrue(older.ok)
        assertTrue("the phone's tick is still there in the answer", CareState.fromWire(older.care!!).skin.log.doneOn(nov6))
        // The same un-tick made at 12_000 wins.
        val newer = handleCareRequest(repository, LinkCareRequest(listOf(untick), madeAtMillis = 12_000))
        assertFalse(CareState.fromWire(newer.care!!).skin.log.doneOn(nov6))
        // A request with no time (a live tick, or from an older desktop app) is made as before.
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) }
        assertFalse(CareState.fromWire(handleCareRequest(repository, LinkCareRequest(listOf(untick))).care!!).skin.log.doneOn(nov6))
    }

    @Test fun theHandlerStillFoldsInTheDesktopsEarlierRecordFirst() {
        val repository = repositoryAt { 10_000L }
        val earlier = CareState(skin = CareState().skin.setEvening(nov6, EveningKind.CALM, true)).toWire()
        val reply = handleCareRequest(repository, LinkCareRequest(emptyList(), mergeCare = earlier))
        assertTrue(CareState.fromWire(reply.care!!).skin.log.doneOn(nov6))
    }

    @Test fun aRequestWithNoTimeIsMadeAsBefore() {
        val repository = repositoryAt { 10_000L }
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) }
        assertFalse("a live request (no time) always applies", repository.apply(listOf(untick)).skin.log.doneOn(nov6))
    }

    @Test fun aRepositoryWithNoChangeLogJustMakesEverything() {
        val repository = CareRepository(Memory())
        repository.change { it.copy(skin = it.skin.setEvening(nov6, EveningKind.CALM, true)) }
        assertFalse(repository.apply(listOf(untick), madeAtMillis = 1).skin.log.doneOn(nov6))
    }

    @Test fun aChangeFromTheDesktopIsMadeSavedAndSurvivesARestart() {
        val storage = Memory()
        val repository = CareRepository(storage)
        val after = repository.apply(listOf(LinkCareCommand("vit.setMark", day, supplement = "CREATINE", flag = true), LinkCareCommand("skin.setEvening", day, kind = "CALM", flag = true)))
        assertEquals(true, after.vitamins.marks[nov6]?.get(Supplement.CREATINE))
        assertEquals(EveningKind.CALM, after.skin.log.usedOn(nov6))
        val restarted = CareRepository(storage)
        assertEquals(after, restarted.state.value)
        assertEquals(repository.wire(), restarted.wire())
    }

    @Test fun thePhonesOwnTickGoesThroughTheSameRecord() {
        val repository = CareRepository(Memory())
        repository.change { it.copy(vitamins = it.vitamins.setMark(nov6, Supplement.ZINC, true)) }
        assertEquals(true, repository.state.value.vitamins.marks[nov6]?.get(Supplement.ZINC))
        // …and a desktop request on top of it leaves the phone's tick alone.
        repository.apply(listOf(LinkCareCommand("vit.setMark", day, supplement = "CREATINE", flag = true)))
        assertEquals(true, repository.state.value.vitamins.marks[nov6]?.get(Supplement.ZINC))
    }

    @Test fun aRecordThatCannotBeReadJustStartsEmpty() {
        assertEquals(CareState(), CareRepository(Memory("not json")).state.value)
        assertEquals(CareState(), CareRepository(Memory(null)).state.value)
    }

    @Test fun nothingIsWrittenWhenAChangeChangesNothing() {
        val storage = Memory()
        val repository = CareRepository(storage)
        repository.apply(listOf(LinkCareCommand("skin.fly")))
        assertEquals(0, storage.writes)
        val tick = LinkCareCommand("vit.setMark", day, supplement = "ZINC", flag = true)
        repository.apply(listOf(tick))
        repository.apply(listOf(tick)) // the same request twice
        assertEquals(1, storage.writes)
    }

    @Test fun theDesktopsEarlierRecordIsJoinedOnceAndThePhonesOwnDaysWin() {
        val repository = CareRepository(Memory())
        repository.apply(listOf(LinkCareCommand("skin.setEvening", day, kind = "CALM", flag = true), LinkCareCommand("skin.start", day)))
        val desktop = CareState().apply(
            listOf(
                LinkCareCommand("skin.start", LocalDate.of(2026, 10, 5).toEpochDay()),
                LinkCareCommand("skin.setSkipped", day, flag = true), // the phone ticked that evening: this is dropped
                LinkCareCommand("skin.setEvening", LocalDate.of(2026, 10, 12).toEpochDay(), kind = "GLYCOLIC", flag = true),
            ),
        ).toWire()
        val merged = repository.mergeIn(desktop)
        assertEquals(LocalDate.of(2026, 10, 5), merged.skin.startedOn)
        assertTrue(merged.skin.log.doneOn(LocalDate.of(2026, 10, 12)))
        assertEquals(EveningKind.CALM, merged.skin.log.usedOn(nov6))
        assertFalse(nov6 in merged.skin.log.eveningsSkipped)
        assertEquals("joining the same record again changes nothing", merged, repository.mergeIn(desktop))
    }

    @Test fun theRecordTravelsAsALinkCareDocumentThatTheDesktopCanRead() {
        val repository = CareRepository(Memory())
        repository.apply(listOf(LinkCareCommand("vit.setMark", day, supplement = "OMEGA_3", flag = false)))
        val wire: LinkCare = repository.wire()
        assertEquals(mapOf(day to mapOf("OMEGA_3" to false)), wire.vitamins.marks)
        assertNull(wire.skin.startedOn)
    }
}
