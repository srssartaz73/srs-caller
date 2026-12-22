package com.srs.darkspace.caller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class SrsThemeId(val label: String, val subtitle: String, val isDark: Boolean) {
    ROYAL_GOLD("SRS Royal Gold", "10th TopperAdda luxury black-gold", true),
    PHANTOM_HACKER("Phantom Hacker", "Pitch black cyber-stealth crimson", true),
    STONE_LIGHT("Stone Light", "Minimal monochrome light", false),
    MIDNIGHT_SLATE("Midnight Slate", "Deep slate with ice blue", true)
}

@Immutable
data class SrsPalette(
    val id: SrsThemeId,
    val isDark: Boolean,
    val background: Color,
    val backgroundGlow: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val borderAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentDark: Color,
    val callGreen: Color,
    val endRed: Color,
    val whatsappGreen: Color,
    val activePillBg: Color,
    val activePillText: Color,
    val badgeTag: String
) {
    val goldBrush: Brush
        get() = Brush.horizontalGradient(listOf(accent, accentDark))

    val bgBrush: Brush
        get() = Brush.verticalGradient(listOf(backgroundGlow, background, background))
}

val RoyalGoldPalette = SrsPalette(
    id = SrsThemeId.ROYAL_GOLD,
    isDark = true,
    background = Color(0xFF070709),
    backgroundGlow = Color(0xFF1A1508),
    surface = Color(0xFF11100C),
    surfaceAlt = Color(0xFF181611),
    border = Color(0xFF2E2614),
    borderAccent = Color(0xFFD4AF37),
    textPrimary = Color(0xFFF8F5EC),
    textSecondary = Color(0xFFA89E84),
    accent = Color(0xFFF5D57A),
    accentDark = Color(0xFFB88A1E),
    callGreen = Color(0xFF16A34A),
    endRed = Color(0xFFE53935),
    whatsappGreen = Color(0xFF22C55E),
    activePillBg = Color(0xFFD4AF37),
    activePillText = Color(0xFF0A0906),
    badgeTag = "SRS // GOLD EDITION"
)

val PhantomHackerPalette = SrsPalette(
    id = SrsThemeId.PHANTOM_HACKER,
    isDark = true,
    background = Color(0xFF040406),
    backgroundGlow = Color(0xFF160508),
    surface = Color(0xFF0C0C10),
    surfaceAlt = Color(0xFF13131A),
    border = Color(0xFF2B1218),
    borderAccent = Color(0xFFFF1744),
    textPrimary = Color(0xFFEAFFF1),
    textSecondary = Color(0xFF7D8C85),
    accent = Color(0xFF00FF88),
    accentDark = Color(0xFF00B862),
    callGreen = Color(0xFF00C853),
    endRed = Color(0xFFFF1744),
    whatsappGreen = Color(0xFF00E676),
    activePillBg = Color(0xFFFF1744),
    activePillText = Color(0xFFFFFFFF),
    badgeTag = "SYS://DARKSPACE_TERM"
)

val StoneLightPalette = SrsPalette(
    id = SrsThemeId.STONE_LIGHT,
    isDark = false,
    background = Color(0xFFF6F6F4),
    backgroundGlow = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEEEEEC),
    border = Color(0xFFE3E3DC),
    borderAccent = Color(0xFF111111),
    textPrimary = Color(0xFF111111),
    textSecondary = Color(0xFF666666),
    accent = Color(0xFF111111),
    accentDark = Color(0xFF333333),
    callGreen = Color(0xFF15803D),
    endRed = Color(0xFFD91E18),
    whatsappGreen = Color(0xFF16A34A),
    activePillBg = Color(0xFF111111),
    activePillText = Color(0xFFFFFFFF),
    badgeTag = "SRS.CALLER // CLEAN"
)

val MidnightSlatePalette = SrsPalette(
    id = SrsThemeId.MIDNIGHT_SLATE,
    isDark = true,
    background = Color(0xFF0F172A),
    backgroundGlow = Color(0xFF152238),
    surface = Color(0xFF1E293B),
    surfaceAlt = Color(0xFF273449),
    border = Color(0xFF334155),
    borderAccent = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    accent = Color(0xFF38BDF8),
    accentDark = Color(0xFF0284C7),
    callGreen = Color(0xFF10B981),
    endRed = Color(0xFFF43F5E),
    whatsappGreen = Color(0xFF22C55E),
    activePillBg = Color(0xFF38BDF8),
    activePillText = Color(0xFF0F172A),
    badgeTag = "SRS // SLATE OS"
)

fun paletteFor(id: SrsThemeId): SrsPalette = when (id) {
    SrsThemeId.ROYAL_GOLD -> RoyalGoldPalette
    SrsThemeId.PHANTOM_HACKER -> PhantomHackerPalette
    SrsThemeId.STONE_LIGHT -> StoneLightPalette
    SrsThemeId.MIDNIGHT_SLATE -> MidnightSlatePalette
}

val LocalSrsPalette = staticCompositionLocalOf { RoyalGoldPalette }

@Composable
fun SrsCallerTheme(themeId: SrsThemeId, content: @Composable () -> Unit) {
    val palette = paletteFor(themeId)
    CompositionLocalProvider(LocalSrsPalette provides palette) {
        content()
    }
}
