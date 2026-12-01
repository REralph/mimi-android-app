package com.example.a2.ui.voice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The Ask Mimi page: a microphone to talk to Mimi, what it heard, what it answered (with Undo when it ticked something), a box to type the same thing, and a few
// things to try. Only Compose and Material3 here (no Android classes, no app theme), so the desktop project can compile this very file and draw it at phone size.

/** What Mimi answered, as the page shows it. */
data class AskReplyUi(val headline: String, val lines: List<String> = emptyList(), val undoable: Boolean = false)

/** Everything the page shows. */
data class AskMimiUi(
    /** The microphone is open. */
    val listening: Boolean = false,
    /** Words heard so far, while still listening. */
    val partial: String = "",
    /** What was last asked (said or typed), or null before anything was. */
    val heard: String? = null,
    val reply: AskReplyUi? = null,
    /** A plain-words message about the microphone or the speech service, or null. */
    val status: String? = null,
    /** Whether answers are read out loud. */
    val speakOn: Boolean = true,
)

/** Things to try, as chips: pressing one asks it. */
val AskMimiSuggestions = listOf(
    "Skin care today",
    "Complete my skin care",
    "What vitamins are left?",
    "Complete morning vitamins",
    "Complete evening vitamins",
    "Am I working today?",
    "When are my days off?",
    "What's on today?",
)

/** The green of the microphone while it listens. */
val ListeningGreen = Color(0xFF4CAF50)

/**
 * The page. [onMic] opens the microphone (or closes it while listening), [onAsk] asks a typed sentence or a pressed suggestion, [onUndo] takes back what was ticked, and
 * [onToggleSpeak] turns the reading aloud on or off. [ref] gives each control its Reference-mode number (the phone app's, passed in): 0.32.1 the microphone, 0.32.2 the sound switch,
 * 0.32.3 Undo, 0.32.4 the typing box, 0.32.5 its Ask button, 0.32.6.n the n-th thing to try.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AskMimiContent(
    ui: AskMimiUi,
    onMic: () -> Unit,
    onAsk: (String) -> Unit,
    onUndo: () -> Unit,
    onToggleSpeak: () -> Unit,
    modifier: Modifier = Modifier,
    ref: (id: String) -> Modifier = { Modifier },
) {
    var typed by remember { mutableStateOf("") }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AskCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MicButton(listening = ui.listening, onClick = onMic, modifier = ref("0.32.1"))
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (ui.listening) "Listening…" else "Ask Mimi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ui.listening) ListeningGreen else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        when {
                            ui.listening && ui.partial.isNotBlank() -> "“${ui.partial}”"
                            ui.listening -> "Say what you'd like…"
                            else -> "Tap the microphone and say it, or type it below."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleSpeak)
                        .then(ref("0.32.2"))
                        .semantics {
                            role = Role.Switch
                            contentDescription = if (ui.speakOn) "Reading answers aloud is on" else "Reading answers aloud is off"
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(if (ui.speakOn) "🔊" else "🔇", fontSize = 20.sp) }
            }
            ui.status?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 10.dp))
            }
        }

        ui.heard?.let { heard ->
            Text(
                "You asked: “$heard”",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        ui.reply?.let { reply ->
            AskCard {
                Text(reply.headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                reply.lines.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                }
                if (reply.undoable) {
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onUndo, modifier = ref("0.32.3")) { Text("↩  Undo") }
                    }
                }
            }
        }

        AskCard {
            Text("Type it instead", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    modifier = Modifier.weight(1f).then(ref("0.32.4")),
                    singleLine = true,
                    placeholder = { Text("Type a request", maxLines = 1) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (typed.isNotBlank()) { onAsk(typed); typed = "" } }),
                )
                TextButton(onClick = { if (typed.isNotBlank()) { onAsk(typed); typed = "" } }, enabled = typed.isNotBlank(), modifier = ref("0.32.5")) { Text("Ask") }
            }
        }

        AskCard {
            Text("Things to try", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AskMimiSuggestions.forEachIndexed { index, suggestion ->
                    AssistChip(onClick = { onAsk(suggestion) }, label = { Text(suggestion) }, modifier = ref("0.32.6.${index + 1}"))
                }
            }
        }

        Text(
            "Hands-free: say “Hey Google, open Ask Mimi” — Mimi opens already listening. Your voice is heard by Google's speech service; Mimi itself sends nothing anywhere.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** The small 🎙 button for the top-right of the Calendar page, beside the 👾: opens the Ask Mimi page. */
@Composable
fun AskMimiButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colour = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(colour.copy(alpha = 0.22f))
            .border(1.dp, colour, CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "Ask Mimi"
            },
        contentAlignment = Alignment.Center,
    ) { Text("🎙", fontSize = 18.sp) }
}

/** The round microphone: green with a ring while listening, otherwise plain. Pressing it starts or stops listening. */
@Composable
private fun MicButton(listening: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colour = if (listening) ListeningGreen else MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(colour.copy(alpha = if (listening) 0.35f else 0.22f))
            .border(if (listening) 3.dp else 1.5.dp, colour, CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (listening) "Stop listening" else "Talk to Mimi"
            },
        contentAlignment = Alignment.Center,
    ) { Text("🎙", fontSize = 28.sp) }
}

/** A rounded, slightly see-through card with a thin edge, like the app's glass cards but made from Material3 alone (so this file stays portable). */
@Composable
private fun AskCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        // Said outright: a see-through colour isn't one of the theme's, so Material can't work out which text colour goes on it and would leave black.
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}
