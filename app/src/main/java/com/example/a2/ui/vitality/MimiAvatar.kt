package com.example.a2.ui.vitality

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.a2.vitality.VitalityBand

// The companion on the Vitality card (2026-11-27): a person instead of an emoji — a young man with a swept-up quiff, short stubble and a medium-brown skin tone (the user asked for "more like a real person, like a version of
// me", in the style of a singer from a boy band, a little darker skinned; a photo or a face scan may come later, this is a drawing). He is drawn with plain Compose paths in a 100 x 100 box, so he looks the same on every
// phone and the desktop project can draw him in its tests. His face follows the mood the card gives him: a big grin when he is radiant, a smile, a straight face, tired eyes, a frown with a bead of sweat, a dizzy
// face when he is out cold, and closed eyes when he is asleep (nothing recorded yet). Everything is a pure function of the mood ([faceFor]), so it can be tested without drawing.

/** How the eyes are drawn. */
enum class EyeStyle { HAPPY, OPEN, HALF, TIRED, DIZZY, CLOSED }

/** How the brows sit: raised in an arch, level, with the outer ends drooping, or worried (the inner ends up). */
enum class BrowStyle { ARCHED, LEVEL, DROOP, WORRIED }

/** How the mouth is drawn. */
enum class MouthStyle { GRIN, SMILE, SLIGHT, FLAT, FROWN, OPEN, ASLEEP }

/** One face: eyes, brows, mouth and the little extras (bags under the eyes, a bead of sweat, blushing cheeks, the sleeping Zs). */
data class Face(val eyes: EyeStyle, val brows: BrowStyle, val mouth: MouthStyle, val bags: Boolean = false, val sweat: Boolean = false, val blush: Boolean = false, val zzz: Boolean = false)

/** The face for a mood: [band] null is asleep (nothing has been recorded yet). */
fun faceFor(band: VitalityBand?): Face = when (band) {
    VitalityBand.RADIANT -> Face(EyeStyle.HAPPY, BrowStyle.ARCHED, MouthStyle.GRIN, blush = true)
    VitalityBand.STRONG -> Face(EyeStyle.OPEN, BrowStyle.ARCHED, MouthStyle.SMILE)
    VitalityBand.STEADY -> Face(EyeStyle.OPEN, BrowStyle.LEVEL, MouthStyle.SLIGHT)
    VitalityBand.RUN_DOWN -> Face(EyeStyle.HALF, BrowStyle.DROOP, MouthStyle.FLAT)
    VitalityBand.DRAINED -> Face(EyeStyle.TIRED, BrowStyle.WORRIED, MouthStyle.FROWN, bags = true, sweat = true)
    VitalityBand.OUT_COLD -> Face(EyeStyle.DIZZY, BrowStyle.WORRIED, MouthStyle.OPEN, bags = true)
    null -> Face(EyeStyle.CLOSED, BrowStyle.LEVEL, MouthStyle.ASLEEP, zzz = true)
}

private val SkinLight = Color(0xFFBF8A62)
private val Skin = Color(0xFFA9744F)
private val SkinShade = Color(0xFF86573A)
private val Hair = Color(0xFF15110E)
private val HairShine = Color(0xFF3A3029)
private val Shirt = Color(0xFF3B4254)
private val ShirtDark = Color(0xFF2A2F3C)
private val EyeWhite = Color(0xFFF2EDE6)
private val Iris = Color(0xFF3A2416)
private val MouthDark = Color(0xFF4F2420)
private val Teeth = Color(0xFFF7F3EC)

/** The drawing's size in its own units: every coordinate below is out of 100. */
private const val UNITS = 100f

/**
 * The companion's picture: head and shoulders of the man described above, with the [face] of the mood. [blink] is asked while it is drawn (so a blink every few seconds redraws only the picture): true closes his eyes
 * for that moment. [size] is the side of the square it is drawn in.
 */
@Composable
fun MimiAvatar(face: Face, size: Dp, modifier: Modifier = Modifier, blink: () -> Boolean = { false }) {
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        withTransform({ scale(side / UNITS, side / UNITS, pivot = Offset.Zero) }) { drawMan(face, blink()) }
    }
}

private fun DrawScope.stroke(path: Path, color: Color, width: Float, alpha: Float = 1f) =
    drawPath(path, color.copy(alpha = alpha), style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun path(build: Path.() -> Unit): Path = Path().apply(build)

private fun DrawScope.drawMan(face: Face, blinking: Boolean) {
    // Shoulders and the shirt, with the V of the neck.
    drawPath(
        path {
            moveTo(6f, 101f)
            cubicTo(7f, 88f, 24f, 80f, 40f, 78.5f)
            lineTo(60f, 78.5f)
            cubicTo(76f, 80f, 93f, 88f, 94f, 101f)
            close()
        },
        Brush.verticalGradient(0f to Shirt, 1f to ShirtDark, startY = 78f, endY = 101f),
    )
    // The neck, in the shade of the chin.
    drawPath(path { moveTo(41f, 62f); lineTo(59f, 62f); lineTo(60f, 80f); quadraticTo(50f, 90f, 40f, 80f); close() }, SkinShade)
    drawPath(path { moveTo(42f, 78.5f); lineTo(50f, 90.5f); lineTo(58f, 78.5f) }, ShirtDark, style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // The ears.
    for (x in listOf(28.6f, 71.4f)) drawOval(SkinShade, Offset(x - 3.2f, 41.5f), Size(6.4f, 10.5f))

    // The head: an egg, lit from the top left.
    val head = path {
        moveTo(29f, 44f)
        cubicTo(29f, 24f, 40f, 18f, 50f, 18f)
        cubicTo(60f, 18f, 71f, 24f, 71f, 44f)
        cubicTo(71f, 60f, 62f, 72.5f, 50f, 72.5f)
        cubicTo(38f, 72.5f, 29f, 60f, 29f, 44f)
        close()
    }
    drawPath(head, Brush.radialGradient(listOf(SkinLight, Skin, SkinShade), center = Offset(44f, 38f), radius = 40f))

    // Blushing cheeks when he is radiant.
    if (face.blush) for (x in listOf(37f, 63f)) drawCircle(Color(0xFFD9805F).copy(alpha = 0.22f), radius = 4.6f, center = Offset(x, 58f))

    // Stubble: a shadow along the jaw and over the lip, with fine dots in it.
    val shadow = path {
        moveTo(29.6f, 49f)
        cubicTo(30f, 62f, 38f, 72f, 50f, 72.3f)
        cubicTo(62f, 72f, 70f, 62f, 70.4f, 49f)
        cubicTo(66f, 55.5f, 62f, 58.5f, 58f, 59.2f)
        cubicTo(55f, 58f, 45f, 58f, 42f, 59.2f)
        cubicTo(38f, 58.5f, 34f, 55.5f, 29.6f, 49f)
        close()
    }
    drawPath(shadow, Hair.copy(alpha = 0.26f))
    var seed = 7
    repeat(70) {
        seed = (seed * 1103515245 + 12345) and 0x7fffffff
        val x = 29f + 42f * ((seed shr 8) % 1000) / 1000f
        seed = (seed * 1103515245 + 12345) and 0x7fffffff
        val y = 52f + 21f * ((seed shr 8) % 1000) / 1000f
        val inJaw = ((x - 50f) / 21f).let { it * it } + ((y - 56f) / 17f).let { it * it } < 1f && y > 58.5f
        val inMouth = x in 41.5f..58.5f && y in 60.5f..68f
        if (inJaw && !inMouth) drawCircle(Hair.copy(alpha = 0.55f), radius = 0.42f, center = Offset(x, y))
    }

    // The hair: a short cap with faded sides, and a quiff swept up and forward.
    drawPath(
        path {
            moveTo(28.4f, 47f)
            cubicTo(25f, 30f, 33f, 16f, 50f, 15f)
            cubicTo(67f, 16f, 75f, 30f, 71.6f, 47f)
            lineTo(70.5f, 42f)
            cubicTo(68f, 33f, 59f, 29.5f, 50f, 29.5f)
            cubicTo(41f, 29.5f, 32f, 33f, 29.5f, 42f)
            close()
        },
        Hair,
    )
    drawPath(
        path {
            moveTo(29.5f, 32f)
            cubicTo(28f, 17f, 44f, 3f, 59f, 5f)
            cubicTo(73f, 7f, 77f, 19f, 72f, 31f)
            cubicTo(67f, 22f, 57f, 18f, 47f, 20f)
            cubicTo(40f, 21.5f, 33f, 25f, 29.5f, 32f)
            close()
        },
        Hair,
    )
    // The shine on the quiff.
    stroke(path { moveTo(40f, 17f); quadraticTo(52f, 7f, 66f, 10.5f) }, HairShine, 1.5f)
    stroke(path { moveTo(36f, 22f); quadraticTo(48f, 12.5f, 69f, 17f) }, HairShine, 1.1f, 0.8f)
    // Sideburns.
    for (x in listOf(30f, 70f)) stroke(path { moveTo(x, 41f); lineTo(if (x < 50f) x + 0.8f else x - 0.8f, 52f) }, Hair, 2.4f)

    // Brows.
    val (browLeft, browRight) = browPaths(face.brows)
    stroke(browLeft, Hair, 2.7f)
    stroke(browRight, Hair, 2.7f)

    // Eyes.
    for ((i, x) in listOf(40.5f, 59.5f).withIndex()) drawEye(face.eyes, blinking, x, 48f, left = i == 0)
    if (face.bags) for (x in listOf(40.5f, 59.5f)) stroke(path { moveTo(x - 4.2f, 52.4f); quadraticTo(x, 54.6f, x + 4.2f, 52.4f) }, SkinShade, 1.3f, 0.7f)

    // The nose.
    stroke(path { moveTo(49.8f, 49f); lineTo(48.4f, 56.2f); quadraticTo(50f, 58f, 52.6f, 56.4f) }, SkinShade, 1.3f, 0.85f)
    for (x in listOf(48.2f, 52.2f)) drawCircle(SkinShade.copy(alpha = 0.55f), radius = 0.7f, center = Offset(x, 57.3f))

    // The mouth.
    drawMouth(face.mouth)

    // A bead of sweat when he is drained; the sleeping Zs when he is asleep.
    if (face.sweat) drawPath(path { moveTo(73f, 33f); quadraticTo(76.5f, 38.5f, 73f, 41f); quadraticTo(69.5f, 38.5f, 73f, 33f); close() }, Color(0xFF9FD3FF).copy(alpha = 0.85f))
    if (face.zzz) {
        stroke(path { moveTo(71f, 20f); lineTo(77f, 20f); lineTo(71f, 27f); lineTo(77f, 27f) }, Color.White, 1.5f, 0.85f)
        stroke(path { moveTo(79f, 9f); lineTo(84f, 9f); lineTo(79f, 15f); lineTo(84f, 15f) }, Color.White, 1.2f, 0.65f)
    }
}

/** The two brow strokes for [style]: (left, right). */
private fun browPaths(style: BrowStyle): Pair<Path, Path> = when (style) {
    BrowStyle.ARCHED -> path { moveTo(34.5f, 42.4f); quadraticTo(40.5f, 37.4f, 46.5f, 40.6f) } to path { moveTo(53.5f, 40.6f); quadraticTo(59.5f, 37.4f, 65.5f, 42.4f) }
    BrowStyle.LEVEL -> path { moveTo(34.5f, 41.2f); quadraticTo(40.5f, 39.8f, 46.5f, 40.8f) } to path { moveTo(53.5f, 40.8f); quadraticTo(59.5f, 39.8f, 65.5f, 41.2f) }
    BrowStyle.DROOP -> path { moveTo(34.5f, 42.8f); quadraticTo(40.5f, 40.2f, 46.5f, 40.8f) } to path { moveTo(53.5f, 40.8f); quadraticTo(59.5f, 40.2f, 65.5f, 42.8f) }
    BrowStyle.WORRIED -> path { moveTo(34.5f, 43.2f); quadraticTo(40.5f, 41.4f, 46.5f, 39.2f) } to path { moveTo(53.5f, 39.2f); quadraticTo(59.5f, 41.4f, 65.5f, 43.2f) }
}

private fun DrawScope.drawEye(style: EyeStyle, blinking: Boolean, x: Float, y: Float, left: Boolean) {
    val closed = blinking && (style == EyeStyle.OPEN || style == EyeStyle.HALF || style == EyeStyle.TIRED)
    when {
        style == EyeStyle.CLOSED || closed -> stroke(path { moveTo(x - 4.6f, y - 0.4f); quadraticTo(x, y + 3.4f, x + 4.6f, y - 0.4f) }, Hair, 1.7f)
        style == EyeStyle.HAPPY -> stroke(path { moveTo(x - 4.6f, y + 1.2f); quadraticTo(x, y - 4.6f, x + 4.6f, y + 1.2f) }, Hair, 2f)
        style == EyeStyle.DIZZY -> {
            stroke(path { moveTo(x - 3.2f, y - 3f); lineTo(x + 3.2f, y + 3f) }, Hair, 1.7f)
            stroke(path { moveTo(x + 3.2f, y - 3f); lineTo(x - 3.2f, y + 3f) }, Hair, 1.7f)
        }
        else -> {
            // How much of the eye the lid covers: none for open, a third for half, more when tired.
            val lid = when (style) { EyeStyle.HALF -> 0.38f; EyeStyle.TIRED -> 0.55f; else -> 0f }
            drawOval(EyeWhite, Offset(x - 4.7f, y - 3.2f), Size(9.4f, 6.4f))
            val look = if (left) 0.5f else -0.5f
            drawCircle(Iris, radius = 2.45f, center = Offset(x + look, y + 0.4f + lid * 2f))
            drawCircle(Color.Black, radius = 1.15f, center = Offset(x + look, y + 0.4f + lid * 2f))
            drawCircle(Color.White.copy(alpha = 0.9f), radius = 0.7f, center = Offset(x + look - 0.9f, y - 0.5f + lid * 2f))
            if (lid > 0f) {
                // The upper lid, in skin, over the top of the eye.
                drawPath(path { moveTo(x - 5f, y - 3.6f); lineTo(x + 5f, y - 3.6f); lineTo(x + 5f, y - 3.2f + 6.4f * lid); quadraticTo(x, y - 2.2f + 6.4f * lid, x - 5f, y - 3.2f + 6.4f * lid); close() }, Skin)
                stroke(path { moveTo(x - 4.8f, y - 3.2f + 6.4f * lid); quadraticTo(x, y - 2.2f + 6.4f * lid, x + 4.8f, y - 3.2f + 6.4f * lid) }, Hair, 1.4f)
            } else {
                stroke(path { moveTo(x - 4.8f, y - 0.6f); quadraticTo(x, y - 4.8f, x + 4.8f, y - 0.6f) }, Hair, 1.4f)
            }
        }
    }
}

private fun DrawScope.drawMouth(style: MouthStyle) {
    when (style) {
        MouthStyle.GRIN -> {
            drawPath(path { moveTo(40.5f, 62f); quadraticTo(50f, 62.6f, 59.5f, 62f); quadraticTo(57f, 73.5f, 50f, 73.5f); quadraticTo(43f, 73.5f, 40.5f, 62f); close() }, MouthDark)
            drawPath(path { moveTo(42f, 62.3f); quadraticTo(50f, 62.9f, 58f, 62.3f); quadraticTo(57f, 66.6f, 50f, 66.6f); quadraticTo(43f, 66.6f, 42f, 62.3f); close() }, Teeth)
            drawPath(path { moveTo(44.5f, 70.2f); quadraticTo(50f, 67.8f, 55.5f, 70.2f); quadraticTo(53f, 73f, 50f, 73f); quadraticTo(47f, 73f, 44.5f, 70.2f); close() }, Color(0xFFC4604F))
        }
        MouthStyle.SMILE -> stroke(path { moveTo(42f, 63.2f); quadraticTo(50f, 70.6f, 58f, 63.2f) }, MouthDark, 2.1f)
        MouthStyle.SLIGHT -> stroke(path { moveTo(43f, 65f); quadraticTo(50f, 67.6f, 57f, 65f) }, MouthDark, 2f)
        MouthStyle.FLAT -> stroke(path { moveTo(43.5f, 66f); quadraticTo(50f, 65.4f, 56.5f, 66.4f) }, MouthDark, 2f)
        MouthStyle.FROWN -> stroke(path { moveTo(43f, 68f); quadraticTo(50f, 62.6f, 57f, 68f) }, MouthDark, 2.1f)
        MouthStyle.OPEN -> {
            drawOval(MouthDark, Offset(46.5f, 62.5f), Size(7f, 8f))
            drawOval(Color(0xFFB9564A), Offset(47.8f, 66.6f), Size(4.4f, 3.2f))
        }
        MouthStyle.ASLEEP -> stroke(path { moveTo(45f, 65.4f); quadraticTo(50f, 66.8f, 55f, 65.4f) }, MouthDark, 1.8f)
    }
}
