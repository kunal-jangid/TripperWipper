package com.tripperwipper.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import com.tripperwipper.app.ble.BikeProfile
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Samsung One UI 9 Adaptive Light & Dark Palette with Royal Enfield Hunter 350 accents.
 * Automatically adapts all surfaces, typography, and accents to the phone's system theme.
 */
val LocalBikeProfile = staticCompositionLocalOf { BikeProfile.ROYAL_ENFIELD_HUNTER_350 }

object HunterColors {
    val AmoledBlack: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> if (dark) Color(0xFF0B0B0D) else Color(0xFFFFFFFF)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFF0A0D0A) else Color(0xFFFFFFFF)
            }
        }

    val OneUiSurface: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> if (dark) Color(0xFF141418) else Color(0xFFFFF8F3)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFF121712) else Color(0xFFF3FAF4)
            }
        }

    val OneUiElevated: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> if (dark) Color(0xFF1E1E24) else Color(0xFFFFEFE3)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFF1B241B) else Color(0xFFE5F5E8)
            }
        }

    val OneUiDivider: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> if (dark) Color(0xFF2A2A32) else Color(0xFFF2D8C4)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFF263326) else Color(0xFFCDE6D2)
            }
        }

    // Aliases for existing surface references
    val GunmetalSurface: Color
        @Composable
        @ReadOnlyComposable
        get() = OneUiSurface

    val GunmetalElevated: Color
        @Composable
        @ReadOnlyComposable
        get() = OneUiElevated

    // Primary accent: Orange for KTM, Lemon/Pastel Green for Royal Enfield
    val OneUiBlue: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> if (dark) Color(0xFFFF6B00) else Color(0xFFE55B00)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFFAEEA00) else Color(0xFF2E7D32)
            }
        }

    // High-contrast foreground text/icon color on OneUiBlue
    val OnPrimaryAccent: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalBikeProfile.current) {
                BikeProfile.KTM_390_ADV_GEN3 -> Color(0xFFFFFFFF)
                BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> if (dark) Color(0xFF0A0D0A) else Color(0xFFFFFFFF)
            }
        }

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
        get() = if (isSystemInDarkTheme()) Color(0xFFF5C542) else Color(0xFFC99700)

    val CrispWhite: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    val MutedSlate: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF94A3B8) else Color(0xFF64748B)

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
    primary = Color(0xFF3B82F6),
    onPrimary = Color(0xFFF8FAFC),
    secondary = Color(0xFFF5C542),
    onSecondary = Color(0xFF090B10),
    tertiary = Color(0xFFFF453A),
    background = Color(0xFF090B10),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF121620),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1B2230),
    onSurfaceVariant = Color(0xFF94A3B8)
)

private val HunterOneUiLightColorScheme = lightColorScheme(
    primary = Color(0xFF1E40AF),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFC99700),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFE11D48),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F3F9),
    onSurfaceVariant = Color(0xFF64748B)
)

@Composable
fun HunterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    bikeProfile: BikeProfile = BikeProfile.ROYAL_ENFIELD_HUNTER_350,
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

    CompositionLocalProvider(
        LocalBikeProfile provides bikeProfile
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = OneUiAdaptiveShapes,
            content = content
        )
    }
}
