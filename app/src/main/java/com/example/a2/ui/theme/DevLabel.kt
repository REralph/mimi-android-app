package com.example.a2.ui.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.a2.data.DeveloperSettingsRepository

/**
 * Measures its content normally but reports zero height to whoever is laying it out — the label
 * still renders at full size and draws on top (see the [zIndex]), it just never pushes sibling
 * content down or grows the parent. Applied outermost (before a call site's own `modifier`, see
 * [DevId]) so it wins regardless of what padding that modifier adds. The small upward lift keeps
 * the label from sitting exactly on top of the very first pixel row of whatever follows.
 */
private fun Modifier.floatingOverlay(): Modifier = this
    .zIndex(10f)
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val liftPx = 2.dp.roundToPx()
        layout(placeable.width, 0) {
            placeable.place(0, -liftPx)
        }
    }

/**
 * A numbered reference label floating above one major page, pop-up, sliding panel, or section
 * when Developer Mode is on — e.g. `DevId("0.4", "Log Habit")` renders "0.4 — LOG HABIT" in red.
 * [id] groups by area (`0.x` Calendar, `1.x` Gym) so a location can be referenced precisely later
 * ("change 0.4") without needing the full name. One [DevId] per component, not per button —
 * deliberately coarser than a full interaction-by-interaction label set. Renders nothing at all
 * when Developer Mode is off — a true no-op, not an invisible placeholder — and floats over its
 * component via [floatingOverlay] rather than taking its own row, so toggling Developer Mode never
 * reflows, resizes, or shifts anything else on screen. Red is the only thing distinguishing it from
 * normal text — deliberately no background/box/extra padding, per an explicit "don't redesign or
 * reposition, just recolor" instruction.
 */
@Composable
fun DevId(id: String, name: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val enabled by DeveloperSettingsRepository.getInstance(context).developerModeEnabled.collectAsState()
    if (!enabled) return

    Text(
        text = "$id — ${name.uppercase()}",
        style = MaterialTheme.typography.labelSmall,
        fontSize = 8.sp,
        fontWeight = FontWeight.Medium,
        color = Color(0xFFFF3B30),
        modifier = Modifier.floatingOverlay().then(modifier).padding(top = 3.dp),
    )
}
