package de.ossilampe.notizcopilot.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

fun hex(s: String): Color = Color(0xFF000000 or s.drop(1).toLong(16))
/** Lesbare Schriftfarbe auf einer Farbfläche, wie im Container. */
fun inkOn(c: Color): Color = if (c.luminance() > 0.2f) Color(0xFF14181D) else Color.White

val LocalDark = staticCompositionLocalOf { false }

/** Farben aus static/style.css des Containers; [accent] ist die dort gewählte Akzentfarbe. */
@Composable
fun NotizTheme(dark: Boolean, accent: Color, content: @Composable () -> Unit) {
    val on = inkOn(accent)
    val scheme = if (dark) darkColorScheme(
        primary = accent, onPrimary = on, secondary = accent, onSecondary = on, primaryContainer = accent, onPrimaryContainer = on,
        secondaryContainer = Color(0xFF2B343E), onSecondaryContainer = Color(0xFFE9EDF1),
        background = Color(0xFF14181D), onBackground = Color(0xFFE9EDF1), surface = Color(0xFF14181D), onSurface = Color(0xFFE9EDF1), onSurfaceVariant = Color(0xFF9BA7B4),
        surfaceVariant = Color(0xFF232A33), surfaceContainerLowest = Color(0xFF14181D), surfaceContainerLow = Color(0xFF1C2229), surfaceContainer = Color(0xFF1C2229),
        surfaceContainerHigh = Color(0xFF232A33), surfaceContainerHighest = Color(0xFF2B343E), outline = Color(0xFF6B7886), outlineVariant = Color(0xFF343E49),
        error = Color(0xFFFF8A80), onError = Color(0xFF14181D), errorContainer = Color(0xFF5C1F1B), onErrorContainer = Color(0xFFFFE3E0), surfaceTint = Color.Transparent,
    ) else lightColorScheme(
        primary = accent, onPrimary = on, secondary = accent, onSecondary = on, primaryContainer = accent, onPrimaryContainer = on,
        secondaryContainer = Color(0xFFCFD6DD), onSecondaryContainer = Color(0xFF191E24),
        background = Color(0xFFECEFF2), onBackground = Color(0xFF191E24), surface = Color(0xFFECEFF2), onSurface = Color(0xFF191E24), onSurfaceVariant = Color(0xFF58636F),
        surfaceVariant = Color(0xFFDDE2E7), surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFF6F8F9), surfaceContainerHighest = Color(0xFFDDE2E7), outline = Color(0xFF7D8894), outlineVariant = Color(0xFFCCD3DA),
        error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFF8C1D18), onErrorContainer = Color.White, surfaceTint = Color.Transparent,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalDark provides dark) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable
fun Ic(name: String, label: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, filled: Boolean = false) =
    Icon(iconVector(name, filled), label, modifier, tint)
