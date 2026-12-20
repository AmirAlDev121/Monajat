package com.amiral.monajat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.amiral.monajat.R

/** Same palette as the approved HTML mockup. */
@Immutable
data class Palette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val text: Color,
    val muted: Color,
    val gold: Color,
    val goldSoft: Color,
    val line: Color,
    val ok: Color,
    val danger: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val isDark: Boolean,
)

val LightPalette = Palette(
    bg = Color(0xFFFBF6EA),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFF4ECD8),
    text = Color(0xFF2B2418),
    muted = Color(0xFF7A6E58),
    gold = Color(0xFFB8892B),
    goldSoft = Color(0xFFF1E1B5),
    line = Color(0xFFE8DDC3),
    ok = Color(0xFF4E8B5F),
    danger = Color(0xFFB5483A),
    heroStart = Color(0xFFC99A38),
    heroEnd = Color(0xFF8E6A1C),
    isDark = false,
)

val DarkPalette = Palette(
    bg = Color(0xFF171B22),
    surface = Color(0xFF212733),
    surface2 = Color(0xFF2A3141),
    text = Color(0xFFEEE9DC),
    muted = Color(0xFF9AA1B0),
    gold = Color(0xFFD9AE55),
    goldSoft = Color(0xFF3A3524),
    line = Color(0xFF323A4B),
    ok = Color(0xFF6DB382),
    danger = Color(0xFFE07B6B),
    heroStart = Color(0xFF6C5320),
    heroEnd = Color(0xFF3B2E12),
    isDark = true,
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val VazirFont = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_medium, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_extrabold, FontWeight.ExtraBold),
)

private fun TextStyle.v(): TextStyle = copy(fontFamily = VazirFont)

private fun vazirTypography(): Typography {
    val b = Typography()
    return Typography(
        displayLarge = b.displayLarge.v(),
        displayMedium = b.displayMedium.v(),
        displaySmall = b.displaySmall.v(),
        headlineLarge = b.headlineLarge.v(),
        headlineMedium = b.headlineMedium.v(),
        headlineSmall = b.headlineSmall.v(),
        titleLarge = b.titleLarge.v(),
        titleMedium = b.titleMedium.v(),
        titleSmall = b.titleSmall.v(),
        bodyLarge = b.bodyLarge.v(),
        bodyMedium = b.bodyMedium.v(),
        bodySmall = b.bodySmall.v(),
        labelLarge = b.labelLarge.v(),
        labelMedium = b.labelMedium.v(),
        labelSmall = b.labelSmall.v(),
    )
}

/** [darkOverride] null = follow the system. The whole app is forced to RTL. */
@Composable
fun MonajatTheme(darkOverride: Boolean?, content: @Composable () -> Unit) {
    val dark = darkOverride ?: isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.gold, onPrimary = Color.White,
            background = p.bg, onBackground = p.text,
            surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surface2, onSurfaceVariant = p.muted,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2,
            outline = p.muted, outlineVariant = p.line,
            error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.gold, onPrimary = Color.White,
            background = p.bg, onBackground = p.text,
            surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surface2, onSurfaceVariant = p.muted,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2,
            outline = p.muted, outlineVariant = p.line,
            error = p.danger,
        )
    }
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(colorScheme = scheme, typography = vazirTypography(), content = content)
    }
}

val palette: Palette
    @Composable get() = LocalPalette.current
