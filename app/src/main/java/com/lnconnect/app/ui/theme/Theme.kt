package com.lnconnect.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.ELECTRIC_VIOLET,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val baseAppColors = if (isDark) DarkBaseColors else LightBaseColors
    val appColors = baseAppColors.copy(
        primaryStart = accentPreset.start,
        primaryEnd = accentPreset.end,
        accent = accentPreset.accent,
        glassBorderStart = accentPreset.start.copy(alpha = if (isDark) 0.34f else 0.28f),
        glassBorderEnd = accentPreset.end.copy(alpha = if (isDark) 0.24f else 0.22f)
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
            onSecondary = Color(0xFF06131A),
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
