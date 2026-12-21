package br.com.kobbo.gara.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Cores do design system Kobbo. */
object Kobbo {
    val Azul = Color(0xFF3B5BFD)
    val Grafite = Color(0xFF12151C)
}

private val LightColors = lightColorScheme(
    primary = Kobbo.Azul,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E9FF),
    onPrimaryContainer = Color(0xFF12151C),
    background = Color(0xFFF3F4F7),
    onBackground = Color(0xFF12151C),
    surface = Color.White,
    onSurface = Color(0xFF12151C),
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF5B6170),
    surfaceContainerLow = Color.White,
    outline = Color(0xFFC9CDD6),
    outlineVariant = Color(0xFFE2E5EB),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7B93FF),
    onPrimary = Color(0xFF0E1014),
    primaryContainer = Color(0xFF1E2650),
    onPrimaryContainer = Color(0xFFECEEF2),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF171A21),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF1F232C),
    onSurfaceVariant = Color(0xFF9AA1AF),
    surfaceContainerLow = Color(0xFF171A21),
    outline = Color(0xFF3A3F4B),
    outlineVariant = Color(0xFF262A33),
)

@Composable
fun GaraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
