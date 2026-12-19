package com.lnconnect.app.ui.screens.welcome

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.BrandCurveHeader
import com.lnconnect.app.ui.components.LightStatusBarIcons
import com.lnconnect.app.ui.components.LNConnectLogo
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/**
 * Layar sambutan setelah splash: logo + nama + tagline LNConnect,
 * dengan dua tombol: Masuk (ke halaman masuk) dan Daftar (ke halaman daftar).
 * Izin notifikasi (Android 13+) diminta sekali saat salah satu tombol diketuk.
 */
@Composable
fun WelcomeScreen(
    onLogin: () -> Unit,
    onRegister: () -> Unit
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Diizinkan atau tidak, pengguna tetap lanjut.
        val action = pendingAction
        pendingAction = null
        action?.invoke()
    }

    fun proceed(action: () -> Unit) {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingAction = action
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    // Logo muncul besar lalu mengecil mulus ke ukuran normal. Teks ikut bergeser ke posisi akhir
    // dari satu nilai animasi yang sama, jadi keduanya selalu sinkron dan tidak saling menimpa.
    val logoSize = 168.dp
    val startScale = 1.5f
    val reducedMotion = rememberReducedMotion()
    val settle = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            delay(250)
            settle.animateTo(1f, tween(durationMillis = 1100, easing = FastOutSlowInEasing))
        }
    }
    val logoScale = startScale - (startScale - 1f) * settle.value
    // Tinggi ekstra logo di bawah titik tengahnya = teks perlu "mundur" sejauh ini saat logo masih besar.
    val textShiftPx = with(LocalDensity.current) { (logoSize * (logoScale - 1f) / 2f).toPx() }
    // Teks muncul pelan seiring logo mengecil.
    val textAlpha = (0.35f + 0.65f * settle.value).coerceIn(0f, 1f)

    LightStatusBarIcons()
    AuroraBackground {
        // Header hijau seperti di Beranda; logo tepat di garis lengkungnya.
        BrandCurveHeader(edgeFraction = 0.25f, centerFraction = 0.34f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp)
                .testTag("welcome_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.9f))

            LNConnectLogo(
                modifier = Modifier.scale(logoScale),
                size = logoSize,
                contentDescriptionText = stringResource(R.string.cd_app_logo)
            )

            Spacer(Modifier.height(24.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    translationY = textShiftPx
                    alpha = textAlpha
                }
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.weight(1.4f))

            WelcomeButton(
                text = "Masuk",
                background = null,
                textColor = androidx.compose.ui.graphics.Color.White,
                testTag = "welcome_login_button",
                onClick = { proceed(onLogin) }
            )
            Spacer(Modifier.height(14.dp))
            WelcomeButton(
                text = "Daftar",
                background = colors.textPrimary,
                textColor = colors.background,
                testTag = "welcome_register_button",
                onClick = { proceed(onRegister) }
            )

            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun WelcomeButton(
    text: String,
    background: androidx.compose.ui.graphics.Color?,
    textColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LNTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(LNTheme.shapes.pill)
            .then(
                if (background != null) Modifier.background(background)
                else Modifier.background(colors.primaryBrush)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
