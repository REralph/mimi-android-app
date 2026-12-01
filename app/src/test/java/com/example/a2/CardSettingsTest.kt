package com.example.a2

import com.example.a2.care.CardDisplayRepository
import com.example.a2.care.EveningKind
import com.example.a2.care.PrefText
import com.example.a2.care.Product
import com.example.a2.care.REMOVABLE_PRODUCTS
import com.example.a2.care.RetiredProductsRepository
import com.example.a2.care.SeasonalUv
import com.example.a2.care.SkinCareLog
import com.example.a2.care.WorkSchedule
import com.example.a2.care.availableKinds
import com.example.a2.care.insteadWithout
import com.example.a2.care.planRoutine
import com.example.a2.care.possibleWithout
import com.example.a2.care.withoutProducts
import com.example.a2.ui.calendar.pointsText
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the cards' settings window (the ⚙ on the Supplements and Skin care cards) keeps: how the cards are shown, which skin products are off the list, and how points read. */
class CardSettingsTest {
    private class Fake(var text: String? = null) : PrefText {
        override fun read() = text
        override fun write(text: String) { this.text = text }
    }

    // ---- how the cards are shown ----

    @Test fun theCardsAreFullSizeUntilTheUserChoosesMinimisedAndTheChoiceIsKept() {
        val storage = Fake()
        val repo = CardDisplayRepository(storage)
        assertTrue(repo.fullSize.value, "full size by default — the user's choice")
        repo.chooseFullSize(false)
        assertFalse(repo.fullSize.value)
        assertFalse(CardDisplayRepository(storage).fullSize.value, "kept for next time")
        repo.chooseFullSize(true)
        assertTrue(CardDisplayRepository(storage).fullSize.value)
    }

    @Test fun choosingWhatIsAlreadyChosenWritesNothing() {
        val storage = Fake()
        CardDisplayRepository(storage).chooseFullSize(true)
        assertEquals(null, storage.text, "nothing to keep: it was already full size")
    }

    // ---- skin products taken off the list ----

    @Test fun aProductTakenOffTheListIsKeptAndPutBackAgain() {
        val storage = Fake()
        val repo = RetiredProductsRepository(storage)
        assertTrue(repo.retired.value.isEmpty())
        repo.retire(Product.GLYCOLIC)
        repo.retire(Product.GLYCOLIC)
        repo.retire(Product.NIACINAMIDE)
        assertEquals(setOf(Product.GLYCOLIC, Product.NIACINAMIDE), repo.retired.value)
        assertEquals(setOf(Product.GLYCOLIC, Product.NIACINAMIDE), RetiredProductsRepository(storage).retired.value, "kept for next time")
        repo.restore(Product.GLYCOLIC)
        assertEquals(setOf(Product.NIACINAMIDE), RetiredProductsRepository(storage).retired.value)
        repo.restore(Product.GLYCOLIC)
        assertEquals(setOf(Product.NIACINAMIDE), repo.retired.value, "putting back what is not off the list does nothing")
    }

    @Test fun onlyTheBuiltInProductsThatCanBeTakenOffAre() {
        val repo = RetiredProductsRepository(Fake())
        Product.entries.filter { it !in REMOVABLE_PRODUCTS }.forEach { repo.retire(it) }
        assertTrue(repo.retired.value.isEmpty(), "the sunscreen is only advice, not one of the user's products")
        assertTrue(Product.MOISTURISER in REMOVABLE_PRODUCTS)
    }

    @Test fun anUnreadableSavedValueJustMeansNothingIsOffTheList() {
        assertTrue(RetiredProductsRepository(Fake("nonsense,GLYCOLIC_THAT_IS_NOT")).retired.value.isEmpty())
        assertEquals(setOf(Product.TONER), RetiredProductsRepository(Fake("nonsense, TONER")).retired.value)
    }

    @Test fun anEveningNeedsEveryProductItPutsOnAndTheNearestOneStandsIn() {
        assertTrue(EveningKind.entries.all { it.possibleWithout(emptySet()) }, "nothing off the list: every evening can happen")
        assertFalse(EveningKind.GLYCOLIC.possibleWithout(setOf(Product.GLYCOLIC)))
        assertEquals(EveningKind.TONER, EveningKind.GLYCOLIC.insteadWithout(setOf(Product.GLYCOLIC)), "the toner takes the Findley treatment's nights")
        assertEquals(EveningKind.GLYCOLIC, EveningKind.TONER.insteadWithout(setOf(Product.TONER)))
        assertEquals(EveningKind.BRIGHTEN, EveningKind.CALM.insteadWithout(setOf(Product.NIACINAMIDE)))
        assertEquals(EveningKind.CALM, EveningKind.BOTH.insteadWithout(setOf(Product.VITAMIN_C)), "the heavier night falls back to the one serum left")
        assertEquals(EveningKind.REST, EveningKind.GLYCOLIC.insteadWithout(setOf(Product.GLYCOLIC, Product.TONER)), "nothing left to exfoliate with: a blank night")
        assertEquals(EveningKind.entries.size, availableKinds(emptySet()).size)
        assertFalse(EveningKind.BOTH in availableKinds(setOf(Product.NIACINAMIDE)))
        assertTrue(EveningKind.REST in availableKinds(REMOVABLE_PRODUCTS.toSet()))
    }

    @Test fun thePlanWithAProductGoneNeverPutsItOn() {
        val today = LocalDate.of(2026, 11, 2)
        val plan = planRoutine(today.plusDays(40), today, 0, SkinCareLog(), WorkSchedule.EMPTY, SeasonalUv, today)
        val retired = setOf(Product.GLYCOLIC, Product.VITAMIN_C)
        val without = plan.withoutProducts(retired)
        assertEquals(plan.size, without.size)
        assertTrue(without.none { day -> day.evening.any { it in retired } }, "a retired product is never in an evening")
        assertTrue(without.none { it.eveningKind == EveningKind.GLYCOLIC || it.eveningKind == EveningKind.BRIGHTEN || it.eveningKind == EveningKind.BOTH })
        assertEquals(plan, plan.withoutProducts(emptySet()), "nothing off the list: the plan as it was")
    }

    // ---- points read ----

    @Test fun pointsReadPlusForWhatIsEarnedAMinusForWhatABadHabitCostsAndZeroForNotScored() {
        assertEquals("+10", pointsText(10))
        assertEquals("+1", pointsText(1))
        assertEquals("−15", pointsText(-15))
        assertEquals("0", pointsText(0))
    }
}
