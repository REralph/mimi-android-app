package com.example.a2

import com.example.a2.care.BEGUN_SUPPLEMENTS
import com.example.a2.care.CareRepository
import com.example.a2.care.CareState
import com.example.a2.care.CareStorage
import com.example.a2.care.DoseState
import com.example.a2.care.Slot
import com.example.a2.care.Supplement
import com.example.a2.care.VitaminSettings
import com.example.a2.care.VitaminState
import com.example.a2.care.careChangedKeys
import com.example.a2.care.careKeysOf
import com.example.a2.care.checkDay
import com.example.a2.care.dosesOn
import com.example.a2.care.planZinc
import com.example.a2.care.vitaminEntries
import com.example.a2.link.LINK_FEATURE_BEGUN_SUPPLEMENTS
import com.example.a2.link.LinkCareCommand
import com.example.a2.link.LinkVitamins
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The clove and the garlic as supplements both apps keep (2026-11-29, "sync the clove and garlic to the phone too"), on the PHONE's copy of the shared code: on the card only from the day they were begun, every evening, nothing
 * counted in the safety check; begun and un-begun by a command in the care record, which is saved and comes back after a restart. (The desktop's own tests run the same checks on its copy.)
 */
class BegunSupplementsTest {
    private val clove = Supplement.CLOVE
    private val garlic = Supplement.GARLIC
    private val tickFrom = LocalDate.of(2026, 11, 5)
    private val today = LocalDate.of(2026, 11, 29)
    private val cloveDay = LocalDate.of(2026, 11, 25)
    private val garlicDay = LocalDate.of(2026, 11, 27)
    private val begun = VitaminSettings(began = mapOf(clove to cloveDay, garlic to garlicDay))

    private fun stateOf(date: LocalDate, supplement: Supplement, settings: VitaminSettings, marks: Map<Supplement, Boolean> = emptyMap()) =
        vitaminEntries(date, today, settings, false, planZinc(today, tickFrom, emptySet(), settings, tickFrom = tickFrom), marks, tickFrom).single { it.supplement == supplement }.state

    private fun begin(supplement: Supplement, day: LocalDate?) =
        if (day != null) LinkCareCommand("vit.begin", day.toEpochDay(), supplement = supplement.name) else LinkCareCommand("vit.begin", supplement = supplement.name, flag = false)

    @Test fun theCloveAndTheGarlicAreNotOnTheCardUntilTheyAreBegun() {
        listOf(today.minusDays(10), today, today.plusDays(3)).forEach { day ->
            assertEquals(DoseState.NONE, stateOf(day, clove, VitaminSettings()), "no clove on $day")
            assertEquals(DoseState.NONE, stateOf(day, garlic, VitaminSettings()), "no garlic on $day")
        }
        assertEquals(setOf(clove, garlic), BEGUN_SUPPLEMENTS)
    }

    @Test fun fromItsDayEachIsAnEveningDoseAndBeforeItNothing() {
        assertEquals(DoseState.NONE, stateOf(cloveDay.minusDays(1), clove, begun))
        assertEquals(DoseState.NOT_TAKEN, stateOf(cloveDay, clove, begun), "unticked and past: not taken (ticking has begun)")
        assertEquals(DoseState.PLANNED, stateOf(today, clove, begun))
        assertEquals(DoseState.PLANNED, stateOf(today.plusDays(2), garlic, begun))
        assertEquals(DoseState.NONE, stateOf(garlicDay.minusDays(1), garlic, begun))
        assertEquals(DoseState.TAKEN, stateOf(cloveDay, clove, begun, mapOf(clove to true)))
        assertEquals(Slot.EVENING, clove.slot)
        assertEquals(Slot.EVENING, garlic.slot)
        assertEquals("Clove", clove.short)
        assertEquals("Garlic", garlic.short)
    }

    @Test fun nothingOfTheTwoIsCountedInTheSafetyCheckAndTheOthersAreUnchanged() {
        val before = dosesOn(today, VitaminSettings(), trained = false).filter { it.supplement != clove && it.supplement != garlic }
        val after = dosesOn(today, begun, trained = false)
        assertEquals(before, after.filter { it.supplement != clove && it.supplement != garlic })
        val lines = after.filter { it.supplement == clove || it.supplement == garlic }
        assertTrue(lines.size == 2 && lines.all { it.taken && it.nutrients.isEmpty() && it.amount.isNotBlank() })
        assertEquals(checkDay(before), checkDay(after))
    }

    @Test fun aCommandBeginsASupplementOnADayAndAnotherClearsIt() {
        val started = VitaminState().apply(begin(clove, cloveDay))
        assertEquals(mapOf(clove to cloveDay), started.settings.began)
        assertEquals(started, started.apply(begin(clove, cloveDay)), "sent twice does the same as once")
        assertEquals(mapOf(clove to cloveDay, garlic to garlicDay), started.apply(begin(garlic, garlicDay)).settings.began)
        assertTrue(started.apply(begin(clove, null)).settings.began.isEmpty())
        val v = VitaminState()
        assertEquals(v, v.apply(begin(Supplement.ZINC, cloveDay)), "zinc is not begun by a day")
        assertEquals(v, v.apply(LinkCareCommand("vit.begin", cloveDay.toEpochDay(), supplement = "UNOBTAINIUM")))
        assertEquals(v, v.apply(LinkCareCommand("vit.begin", supplement = clove.name)), "no day and no flag")
    }

    @Test fun theDaysSurviveTheTripToTheWireAndBack() {
        val v = VitaminState(settings = begun).ensureStarted(tickFrom)
        assertEquals(mapOf("CLOVE" to cloveDay.toEpochDay(), "GARLIC" to garlicDay.toEpochDay()), v.toWire().began)
        assertEquals(v.settings.began, VitaminState.fromWire(v.toWire()).settings.began)
        val odd = LinkVitamins(began = mapOf("UNOBTAINIUM" to 5L, "ZINC" to 6L, "CLOVE" to cloveDay.toEpochDay()))
        assertEquals(mapOf(clove to cloveDay), VitaminState.fromWire(odd).settings.began)
    }

    @Test fun whenTwoRecordsAreJoinedADayTheFirstOneHoldsWins() {
        val mine = VitaminState(settings = VitaminSettings(began = mapOf(clove to cloveDay)))
        val theirs = VitaminState(settings = VitaminSettings(began = mapOf(clove to garlicDay, garlic to garlicDay)))
        assertEquals(mapOf(clove to cloveDay, garlic to garlicDay), mine.mergedWith(theirs).settings.began)
    }

    @Test fun aBeginIsOneThingToTheLaterChangeWinsRule() {
        assertEquals(listOf("vit:setting:began:CLOVE"), careKeysOf(begin(clove, cloveDay)))
        assertEquals(setOf("vit:setting:began:CLOVE"), careChangedKeys(CareState(), CareState(vitamins = VitaminState(settings = VitaminSettings(began = mapOf(clove to cloveDay))))))
        assertTrue(careKeysOf(LinkCareCommand("vit.resetDay", cloveDay.toEpochDay())).contains("vit:mark:${cloveDay.toEpochDay()}:CLOVE"))
    }

    private class Memory(var text: String? = null) : CareStorage {
        override fun read() = text
        override fun write(text: String) { this.text = text }
    }

    @Test fun theRecordKeepsTheBeginAcrossARestartAndSaysItInTheWire() {
        val storage = Memory()
        val repository = CareRepository(storage)
        repository.apply(listOf(begin(clove, cloveDay), LinkCareCommand("vit.setMark", cloveDay.toEpochDay(), supplement = clove.name, flag = true)))
        assertEquals(mapOf("CLOVE" to cloveDay.toEpochDay()), repository.wire().vitamins.began)
        val restarted = CareRepository(storage)
        assertEquals(mapOf(clove to cloveDay), restarted.state.value.vitamins.settings.began)
        assertEquals(true, restarted.state.value.vitamins.marks[cloveDay]?.get(clove))
    }

    @Test fun thePhoneAnnouncesItKeepsThem() {
        assertEquals("supplements.begun", LINK_FEATURE_BEGUN_SUPPLEMENTS)
    }
}
