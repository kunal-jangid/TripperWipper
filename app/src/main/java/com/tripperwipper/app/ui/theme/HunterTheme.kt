package com.tripperwipper.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Samsung One UI 9 Adaptive Light & Dark Palette with Royal Enfield Hunter 350 accents.
 * Automatically adapts all surfaces, typography, and accents to the phone's system theme.
 */
object HunterColors {
    val AmoledBlack: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF000000) else Color(0xFFF2F2F7)

    val OneUiSurface: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF17171A) else Color(0xFFFFFFFF)

    val OneUiElevated: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF222227) else Color(0xFFF0F2F6)

    val OneUiDivider: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF2C2C32) else Color(0xFFE2E4EA)

    // Aliases for existing surface references
    val GunmetalSurface: Color
        @Composable
        @ReadOnlyComposable
        get() = OneUiSurface

    val GunmetalElevated: Color
        @Composable
        @ReadOnlyComposable
        get() = OneUiElevated

    // One UI 9 Semantic & Action Accents
    val OneUiBlue: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF387AFF) else Color(0xFF0381FE)

    val OneUiGreen: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF32D74B) else Color(0xFF16A34A)

    val RebelRed: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFFFF453A) else Color(0xFFE11D48)

    val InstrumentAmber: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFFFF9F0A) else Color(0xFFD97706)

    val CrispWhite: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFFF5F5F7) else Color(0xFF121216)

    val MutedSlate: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF9898A0) else Color(0xFF5E6068)

    // Telemetry Speed Bracket Palette
    val BracketSlowBlue = Color(0xFF3B82F6)
    val BracketCityGreen = Color(0xFF10B981)
    val BracketCruisingAmber = Color(0xFFF59E0B)
    val BracketSpiritedRed = Color(0xFFEF4444)
}

object OneUiShapes {
    val CardShape = RoundedCornerShape(26.dp)
    val InnerTileShape = RoundedCornerShape(18.dp)
    val PillShape = RoundedCornerShape(50)
}

private val OneUiAdaptiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val HunterOneUiDarkColorScheme = darkColorScheme(
    primary = Color(0xFF387AFF),
    onPrimary = Color(0xFFF5F5F7),
    secondary = Color(0xFFFF9F0A),
    onSecondary = Color(0xFF000000),
    tertiary = Color(0xFFFF453A),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF17171A),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF222227),
    onSurfaceVariant = Color(0xFF9898A0)
)

private val HunterOneUiLightColorScheme = lightColorScheme(
    primary = Color(0xFF0381FE),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFD97706),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFE11D48),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF121216),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121216),
    surfaceVariant = Color(0xFFF0F2F6),
    onSurfaceVariant = Color(0xFF5E6068)
)

@Composable
fun HunterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) HunterOneUiDarkColorScheme else HunterOneUiLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colorScheme.surface.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = OneUiAdaptiveShapes,
        content = content
    )
}
