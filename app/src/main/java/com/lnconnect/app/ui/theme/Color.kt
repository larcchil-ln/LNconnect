package com.lnconnect.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, DARK, LIGHT }

enum class AccentPreset(
    val key: String,
    val label: String,
    val start: Color,
    val end: Color,
    val accent: Color
) {
    ELECTRIC_VIOLET(
        key = "electric_violet",
        label = "Ungu Elektrik",
        start = Color(0xFF7C5CFF),
        end = Color(0xFF00D4FF),
        accent = Color(0xFFFF5CA8)
    ),
    CYBER_ROSE(
        key = "cyber_rose",
        label = "Mawar Neon",
        start = Color(0xFFFF5CA8),
        end = Color(0xFF7C5CFF),
        accent = Color(0xFF00D4FF)
    ),
    EMERALD_PULSE(
        key = "emerald_pulse",
        label = "Zamrud Siber",
        start = Color(0xFF2EE6A6),
        end = Color(0xFF00D4FF),
        accent = Color(0xFF7C5CFF)
    );

    companion object {
        fun fromKey(key: String?): AccentPreset =
            entries.firstOrNull { it.key == key } ?: ELECTRIC_VIOLET
    }
}

@Immutable
data class AppColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val outline: Color,
    val outlineStrong: Color,
    val primaryStart: Color,
    val primaryEnd: Color,
    val accent: Color,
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
    val shimmerBase: Color,
    val shimmerHighlight: Color
) {
    val primaryBrush: Brush
        get() = Brush.linearGradient(listOf(primaryStart, primaryEnd))

    val accentBrush: Brush
        get() = Brush.linearGradient(listOf(primaryStart, accent, primaryEnd))

    val glassBorderBrush: Brush
        get() = Brush.linearGradient(listOf(glassBorderStart, glassBorderEnd))

    val glassHighlightBrush: Brush
        get() = Brush.verticalGradient(
            listOf(
                if (isDark) Color(0x2EFFFFFF) else Color(0x99FFFFFF),
                glassBorderStart.copy(alpha = if (isDark) 0.22f else 0.16f),
                glassBorderEnd.copy(alpha = if (isDark) 0.14f else 0.10f)
            )
        )
}

val DarkBaseColors = AppColors(
    isDark = true,
    background = Color(0xFF0B0B12),
    surface = Color(0xFF14141F),
    elevated = Color(0xFF1C1C2B),
    outline = Color(0x1AFFFFFF),
    outlineStrong = Color(0x33FFFFFF),
    primaryStart = Color(0xFF7C5CFF),
    primaryEnd = Color(0xFF00D4FF),
    accent = Color(0xFFFF5CA8),
    online = Color(0xFF2EE6A6),
    danger = Color(0xFFFF4D6D),
    warning = Color(0xFFFFB020),
    textPrimary = Color(0xFFF5F6FA),
    textSecondary = Color(0xFFB4B7C9),
    textMuted = Color(0xFF7A7E96),
    glassBackground = Color(0xCC14141F),
    glassBorderStart = Color(0x4D7C5CFF),
    glassBorderEnd = Color(0x3300D4FF),
    incomingBubble = Color(0xFF1C1C2B),
    shimmerBase = Color(0xFF181826),
    shimmerHighlight = Color(0xFF26263A)
)

val LightBaseColors = AppColors(
    isDark = false,
    background = Color(0xFFF6F7FB),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFEDF0F7),
    outline = Color(0x1414141F),
    outlineStrong = Color(0x2914141F),
    primaryStart = Color(0xFF6B4BFF),
    primaryEnd = Color(0xFF00AEE6),
    accent = Color(0xFFE93E8F),
    online = Color(0xFF12B886),
    danger = Color(0xFFE03156),
    warning = Color(0xFFE69100),
    textPrimary = Color(0xFF11131C),
    textSecondary = Color(0xFF4E546B),
    textMuted = Color(0xFF7C829B),
    glassBackground = Color(0xE6FFFFFF),
    glassBorderStart = Color(0x406B4BFF),
    glassBorderEnd = Color(0x3300AEE6),
    incomingBubble = Color(0xFFEDF0F7),
    shimmerBase = Color(0xFFE6E9F2),
    shimmerHighlight = Color(0xFFF4F6FC)
)

val LocalAppColors = staticCompositionLocalOf { DarkBaseColors }
