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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.a2.data.ProgrammeWithDays
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader

/** Serves both "Select Programme" and "Edit Programme" from the Gym menu — each row lets you
 * activate it (the main tap target) or open its editor (pencil icon), so there's one list rather
 * than two near-identical screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymProgrammeListScreen(
    viewModel: GymProgrammeListViewModel = viewModel(),
    onBack: () -> Unit,
    onEditProgramme: (Long) -> Unit,
    onCreateProgramme: () -> Unit,
) {
    val programmes by viewModel.programmes.collectAsState()

    Scaffold(
        topBar = { GlassPageHeader(title = "Programmes", onBack = onBack) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(onClick = onCreateProgramme) {
                    Icon(Icons.Filled.Add, contentDescription = "Create programme")
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
        DevId("1.2", "Programme", modifier = Modifier.padding(start = 16.dp, top = 4.dp))
        if (programmes.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No programmes yet — tap + to create one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(programmes, key = { it.programme.id }) { item ->
                    ProgrammeRow(
                        item = item,
                        onActivate = { viewModel.activate(item.programme.id) },
                        onEdit = { onEditProgramme(item.programme.id) },
                        onDelete = { viewModel.delete(item.programme) },
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ProgrammeRow(item: ProgrammeWithDays, onActivate: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.programme.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (item.days.isEmpty()) "No days configured" else item.days.sortedBy { it.orderIndex }.joinToString(" → ") { it.label },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                }
            }
            if (item.programme.isActive) {
                Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text("Active programme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            } else {
                Column {
                    OutlinedButton(onClick = onActivate, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Select")
                    }
                }
            }
        }
    }
}
