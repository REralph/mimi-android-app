package com.example.a2.ui.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader

/** The recurring "Daily Morning Mobility" checklist — defined once (see
 * GymRepository.seedDailyRoutineIfNeeded), logged per day rather than re-entered every day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyMobilityScreen(viewModel: DailyMobilityViewModel = viewModel(), onBack: () -> Unit) {
    val routines by viewModel.routines.collectAsState()
    val done by viewModel.doneToday.collectAsState()
    val routine = routines.firstOrNull()

    Scaffold(
        topBar = { GlassPageHeader(title = routine?.routine?.name ?: "Daily Mobility", onBack = onBack) },
    ) { padding ->
        if (routine == null) {
            Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No routine configured yet.", style = MaterialTheme.typography.bodyMedium)
            }
            return@Scaffold
        }

        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            DevId("1.14", "Daily Mobility", modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(routine.exercises, key = { it.id }) { exercise ->
                    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(exercise.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            }
                            Text(
                                exercise.prescription,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Column {
                Button(
                    onClick = viewModel::toggleDoneToday,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Text(if (done) "Done for today ✓" else "Mark done for today")
                }
            }
        }
    }
}
