package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Centralized theme tokens for DocMind Home Screen matching the reference dark UI design.
 * Keeps styling consistent without hardcoding ad-hoc values across composables.
 */
object HomeThemeTokens {
    // ─── Backgrounds ──────────────────────────────────────────────────────────
    val BackgroundDark = Color(0xFF080C14)
    val BackgroundAuraCenter = Color(0xFF0E1E38)
    val BackgroundAuraOuter = Color(0xFF080C14)

    // ─── Header Elements ──────────────────────────────────────────────────────
    val HeaderIconCircleBg = Color(0xFF141C2A)
    val HeaderIconBorder = Color(0xFF1F2B3E)
    val HeaderIconTint = Color(0xFFCFD6E2)
    val HeaderNotificationDot = Color(0xFF38BDF8) // Vibrant sky-cyan

    val HeaderTitleText = Color(0xFFFFFFFF)
    val HeaderSubtitleText = Color(0xFF8E9BAE)

    // ─── Search Bar ───────────────────────────────────────────────────────────
    val SearchBarBg = Color(0xFF101725)
    val SearchBarBorder = Color(0xFF1D293E)
    val SearchPlaceholder = Color(0xFF7E8B9F)
    val SearchIconTint = Color(0xFF64748B)
    val SearchFilterTint = Color(0xFF8E9BAE)
    val SearchBarShape = RoundedCornerShape(26.dp)

    // ─── Quick Actions ────────────────────────────────────────────────────────
    val ActionCardShape = RoundedCornerShape(18.dp)

    // Add Card
    val ActionAddBg = Color(0xFF111A29)
    val ActionAddBorder = Color(0xFF1B273D)
    val ActionAddIconCircle = Color(0xFF192B45)
    val ActionAddIconTint = Color(0xFF38BDF8)

    // Scan Card
    val ActionScanBg = Color(0xFF171324)
    val ActionScanBorder = Color(0xFF281F3B)
    val ActionScanIconCircle = Color(0xFF2E1C44)
    val ActionScanIconTint = Color(0xFFC084FC)

    // Ask AI Card
    val ActionAiGradient = Brush.horizontalGradient(
        listOf(
            Color(0xFF2563EB),
            Color(0xFF1D4ED8)
        )
    )
    val ActionAiBorder = Color(0xFF3B82F6)
    val ActionAiIconCircle = Color(0x33FFFFFF)
    val ActionAiIconTint = Color(0xFFFFFFFF)

    val ActionTitleText = Color(0xFFFFFFFF)
    val ActionSubtitleText = Color(0xFF8E9BAE)

    // ─── Hero Banner ──────────────────────────────────────────────────────────
    val HeroGradient = Brush.horizontalGradient(
        listOf(
            Color(0xFF0E2243),
            Color(0xFF132F5C)
        )
    )
    val HeroBorder = Color(0xFF1B3B6B)
    val HeroShape = RoundedCornerShape(22.dp)
    val HeroTitleKnowledge = Color(0xFF38BDF8) // "knowledge." highlighted in bright blue
    val HeroSubtitleText = Color(0xFF94A3B8)

    // ─── Recent Documents Empty State ─────────────────────────────────────────
    val EmptyContainerBg = Color(0xFF0B1320)
    val EmptyDashedBorder = Color(0xFF1A2B42)
    val EmptyContainerShape = RoundedCornerShape(22.dp)
    val EmptyTitleText = Color(0xFFFFFFFF)
    val EmptyBodyText = Color(0xFF8E9BAE)
    val EmptyButtonBg = Color(0xFF6BA3FF) // Soft bright sky-blue CTA pill
    val EmptyButtonText = Color(0xFF091424) // Deep navy text on sky-blue pill
    val EmptyButtonShape = RoundedCornerShape(24.dp)

    // ─── Category Cards (Types & Categories) ──────────────────────────────────
    val CategoryCardShape = RoundedCornerShape(16.dp)

    // All
    val CatAllBg = Color(0xFF101A2A)
    val CatAllBorder = Color(0xFF1B2A40)
    val CatAllIconTint = Color(0xFF3B82F6)
    val CatAllIconCircle = Color(0xFF1A2D48)

    // PDFs
    val CatPdfBg = Color(0xFF201319)
    val CatPdfBorder = Color(0xFF331C26)
    val CatPdfIconTint = Color(0xFFEF4444)
    val CatPdfIconCircle = Color(0xFF381A25)

    // Notes
    val CatNoteBg = Color(0xFF10211D)
    val CatNoteBorder = Color(0xFF18362E)
    val CatNoteIconTint = Color(0xFF10B981)
    val CatNoteIconCircle = Color(0xFF15332A)

    // Images
    val CatImageBg = Color(0xFF221912)
    val CatImageBorder = Color(0xFF36251A)
    val CatImageIconTint = Color(0xFFF59E0B)
    val CatImageIconCircle = Color(0xFF362417)

    // Others
    val CatOtherBg = Color(0xFF1D1329)
    val CatOtherBorder = Color(0xFF2F1D42)
    val CatOtherIconTint = Color(0xFFA855F7)
    val CatOtherIconCircle = Color(0xFF2F1A44)

    val CatTitleText = Color(0xFFFFFFFF)
    val CatCountText = Color(0xFF7E8B9F)

    // ─── Section Headers ──────────────────────────────────────────────────────
    val SectionTitleText = Color(0xFFFFFFFF)
    val SectionViewAllText = Color(0xFF38BDF8)

    // ─── Bottom Navigation ────────────────────────────────────────────────────
    val BottomNavBg = Color(0xFF0C1322)
    val BottomNavBorder = Color(0xFF1A283E)
    val BottomNavShape = RoundedCornerShape(32.dp)
    val BottomNavSelectedPill = Color(0xFF1A355A)
    val BottomNavSelectedTint = Color(0xFF38BDF8)
    val BottomNavUnselectedTint = Color(0xFF64748B)
}
