package com.renoko.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.renoko.app.data.AppearanceMode

@Immutable
data class RenokoExtendedColors(
    val critical: Color,
    val onCritical: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val divider: Color,
    val focus: Color
)

private val LightExtendedColors = RenokoExtendedColors(
    critical = Color(0xFFB3261E),
    onCritical = Color(0xFFFFFFFF),
    success = Color(0xFF177A4C),
    successContainer = Color(0xFFDDF6E9),
    warning = Color(0xFF8A5A00),
    warningContainer = Color(0xFFFFF1D6),
    info = Color(0xFF0E7490),
    infoContainer = Color(0xFFDDF4F8),
    onInfoContainer = Color(0xFF07424F),
    divider = Color(0xFFDCE4F2),
    focus = Color(0xFF0A4DA2)
)

private val DarkExtendedColors = RenokoExtendedColors(
    critical = Color(0xFFD32F2F),
    onCritical = Color(0xFFFFFFFF),
    success = Color(0xFF4CC38A),
    successContainer = Color(0xFF0E3A26),
    warning = Color(0xFFE0A84B),
    warningContainer = Color(0xFF3F2D0B),
    info = Color(0xFF67D4E8),
    infoContainer = Color(0xFF0B3A45),
    onInfoContainer = Color(0xFFD0F3FA),
    divider = Color(0xFF263149),
    focus = Color(0xFFB8D0FF)
)

val LocalRenokoColors = staticCompositionLocalOf { LightExtendedColors }

/** Exact light palette from Figma file 56CPtqmngRc4kcdfnuQoAp, page "Tokens". */
private val RenokoLightColorScheme = lightColorScheme(
    primary = Color(0xFF1D58C9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2A66),
    secondary = Color(0xFFA8402A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE3DA),
    onSecondaryContainer = Color(0xFF6B2112),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F9FF),
    onBackground = Color(0xFF141A24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141A24),
    surfaceVariant = Color(0xFFEAF0FA),
    onSurfaceVariant = Color(0xFF4D5667),
    outline = Color(0xFF69758A),
    outlineVariant = Color(0xFFDCE4F2)
)

/** Exact dark palette from Figma file 56CPtqmngRc4kcdfnuQoAp, page "Tokens". */
private val RenokoDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8DB4FF),
    onPrimary = Color(0xFF08224F),
    primaryContainer = Color(0xFF1B3F85),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFFFB4A1),
    onSecondary = Color(0xFF561E11),
    secondaryContainer = Color(0xFF5C2214),
    onSecondaryContainer = Color(0xFFFFDBD1),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF4D0002),
    errorContainer = Color(0xFF6E1616),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE8EDF7),
    surface = Color(0xFF131C2E),
    onSurface = Color(0xFFE8EDF7),
    surfaceVariant = Color(0xFF1C2740),
    onSurfaceVariant = Color(0xFFAAB4C6),
    outline = Color(0xFF8791A5),
    outlineVariant = Color(0xFF263149)
)

/**
 * Exact Android typography scale from Figma file 56CPtqmngRc4kcdfnuQoAp ("Roboto, sp").
 * Uses Android's native Roboto (FontFamily.SansSerif) so every weight (400/600/700) renders crisply.
 */
private val RenokoFontFamily = FontFamily.SansSerif

private val RenokoTypography = Typography(
    // Figma largeTitle: 34/41 Bold
    displaySmall = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp
    ),
    // Figma title: 26/32 SemiBold
    headlineMedium = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    // Figma section: 21/28 SemiBold
    titleLarge = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    // Figma body: 17/26 Regular
    bodyLarge = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 26.sp
    ),
    // Figma secondary: 15/22 Regular
    bodyMedium = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    // Figma button: 16/20 SemiBold
    labelLarge = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp
    ),
    // Figma label: 13/18 Regular
    labelMedium = TextStyle(
        fontFamily = RenokoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
)

private val RenokoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RenokoTheme(
    appearanceMode: AppearanceMode = AppearanceMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val colorScheme = if (darkTheme) RenokoDarkColorScheme else RenokoLightColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.LaunchedEffect(view, darkTheme) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalRenokoColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RenokoTypography,
            shapes = RenokoShapes,
            content = content
        )
    }
}
