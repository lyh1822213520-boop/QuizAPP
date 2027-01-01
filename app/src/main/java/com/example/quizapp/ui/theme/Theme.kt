package com.example.quizapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Material3 色板里没有“答对/答错”这两组语义色，
 * 这里用 CompositionLocal 补上，界面里通过 MaterialTheme.quizColors 取用。
 */
@Immutable
data class QuizColors(
    val correct: Color,
    val correctContainer: Color,
    val wrong: Color,
    val wrongContainer: Color,
)

private val LightQuizColors = QuizColors(
    correct = Color(0xFF15803D),
    correctContainer = Color(0xFFDCFCE7),
    wrong = Color(0xFFB91C1C),
    wrongContainer = Color(0xFFFEE2E2),
)

private val DarkQuizColors = QuizColors(
    correct = Color(0xFF86EFAC),
    correctContainer = Color(0xFF14532D),
    wrong = Color(0xFFFCA5A5),
    wrongContainer = Color(0xFF7F1D1D),
)

val LocalQuizColors = staticCompositionLocalOf { LightQuizColors }

val MaterialTheme.quizColors: QuizColors
    @Composable
    get() = LocalQuizColors.current

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = PrimaryContainerBlue,
    onPrimaryContainer = OnPrimaryContainerBlue,
    secondary = Color(0xFF4B5563),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5E7EB),
    onSecondaryContainer = Color(0xFF1F2937),
    background = PageBackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = Color(0xFF9CA3AF),
    outlineVariant = OutlineVariantLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryBlueDark,
    onPrimary = OnPrimaryBlueDark,
    primaryContainer = PrimaryContainerBlueDark,
    onPrimaryContainer = OnPrimaryContainerBlueDark,
    secondary = Color(0xFFB6BDC9),
    onSecondary = Color(0xFF1F2937),
    secondaryContainer = Color(0xFF2A2F3A),
    onSecondaryContainer = OnSurfaceDark,
    background = PageBackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = Color(0xFF5B6472),
    outlineVariant = OutlineVariantDark,
)

@Composable
fun QuizAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val quizColors = if (darkTheme) DarkQuizColors else LightQuizColors
    CompositionLocalProvider(LocalQuizColors provides quizColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
