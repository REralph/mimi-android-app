package com.example.a2.ui.gym

private const val SAFE_INCREMENT = 2.5

/**
 * Suggests a next-session weight: the highest number found in [reference] plus a small,
 * conservative increment. Source weight strings are free text (e.g. "20x22x24x30"), so this
 * is a starting-point suggestion, not a validated target — the field stays freely editable.
 */
fun suggestNextWeight(reference: String): String {
    val numbers = Regex("\\d+(?:\\.\\d+)?").findAll(reference).map { it.value.toDouble() }.toList()
    val max = numbers.maxOrNull() ?: return ""
    val suggested = max + SAFE_INCREMENT
    return if (suggested == suggested.toLong().toDouble()) {
        suggested.toLong().toString()
    } else {
        suggested.toString()
    }
}
