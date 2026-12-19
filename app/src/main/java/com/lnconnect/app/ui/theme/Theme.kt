package com.lnconnect.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

object LNTheme {
    val colors: AppColors
        @Composable get() = LocalAppColors.current

    val spacing: LNSpacing
        @Composable get() = LocalAppSpacing.current

    val shapes: LNShapes
        @Composable get() = LocalAppShapes.current
}

@Composable
fun LNConnectTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    accentPreset: AccentPreset = AccentPreset.FOREST_EMERALD,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val targetColors = paletteFor(accentPreset, isDark)
    val themeAnimSpec = AppMotion.standardTween<Color>(AppMotion.NormalMs)

    val animBg by animateColorAsState(targetColors.background, themeAnimSpec, label = "theme_bg")
    val animSurface by animateColorAsState(targetColors.surface, themeAnimSpec, label = "theme_surface")
    val animElevated by animateColorAsState(targetColors.elevated, themeAnimSpec, label = "theme_elevated")
    val animPrimaryStart by animateColorAsState(targetColors.primaryStart, themeAnimSpec, label = "theme_p1")
    val animPrimaryEnd by animateColorAsState(targetColors.primaryEnd, themeAnimSpec, label = "theme_p2")
    val animAccent by animateColorAsState(targetColors.accent, themeAnimSpec, label = "theme_accent")
    val animIconPrimary by animateColorAsState(targetColors.iconPrimary, themeAnimSpec, label = "theme_icon1")
    val animIconSecondary by animateColorAsState(targetColors.iconSecondary, themeAnimSpec, label = "theme_icon2")
    val animIncomingBubble by animateColorAsState(targetColors.incomingBubble, themeAnimSpec, label = "theme_in_bubble")
    val animIncomingBorder by animateColorAsState(targetColors.incomingBubbleBorder, themeAnimSpec, label = "theme_in_border")
    val animOutgoingStart by animateColorAsState(targetColors.outgoingBubbleStart, themeAnimSpec, label = "theme_out_1")
    val animOutgoingEnd by animateColorAsState(targetColors.outgoingBubbleEnd, themeAnimSpec, label = "theme_out_2")
    val animGlassBg by animateColorAsState(targetColors.glassBackground, themeAnimSpec, label = "theme_glass_bg")

    val appColors = targetColors.copy(
        background = animBg,
        surface = animSurface,
        elevated = animElevated,
        primaryStart = animPrimaryStart,
        primaryEnd = animPrimaryEnd,
        accent = animAccent,
        iconPrimary = animIconPrimary,
        iconSecondary = animIconSecondary,
        incomingBubble = animIncomingBubble,
        incomingBubbleBorder = animIncomingBorder,
        outgoingBubbleStart = animOutgoingStart,
        outgoingBubbleEnd = animOutgoingEnd,
        glassBackground = animGlassBg,
        glassBorderStart = animPrimaryStart.copy(alpha = if (isDark) 0.36f else 0.22f),
        glassBorderEnd = animPrimaryEnd.copy(alpha = if (isDark) 0.26f else 0.16f)
    )

    val context = LocalContext.current
    val m3ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkColorScheme(
            primary = appColors.primaryStart,
            onPrimary = Color.White,
            secondary = appColors.primaryEnd,
            onSecondary = Color(0xFF041410),
            tertiary = appColors.accent,
            onTertiary = Color.White,
            background = appColors.background,
            onBackground = appColors.textPrimary,
            surface = appColors.surface,
            onSurface = appColors.textPrimary,
            surfaceVariant = appColors.elevated,
            onSurfaceVariant = appColors.textSecondary,
            outline = appColors.outlineStrong,
            outlineVariant = appColors.outline,
            error = appColors.danger,
            onError = Color.White
        )
        else -> lightColorScheme(
            primary = appColors.primaryStart,
            onPrimary = Color.White,
            secondary = appColors.primaryEnd,
            onSecondary = Color.White,
            tertiary = appColors.accent,
            onTertiary = Color.White,
            background = appColors.background,
            onBackground = appColors.textPrimary,
            surface = appColors.surface,
            onSurface = appColors.textPrimary,
            surfaceVariant = appColors.elevated,
            onSurfaceVariant = appColors.textSecondary,
            outline = appColors.outlineStrong,
            outlineVariant = appColors.outline,
            error = appColors.danger,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalAppColors provides appColors,
        LocalAppSpacing provides AppSpacing,
        LocalAppShapes provides AppShapes
    ) {
        MaterialTheme(
            colorScheme = m3ColorScheme,
            typography = AppTypography,
            shapes = MaterialAppShapes,
            content = content
        )
    }
}
