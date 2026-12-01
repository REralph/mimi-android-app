package com.example.a2.ui.dreams

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.Dream
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Dreams' own Home page — independent third bottom-nav section, structurally mirroring Gym Home's
 * shell (title row + FAB in a Scaffold, no drawer since Dreams has nothing to put in one). The
 * date selector is an optional filter, not a required one: unset shows the full newest-first
 * timeline (see [DreamViewModel.selectedDate]); picking a date narrows it, and the small close
 * icon clears it back to the full list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DreamsHomeScreen(
    viewModel: DreamViewModel = viewModel(),
    onRecordDream: (dreamId: Long, defaultDateEpochDay: Long) -> Unit = { _, _ -> },
) {
    val allDreams by viewModel.allDreams.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()

    var showDatePicker by remember { mutableStateOf(false) }
    var detailsDream by remember { mutableStateOf<Dream?>(null) }

    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    val shownDreams = remember(allDreams, selectedDate) {
        val filterDate = selectedDate
        if (filterDate == null) allDreams else allDreams.filter { LocalDate.ofEpochDay(it.dateEpochDay) == filterDate }
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Dreams",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showDatePicker = true }) {
                    Text(selectedDate?.format(dateFmt) ?: "All dates")
                }
                if (selectedDate != null) {
                    IconButton(onClick = { viewModel.selectDate(null) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear date filter")
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { onRecordDream(0L, (selectedDate ?: LocalDate.now()).toEpochDay()) }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text("Add Dream")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            DevId("2.1", "Dreams Home", modifier = Modifier.padding(start = 16.dp, top = 4.dp))

            if (shownDreams.isEmpty()) {
                Text(
                    text = if (selectedDate != null) "No dreams recorded on this date." else "No dreams recorded yet — tap + Add Dream to log one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shownDreams, key = { it.id }) { dream ->
                        DreamEntryCard(dream = dream, dateFmt = dateFmt, onClick = { detailsDream = dream })
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (selectedDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.selectDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    detailsDream?.let { captured ->
        // Re-resolve against the live list so an edit made through Record Dream is reflected
        // immediately if the user reopens details without dismissing first.
        val current = allDreams.find { it.id == captured.id } ?: captured
        DreamDetailsDialog(
            dream = current,
            dateFmt = dateFmt,
            onDismiss = { detailsDream = null },
            onEdit = { onRecordDream(current.id, current.dateEpochDay); detailsDream = null },
            onDelete = { viewModel.delete(current); detailsDream = null },
        )
    }
}

@Composable
private fun DreamEntryCard(dream: Dream, dateFmt: DateTimeFormatter, onClick: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(
            text = LocalDate.ofEpochDay(dream.dateEpochDay).format(dateFmt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = dream.title.ifBlank { "Untitled dream" },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 2.dp),
        )
        if (dream.description.isNotBlank()) {
            Text(
                text = dream.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
