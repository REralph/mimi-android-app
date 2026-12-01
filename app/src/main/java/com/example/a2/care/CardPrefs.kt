package com.example.a2.care

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Two small settings the phone keeps for the Supplements and Skin care cards (2026-11-26), the desktop's two: how the cards are shown (always full size, or minimised with an arrow that opens them) and which of the
// built-in skin products have been taken off the user's list (the evening plan then leaves them out — see SkinProducts.kt). Both are the phone's own: the desktop keeps its own copy of each. The skin products the
// user ADDED live in the care record itself (CareState), which both apps share.

/** Where a setting is kept: the app's private preferences, or a fake in the unit tests. */
interface PrefText {
    fun read(): String?
    fun write(text: String)
}

/**
 * How the Supplements and Skin care cards are shown: [fullSize] true = the whole list is always there and there is no arrow; false = they start minimised and the arrow opens them. Full size unless the user chose
 * minimised in the cards' settings window.
 */
class CardDisplayRepository(private val storage: PrefText) {
    private val _fullSize = MutableStateFlow(storage.read() != "minimised")

    val fullSize: StateFlow<Boolean> = _fullSize.asStateFlow()

    @Synchronized
    fun chooseFullSize(value: Boolean) {
        if (value == _fullSize.value) return
        _fullSize.value = value
        storage.write(if (value) "full" else "minimised")
    }

    companion object {
        @Volatile
        private var instance: CardDisplayRepository? = null

        fun getInstance(context: Context): CardDisplayRepository =
            instance ?: synchronized(this) { instance ?: CardDisplayRepository(PrefsText(context.applicationContext, "card_display")).also { instance = it } }
    }
}

/** The built-in skin products taken off the list: the plan is worked out and then [withoutProducts] leaves them out. */
class RetiredProductsRepository(private val storage: PrefText) {
    private val _retired = MutableStateFlow(load())

    val retired: StateFlow<Set<Product>> = _retired.asStateFlow()

    private fun load(): Set<Product> =
        storage.read().orEmpty().split(',').mapNotNull { name -> REMOVABLE_PRODUCTS.firstOrNull { it.name == name.trim() } }.toSet()

    private fun save(value: Set<Product>) {
        _retired.value = value
        storage.write(value.joinToString(",") { it.name })
    }

    /** Takes [product] off the list (only the built-in ones that can be). */
    @Synchronized
    fun retire(product: Product) {
        if (product !in REMOVABLE_PRODUCTS || product in _retired.value) return
        save(_retired.value + product)
    }

    /** Puts a product taken off the list back. */
    @Synchronized
    fun restore(product: Product) {
        if (product !in _retired.value) return
        save(_retired.value - product)
    }

    companion object {
        @Volatile
        private var instance: RetiredProductsRepository? = null

        fun getInstance(context: Context): RetiredProductsRepository =
            instance ?: synchronized(this) { instance ?: RetiredProductsRepository(PrefsText(context.applicationContext, "skin_retired")).also { instance = it } }
    }
}

private class PrefsText(context: Context, name: String) : PrefText {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("value", null)
    override fun write(text: String) { prefs.edit().putString("value", text).apply() }
}
