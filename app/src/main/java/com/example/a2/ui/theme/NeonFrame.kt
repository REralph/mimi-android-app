package com.example.a2.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The red neon frame today's day wears on the Calendar — the same look as on the desktop app: a soft halo that spills a little outside the
// cell, and a thin crisp red tube along the edge with a paler line inside it.

/**
 * How bright the whole neon frame is, 0 (gone) to 1 (as first drawn): the desktop's strength. The glow and the tube are each drawn at full
 * strength into one layer and the layer is shown at this fraction, so everything is exactly this much as bright.
 */
const val NEON_BRIGHTNESS = 0.45f

/** The red of the neon tube: strong and a little pink, like a red neon sign. */
val NeonRed = Color(0xFFFF1F2E)

/** What a neon tube looks like at its hottest, in the middle of the line: a very pale pink. */
val NeonCore = Color(0xFFFFD2CC)

/** The halo behind a framed thing, spilling outside its edges as well as inside (so put it before any `clip`). With [enabled] false it does nothing. */
fun Modifier.neonGlow(corner: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else drawBehind {
    val radius = corner.toPx()
    val reach = 40.dp.toPx() // how far outside the edges the glow can spill: the layer must be big enough to hold it
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val layer = native.saveLayerAlpha(-reach, -reach, size.width + reach, size.height + reach, (NEON_BRIGHTNESS * 255).toInt())
        // (stroke width, blur spread, strength) of each layer: the wide one is the haze, the narrow one the bright rim.
        listOf(Triple(12.dp, 11.dp, 0.80f), Triple(6.dp, 4.dp, 0.95f)).forEach { (width, spread, strength) ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = width.toPx()
                color = NeonRed.copy(alpha = strength).toArgb()
                maskFilter = BlurMaskFilter(spread.toPx(), BlurMaskFilter.Blur.NORMAL)
            }
            native.drawRoundRect(RectF(0f, 0f, size.width, size.height), radius, radius, paint)
        }
        native.restoreToCount(layer)
    }
}

/** The tube: a thin crisp red line along the edge with a paler, hotter line inside it, drawn over the content (inside the `clip`). With [enabled] false it does nothing. */
fun Modifier.neonLine(corner: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else drawWithContent {
    drawContent()
    val radius = corner.toPx()
    val outer = 3.dp.toPx()
    val inner = 1.4.dp.toPx()
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val layer = native.saveLayerAlpha(0f, 0f, size.width, size.height, (NEON_BRIGHTNESS * 255).toInt())
        drawRoundRect(
            NeonRed, topLeft = Offset(outer / 2, outer / 2), size = Size(size.width - outer, size.height - outer),
            cornerRadius = CornerRadius(radius - outer / 2), style = Stroke(outer),
        )
        drawRoundRect(
            NeonCore, topLeft = Offset(outer / 2, outer / 2), size = Size(size.width - outer, size.height - outer),
            cornerRadius = CornerRadius(radius - outer / 2), style = Stroke(inner),
        )
        native.restoreToCount(layer)
    }
}

// (Today's WHITE frame, for a day that has a habit colour, is plain Compose drawing in HabitNeon.kt: todayWhiteGlow and todayWhiteTube.)
