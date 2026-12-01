package com.example.a2

import com.example.a2.vitality.VitalityLevel
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.VitalityStorage
import com.example.a2.vitality.openLevel
import com.example.a2.vitality.withLevel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How much of the phone's Vitality card opens showing (2026-11-26, the desktop's three sizes): one row, a summary or everything — what the settings keep and the arrow steps through. */
class VitalityLevelTest {
    private class MemoryStorage(var text: String? = null) : VitalityStorage {
        override fun read() = text
        override fun write(text: String) { this.text = text }
    }

    @Test fun theCardOpensAsTheSimpleFrontUntilTheUserChoosesAndAnOlderFoldedFileOpensAsOneRow() {
        assertEquals(VitalityLevel.SUMMARY, VitalityState().openLevel(), "2026-11-27: the simple front — it opened as everything before, and \"More\" opens the rest")
        assertEquals(VitalityLevel.ONE_ROW, VitalityState(collapsed = true).openLevel(), "the old fold flag meant one row")
        assertEquals(VitalityLevel.SUMMARY, VitalityState(collapsed = true, level = "SUMMARY").openLevel(), "a chosen level wins over the old flag")
        assertEquals(VitalityLevel.FULL, VitalityState(level = "FULL").openLevel(), "and so does the full card")
        assertEquals(VitalityLevel.SUMMARY, VitalityState(level = "NOT_A_LEVEL").openLevel(), "a level that isn't one is ignored")
    }

    @Test fun choosingALevelIsKeptAndKeepsTheOldFoldFlagInStep() {
        val storage = MemoryStorage()
        val repo = VitalityRepository(storage)
        repo.chooseLevel(VitalityLevel.SUMMARY)
        assertEquals(VitalityLevel.SUMMARY, VitalityRepository(storage).state.value.openLevel(), "kept for next time")
        assertFalse(VitalityRepository(storage).state.value.collapsed)
        repo.chooseLevel(VitalityLevel.ONE_ROW)
        assertTrue(VitalityRepository(storage).state.value.collapsed, "one row is the folded card")
        assertEquals(VitalityLevel.FULL, VitalityState().withLevel(VitalityLevel.FULL).openLevel())
    }

    @Test fun theOldTwoWayFoldStillWorksAndTheArrowStepsRoundTheThree() {
        val repo = VitalityRepository(MemoryStorage())
        repo.toggleCollapsed()
        assertEquals(VitalityLevel.ONE_ROW, repo.state.value.openLevel())
        repo.toggleCollapsed()
        assertEquals(VitalityLevel.FULL, repo.state.value.openLevel())
        assertEquals(VitalityLevel.SUMMARY, VitalityLevel.ONE_ROW.next())
        assertEquals(VitalityLevel.FULL, VitalityLevel.SUMMARY.next())
        assertEquals(VitalityLevel.ONE_ROW, VitalityLevel.FULL.next(), "from everything back round to one row")
    }
}
