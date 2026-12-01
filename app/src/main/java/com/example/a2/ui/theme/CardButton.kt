package com.example.a2.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The phone's copy of the desktop's standard card button (2026-11-26, "keep a consistency — the shape, the size, the buttons, the ticks"): a round button, white at 12%, with one glyph in it — the gear, the fold arrow, the ?.
// It is 30 dp here (a finger needs more than the desktop's 24 dp pointer). The tick is the neon green one (NeonTick) everywhere.

/** The size of the round button at the right of a card's title. */
const val CARD_BUTTON_DP = 30

/** One round card button: a single [glyph] on a faint disc. */
@Composable
fun CardButton(glyph: String, modifier: Modifier = Modifier, fontSize: TextUnit = 13.sp, bold: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = modifier.size(CARD_BUTTON_DP.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = fontSize, fontWeight = if (bold) FontWeight.Bold else null, color = MaterialTheme.colorScheme.onSurface) }
}

/** THE settings button — a gear in a [CardButton] — the same on the Supplements card and the Skin care card. */
@Composable
fun CardSettingsButton(modifier: Modifier = Modifier, onClick: () -> Unit) = CardButton("⚙", modifier, fontSize = 15.sp, onClick = onClick)
