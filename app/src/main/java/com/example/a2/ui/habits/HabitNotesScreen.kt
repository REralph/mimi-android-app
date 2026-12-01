package com.example.a2.ui.habits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.CustomHabit
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import com.example.a2.ui.theme.NeonTick

private const val BULLET_PREFIX = "• "

/**
 * Personal guidance per habit — no page title, no back-arrow bar (the system back gesture already
 * handles that; see Navigation.kt), just a "Select Habits" picker over a plain stacked list of
 * whichever habits are picked, each showing its own bullet notes directly — no per-habit card, no
 * single shared editor to switch between. [HabitNotesViewModel.eligibleHabits] (Show in
 * Information on) is only the *candidate* pool offered by the picker; which of those are actually
 * shown here is a separate, independently persisted choice (see HabitNote.selected) that the user
 * can change at any time without losing anything already written for a deselected habit. Reads
 * habit name/emoji live from the habit table every time, so a rename/recolour or a newly created/
 * deleted habit is reflected with no extra step. Notes save on every keystroke, no Save button.
 */
@Composable
fun HabitNotesScreen(viewModel: HabitNotesViewModel = viewModel()) {
    val eligibleHabits by viewModel.eligibleHabits.collectAsState()
    val selectedHabitIds by viewModel.selectedHabitIds.collectAsState()
    val notesByHabitId by viewModel.notesByHabitId.collectAsState()
    var showSelector by remember { mutableStateOf(false) }

    val selectedHabits = eligibleHabits.filter { it.id in selectedHabitIds }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        DevId("0.16", "Habit Notes")
        TextButton(onClick = { showSelector = true }, modifier = Modifier.padding(0.dp)) {
            Text("Select Habits")
        }

        if (selectedHabits.isEmpty()) {
            Text(
                "No habits selected yet — tap Select Habits above to choose which ones to write notes for.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            selectedHabits.forEachIndexed { index, habit ->
                HabitBulletNotes(
                    habit = habit,
                    initialText = notesByHabitId[habit.id] ?: "",
                    onTextChange = { text -> viewModel.updateNote(habit.id, text) },
                    modifier = Modifier.padding(top = if (index == 0) 12.dp else 20.dp),
                )
            }
        }
    }

    if (showSelector) {
        SelectHabitsDialog(
            habits = eligibleHabits,
            selectedIds = selectedHabitIds,
            onToggle = viewModel::setSelected,
            onDismiss = { showSelector = false },
        )
    }
}

/** One selected habit's name and its own bullet editor, stacked plainly under the previous one —
 * no card, no border, no square, just spacing (see [HabitNotesScreen]'s padding-per-item). */
@Composable
private fun HabitBulletNotes(
    habit: CustomHabit,
    initialText: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Seeded once per habit rather than bound straight to the incoming StateFlow value: typing
    // needs to feel instant, not wait on a Room write + Flow round-trip for every keystroke.
    // TextFieldValue rather than a plain String specifically so the cursor position can be set
    // explicitly after each transformation below — a plain String value can't tell Compose where
    // the cursor should land once bullet text has been inserted for it.
    var fieldValue by remember(habit.id) { mutableStateOf(normalizeToBullets(initialText)) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text("${habit.emoji} ${habit.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = fieldValue,
            onValueChange = { new ->
                val updated = applyBulletRules(fieldValue, new)
                fieldValue = updated
                onTextChange(updated.text)
            },
            placeholder = { Text("$BULLET_PREFIX …") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

/** "Select Habits" — a plain checklist over [HabitNotesViewModel.eligibleHabits], emoji + name
 * only (no colour swatch, no streak/total/last-date, no display-value toggles — those belong to
 * Edit Habit, not here). Each checkbox commits immediately; there's no separate Save action. */
@Composable
private fun SelectHabitsDialog(
    habits: List<CustomHabit>,
    selectedIds: Set<Long>,
    onToggle: (habitId: Long, selected: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Select Habits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Choose which habits appear on this page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
                if (habits.isEmpty()) {
                    Text(
                        "No habits available yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    habits.forEach { habit ->
                        val checked = habit.id in selectedIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(habit.id, !checked) }
                                .padding(vertical = 4.dp),
                        ) {
                            // The app's one tick (the neon ✓), as everywhere else.
                            NeonTick(done = checked, box = 36.dp, onClick = { onToggle(habit.id, !checked) })
                            Text("${habit.emoji} ${habit.name}", modifier = Modifier.padding(start = 2.dp))
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
            }
        }
    }
}

/** Ensures every non-blank line starts with the bullet marker — applied once when a habit's saved
 * text is first loaded into the editor, so existing plain-paragraph notes from before this layout
 * (or a blank note, which gets a single empty bullet to start typing into) still display bulleted.
 * Cursor starts at the very end either way: for a fresh blank note that's right after the bullet
 * marker it just got (since the marker is the whole text), and for an existing note it's ready to
 * keep adding without needing to navigate there first. */
private fun normalizeToBullets(text: String): TextFieldValue {
    val normalized = if (text.isBlank()) {
        BULLET_PREFIX
    } else {
        text.lines().joinToString("\n") { line -> if (line.isBlank() || line.startsWith(BULLET_PREFIX)) line else "$BULLET_PREFIX$line" }
    }
    return TextFieldValue(normalized, selection = TextRange(normalized.length))
}

/**
 * The bullet editor's whole behaviour lives here, gated on exactly one character having been
 * inserted (a plain keystroke) — paste, backspace and selection-delete all have a length delta
 * other than +1 and pass straight through untouched, which is what keeps normal editing/deleting/
 * reordering completely ordinary. For that one keystroke:
 * - Enter on a line with real content: starts a new bullet right after it, cursor placed right
 *   after that new marker so typing continues immediately (see [findLineStart]).
 * - Enter on an already-empty bullet ("• " with nothing typed after it): removes that empty
 *   bullet's marker instead of adding yet another one — pressing Enter twice ends the list rather
 *   than piling up blank bullets.
 * - The first letter typed right after a bullet marker: capitalised automatically. Only fires
 *   when the insertion point is immediately after "• " — never mid-sentence, since any other
 *   position fails that check and falls through unchanged.
 */
private fun applyBulletRules(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val oldText = old.text
    val newText = new.text
    if (newText.length != oldText.length + 1) return new

    var i = 0
    while (i < oldText.length && oldText[i] == newText[i]) i++
    val insertedChar = newText[i]

    return when {
        insertedChar == '\n' -> {
            val lineStart = findLineStart(newText, i)
            val lineBeforeEnter = newText.substring(lineStart, i)
            if (lineBeforeEnter == BULLET_PREFIX) {
                val transformed = newText.substring(0, lineStart) + newText.substring(i + 1)
                TextFieldValue(transformed, selection = TextRange(lineStart))
            } else {
                val transformed = newText.substring(0, i + 1) + BULLET_PREFIX + newText.substring(i + 1)
                TextFieldValue(transformed, selection = TextRange(i + 1 + BULLET_PREFIX.length))
            }
        }
        insertedChar.isLowerCase() && newText.substring(findLineStart(newText, i), i) == BULLET_PREFIX -> {
            val transformed = newText.substring(0, i) + insertedChar.uppercaseChar() + newText.substring(i + 1)
            TextFieldValue(transformed, selection = TextRange(i + 1))
        }
        else -> new
    }
}

private fun findLineStart(text: String, fromIndex: Int): Int = text.lastIndexOf('\n', fromIndex - 1) + 1
