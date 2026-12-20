package com.lnconnect.app.ui.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.lnconnect.app.ui.theme.LNTheme

/**
 * Bentuk header dengan tepi bawah melengkung ("senyum"): di kiri/kanan layar tepinya di [edgeFraction]
 * dari tinggi, dan makin ke tengah makin turun sampai [centerFraction]. Keduanya pecahan dari tinggi area.
 */
private class BrandCurveShape(
    private val edgeFraction: Float,
    private val centerFraction: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val edgeY = size.height * edgeFraction
        val centerY = size.height * centerFraction
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, edgeY)
            // Kurva kuadratik: titik kontrol diatur supaya titik tengah kurva tepat di centerY.
            quadraticBezierTo(size.width / 2f, 2f * centerY - edgeY, 0f, edgeY)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Latar header hijau bergradasi seperti header di Beranda (gradasi tema + kilau putih di kanan atas),
 * dengan tepi bawah melengkung. Ditaruh paling bawah di dalam Box layar; isi layar digambar di atasnya.
 */
@Composable
fun BrandCurveHeader(
    edgeFraction: Float,
    centerFraction: Float,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    val shape = remember(edgeFraction, centerFraction) { BrandCurveShape(edgeFraction, centerFraction) }
    Box(
        modifier
            .fillMaxSize()
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.primaryStart, colors.primaryEnd)))
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.92f, 0f),
                        radius = size.width * 0.85f
                    )
                )
            }
    )
}

/**
 * Ikon status bar jadi putih selama layar ini tampil (karena latar atasnya hijau gelap).
 * Saat keluar, ikon dikembalikan sesuai tema aplikasi (bukan nilai "sebelumnya" yang bisa
 * salah akibat urutan transisi antar layar, yang bikin jam/notif jadi putih di header terang).
 */
@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    val isDark = com.lnconnect.app.ui.theme.LNTheme.colors.isDark
    DisposableEffect(view, isDark) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !isDark
        }
    }
}

/** Paksa ikon status bar gelap/terang sesuai warna latar header layar ini. */
@Composable
fun StatusBarIconsForTheme() {
    val view = LocalView.current
    if (view.isInEditMode) return
    val isDark = com.lnconnect.app.ui.theme.LNTheme.colors.isDark
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
    }
}
