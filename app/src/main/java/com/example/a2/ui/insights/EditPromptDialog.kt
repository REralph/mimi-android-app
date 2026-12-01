package com.example.a2.ui.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface

/**
 * A small overlay (not a page — see the Menu's Copy Prompt section, which expands inline rather
 * than navigating anywhere) for editing exactly what the AI should analyse. Saves as you type,
 * same immediate-save convention as everything else in the habit/prompt UI.
 */
@Composable
fun EditPromptDialog(value: String, onValueChange: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(16.dp), alpha = 0.92f) {
            Column(modifier = Modifier.padding(16.dp)) {
                DevId("0.11", "Edit Prompt")
                Text("Edit Prompt", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "This is exactly what I want the AI to analyse.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 10,
                    placeholder = {
                        Text("e.g. Analyse how my habits and training are progressing this week. Tell me what is improving, what needs attention, and what I should do next.")
                    },
                )
                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    Column {
                        TextButton(onClick = onDismiss) { Text("Done") }
                    }
                }
            }
        }
    }
}
