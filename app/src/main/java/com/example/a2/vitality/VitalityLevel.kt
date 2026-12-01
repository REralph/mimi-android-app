package com.example.a2.vitality

/**
 * How much of the Vitality card is showing (2026-11-26, the desktop's three sizes): **one row** (the face, the score, the blue days and the rank), a **summary** (the companion with its animation, the points
 * tally, what has been skipped, what is needed now and the last fortnight's squares) or the **full** card. The user chooses which one the card OPENS as, in its settings; the arrow on the card steps through the
 * three for that visit.
 */
enum class VitalityLevel {
    ONE_ROW, SUMMARY, FULL;

    /** The next one up, and from the full card back round to one row — what the arrow does. */
    fun next(): VitalityLevel = entries[(ordinal + 1) % entries.size]
}
