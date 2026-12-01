package com.example.a2.ui.dreams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.a2.data.Dream
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Full detail view for one dream — date, title, full description, then Edit/Delete. Delete is a
 * single tap with no extra confirmation step, matching this app's existing delete convention
 * (Edit Habit, Gym programme rows) rather than adding a new pattern just for Dreams. */
@Composable
fun DreamDetailsDialog(
    dream: Dream,
    dateFmt: DateTimeFormatter,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
            ) {
                DevId("2.3", "Dream Details")
                Text(
                    text = LocalDate.ofEpochDay(dream.dateEpochDay).format(dateFmt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = dream.title.ifBlank { "Untitled dream" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = dream.description.ifBlank { "No description." },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                    Row {
                        TextButton(onClick = onDismiss) { Text("Close") }
                        TextButton(onClick = onEdit) { Text("Edit") }
                    }
                }
            }
        }
    }
}
