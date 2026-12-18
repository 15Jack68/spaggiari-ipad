package it.restyle.classeviva

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Colori semantici (stessa famiglia iOS dell'estensione)
val Green = Color(0xFF30D158)
val Orange = Color(0xFFFF9F0A)
val Red = Color(0xFFFF453A)
val Gray = Color(0xFF8E8E93)

// Colori per materia: assegnati in modo stabile dal nome
private val SubjectPalette = listOf(
    Color(0xFF0A84FF), Color(0xFF5E5CE6), Color(0xFFBF5AF2), Color(0xFFFF375F),
    Color(0xFFFF9F0A), Color(0xFF30B050), Color(0xFF30B0C7), Color(0xFFE0A800),
)

fun subjectColor(name: String): Color {
    val key = name.substringBefore(" / ").lowercase().trim()
    if (key.isBlank()) return Gray
    return SubjectPalette[(key.hashCode() and 0x7fffffff) % SubjectPalette.size]
}

val LocalIsDark = staticCompositionLocalOf { false }

fun heroBrush(dark: Boolean) = Brush.linearGradient(
    if (dark) listOf(Color(0xFF0B5FD6), Color(0xFF4A48C9)) else listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6)),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF007AFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEBFF), onPrimaryContainer = Color(0xFF003A80),
    secondary = Color(0xFF5E5CE6), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E7FB), onSecondaryContainer = Color(0xFF1E1D6B),
    tertiary = Color(0xFF30B0C7), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD8F3F8), onTertiaryContainer = Color(0xFF07414C),
    background = Color(0xFFF3F4F8), onBackground = Color(0xFF0E1013),
    surface = Color.White, onSurface = Color(0xFF0E1013),
    surfaceVariant = Color(0xFFEAECF3), onSurfaceVariant = Color(0xFF6A7080),
    surfaceTint = Color(0xFF007AFF),
    outline = Color(0xFFC3C7D2), outlineVariant = Color(0xFFE2E4EC),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FC),
    surfaceContainer = Color(0xFFF1F2F7), surfaceContainerHigh = Color(0xFFEBEDF3),
    surfaceContainerHighest = Color(0xFFE5E7EE),
    error = Color(0xFFFF3B30), onError = Color.White,
    errorContainer = Color(0xFFFFE1DF), onErrorContainer = Color(0xFF7A0F08),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4DA3FF), onPrimary = Color(0xFF00305F),
    primaryContainer = Color(0xFF0B3C78), onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFF8584FF), onSecondary = Color(0xFF1A1960),
    secondaryContainer = Color(0xFF2E2D6E), onSecondaryContainer = Color(0xFFE2E1FF),
    tertiary = Color(0xFF55CDE3), onTertiary = Color(0xFF00363F),
    tertiaryContainer = Color(0xFF0E4A56), onTertiaryContainer = Color(0xFFCFF3FA),
    background = Color(0xFF08080A), onBackground = Color(0xFFF2F3F7),
    surface = Color(0xFF151518), onSurface = Color(0xFFF2F3F7),
    surfaceVariant = Color(0xFF242429), onSurfaceVariant = Color(0xFF9BA0AE),
    surfaceTint = Color(0xFF4DA3FF),
    outline = Color(0xFF4A4C57), outlineVariant = Color(0xFF2A2A30),
    surfaceContainerLowest = Color(0xFF0C0C0E), surfaceContainerLow = Color(0xFF121215),
    surfaceContainer = Color(0xFF1A1A1E), surfaceContainerHigh = Color(0xFF212126),
    surfaceContainerHighest = Color(0xFF28282E),
    error = Color(0xFFFF6A60), onError = Color(0xFF4A0600),
    errorContainer = Color(0xFF5C1510), onErrorContainer = Color(0xFFFFDAD6),
)

private val AppTypography = Typography().let {
    it.copy(
        headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
        titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Passa da tema chiaro a scuro (la scelta viene salvata da MainActivity). */
val LocalToggleTheme = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalIsDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
