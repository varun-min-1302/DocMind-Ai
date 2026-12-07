package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.AppColorTheme

/**
 * Swiss Archival Design System ("Editorial Paper & Ink")
 * Dual-mode palette synced with Settings (Light Warm Alabaster + Dark Warm Charcoal),
 * hairline borders, tabular monospace metadata, and crisp International Orange accent.
 */
@Immutable
data class SwissPalette(
    val isDark: Boolean,
    val canvas: Color,
    val paper: Color,
    val paperSubtle: Color,
    val paperRecessed: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val hairline: Color,
    val hairlineSubtle: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSubtle: Color,
    val accentBorder: Color,
    val badgeBg: Color,
    val badgeInk: Color,
    val emerald: Color,
    val emeraldSubtle: Color,
    val amber: Color,
    val amberSubtle: Color,
    val danger: Color,
    val dangerSubtle: Color,
)

val SwissLightPalette = SwissPalette(
    isDark = false,
    canvas = Color(0xFFF7F5F0),
    paper = Color(0xFFFFFFFF),
    paperSubtle = Color(0xFFFAF9F6),
    paperRecessed = Color(0xFFF0EDE5),
    ink = Color(0xFF141413),
    inkSecondary = Color(0xFF5C5B57),
    inkMuted = Color(0xFF706F6A),
    hairline = Color(0xFFDFDCD3),
    hairlineSubtle = Color(0xFFEFECE5),
    accent = Color(0xFFD94E28),
    onAccent = Color(0xFFFFFFFF),
    accentSubtle = Color(0xFFFDF3EF),
    accentBorder = Color(0xFFF2B8A6),
    badgeBg = Color(0xFF141413),
    badgeInk = Color(0xFFF7F5F0),
    emerald = Color(0xFF1F7A54),
    emeraldSubtle = Color(0xFFECF7F1),
    amber = Color(0xFFB45309),
    amberSubtle = Color(0xFFFEF6EA),
    danger = Color(0xFFB91C1C),
    dangerSubtle = Color(0xFFFEF2F2),
)

val SwissDarkPalette = SwissPalette(
    isDark = true,
    canvas = Color(0xFF121211),
    paper = Color(0xFF1C1C1A),
    paperSubtle = Color(0xFF232220),
    paperRecessed = Color(0xFF161614),
    ink = Color(0xFFF5F3EE),
    inkSecondary = Color(0xFFB3B0A8),
    inkMuted = Color(0xFF85827A),
    hairline = Color(0xFF2E2D2A),
    hairlineSubtle = Color(0xFF242320),
    accent = Color(0xFFE8623C),
    onAccent = Color(0xFFFFFFFF),
    accentSubtle = Color(0xFF2E1D17),
    accentBorder = Color(0xFF613527),
    badgeBg = Color(0xFFF5F3EE),
    badgeInk = Color(0xFF121211),
    emerald = Color(0xFF52B788),
    emeraldSubtle = Color(0xFF142920),
    amber = Color(0xFFF59E0B),
    amberSubtle = Color(0xFF2A2112),
    danger = Color(0xFFF87171),
    dangerSubtle = Color(0xFF2D1616),
)

fun swissPaletteFor(colorTheme: AppColorTheme, dark: Boolean): SwissPalette {
    val base = if (dark) SwissDarkPalette else SwissLightPalette
    if (colorTheme == AppColorTheme.DOCMIND) return base

    val customAccent = when (colorTheme) {
        AppColorTheme.OCEAN -> if (dark) Color(0xFF38BDF8) else Color(0xFF026AA7)
        AppColorTheme.LAVENDER -> if (dark) Color(0xFFB4A5FF) else Color(0xFF5B4E9E)
        AppColorTheme.FOREST -> if (dark) Color(0xFF6EE7B7) else Color(0xFF2D6A4F)
        AppColorTheme.SUNSET -> if (dark) Color(0xFFFB923C) else Color(0xFFC2410C)
        AppColorTheme.MONOCHROME -> if (dark) Color(0xFFE5E5E5) else Color(0xFF262626)
        AppColorTheme.DOCMIND -> base.accent
    }
    val customOnAccent = if (colorTheme == AppColorTheme.MONOCHROME && dark) Color(0xFF141413) else Color.White
    return base.copy(
        accent = customAccent,
        onAccent = customOnAccent,
        accentSubtle = customAccent.copy(alpha = if (dark) 0.16f else 0.09f),
        accentBorder = customAccent.copy(alpha = if (dark) 0.42f else 0.30f),
    )
}

val LocalSwissPalette = staticCompositionLocalOf { SwissLightPalette }

object SwissArchival {
    val palette: SwissPalette
        @Composable get() = LocalSwissPalette.current

    val HairlineWidth = 0.85.dp
    val CardShape = RoundedCornerShape(16.dp)
    val SmallCardShape = RoundedCornerShape(12.dp)
    val CoverShape = RoundedCornerShape(10.dp)
    val MiniCoverShape = RoundedCornerShape(5.dp)
    val PillShape = RoundedCornerShape(999.dp)
    val SheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    fun monoLabel(
        color: Color,
        fontSizeSp: Float = 10.5f,
        fontWeight: FontWeight = FontWeight.Medium,
        letterSpacingSp: Float = 0.6f,
    ) = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = fontWeight,
        fontSize = fontSizeSp.sp,
        letterSpacing = letterSpacingSp.sp,
        color = color
    )
}
