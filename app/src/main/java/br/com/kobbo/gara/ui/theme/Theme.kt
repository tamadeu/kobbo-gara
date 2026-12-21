package br.com.kobbo.gara.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import br.com.kobbo.gara.R

/** Cores do design system Kobbo. */
object Kobbo {
    val Azul = Color(0xFF3B5BFD)
    val Grafite = Color(0xFF12151C)
}

/** Fontes do design system Kobbo: Space Grotesk nos títulos, Inter no texto. */
object GaraFonts {
    val Display = FontFamily(
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    )
    val Sans = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
    )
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
    surfaceContainerHigh = Color.White,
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
    surfaceContainerHigh = Color(0xFF1F232C),
    outline = Color(0xFF3A3F4B),
    outlineVariant = Color(0xFF262A33),
)

private fun TextStyle.inter() = copy(fontFamily = GaraFonts.Sans)
private fun TextStyle.display() = copy(fontFamily = GaraFonts.Display)

private val GaraTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.display(),
        displayMedium = t.displayMedium.display(),
        displaySmall = t.displaySmall.display(),
        headlineLarge = t.headlineLarge.display(),
        headlineMedium = t.headlineMedium.display(),
        headlineSmall = t.headlineSmall.display(),
        titleLarge = t.titleLarge.display(),
        titleMedium = t.titleMedium.inter(),
        titleSmall = t.titleSmall.inter(),
        bodyLarge = t.bodyLarge.inter(),
        bodyMedium = t.bodyMedium.inter(),
        bodySmall = t.bodySmall.inter(),
        labelLarge = t.labelLarge.inter(),
        labelMedium = t.labelMedium.inter(),
        labelSmall = t.labelSmall.inter(),
    )
}

@Composable
fun GaraTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = GaraTypography,
        content = content,
    )
}
