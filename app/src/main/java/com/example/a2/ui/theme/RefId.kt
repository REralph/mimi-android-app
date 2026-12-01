package com.example.a2.ui.theme

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.data.DeveloperSettingsRepository

/**
 * A small red reference number ([id], like "0.1.6") in the top-left corner of a button or other control while Reference mode is on, so the user can point at
 * exactly that control by its number ("change 0.1.6"). Whole pages, pop-ups and sections get their label from [DevId]; this is the same idea for the controls
 * inside them. It only draws on top of what is already there (it takes no room and moves nothing), and with Reference mode off it adds nothing at all.
 *
 * Numbers are `section.control`: the control's number is added after its section's ("0.28" is the days-off section, "0.28.1" its Pick date button). A number
 * is never reused for something else once given.
 */
fun Modifier.refId(id: String): Modifier = composed {
    val context = LocalContext.current
    val enabled by DeveloperSettingsRepository.getInstance(context).developerModeEnabled.collectAsState()
    if (!enabled || id.isBlank()) {
        Modifier
    } else {
        val measurer = rememberTextMeasurer()
        val style = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Medium, color = RefColor)
        Modifier.drawWithContent {
            drawContent()
            val label = measurer.measure(id, style)
            val pad = 1.5.dp.toPx()
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.78f),
                topLeft = Offset.Zero,
                size = Size(label.size.width + 2 * pad, label.size.height + pad),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawText(label, topLeft = Offset(pad, pad / 2))
        }
    }
}

/** The red of every reference label (the same as [DevId]'s). */
val RefColor = Color(0xFFFF3B30)
