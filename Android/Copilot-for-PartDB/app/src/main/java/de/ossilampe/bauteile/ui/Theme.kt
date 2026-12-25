package de.ossilampe.bauteile.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource

val Brand = Color(0xFFEF9F27)
val OnBrand = Color(0xFF2B1B00)

private val Dark = darkColorScheme(
    primary = Brand, onPrimary = OnBrand, secondary = Brand, onSecondary = OnBrand,
    primaryContainer = Color(0xFF3A2C12), onPrimaryContainer = Color(0xFFFFD79A),
    secondaryContainer = Color(0xFF3A2C12), onSecondaryContainer = Color(0xFFFFD79A),
    background = Color(0xFF141414), surface = Color(0xFF141414), onBackground = Color(0xFFF0EEEA), onSurface = Color(0xFFF0EEEA),
    onSurfaceVariant = Color(0xFFB8B4AC), surfaceVariant = Color(0xFF2A2926),
    surfaceContainerLow = Color(0xFF1E1D1B), surfaceContainer = Color(0xFF1E1D1B), surfaceContainerHigh = Color(0xFF2A2926), surfaceContainerHighest = Color(0xFF2A2926),
    outline = Color(0xFF7C786F), outlineVariant = Color(0xFF3B3935),
)

private val Light = lightColorScheme(
    primary = Color(0xFF7A4B00), onPrimary = Color.White, secondary = Color(0xFF7A4B00), onSecondary = Color.White,
    primaryContainer = Color(0xFFFFE2B3), onPrimaryContainer = Color(0xFF4A2D00),
    secondaryContainer = Color(0xFFFFE2B3), onSecondaryContainer = Color(0xFF4A2D00),
    background = Color(0xFFF7F6F3), surface = Color(0xFFF7F6F3), onBackground = Color(0xFF1C1B19), onSurface = Color(0xFF1C1B19),
    onSurfaceVariant = Color(0xFF5B574F), surfaceVariant = Color(0xFFEAE7E0),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEAE7E0), surfaceContainerHighest = Color(0xFFEAE7E0),
    outline = Color(0xFF8A857A), outlineVariant = Color(0xFFDAD6CD),
)

@Composable
fun BauteileTheme(dark: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)

@Composable
fun Ic(@DrawableRes id: Int, label: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), label, modifier, tint)
