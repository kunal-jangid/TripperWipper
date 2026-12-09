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
val LocalDesignPreset = staticCompositionLocalOf { DesignSystemPreset.NORDIC_PRECISION }
val LocalBikeProfile = staticCompositionLocalOf { BikeProfile.ROYAL_ENFIELD_HUNTER_350 }

object HunterColors {
    val AmoledBlack: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalDesignPreset.current) {
                DesignSystemPreset.NORDIC_PRECISION -> if (dark) Color(0xFF111318) else Color(0xFFFAFAFC)
                DesignSystemPreset.MOTO_MINIMAL -> if (dark) Color(0xFF0D0D0F) else Color(0xFFF7F7F5)
            }
        }

    val OneUiSurface: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalDesignPreset.current) {
                DesignSystemPreset.NORDIC_PRECISION -> if (dark) Color(0xFF181B22) else Color(0xFFFFFFFF)
                DesignSystemPreset.MOTO_MINIMAL -> if (dark) Color(0xFF151518) else Color(0xFFFFFFFF)
            }
        }

    val OneUiElevated: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalDesignPreset.current) {
                DesignSystemPreset.NORDIC_PRECISION -> if (dark) Color(0xFF202530) else Color(0xFFF1F3F9)
                DesignSystemPreset.MOTO_MINIMAL -> if (dark) Color(0xFF1E1E22) else Color(0xFFEFECE6)
            }
        }

    val OneUiDivider: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            return when (LocalDesignPreset.current) {
                DesignSystemPreset.NORDIC_PRECISION -> if (dark) Color(0xFF283040) else Color(0xFFE2E8F0)
                DesignSystemPreset.MOTO_MINIMAL -> if (dark) Color(0xFF2A2A2E) else Color(0xFFE4E2DC)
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

    // Primary accent: bike-adaptive in Moto Minimal, crisp blue in Nordic Precision
    val OneUiBlue: Color
        @Composable
        @ReadOnlyComposable
        get() {
            val dark = isSystemInDarkTheme()
            val isKtm = LocalBikeProfile.current == BikeProfile.KTM_390_ADV_GEN3
            return if (LocalDesignPreset.current == DesignSystemPreset.MOTO_MINIMAL && isKtm) {
                if (dark) Color(0xFFFF7A1A) else Color(0xFFE55B00)
            } else {
                if (dark) Color(0xFF3B82F6) else Color(0xFF1E40AF)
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
    designPreset: DesignSystemPreset = DesignSystemPreset.NORDIC_PRECISION,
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
        LocalDesignPreset provides designPreset,
        LocalBikeProfile provides bikeProfile
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = OneUiAdaptiveShapes,
            content = content
        )
    }
}
