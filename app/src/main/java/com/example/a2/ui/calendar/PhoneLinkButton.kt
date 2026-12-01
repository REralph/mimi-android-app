package com.example.a2.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.a2.ui.theme.RetroPhone

/** The size of the button (the jelly phone stands in the middle of it, a little smaller, with room round it for the glow). */
internal const val PHONE_LINK_BUTTON_DP = 36

/** The size of the jelly phone's drawing on the button (2026-11-26: a little smaller than the button, so the glow has room round it). */
internal const val PHONE_LINK_ICON_DP = 28

/**
 * The jelly phone at the right of the Calendar's top row (replacing the 🎙, which is in Settings now): a little smaller than its button, with its own neon green glow behind the phone while the phone is connected to the PC;
 * dull, with no glow, when it isn't. Pressing it opens the Desktop link page. (It had a thin ring of neon round it as well, 2026-11-26 to 2026-12-01: taken away at the user's request, the glow behind the phone stays.)
 */
@Composable
fun PhoneLinkButton(connected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(PHONE_LINK_BUTTON_DP.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (connected) "Connected to the desktop. Opens the Desktop link page" else "Not connected to the desktop. Opens the Desktop link page"
            },
        contentAlignment = Alignment.Center,
    ) { RetroPhone(connected = connected, size = PHONE_LINK_ICON_DP.dp) }
}
