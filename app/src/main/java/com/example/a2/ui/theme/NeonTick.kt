package com.example.a2.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The app's one tick (2026-11-26, the desktop's since 2026-11-21): a bare ✓ with no circle round it — dim white until it is ticked, then a neon green with a soft glow. Drawn as strokes, so it looks the same on
// every phone whatever fonts it has. The pressable area stays the size the round tick had.

/** The neon green of a ticked ✓ (the desktop's). */
val NeonGreen = Color(0xFF39FF14)

/** The soft green of a ✓ that is only presumed (counted as taken, but never ticked). */
val PresumedGreen = Color(0xFF6FCF97)

/**
 * The ✓: neon green with a glow when [done], a soft green one when [presumed], otherwise a dim white one. [small] draws it smaller (for the rows of nights already gone) without changing the pressable
 * [box], so the ticks of a list stay in a straight line.
 */
@Composable
fun NeonTick(
    done: Boolean,
    modifier: Modifier = Modifier,
    presumed: Boolean = false,
    small: Boolean = false,
    box: Dp = 30.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier.size(box).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NeonCheck(done = done, presumed = presumed, size = box * (if (small) 0.42f else 0.55f))
    }
}

/** How long the ✓ takes to draw itself when it is ticked (and to fade out when it is taken back), in milliseconds. */
const val TICK_ANIMATION_MS = 260

/**
 * The ✓ itself: a dim white one while it is not ticked (a soft green one if it is only presumed), and, once ticked, the neon green one with its glow — which DRAWS ITSELF in, stroke by stroke, over [TICK_ANIMATION_MS] ms when the
 * tick is made (and runs back out when it is taken back). A ✓ that is already ticked when it first appears is simply there. Drawn as strokes, so it looks the same on every phone whatever fonts it has.
 */
@Composable
fun NeonCheck(done: Boolean, presumed: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(if (done) 1f else 0f, tween(TICK_ANIMATION_MS, easing = FastOutSlowInEasing), label = "tick")
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Stroke widths are given for a 15 dp ✓ (the desktop's) and scale with the one drawn.
        val unit = (w / 15.dp.toPx())
        val check = Path().apply { moveTo(w * 0.05f, h * 0.55f); lineTo(w * 0.38f, h * 0.88f); lineTo(w * 0.95f, h * 0.15f) }
        fun line(path: Path, color: Color, width: Float) = drawPath(path, color, style = Stroke(width = width.dp.toPx() * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Underneath: what it is until it is ticked.
        if (progress < 1f) line(check, if (presumed) PresumedGreen.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.32f), 2f)
        if (progress > 0f) {
            val drawn = Path().also { target -> PathMeasure().also { it.setPath(check, false); it.getSegment(0f, it.length * progress, target, true) } }
            // The glow: wider and wider strokes, fainter and fainter, under the bright core.
            line(drawn, NeonGreen.copy(alpha = 0.10f), 8f)
            line(drawn, NeonGreen.copy(alpha = 0.18f), 5.5f)
            line(drawn, NeonGreen.copy(alpha = 0.32f), 3.8f)
            line(drawn, NeonGreen, 2.2f)
        }
    }
}
