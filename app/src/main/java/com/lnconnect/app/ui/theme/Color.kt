package com.lnconnect.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class AccentPreset(
    val key: String,
    val label: String,
    val subtitle: String,
    val start: Color,
    val end: Color,
    val accent: Color,
    val lightBgPreview: Color,
    val darkBgPreview: Color,
    val bubbleLightPreview: Color,
    val usesWallpaperBackdrop: Boolean = false
) {
    FOREST_EMERALD(
        key = "forest_emerald",
        label = "Noir Green",
        subtitle = "Hitam, putih & hijau premium",
        start = Color(0xFF0B4D32),
        end = Color(0xFF1B9A62),
        accent = Color(0xFF34D27B),
        lightBgPreview = Color(0xFFF7F7F5),
        darkBgPreview = Color(0xFF000000),
        bubbleLightPreview = Color(0xFFFFFFFF)
    ),
    EMERALD_PULSE(
        key = "emerald_pulse",
        label = "Emerald",
        subtitle = "Zamrud botani segar",
        start = Color(0xFF047857),
        end = Color(0xFF10B981),
        accent = Color(0xFF0D9488),
        lightBgPreview = Color(0xFFEEFBF4),
        darkBgPreview = Color(0xFF051610),
        bubbleLightPreview = Color(0xFFE0F6EB)
    ),
    MINT_BREEZE(
        key = "mint_breeze",
        label = "Mint",
        subtitle = "Mint sejuk & giok cerah",
        start = Color(0xFF0A6C63),
        end = Color(0xFF14B8A6),
        accent = Color(0xFF22C55E),
        lightBgPreview = Color(0xFFEAF9F6),
        darkBgPreview = Color(0xFF041615),
        bubbleLightPreview = Color(0xFFD7F2EC)
    ),
    OCEAN_MIST(
        key = "ocean_mist",
        label = "Ocean Mist",
        subtitle = "Deep Teal & kabut samudra",
        start = Color(0xFF063B40),
        end = Color(0xFF167B80),
        accent = Color(0xFF2DD4BF),
        lightBgPreview = Color(0xFFE5F2F3),
        darkBgPreview = Color(0xFF041517),
        bubbleLightPreview = Color(0xFFD6ECEE),
        usesWallpaperBackdrop = true
    );

    companion object {
        fun fromKey(key: String?): AccentPreset = when (key) {
            "forest_emerald" -> FOREST_EMERALD
            "emerald_pulse" -> EMERALD_PULSE
            "mint_breeze", "electric_violet" -> MINT_BREEZE
            "ocean_mist", "cyber_rose" -> OCEAN_MIST
            else -> FOREST_EMERALD
        }
    }
}

@Immutable
data class AppColors(
    val isDark: Boolean,
    val preset: AccentPreset,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val outline: Color,
    val outlineStrong: Color,
    val primaryStart: Color,
    val primaryEnd: Color,
    val accent: Color,
    val iconPrimary: Color,
    val iconSecondary: Color,
    val online: Color,
    val danger: Color,
    val warning: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val glassBackground: Color,
    val glassBorderStart: Color,
    val glassBorderEnd: Color,
    val incomingBubble: Color,
    val incomingBubbleBorder: Color,
    val outgoingBubbleStart: Color,
    val outgoingBubbleEnd: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val useOceanMistBackdrop: Boolean
) {
    val primaryBrush: Brush
        get() = Brush.linearGradient(listOf(primaryStart, primaryEnd))

    val outgoingBubbleBrush: Brush
        get() = Brush.linearGradient(listOf(outgoingBubbleStart, outgoingBubbleEnd))

    val accentBrush: Brush
        get() = Brush.linearGradient(listOf(primaryStart, accent, primaryEnd))

    val glassBorderBrush: Brush
        get() = Brush.linearGradient(listOf(glassBorderStart, glassBorderEnd))

    val glassHighlightBrush: Brush
        get() = Brush.verticalGradient(
            listOf(
                if (isDark) Color(0x2EFFFFFF) else Color(0xFFFFFFFF),
                glassBorderStart.copy(alpha = if (isDark) 0.24f else 0.16f),
                glassBorderEnd.copy(alpha = if (isDark) 0.16f else 0.10f)
            )
        )
}

fun paletteFor(preset: AccentPreset, isDark: Boolean): AppColors = when (preset) {
    AccentPreset.FOREST_EMERALD -> if (isDark) {
        // Premium Noir: hitam pekat + putih + hijau zamrud
        AppColors(
            isDark = true,
            preset = preset,
            background = Color(0xFF000000),
            surface = Color(0xFF0C0C0C),
            elevated = Color(0xFF171717),
            outline = Color(0x1FFFFFFF),
            outlineStrong = Color(0x38FFFFFF),
            primaryStart = Color(0xFF0B4D32),
            primaryEnd = Color(0xFF1B9A62),
            accent = Color(0xFF34D27B),
            iconPrimary = Color(0xFF34D27B),
            iconSecondary = Color(0xFFB8E9CF),
            online = Color(0xFF22C55E),
            danger = Color(0xFFFF4D6D),
            warning = Color(0xFFFFB020),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB9B9B9),
            textMuted = Color(0xFF7C7C7C),
            glassBackground = Color(0xE6101010),
            glassBorderStart = Color(0x33FFFFFF),
            glassBorderEnd = Color(0x1A34D27B),
            incomingBubble = Color(0xFF1A1A1A),
            incomingBubbleBorder = Color(0x14FFFFFF),
            outgoingBubbleStart = Color(0xFF0B4D32),
            outgoingBubbleEnd = Color(0xFF17895A),
            shimmerBase = Color(0xFF141414),
            shimmerHighlight = Color(0xFF222222),
            useOceanMistBackdrop = false
        )
    } else {
        AppColors(
            isDark = false,
            preset = preset,
            background = Color(0xFFF7F7F5),
            surface = Color(0xFFFFFFFF),
            elevated = Color(0xFFEFEFEC),
            outline = Color(0x1A000000),
            outlineStrong = Color(0x2E000000),
            primaryStart = Color(0xFF0B4D32),
            primaryEnd = Color(0xFF1B9A62),
            accent = Color(0xFF16A34A),
            iconPrimary = Color(0xFF0B4D32),
            iconSecondary = Color(0xFF1B7F54),
            online = Color(0xFF22C55E),
            danger = Color(0xFFD92D4B),
            warning = Color(0xFFD97706),
            textPrimary = Color(0xFF0A0A0A),
            textSecondary = Color(0xFF4A4A4A),
            textMuted = Color(0xFF808080),
            glassBackground = Color(0xF5FFFFFF),
            glassBorderStart = Color(0x24000000),
            glassBorderEnd = Color(0x1A16A34A),
            incomingBubble = Color(0xFFFFFFFF),
            incomingBubbleBorder = Color(0xFFE4E4E0),
            outgoingBubbleStart = Color(0xFF0B4D32),
            outgoingBubbleEnd = Color(0xFF17895A),
            shimmerBase = Color(0xFFE8E8E4),
            shimmerHighlight = Color(0xFFF5F5F2),
            useOceanMistBackdrop = false
        )
    }

    AccentPreset.EMERALD_PULSE -> if (isDark) {
        AppColors(
            isDark = true,
            preset = preset,
            background = Color(0xFF051610),
            surface = Color(0xFF0A231A),
            elevated = Color(0xFF113226),
            outline = Color(0x2434D399),
            outlineStrong = Color(0x4734D399),
            primaryStart = Color(0xFF047857),
            primaryEnd = Color(0xFF10B981),
            accent = Color(0xFF2DD4BF),
            iconPrimary = Color(0xFF34D399),
            iconSecondary = Color(0xFF5EEAD4),
            online = Color(0xFF2EE6A6),
            danger = Color(0xFFFF4D6D),
            warning = Color(0xFFFFB020),
            textPrimary = Color(0xFFF0FAF5),
            textSecondary = Color(0xFFACD1C2),
            textMuted = Color(0xFF719B8B),
            glassBackground = Color(0xE00A231A),
            glassBorderStart = Color(0x5210B981),
            glassBorderEnd = Color(0x382DD4BF),
            incomingBubble = Color(0xFF113226),
            incomingBubbleBorder = Color(0x3834D399),
            outgoingBubbleStart = Color(0xFF046C4E),
            outgoingBubbleEnd = Color(0xFF0E9F72),
            shimmerBase = Color(0xFF0E2920),
            shimmerHighlight = Color(0xFF184234),
            useOceanMistBackdrop = false
        )
    } else {
        AppColors(
            isDark = false,
            preset = preset,
            background = Color(0xFFEEFBF4),
            surface = Color(0xFFFAFFFC),
            elevated = Color(0xFFD9F3E6),
            outline = Color(0x1F047857),
            outlineStrong = Color(0x38047857),
            primaryStart = Color(0xFF047857),
            primaryEnd = Color(0xFF10B981),
            accent = Color(0xFF0D9488),
            iconPrimary = Color(0xFF047857),
            iconSecondary = Color(0xFF0D9488),
            online = Color(0xFF059669),
            danger = Color(0xFFD92D4B),
            warning = Color(0xFFD97706),
            textPrimary = Color(0xFF062319),
            textSecondary = Color(0xFF2F5E4D),
            textMuted = Color(0xFF5C8A79),
            glassBackground = Color(0xF5FAFFFC),
            glassBorderStart = Color(0x33047857),
            glassBorderEnd = Color(0x2E10B981),
            incomingBubble = Color(0xFFE0F6EB),
            incomingBubbleBorder = Color(0xFFB7E5CE),
            outgoingBubbleStart = Color(0xFF046C4E),
            outgoingBubbleEnd = Color(0xFF0EA373),
            shimmerBase = Color(0xFFD3EFE1),
            shimmerHighlight = Color(0xFFEAF9F1),
            useOceanMistBackdrop = false
        )
    }

    AccentPreset.MINT_BREEZE -> if (isDark) {
        AppColors(
            isDark = true,
            preset = preset,
            background = Color(0xFF041615),
            surface = Color(0xFF092220),
            elevated = Color(0xFF10322F),
            outline = Color(0x265EEAD4),
            outlineStrong = Color(0x4A5EEAD4),
            primaryStart = Color(0xFF0D7A70),
            primaryEnd = Color(0xFF14B8A6),
            accent = Color(0xFF6EE7B7),
            iconPrimary = Color(0xFF5EEAD4),
            iconSecondary = Color(0xFF6EE7B7),
            online = Color(0xFF34D399),
            danger = Color(0xFFFF4D6D),
            warning = Color(0xFFFFB020),
            textPrimary = Color(0xFFEDFAF8),
            textSecondary = Color(0xFFA7D4CE),
            textMuted = Color(0xFF6BA099),
            glassBackground = Color(0xE0092220),
            glassBorderStart = Color(0x5214B8A6),
            glassBorderEnd = Color(0x3D6EE7B7),
            incomingBubble = Color(0xFF10322F),
            incomingBubbleBorder = Color(0x3D5EEAD4),
            outgoingBubbleStart = Color(0xFF0A665E),
            outgoingBubbleEnd = Color(0xFF11998E),
            shimmerBase = Color(0xFF0C2A27),
            shimmerHighlight = Color(0xFF15433F),
            useOceanMistBackdrop = false
        )
    } else {
        AppColors(
            isDark = false,
            preset = preset,
            background = Color(0xFFEAF9F6),
            surface = Color(0xFFF7FEFC),
            elevated = Color(0xFFD4F2EC),
            outline = Color(0x210A6C63),
            outlineStrong = Color(0x380A6C63),
            primaryStart = Color(0xFF0A6C63),
            primaryEnd = Color(0xFF129C8E),
            accent = Color(0xFF10B981),
            iconPrimary = Color(0xFF0A6C63),
            iconSecondary = Color(0xFF129C8E),
            online = Color(0xFF10B981),
            danger = Color(0xFFD92D4B),
            warning = Color(0xFFD97706),
            textPrimary = Color(0xFF052422),
            textSecondary = Color(0xFF2B615C),
            textMuted = Color(0xFF588D87),
            glassBackground = Color(0xF5F7FEFC),
            glassBorderStart = Color(0x330A6C63),
            glassBorderEnd = Color(0x3014B8A6),
            incomingBubble = Color(0xFFD8F3EC),
            incomingBubbleBorder = Color(0xFFB0E3D7),
            outgoingBubbleStart = Color(0xFF085C54),
            outgoingBubbleEnd = Color(0xFF0E8E81),
            shimmerBase = Color(0xFFCDEEE7),
            shimmerHighlight = Color(0xFFE6F9F5),
            useOceanMistBackdrop = false
        )
    }

    AccentPreset.OCEAN_MIST -> if (isDark) {
        AppColors(
            isDark = true,
            preset = preset,
            background = Color(0xFF041517),
            surface = Color(0xCC082225),
            elevated = Color(0xE6103236),
            outline = Color(0x294FD1C5),
            outlineStrong = Color(0x4D4FD1C5),
            primaryStart = Color(0xFF094B50),
            primaryEnd = Color(0xFF17878B),
            accent = Color(0xFF4FD1C5),
            iconPrimary = Color(0xFF4FD1C5),
            iconSecondary = Color(0xFF81E6D9),
            online = Color(0xFF2EE6A6),
            danger = Color(0xFFFF4D6D),
            warning = Color(0xFFFFB020),
            textPrimary = Color(0xFFECF8F9),
            textSecondary = Color(0xFFA7CFD3),
            textMuted = Color(0xFF6B9BA0),
            glassBackground = Color(0xD6082225),
            glassBorderStart = Color(0x5217878B),
            glassBorderEnd = Color(0x3D4FD1C5),
            incomingBubble = Color(0xE8113438),
            incomingBubbleBorder = Color(0x474FD1C5),
            outgoingBubbleStart = Color(0xFF063B40),
            outgoingBubbleEnd = Color(0xFF14797E),
            shimmerBase = Color(0xFF0C2B2E),
            shimmerHighlight = Color(0xFF15454A),
            useOceanMistBackdrop = true
        )
    } else {
        AppColors(
            isDark = false,
            preset = preset,
            background = Color(0xFFE5F2F3),
            surface = Color(0xEBFAFCFC),
            elevated = Color(0xFFD3E9EB),
            outline = Color(0x21063B40),
            outlineStrong = Color(0x3D063B40),
            primaryStart = Color(0xFF063B40),
            primaryEnd = Color(0xFF14797E),
            accent = Color(0xFF0D9488),
            iconPrimary = Color(0xFF063B40),
            iconSecondary = Color(0xFF14797E),
            online = Color(0xFF0F9D76),
            danger = Color(0xFFD92D4B),
            warning = Color(0xFFD97706),
            textPrimary = Color(0xFF052124),
            textSecondary = Color(0xFF2E595E),
            textMuted = Color(0xFF5A8489),
            glassBackground = Color(0xECF7FCFC),
            glassBorderStart = Color(0x33063B40),
            glassBorderEnd = Color(0x2E14797E),
            incomingBubble = Color(0xF5FFFFFF),
            incomingBubbleBorder = Color(0xFFB8DCE0),
            outgoingBubbleStart = Color(0xFF063B40),
            outgoingBubbleEnd = Color(0xFF14797E),
            shimmerBase = Color(0xFFCDE3E6),
            shimmerHighlight = Color(0xFFE8F4F5),
            useOceanMistBackdrop = true
        )
    }
}

val DarkBaseColors = paletteFor(AccentPreset.FOREST_EMERALD, isDark = true)
val LightBaseColors = paletteFor(AccentPreset.FOREST_EMERALD, isDark = false)

val LocalAppColors = staticCompositionLocalOf { LightBaseColors }
