package com.example.indianscientists.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.ThemeMode

/** The language content is shown in. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B4F6C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE5EE),
    onPrimaryContainer = Color(0xFF06303F),
    secondary = Color(0xFF45616D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE7EB),
    onSecondaryContainer = Color(0xFF16303A),
    tertiary = Color(0xFF8A5100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2B8),
    onTertiaryContainer = Color(0xFF3B2200),
    background = Color(0xFFF2F5F5),
    onBackground = Color(0xFF13222A),
    surface = Color(0xFFF2F5F5),
    onSurface = Color(0xFF13222A),
    surfaceVariant = Color(0xFFE0E8EA),
    onSurfaceVariant = Color(0xFF475A63),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE9EFF0),
    surfaceContainerHigh = Color(0xFFE3EAEC),
    surfaceContainerHighest = Color(0xFFDCE5E8),
    outline = Color(0xFF71858E),
    outlineVariant = Color(0xFFC6D2D6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CCBE6),
    onPrimary = Color(0xFF053446),
    primaryContainer = Color(0xFF114A61),
    onPrimaryContainer = Color(0xFFD2ECF7),
    secondary = Color(0xFFB0CAD4),
    onSecondary = Color(0xFF1B333D),
    secondaryContainer = Color(0xFF2A434E),
    onSecondaryContainer = Color(0xFFD5E6ED),
    tertiary = Color(0xFFF5BD5A),
    onTertiary = Color(0xFF432B00),
    tertiaryContainer = Color(0xFF5A3D08),
    onTertiaryContainer = Color(0xFFFFE2B8),
    background = Color(0xFF0D181E),
    onBackground = Color(0xFFE0E9ED),
    surface = Color(0xFF0D181E),
    onSurface = Color(0xFFE0E9ED),
    surfaceVariant = Color(0xFF24353E),
    onSurfaceVariant = Color(0xFFAABCC4),
    surfaceContainerLowest = Color(0xFF09131A),
    surfaceContainerLow = Color(0xFF15252D),
    surfaceContainer = Color(0xFF1A2B34),
    surfaceContainerHigh = Color(0xFF22343D),
    surfaceContainerHighest = Color(0xFF2B3E48),
    outline = Color(0xFF82959E),
    outlineVariant = Color(0xFF374A54),
)

// Hind covers Latin and Devanagari; Hind Vadodara is the same design for Latin and Gujarati.
// Before swapping the Gujarati font, check conjuncts such as "વૈજ્ઞાનિક" on a device: some fonts (Mukta Vaani is one)
// lose them when text is tagged as Gujarati, which Android does.
private val Hind = FontFamily(
    Font(R.font.hind_regular, FontWeight.Normal),
    Font(R.font.hind_semibold, FontWeight.SemiBold),
    Font(R.font.hind_bold, FontWeight.Bold),
)
private val HindVadodara = FontFamily(
    Font(R.font.hind_vadodara_regular, FontWeight.Normal),
    Font(R.font.hind_vadodara_semibold, FontWeight.SemiBold),
    Font(R.font.hind_vadodara_bold, FontWeight.Bold),
)

/** Line heights are generous because Gujarati and Hindi have marks above and below the letters. */
private fun typography(family: FontFamily): Typography {
    fun style(size: Int, line: Int, weight: FontWeight) =
        TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)
    return Typography(
        displaySmall = style(34, 44, FontWeight.Bold),
        headlineLarge = style(30, 40, FontWeight.Bold),
        headlineMedium = style(26, 36, FontWeight.Bold),
        headlineSmall = style(23, 32, FontWeight.Bold),
        titleLarge = style(20, 29, FontWeight.SemiBold),
        titleMedium = style(17, 25, FontWeight.SemiBold),
        titleSmall = style(15, 22, FontWeight.SemiBold),
        bodyLarge = style(17, 28, FontWeight.Normal),
        bodyMedium = style(15, 23, FontWeight.Normal),
        bodySmall = style(13, 20, FontWeight.Normal),
        labelLarge = style(15, 22, FontWeight.SemiBold),
        labelMedium = style(13, 19, FontWeight.SemiBold),
        labelSmall = style(12, 17, FontWeight.SemiBold),
    )
}

private val HindTypography = typography(Hind)
private val HindVadodaraTypography = typography(HindVadodara)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun IndianScientistsTheme(language: AppLanguage, dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppLanguage provides language) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = if (language == AppLanguage.GUJARATI) HindVadodaraTypography else HindTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
