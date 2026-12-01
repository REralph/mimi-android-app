package com.example.a2.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Two bits of neon the Calendar page is drawn with (2026-11-27), both the desktop app's looks brought to the phone and both plain Compose drawing (no Android classes, no blur filter), so they look the same on
// every phone and the desktop project can draw them in its tests:
//  - the habit lines of a day's cell: two thin vertical tubes INSIDE the cell, one near its left edge and one near its right, in the colour of the habit(s) done that day (the dots this replaces sat in the corner);
//  - the white neon line between the sections of the page, the same soft snowy white as the line between months on the desktop.

/** How bright a habit's neon is on a day's cell: well below the red of today, so the colours read as a quiet glow. The whole of it — tube and haze — is drawn into one layer shown at this strength. */
const val HABIT_NEON_BRIGHTNESS = 0.5f

/** The most habit colours a cell's lines share between them (a seventh would be too crowded to tell apart). */
const val HABIT_NEON_MAX = 6

/**
 * The hot core down the middle of each habit line (2026-11-28: "a thin line, ever so thin, in the middle of the neon, where the light is really bright, and around it the faded neon colour"): a hairline this thin, in dp,
 * drawn at FULL strength over the faded line (the line and its haze stay at [HABIT_NEON_BRIGHTNESS]) — like the white-hot centre of a real neon tube. The same numbers as the desktop's.
 */
const val HABIT_CORE_DP = 0.8f

/** How far the core's colour is brightened toward white (0 = the habit's own colour, 1 = pure white): bright, but still a hint of the habit's colour. */
const val HABIT_CORE_WHITENESS = 0.6f

/** The core's colours along the line: [habitLineStops] with each colour brightened toward white by [HABIT_CORE_WHITENESS], so the core follows the shares the line gives each habit. */
fun habitCoreStops(colors: List<Color>): List<Pair<Float, Color>> =
    habitLineStops(colors).map { (position, color) -> position to lerp(color, Color.White, HABIT_CORE_WHITENESS) }

/**
 * How the colours of the habits done on a day are laid along a line: top to bottom, each colour gets the same share of the line, as (position 0..1, colour) stops for a gradient. Each colour holds its own share
 * and only blends into the next over a short stretch where they meet (15% of a share on each side), so one habit is a plain line in its colour and several are bands of equal length, never one colour crowding the
 * others out. A repeated colour is a share of its own. At most [HABIT_NEON_MAX] are laid out. The same numbers as the desktop's.
 */
fun habitLineStops(colors: List<Color>): List<Pair<Float, Color>> {
    val shown = colors.take(HABIT_NEON_MAX)
    if (shown.isEmpty()) return emptyList()
    val n = shown.size
    val blend = 0.15f / n // half of the stretch where two neighbours blend: 15% of one share
    return shown.flatMapIndexed { i, color ->
        val start = if (i == 0) 0f else i.toFloat() / n + blend
        val end = if (i == n - 1) 1f else (i + 1).toFloat() / n - blend
        listOf(start to color, end to color)
    }
}

/**
 * A day's habits as neon: two thin vertical tubes inside the cell, [edge] from its left and right edges (plus [inset], to keep clear of another line there — today's frame), from just below the rounded top corner to
 * just above the bottom one, in the colour of the habit(s) done that day — a green habit, green lines. With several habits each line is shared out equally between their colours, top to bottom (see [habitLineStops]).
 * A crisp tube with a soft haze round it, all shown at [HABIT_NEON_BRIGHTNESS] (times [fade]). Drawn over the content, inside the cell's clip. With no [colors] it does nothing.
 */
fun Modifier.habitNeon(colors: List<Color>, corner: Dp, inset: Dp = 0.dp, edge: Dp = 3.dp, fade: Float = 1f): Modifier = if (colors.isEmpty()) this else drawWithContent {
    drawContent()
    val stops = habitLineStops(colors).toTypedArray()
    val x0 = (inset + edge).toPx()
    val top = corner.toPx() * 0.9f
    val bottom = size.height - top
    if (bottom - top < 10.dp.toPx() || size.width < 2 * x0 + 12.dp.toPx()) return@drawWithContent
    // Everything goes into one layer shown at the neon's brightness, so the haze and the tube add up inside it and the whole is exactly that bright.
    drawIntoCanvas { it.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = HABIT_NEON_BRIGHTNESS * fade }) }
    for (x in listOf(x0, size.width - x0)) {
        val brush = Brush.verticalGradient(*stops, startY = top, endY = bottom)
        // The haze: wide, faint strokes under narrow, brighter ones, so the light falls away smoothly on both sides of the tube.
        for ((width, strength) in listOf(7.dp to 0.12f, 4.5.dp to 0.2f, 3.dp to 0.34f)) {
            drawLine(brush, Offset(x, top), Offset(x, bottom), strokeWidth = width.toPx(), cap = StrokeCap.Round, alpha = strength)
        }
        // The tube itself: thin and crisp, one gradient down the whole line.
        drawLine(brush, Offset(x, top), Offset(x, bottom), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    }
    drawIntoCanvas { it.restore() }
    // The hot core: a hairline down the middle of each line, at full strength (outside the dimmed layer above), in the habit colours brightened toward white — it is what makes the line look lit from inside.
    val coreStops = habitCoreStops(colors).toTypedArray()
    val core = maxOf(HABIT_CORE_DP.dp.toPx(), 1f)
    for (x in listOf(x0, size.width - x0)) {
        drawLine(Brush.verticalGradient(*coreStops, startY = top, endY = bottom), Offset(x, top), Offset(x, bottom), strokeWidth = core, cap = StrokeCap.Round, alpha = fade)
    }
}

// ---- today's frame when the day has a habit colour ----

/** The white of today's frame: the same pale, cold white as the glow round the boxes, a little bluer than the pure white of its hot core. */
val TodayWhite = Color(0xFFEAF0FF)

/** How thick the white line round today's cell is, in dp: a THIN line going round the edge of the border (2026-11-28; the desktop's is the same 1.8 dp) — it was 4.5 dp a day earlier — and how thick its hot core is. */
const val TODAY_WHITE_TUBE_DP = 1.8f
const val TODAY_WHITE_CORE_DP = 0.85f

/** How strong the tube is, and how strong its soft glow is (the glow is a few faint strokes, widest first: (width in dp centred on the edge, strength)). */
const val TODAY_WHITE_TUBE_ALPHA = 0.62f
const val TODAY_WHITE_GLOW_BRIGHTNESS = 0.65f

/** Today's cell is always this much bigger than the others on the phone too (4%): "it should already be slightly bigger" (2026-11-28). */
const val TODAY_REST_SCALE = 1.04f
val TODAY_WHITE_GLOW_LAYERS: List<Pair<Float, Float>> = listOf(10f to 0.03f, 7.5f to 0.045f, 5.5f to 0.07f, 4f to 0.10f, 2.8f to 0.15f)

/**
 * The soft glow round today's cell when the day has a habit colour: white strokes centred on the cell's edge, wide and faint to narrow and brighter, so the light falls away smoothly on both sides of the line. Put it before
 * the cell's `clip`, so the part outside the edge shows. With [enabled] false it does nothing. (The desktop's is a blurred stroke; this is plain drawing, so it looks the same on every phone.)
 */
fun Modifier.todayWhiteGlow(corner: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else drawBehind {
    val radius = corner.toPx()
    for ((width, strength) in TODAY_WHITE_GLOW_LAYERS) {
        drawRoundRect(TodayWhite.copy(alpha = strength * TODAY_WHITE_GLOW_BRIGHTNESS), topLeft = Offset.Zero, size = size, cornerRadius = CornerRadius(radius), style = Stroke(width.dp.toPx()))
    }
}

/**
 * The white line itself, going round the very edge of today's cell when the day has a habit colour: [TODAY_WHITE_TUBE_DP] thick, with a brighter, thinner core. Drawn over the content, inside the cell's `clip`. With [enabled]
 * false it does nothing.
 */
fun Modifier.todayWhiteTube(corner: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else drawWithContent {
    drawContent()
    val tube = TODAY_WHITE_TUBE_DP.dp.toPx()
    val radius = (corner.toPx() - tube / 2f).coerceAtLeast(0f)
    drawRoundRect(TodayWhite.copy(alpha = TODAY_WHITE_TUBE_ALPHA), topLeft = Offset(tube / 2f, tube / 2f), size = Size(size.width - tube, size.height - tube), cornerRadius = CornerRadius(radius), style = Stroke(tube))
    drawRoundRect(Color.White.copy(alpha = TODAY_WHITE_TUBE_ALPHA), topLeft = Offset(tube / 2f, tube / 2f), size = Size(size.width - tube, size.height - tube), cornerRadius = CornerRadius(radius), style = Stroke(TODAY_WHITE_CORE_DP.dp.toPx()))
}

/** Makes today's cell [TODAY_REST_SCALE] bigger (drawn bigger only: nothing else on the page moves). With [enabled] false it does nothing. Put it before [selectedDay] so a risen today is both. */
fun Modifier.todayRestSize(enabled: Boolean = true): Modifier = if (!enabled) this else graphicsLayer {
    scaleX = TODAY_REST_SCALE
    scaleY = TODAY_REST_SCALE
}

/** The colour of the line between the sections: a white neon, the pale cold white of the glow round the boxes (the desktop's line between months is the same). */
val NeonLineWhite = Color(0xFFE4EEFF)

/** How bright the whole faded line is — half, as on the desktop. */
const val NEON_DIVIDER_STRENGTH = 0.5f

/** The strengths of the strokes a neon line is built from, widest and faintest first: (width in dp, how strong it is at full brightness). The last is the crisp rim. */
val NEON_DIVIDER_LAYERS: List<Pair<Float, Float>> = listOf(7f to 0.10f, 4.5f to 0.18f, 3f to 0.30f, 1.6f to 1f)

/** How tall the space the line is drawn in is, in dp: the line itself with its haze above and below (the sections it separates sit directly against this, with no gap of their own). */
const val NEON_DIVIDER_HEIGHT_DP = 9

/** The same line standing upright, between two things side by side (the Tasks and the Skin care halves of one row): it takes [NEON_DIVIDER_HEIGHT_DP] of width and the height it is given. */
@Composable
fun NeonVerticalDivider(modifier: Modifier = Modifier, color: Color = NeonLineWhite) {
    Box(modifier.width(NEON_DIVIDER_HEIGHT_DP.dp).fillMaxHeight()) {
        Canvas(Modifier.width(NEON_DIVIDER_HEIGHT_DP.dp).fillMaxHeight()) {
            val x = size.width / 2f
            val fade = Brush.verticalGradient(0f to Color.Transparent, 0.1f to color, 0.9f to color, 1f to Color.Transparent)
            drawIntoCanvas { it.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = NEON_DIVIDER_STRENGTH }) }
            for ((width, strength) in NEON_DIVIDER_LAYERS) {
                drawLine(fade, Offset(x, 0f), Offset(x, size.height), strokeWidth = width.dp.toPx(), alpha = strength)
            }
            drawIntoCanvas { it.restore() }
        }
    }
}

/**
 * One line of white neon, edge to edge, to cut between two sections of the page in place of a gap: a thin bright rim with a soft haze above and below it, fading out towards both ends. It takes the whole
 * width it is given and [NEON_DIVIDER_HEIGHT_DP] of height.
 */
@Composable
fun NeonDivider(modifier: Modifier = Modifier, color: Color = NeonLineWhite) {
    Box(modifier.fillMaxWidth().height(NEON_DIVIDER_HEIGHT_DP.dp)) {
        Canvas(Modifier.fillMaxWidth().height(NEON_DIVIDER_HEIGHT_DP.dp)) {
            val y = size.height / 2f
            val fade = Brush.horizontalGradient(
                0f to Color.Transparent,
                0.07f to color,
                0.93f to color,
                1f to Color.Transparent,
            )
            drawIntoCanvas { it.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = NEON_DIVIDER_STRENGTH }) }
            for ((width, strength) in NEON_DIVIDER_LAYERS) {
                drawLine(fade, Offset(0f, y), Offset(size.width, y), strokeWidth = width.dp.toPx(), alpha = strength)
            }
            drawIntoCanvas { it.restore() }
        }
    }
}
