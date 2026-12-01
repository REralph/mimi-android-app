package com.example.a2

import com.example.a2.ui.theme.WHITE_GLOW_BRIGHTNESS
import com.example.a2.ui.theme.WHITE_GLOW_REACH_DP
import com.example.a2.ui.theme.whiteGlowAlpha
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The snowy-white glow round the cards: strongest at the edge, fading smoothly, gone beyond its reach, as bright as the desktop's quarter. */
class WhiteGlowTest {
    @Test fun itIsStrongestAtTheEdgeAndFadesAwaySmoothly() {
        val alphas = (0 until WHITE_GLOW_REACH_DP).map { whiteGlowAlpha(it + 0.5f) }
        alphas.zipWithNext().forEach { (near, far) -> assertTrue(far <= near, "it never brightens going outward: $alphas") }
        assertTrue(alphas.first() > alphas.last() * 10, "and it fades a long way: $alphas")
        alphas.zipWithNext().forEach { (near, far) -> assertTrue(near - far < 0.06f, "no step: $alphas") }
        assertTrue(alphas.last() < 0.01f, "next to nothing at the far edge: ${alphas.last()}")
    }

    @Test fun itIsGoneInsideTheBoxAndBeyondItsReach() {
        assertEquals(0f, whiteGlowAlpha(-1f))
        assertEquals(0f, whiteGlowAlpha(WHITE_GLOW_REACH_DP + 1f))
    }

    @Test fun itIsAQuarterBrightAndScalesWithItsBrightness() {
        assertEquals(0.25f, WHITE_GLOW_BRIGHTNESS)
        assertTrue(whiteGlowAlpha(0.5f) in 0.12f..0.3f, "the edge is a pale halo, not a bright rim: ${whiteGlowAlpha(0.5f)}")
        assertEquals(0f, whiteGlowAlpha(0.5f, brightness = 0f))
        assertTrue(whiteGlowAlpha(0.5f, brightness = 0.5f) > whiteGlowAlpha(0.5f, brightness = 0.25f))
    }
}
