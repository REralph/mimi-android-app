package com.example.a2.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The app's one glass surface primitive — translucent [MaterialTheme.colorScheme.surface] over
 * the app's pure-black background, a soft thin border, a soft shadow, rounded corners, and a
 * faint top-down white highlight standing in for a light reflection off glass. [alpha] defaults
 * high (mostly opaque, only a little translucency) rather than the washed-out low-opacity look a
 * lighter background could get away with — against true black, a low-alpha dark surface loses
 * almost all definition and reads as more black rather than as a distinct floating panel.
 * Deliberately still no background blur (blurring what's *behind* the surface): that needs either
 * cross-layer capture on API 31+ or a third-party library (e.g. Haze), which is a real
 * dependency/compat decision rather than a styling tweak — worth a separate call rather than
 * bundling it into this pass. [GlassCard] and [GlassPageHeader] are both thin wrappers of this, so
 * every glass element in the app shares one visual definition.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    alpha: Float = 0.85f,
    color: Color = MaterialTheme.colorScheme.surface,
    // The snowy-white glow round the surface (see WhiteGlow.kt), as on the desktop; 0 for none.
    glow: Float = WHITE_GLOW_BRIGHTNESS,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = shape,
        color = color.copy(alpha = alpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier.whiteGlow(shape, glow),
    ) {
        // Reflection highlight: a soft light-to-clear sheen along the top edge, the way light
        // catches the top of a glass panel. drawWithContent (rather than a sibling Box sized off
        // BoxScope.matchParentSize) draws relative to this Box's own resolved size, so it works
        // whether the surface is fixed-size (the bottom bar) or wraps its content (dialogs, popups).
        Box(
            modifier = Modifier.drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.07f),
                            Color.White.copy(alpha = 0f),
                        ),
                    ),
                )
            },
        ) {
            content()
        }
    }
}

/** A glass-style content card — the app's standard container for grouped information (habit
 * summaries, event lists, exercise rows) in place of a plain Material [androidx.compose.material3.Card].
 * [color] defaults to the neutral surface tint; pass e.g. `MaterialTheme.colorScheme.primaryContainer`
 * to emphasise a card (like "today" on the Gym timeline) without a heavy solid block. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.surface,
    glow: Float = WHITE_GLOW_BRIGHTNESS,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = modifier, shape = shape, color = color, glow = glow) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * The app's standard secondary-page header: "‹ Back | Title", used in place of a plain
 * [androidx.compose.material3.TopAppBar] everywhere except the three bottom-nav destinations
 * (Calendar/Gym/Habits) — see spec point 10. Only [onBack] (and the system back gesture) should
 * ever navigate away from a page using this header; nothing else on the page should double as a
 * back control.
 */
@Composable
fun GlassPageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    /** The Reference-mode number of the back arrow (blank: none). */
    backRef: String = "",
) {
    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                IconButton(onClick = onBack, modifier = Modifier.refId(backRef)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            actions()
        }
    }
}
