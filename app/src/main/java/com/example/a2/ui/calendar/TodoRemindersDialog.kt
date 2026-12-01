package com.example.a2.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.a2.data.CalendarExtras
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import com.example.a2.ui.theme.refId

/** The most days ahead a repeating thing can be set to show before it is due (past it, "always": see [ALWAYS_LEAD_DAYS]). */
const val MAX_REMINDER_DAYS = 30

/**
 * The To do box's pencil (DevId 0.14.10, 2026-12-01): for each thing that comes round again, does it keep reminding and from how many days before it is due — "−" and "+" change the days, **∞** keeps it in the list all the
 * time (dim until a week before it is due, then brighter). It is the same window the task's or event's own form has ("Show on the list X days before"), kept with the task or event. [onSetDays] saves a change.
 */
@Composable
fun TodoRemindersDialog(items: List<UpcomingItem>, extras: CalendarExtras, onSetDays: (UpcomingItem, Int) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(16.dp).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DevId("0.14.10", "To do reminders")
                Text("Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "A thing that repeats stays out of the list until it is this many days from being due. ∞ keeps it in the list all the time, dim until a week before.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                if (items.isEmpty()) Text("Nothing repeats yet.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                items.forEachIndexed { index, item ->
                    val lead = leadDaysOf(item)
                    val always = lead >= ALWAYS_LEAD_DAYS
                    Row(modifier = Modifier.fillMaxWidth().refId("0.14.10.${index + 1}"), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            ((rowEmoji(item.title, extras) ?: "🔁") + "  " + item.title),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        SectionButton("−", modifier = Modifier.refId("0.14.10.${index + 1}.1"), onClick = { onSetDays(item, if (always) MAX_REMINDER_DAYS else (lead - 1).coerceAtLeast(0)) })
                        Text(
                            if (always) "always" else if (lead == 1) "1 day" else "$lead days",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(70.dp),
                        )
                        SectionButton("+", modifier = Modifier.refId("0.14.10.${index + 1}.2"), onClick = { if (!always) onSetDays(item, (lead + 1).coerceAtMost(MAX_REMINDER_DAYS)) })
                        SectionButton("∞", modifier = Modifier.padding(start = 6.dp).refId("0.14.10.${index + 1}.3"), onClick = { onSetDays(item, if (always) defaultLeadDays(item.title) else ALWAYS_LEAD_DAYS) })
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).refId("0.14.10.100")) { Text("Close") }
            }
        }
    }
}
