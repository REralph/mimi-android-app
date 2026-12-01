package com.example.a2.data

import android.content.Context
import java.time.LocalDate

private const val PREFS_NAME = "gym_import"
private const val KEY_IMPORTED_JULY_2026 = "imported_july_2026_v1"

/**
 * One-time import of the user's real July 2026 workout history (5 strength sessions + 2 runs),
 * typed in directly rather than seeded from a bundled asset since it's the user's actual data, not
 * app-default sample content — see GymRepository.seedIfEmpty for that. Gated by a SharedPreferences
 * flag rather than "table is empty" (the user already has unrelated ad-hoc sessions logged, so that
 * check would never pass) — runs exactly once per install. Every value is transcribed exactly as
 * supplied: nothing here is computed, rounded, or unit-converted, including odd-looking values like
 * "1.3 min" that were explicitly flagged as ambiguous but not to be silently corrected.
 *
 * This same date range (14–24 July 2026) already had 13 sessions in it from real prior use of the
 * old free-text "Add Session" dialog — messy in places (the two Run sessions were scrambled by that
 * dialog's naive line parser) but genuine history. Per the user's explicit choice, this import
 * deletes that existing range first rather than appending alongside it, so the clean version fully
 * replaces it instead of creating duplicate cards for the same dates.
 */
suspend fun importJuly2026HistoryIfNeeded(context: Context, repository: GymRepository) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (prefs.getBoolean(KEY_IMPORTED_JULY_2026, false)) return

    repository.deleteSessionsInRange(LocalDate.parse("2026-07-14"), LocalDate.parse("2026-07-24"))

    fun entry(name: String, weight: String = "", sets: String = "", rest: String = "", newWeight: String = "") =
        WorkoutEntry(sessionId = 0, name = name, weight = weight, sets = sets, rest = rest, newWeight = newWeight)

    suspend fun strength(date: String, label: String, entries: List<WorkoutEntry>) {
        repository.saveSession(WorkoutSession(dateEpochDay = LocalDate.parse(date).toEpochDay(), label = label), entries)
    }

    suspend fun run(date: String, label: String, run: RunSession) {
        repository.saveRunSession(WorkoutSession(dateEpochDay = LocalDate.parse(date).toEpochDay(), label = label), run)
    }

    strength(
        "2026-07-14", "Push",
        listOf(
            entry("Bench Press", weight = "20×22×24×26", sets = "4×8", rest = "75 sec"),
            entry("Incline Dumbbell Press", weight = "8×8×10", sets = "3×10"),
            entry("Dips", sets = "3×5–8", rest = "90 sec"),
            entry("Lateral Raises"),
            entry("Overhead Dumbbell Triceps Extension"),
        ),
    )

    strength(
        "2026-07-15", "Pull",
        listOf(
            entry("Pull-ups", sets = "4×Max", rest = "4 min"),
            entry("Barbell Rows", sets = "4×8"),
            entry("One-arm Dumbbell Rows", sets = "3×10"),
            entry("Hammer Curls", sets = "3×12"),
            entry("Barbell Curls", sets = "3×10"),
            entry("Rear Delt Raises", sets = "3×15"),
        ),
    )

    strength(
        "2026-07-17", "Legs",
        listOf(
            entry("Back Squats", weight = "20×22×26×28", sets = "4×8", rest = "2 min"),
            entry("Romanian Deadlifts", sets = "4×8", rest = "2 min"),
            entry("Bulgarian Split Squats", sets = "3×10 each", rest = "90 sec"),
            entry("Walking Lunges", sets = "3×12 each", rest = "1 min"),
            entry("Standing Calf Raises", sets = "4×20", rest = "60 sec"),
            entry("Plank", sets = "3×60 sec", rest = "60 sec"),
        ),
    )

    strength(
        "2026-07-19", "Upper Body Strength",
        listOf(
            entry("Bench Press", weight = "22×24×24×26×28", sets = "5×8", rest = "2–3 min", newWeight = "24×24×26×26×28"),
            entry("Pull-ups", sets = "5×Max", rest = "2–3 min"),
            entry("Overhead Press", weight = "8×8×8", sets = "3×10", rest = "1.3 min"),
            entry("Barbell Rows", sets = "4×8", rest = "2 min"),
            entry("Dips", sets = "3×12", rest = "90 sec"),
        ),
    )

    strength(
        "2026-07-24", "Push",
        listOf(
            entry("Bench Press", weight = "20×22×24×30", sets = "4×8", rest = "2 min", newWeight = "22×24×24×30"),
            entry("Incline DB Press", weight = "10×10×10", sets = "3×10", rest = "1.3 min", newWeight = "10×10×12"),
            entry("Overhead DB Press", weight = "10×10×10", sets = "3×8", rest = "1.3 min"),
            entry("Dips", weight = "2×2×2", sets = "3×5–8", rest = "1.3 min"),
            entry("DB Lateral Raises", weight = "4×4×6", sets = "3×12–15", rest = "1 min"),
            entry("Overhead DB Triceps Extension", sets = "3×10–12", rest = "1 min"),
        ),
    )

    run(
        "2026-07-15", "Run #1",
        RunSession(
            sessionId = 0,
            distance = "1.68 km",
            movingTime = "13:23",
            elapsedTime = "13:24",
            avgPace = "7:56/km",
            split400m = "approximately 2:20",
            splitHalfMile = "5:05",
            split1km = "7:00",
            split1Mile = "12:29",
            elevationGain = "5 m",
            maxSpeed = "17.9 km/h",
        ),
    )

    run(
        "2026-07-17", "Run #2",
        RunSession(
            sessionId = 0,
            distance = "2.39 km",
            movingTime = "19:40",
            avgPace = "8:12/km",
            split400m = "2:12",
            splitHalfMile = "5:10",
            split1km = "6:20",
            split1Mile = "11:43",
        ),
    )

    prefs.edit().putBoolean(KEY_IMPORTED_JULY_2026, true).apply()
}
