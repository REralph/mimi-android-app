package com.example.a2.ui.vitality

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.a2.vitality.BAD_HABIT_DAMAGE
import com.example.a2.vitality.BLUE_DAY_SCORE
import com.example.a2.vitality.BONUS_POINTS
import com.example.a2.vitality.CHORE_POINTS
import com.example.a2.vitality.CHORE_WEIGHT
import com.example.a2.vitality.STREAK_CAP_DAYS
import com.example.a2.vitality.STREAK_STEP_POINTS
import com.example.a2.vitality.consistencyCap
import com.example.a2.vitality.FREE_MISSES
import com.example.a2.vitality.FREE_MISS_DAYS
import com.example.a2.vitality.GOOD_HABIT_POINTS
import com.example.a2.vitality.GYM_POWER_UP
import com.example.a2.vitality.SKIN_WEIGHT
import com.example.a2.vitality.SquareTone
import com.example.a2.vitality.VITALITY_DAYS
import com.example.a2.vitality.VITALITY_RECENT_DAYS
import com.example.a2.vitality.VitalityBand
import com.example.a2.vitality.VITAMIN_WEIGHT
import com.example.a2.vitality.VitalityRank
import com.example.a2.vitality.escalated
import com.example.a2.vitality.tonePoints

/**
 * The "How points work" window of the Vitality card (the ? button), written for someone who has never seen the card: the idea in one line, what a day is worth, what goes on top and what comes off, how doing the same thing
 * again makes it count for more (with the real figures worked out from the same rules the card scores with), and how the days add up to a rank. Every number in it is read from the same constants the card uses, so the window
 * cannot say one thing while the card does another. (Window 0.33.9, Close 0.33.9.100.)
 */
@Composable
internal fun VitalityPointsDialog(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("💙 How points work") },
        text = {
            Column(modifier = Modifier.then(ref("0.33.9")).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Do good things and your score goes up. Do bad ones and it comes down. The more often you repeat something, the more it counts.", style = MaterialTheme.typography.bodyMedium)

                Heading("The score")
                Text(
                    "Under the picture are the points you have gathered out of what each stretch of days could have given: every day is worth up to 100, so Today is out of 100, 3 days out of 300 and 7 days out of 700. The fourth tile goes through a Month (out of 3,000), 3 months (out of 9,000) and All — every day since the record began, so it keeps climbing — each time you press it (kept for next time).",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Today counts only what you have really done so far: a vitamin still to take, or tonight's skin care, earns nothing until you tick it (the card says how many points are still to earn).",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    "A day with no record (before you began ticking) isn't counted against you: it adds nothing to the number or to what it is out of.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Heading("On the Calendar")
                Text(
                    "Every day shows +N — the points it banked, out of 100 — and, in red, −M: how far it fell short of 100 (a vitamin missed, the skin care not done, a bad habit). Today shows what is banked so far. Press a day and the Vitality card shows it at the top: its points, what earned them (green) and what lost them (red), and the score added up to that day.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Heading("Where the points go")
                Text(
                    "Under the score the card lists, for the last $VITALITY_RECENT_DAYS days, what earned points (▲ gaining) and what lost them (▼ losing: what was missed, and what the bad habits cost), biggest first, with how many days each happened on.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Heading("His moods")
                Text(
                    "His face follows the average points a day over the last $VITALITY_RECENT_DAYS days: " + VitalityBand.entries.reversed().joinToString("  ") { "${it.emoji} ${it.min}+" } + ".",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "The row of faces shows how he was on each of the last days (the older, the fainter). The ladder shows every mood, his own in a ring and the others fading the further they are — worse to the left, better to the right — with what it takes to climb to the next one.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )

                Heading("1 · Every day is worth 100")
                PartRow("💊", "Vitamins & supplements", "$VITAMIN_WEIGHT", "tick each one when you take it")
                PartRow("🧴", "Skin care", "$SKIN_WEIGHT", "tick the evening when it's done")
                PartRow("🔁", "Repeating things", "$CHORE_WEIGHT", "water change, bed cover…: on time = all of it, late = half")
                Text("Anything not on a day hands its share to the rest, so a day of only vitamins is still worth 100.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)

                Heading("2 · On top, and off")
                Text("⚡ A gym day +$GYM_POWER_UP    🌟 A good habit +$GOOD_HABIT_POINTS    ⭐ A bonus thing +$BONUS_POINTS", style = MaterialTheme.typography.bodySmall)
                Text("💥 A bad habit −$BAD_HABIT_DAMAGE", style = MaterialTheme.typography.bodySmall)
                Text("The ⚙ sets how much each of your habits is worth, and which ones are bad.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)

                Heading("3 · Repeat it and it grows")
                Text("Do the same thing again within a week and it counts for more: the first time ×1, the second ×2, the third ×3. Small things stop at ×3; things worth 12 points or more climb to ×4, and 20 or more to ×5.", style = MaterialTheme.typography.bodySmall)
                GrowRow("🏋️", "Gym day", steps(GYM_POWER_UP))
                GrowRow("📱", "A bad habit", steps(-BAD_HABIT_DAMAGE))
                GrowRow("🔁", "A repeating thing, on time, run after run", steps(CHORE_POINTS))
                GrowRow("🔥", "Streak, each day in a row", (1..STREAK_CAP_DAYS).joinToString(" → ") { "+${it * STREAK_STEP_POINTS}" } + " …")

                Heading("4 · Forgiveness")
                Text(
                    "Each thing (each vitamin, the skin care, each repeating thing) can be missed $FREE_MISSES times in any $FREE_MISS_DAYS days for free — shown as “Excused”.",
                    style = MaterialTheme.typography.bodySmall,
                )

                Heading("5 · The small portraits")
                Text(
                    "Beside him are two small portraits: at the top left how he was a week ago, at the bottom right how he COULD be if the biggest things the week lost were put right — the card lists them under “What to change”, with the points a week each would give back.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.then(ref("0.33.9.100"))) { Text("Close") } },
    )
}

/** The figures for each time up to the ceiling, as the card works them out: +10 → +20 → +30. */
internal fun steps(usual: Int): String = (0 until consistencyCap(usual)).joinToString(" → ") { i -> escalated(usual, i).let { if (it < 0) "−${-it}" else "+$it" } }

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = VitalityBlue, modifier = Modifier.padding(top = 6.dp))
}

/** One part of the day: its emoji, name and points, and a line saying how it is earned. */
@Composable
private fun PartRow(emoji: String, name: String, points: String, how: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(emoji, style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.weight(1f)) {
            Text("$name — $points", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(how, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One thing that grows with repeats: its emoji and name, and the figures for the first four times. */
@Composable
private fun GrowRow(emoji: String, name: String, figures: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(emoji, style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(figures, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}
