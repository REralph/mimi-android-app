package com.example.a2.ui.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

// The 👾 on the phone's Habits section (2026-11-29; it was a button in the Calendar's top row, 0.1.8, which is retired): the emoji with the time left in small type beside it, at the right of the section's title.
// Pressing it shows and hides the countdown section. The day the countdown goes to also gets the 👾 on the month grid, in its corner, with a green neon ring round the cell. Plain Compose only (no Android
// classes), so the desktop project can compile and draw this file in its tests.

/** The purple of the glow behind the 👾 while the countdown is showing (2026-12-01: it was a green box with a green outline round the chip). */
val DayOffPurple = Color(0xFFB45CFF)

/** How far the purple glow behind the 👾 reaches, in dp (its middle is the emoji's). */
internal const val DAY_OFF_GLOW_REACH_DP = 22

/**
 * The chip (its words come from [com.example.a2.data.dayOffChipText]): the 👾 and the time left, in the countdown's green. [open] — the section it shows is down — gives the 👾 a soft purple glow behind it
 * (2026-12-01); there is no box or outline round the chip any more, shown or not.
 */
@Composable
fun DayOffChip(text: String, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    // The flying 👾 starts from here: the chip tells the page where it is.
    val flight = LocalDayOffFlight.current
    Row(
        modifier = modifier
            .onGloballyPositioned { flight?.chip = it.boundsInRoot() }
            // The glow, drawn before the clip so it can spill a little outside the chip: a purple that fades out from the middle of the 👾.
            .drawBehind {
                if (open) {
                    val centre = Offset(7.dp.toPx() + 8.dp.toPx(), size.height / 2f)
                    val reach = DAY_OFF_GLOW_REACH_DP.dp.toPx()
                    drawCircle(Brush.radialGradient(listOf(DayOffPurple.copy(alpha = 0.60f), DayOffPurple.copy(alpha = 0.26f), Color.Transparent), center = centre, radius = reach), reach, centre)
                }
            }
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button; contentDescription = "Countdown to my next days off: $text — press to " + if (open) "hide it" else "show it" }
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("👾", fontSize = 14.sp)
        Text(text, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = CountdownGreen, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
    }
}

/**
 * The 👾 in the corner of the day the countdown goes to: it flies there from its chip on the Habits section (see DayOffFlight.kt) and, when it lands, pops — a little big, settling on a spring — and stays.
 * While a flight is on its way it is hidden, so there is only ever one 👾.
 */
@Composable
fun DayOffMarker(modifier: Modifier = Modifier) {
    val flight = LocalDayOffFlight.current
    val hidden = flight?.flying == true
    val pop = remember { Animatable(1f) }
    LaunchedEffect(hidden) {
        if (!hidden) {
            pop.snapTo(1f)
            pop.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
        }
    }
    var mine by remember { mutableStateOf<Rect?>(null) }
    Text(
        "👾",
        fontSize = 12.sp,
        lineHeight = 14.sp,
        modifier = modifier
            .onGloballyPositioned { c ->
                mine = c.boundsInRoot()
                flight?.marker = mine
            }
            .graphicsLayer {
                val p = pop.value.coerceIn(0f, 1f)
                alpha = if (hidden) 0f else 1f - 0.6f * p
                val grow = 1f + 0.9f * p
                scaleX = grow
                scaleY = grow
            },
    )
    // A cell that stops being the day (or scrolls away) takes its place off the page's note, so the flight never aims at a cell that is gone.
    DisposableEffect(flight) { onDispose { if (flight != null && flight.marker == mine) flight.marker = null } }
}

/** The strokes of the green neon ring round the day the countdown goes to, widest and faintest first: (width in dp centred on the edge, strength). */
val DAY_OFF_GLOW_LAYERS: List<Pair<Float, Float>> = listOf(8f to 0.05f, 5.5f to 0.09f, 3.5f to 0.15f, 2.2f to 0.24f)

/** The ring itself: a thin bright line on the very edge of the cell. */
const val DAY_OFF_LINE_DP = 1.2f

/**
 * A green neon ring round a cell ([enabled] for the day the countdown goes to): a soft glow spilling a little outside it (put this before the cell's clip) and a thin bright line on its edge. Plain drawing,
 * so it looks the same on every phone. With [enabled] false it does nothing.
 */
fun Modifier.dayOffGlow(corner: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else drawBehind {
    val radius = CornerRadius(corner.toPx())
    for ((width, strength) in DAY_OFF_GLOW_LAYERS) {
        drawRoundRect(CountdownGreen.copy(alpha = strength), size = size, cornerRadius = radius, style = Stroke(width.dp.toPx()))
    }
    val line = DAY_OFF_LINE_DP.dp.toPx()
    drawRoundRect(CountdownGreen.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(line / 2f, line / 2f), size = androidx.compose.ui.geometry.Size(size.width - line, size.height - line), cornerRadius = CornerRadius((corner.toPx() - line / 2f).coerceAtLeast(0f)), style = Stroke(line))
}
