package com.example.a2.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    tertiary = DarkTertiary,
    // Transparent, not black: every page's Scaffold takes its colour from here, and a see-through page lets the slow starry snow drawn once behind
    // the whole app (MainActivity, on black) show through. The black itself is the box behind it. (DarkBackground stays defined: it is that black.)
    background = Color.Transparent,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    tertiary = LightTertiary,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
)

/**
 * A deliberately controlled palette rather than Material You dynamic color — the minimal
 * glass look this app is designed around needs a consistent, predictable background/accent pair,
 * not one that shifts with the device wallpaper. Both light and dark variants share the same
 * accent family so glass surfaces (translucent [MaterialTheme.colorScheme.surface] with a soft
 * border/shadow — see ui/theme/Glass.kt) read correctly in either mode.
 *
 * [darkTheme] defaults to `true` rather than following the system setting: the dark/black-glass
 * palette is now the app's one committed look (see the Dark Glass UI redesign) rather than a
 * variant that adapts to the device's light/dark setting — [LightBackground] and friends stay
 * defined but unused so this stays reversible if that ever changes, without needing to rebuild
 * the light palette from scratch.
 */
@Composable
fun A2Theme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
