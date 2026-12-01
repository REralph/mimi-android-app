package com.example.a2.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.pow

// The soft snowy-white glow round every box — the look the desktop app (Mimi) has had since 2026-11-19, brought to the phone (2026-11-26). It is drawn OUTSIDE the box only, behind it, as a stack of
// thin rounded outlines that fade out with distance, so it is plain Compose drawing (it looks the same on every phone, and the tests can draw it on the PC) rather than a blur filter.

/** How bright the glow is, 0 (gone) to 1: a quarter, the same as on the desktop. */
const val WHITE_GLOW_BRIGHTNESS = 0.25f

/** The snowy white of the glow: very pale, with a hint of cold blue (the same as on the desktop). */
val SnowWhite = Color(0xFFE4EEFF)

/** How far outside the edge the glow reaches, in dp. */
const val WHITE_GLOW_REACH_DP = 32

/**
 * How strong the glow is on each 1 dp ring going outward from the edge, for the full-strength glow of a quarter brightness divided by that quarter: measured off the desktop's own glow (a blur) so the two
 * agree — nearly flat for the first few dp, then fading away slowly. Past the table it keeps fading by a tenth every dp.
 */
private val GLOW_PROFILE = floatArrayOf(0.596f, 0.596f, 0.580f, 0.549f, 0.518f, 0.471f, 0.408f, 0.376f, 0.329f, 0.298f, 0.251f, 0.220f, 0.204f, 0.173f, 0.157f, 0.141f, 0.125f, 0.110f)

/** How strong the glow is [distanceDp] outside the edge for a glow of [brightness]: strongest at the edge, fading away smoothly, nothing beyond [WHITE_GLOW_REACH_DP]. */
fun whiteGlowAlpha(distanceDp: Float, brightness: Float = WHITE_GLOW_BRIGHTNESS): Float {
    if (distanceDp < 0f || distanceDp > WHITE_GLOW_REACH_DP) return 0f
    val k = distanceDp.toInt().coerceAtLeast(0)
    val profile = if (k < GLOW_PROFILE.size) GLOW_PROFILE[k] else GLOW_PROFILE.last() * 0.9f.pow(k - GLOW_PROFILE.size + 1)
    return (brightness * profile).coerceIn(0f, 1f)
}

/**
 * A soft snowy-white halo round a box of [shape], on the OUTSIDE only (nothing is drawn where the box itself is, so it looks exactly as it did and there is only a halo). Drawn behind whatever follows it
 * in the modifier chain. With [brightness] 0 it does nothing; a shape that is neither a rectangle nor a rounded one gets no glow.
 */
fun Modifier.whiteGlow(shape: Shape, brightness: Float = WHITE_GLOW_BRIGHTNESS): Modifier = if (brightness <= 0f) this else drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    if (outline is Outline.Generic) return@drawBehind
    val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
    val ring = 1.15.dp.toPx() // a little over the 1 dp step, so the rings overlap rather than leave gaps
    for (step in 0 until WHITE_GLOW_REACH_DP) {
        val distance = (step + 0.5f)
        val d = distance.dp.toPx()
        drawRoundRect(
            color = SnowWhite.copy(alpha = whiteGlowAlpha(distance, brightness)),
            topLeft = Offset(-d, -d),
            size = Size(size.width + 2 * d, size.height + 2 * d),
            cornerRadius = CornerRadius(radius + d),
            style = Stroke(width = ring),
        )
    }
}
