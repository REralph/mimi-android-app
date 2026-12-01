package com.example.a2.ui.vitality

import com.example.a2.vitality.VitalityLevel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.a2.ui.theme.NeonGreen
import com.example.a2.vitality.BAD_HABIT_DAMAGE
import com.example.a2.vitality.GOOD_HABIT_POINTS
import com.example.a2.vitality.MAX_HABIT_POINTS

/** One habit in the window that gives habits their points: its id, emoji and name, and what it is worth now (negative for a bad habit, positive for a good one, 0 when it isn't scored). */
data class HabitChoice(val id: Long, val emoji: String, val name: String, val points: Int)

/**
 * The window that gives each habit (never the streak habit) its points: **−** and **+** change the number — below zero it is a bad habit that costs that many off the day it is logged, above zero a good one that earns them, 0
 * is not scored — and a way back to the default. (Window 0.33.5; each row 0.33.5.n with − 0.33.5.n.1 and + 0.33.5.n.2, the default 0.33.5.99, Close 0.33.5.100.)
 */
@Composable
internal fun VitalityHabitsDialog(
    habits: List<HabitChoice>,
    onPoints: (id: Long, signed: Int) -> Unit,
    onUseDefault: () -> Unit,
    onClose: () -> Unit,
    // How the card opens (one row, a summary or everything) and the way to change it; null = the dialog only has the habits.
    level: VitalityLevel? = null,
    onLevel: (VitalityLevel) -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (level != null) "⚙ Vitality settings" else "⭐ What is each habit worth?") },
        text = {
            Column(modifier = Modifier.then(ref("0.33.5")).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (level != null) {
                    // How the card opens (2026-11-26): the arrow on the card steps through these for one visit; this is the one it starts as.
                    Text("How the card opens", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(VitalityLevel.ONE_ROW to "One row", VitalityLevel.SUMMARY to "Simple", VitalityLevel.FULL to "Everything").forEachIndexed { i, (option, label) ->
                            FilterChip(selected = level == option, onClick = { onLevel(option) }, label = { Text(label) }, modifier = ref("0.33.5.${91 + i}"))
                        }
                    }
                    Text(
                        when (level) {
                            VitalityLevel.ONE_ROW -> "One line: my face, the score, the blue days and the rank."
                            VitalityLevel.SUMMARY -> "The simple front: my portrait, the score, your rank and how far to the next, what is needed and the last fortnight. “More” opens the rest."
                            VitalityLevel.FULL -> "Everything: the 60 days, what is needed, the bonus things, where I'm low and More information."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("What is each habit worth?", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                }
                Text(
                    "Give each habit points: a bad habit costs that many off the day it is logged (−$BAD_HABIT_DAMAGE is usual); a good one earns them (+$GOOD_HABIT_POINTS is usual for the gym, a run and the like). 0 means it isn't scored. Do the same thing again within a week and it counts for more. Until you choose, Mimi guesses from what breaks your streak and from the habit's name.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (habits.isEmpty()) Text("There are no habits yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                habits.forEachIndexed { index, habit ->
                    Row(modifier = Modifier.fillMaxWidth().then(ref("0.33.5.${index + 1}")), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${habit.emoji}  ${habit.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        PointsStep("−", enabled = habit.points > -MAX_HABIT_POINTS, modifier = ref("0.33.5.${index + 1}.1")) { onPoints(habit.id, habit.points - 1) }
                        Text(
                            if (habit.points > 0) "+${habit.points}" else if (habit.points < 0) "−${-habit.points}" else "0",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (habit.points > 0) NeonGreen else if (habit.points < 0) DamageRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(36.dp),
                            textAlign = TextAlign.Center,
                        )
                        PointsStep("+", enabled = habit.points < MAX_HABIT_POINTS, modifier = ref("0.33.5.${index + 1}.2")) { onPoints(habit.id, habit.points + 1) }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onUseDefault, modifier = Modifier.then(ref("0.33.5.99"))) { Text("Use the default", color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.then(ref("0.33.5.100"))) { Text("Close") } },
    )
}
