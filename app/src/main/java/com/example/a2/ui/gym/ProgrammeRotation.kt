package com.example.a2.ui.gym

import com.example.a2.data.ProgrammeDay
import com.example.a2.data.ProgrammeWithDays

/**
 * Today's scheduled day per the programme's completion-driven rotation pointer
 * ([com.example.a2.data.WorkoutProgramme.currentDayIndex]), or null when there's no active
 * programme or it has no days configured — both cases mean "Rest Day" on the Home screen. The
 * pointer only advances when a workout is actually finished (see
 * GymRepository.advanceProgrammeDay), so it's never date-driven and never skips ahead on its own.
 */
fun todaysDay(programme: ProgrammeWithDays?): ProgrammeDay? {
    val days = programme?.days?.sortedBy { it.orderIndex } ?: return null
    if (days.isEmpty()) return null
    return days[programme.programme.currentDayIndex.mod(days.size)]
}

/** The day that will become "today" once the current one is finished. */
fun nextDay(programme: ProgrammeWithDays?): ProgrammeDay? {
    val days = programme?.days?.sortedBy { it.orderIndex } ?: return null
    if (days.isEmpty()) return null
    return days[(programme.programme.currentDayIndex + 1).mod(days.size)]
}
