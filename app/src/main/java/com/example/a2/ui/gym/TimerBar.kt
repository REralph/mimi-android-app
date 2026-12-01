package com.example.a2.ui.gym

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.a2.data.WorkoutEntry
import kotlinx.coroutines.delay

private val presets = listOf(60, 90, 120)

private fun parseDefaultSeconds(rest: String): Int {
    val lower = rest.lowercase()
    Regex("(\\d+(?:\\.\\d+)?)\\s*min").find(lower)?.let {
        return (it.groupValues[1].toDouble() * 60).toInt()
    }
    Regex("(\\d+)\\s*sec").find(lower)?.let {
        return it.groupValues[1].toInt()
    }
    return 90
}

@Composable
fun TimerBar(activeExercise: WorkoutEntry?) {
    val context = LocalContext.current
    var selectedDuration by remember { mutableIntStateOf(90) }
    var remainingSeconds by remember { mutableIntStateOf(90) }
    var isRunning by remember { mutableStateOf(false) }
    var customSeconds by remember { mutableStateOf("") }

    LaunchedEffect(activeExercise?.id) {
        isRunning = false
        val duration = activeExercise?.let { parseDefaultSeconds(it.rest) } ?: 90
        selectedDuration = duration
        remainingSeconds = duration
    }

    LaunchedEffect(isRunning, remainingSeconds) {
        if (isRunning && remainingSeconds > 0) {
            delay(1000)
            remainingSeconds -= 1
            if (remainingSeconds == 0) {
                isRunning = false
                vibrate(context)
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = activeExercise?.let { "Timer — ${it.name}" } ?: "Timer",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "%d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                presets.forEach { seconds ->
                    FilterChip(
                        selected = selectedDuration == seconds && customSeconds.isEmpty(),
                        onClick = {
                            selectedDuration = seconds
                            remainingSeconds = seconds
                            isRunning = false
                            customSeconds = ""
                        },
                        label = { Text("${seconds}s") },
                    )
                }
                TextField(
                    value = customSeconds,
                    onValueChange = { input ->
                        customSeconds = input.filter { it.isDigit() }
                        customSeconds.toIntOrNull()?.let {
                            selectedDuration = it
                            remainingSeconds = it
                            isRunning = false
                        }
                    },
                    label = { Text("Custom s") },
                    modifier = Modifier.width(90.dp),
                    singleLine = true,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { isRunning = !isRunning }, modifier = Modifier.weight(1f)) {
                    Text(if (isRunning) "Pause" else "Start")
                }
                OutlinedButton(
                    onClick = {
                        isRunning = false
                        remainingSeconds = selectedDuration
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Reset") }
            }
        }
    }
}

private fun vibrate(context: android.content.Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator?.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
