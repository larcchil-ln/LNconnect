package com.lnconnect.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.call.CallForegroundService
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.call.CallPhase
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.local.UserPreferences
import com.lnconnect.app.push.PushNotificationHelper
import com.lnconnect.app.ui.navigation.LNConnectNavHost
import com.lnconnect.app.ui.screens.call.CallOverlay
import com.lnconnect.app.ui.screens.call.CallTopBannerHost
import com.lnconnect.app.ui.theme.LNConnectTheme
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.screens.call.LocalCallManager
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import com.lnconnect.app.ui.theme.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesStore: PreferencesStore

    @Inject
    lateinit var callManager: CallManager

    private var pendingAutoAnswer by mutableStateOf(false)
    private var pendingOpenChatId by mutableStateOf<String?>(null)
    private var pendingOpenLnAi by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        handleCallIntent(intent)
        handleNotificationIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            val prefs by preferencesStore.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val activeCall by callManager.activeCall.collectAsStateWithLifecycle()

            LaunchedEffect(activeCall?.phase) {
                val showOverLock = activeCall?.phase == CallPhase.RINGING_INCOMING
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    setShowWhenLocked(showOverLock)
                    setTurnScreenOn(showOverLock)
                }
            }

            // Android 12+: auto-enter PiP harus sudah dipasang SEBELUM pengguna menekan Home / gestur
            // pindah app. Memanggil enterPictureInPictureMode() baru saat onUserLeaveHint sering terlambat
            // (tidak muncul di Android 15/16 dengan navigasi gestur).
            val pipEligible = activeCall?.let {
                (it.kind == "video" || it.remoteSharing) && !it.isSharingScreen && !it.screenPrompt &&
                    (it.phase == CallPhase.CONNECTED || it.phase == CallPhase.CONNECTING)
            } == true
            LaunchedEffect(pipEligible) { updatePipParams(pipEligible) }

            val isDark = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            LNConnectTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
                dynamicColor = prefs.dynamicColor
            ) {
                // Window & akar aplikasi mengikuti warna tema aplikasi (bukan mode HP),
                // supaya tidak ada kilatan putih saat transisi layar.
                val appBackground = LNTheme.colors.background
                LaunchedEffect(appBackground) {
                    window.setBackgroundDrawable(ColorDrawable(appBackground.toArgb()))
                }
                CompositionLocalProvider(LocalCallManager provides callManager) {
                Box(modifier = Modifier.fillMaxSize().background(appBackground)) {
                    CallTopBannerHost(
                        inPip = com.lnconnect.app.ui.screens.call.rememberIsInPipMode(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LNConnectNavHost(
                            pendingOpenChatId = pendingOpenChatId,
                            onConsumeOpenChatId = { pendingOpenChatId = null },
                            pendingOpenLnAi = pendingOpenLnAi,
                            onConsumeOpenLnAi = { pendingOpenLnAi = false }
                        )
                    }
                    com.lnconnect.app.ui.components.UpdatePrompt()
                    CallOverlay(
                        callManager = callManager,
                        pendingAutoAnswer = pendingAutoAnswer,
                        onConsumeAutoAnswer = { pendingAutoAnswer = false },
                        onEnterSystemPip = { enterVideoPipIfSupported() }
                    )
                }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        com.lnconnect.app.push.AppForeground.isForeground = true
        com.lnconnect.app.push.LnAiNotifier.cancelDone(this)
        ChatLockStore.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        com.lnconnect.app.push.AppForeground.isForeground = false
        ChatLockStore.onAppBackground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCallIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ memakai auto-enter (lihat updatePipParams). Cara lama hanya untuk Android 8-11.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val active = callManager.activeCall.value
        if (active != null && (active.kind == "video" || active.remoteSharing) &&
            !active.isSharingScreen && !active.screenPrompt &&
            (active.phase == CallPhase.CONNECTED || active.phase == CallPhase.CONNECTING)
        ) {
            enterVideoPipIfSupported()
        }
    }

    private fun handleCallIntent(intent: Intent?) {
        val action = intent?.getStringExtra(CallForegroundService.EXTRA_CALL_ACTION) ?: return
        if (action == "answer") {
            pendingAutoAnswer = true
        }
        intent.removeExtra(CallForegroundService.EXTRA_CALL_ACTION)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(com.lnconnect.app.push.LnAiNotifier.EXTRA_OPEN_LN_AI, false) == true) {
            pendingOpenLnAi = true
            intent.removeExtra(com.lnconnect.app.push.LnAiNotifier.EXTRA_OPEN_LN_AI)
        }
        val chatId = intent?.getStringExtra(PushNotificationHelper.EXTRA_OPEN_CHAT_ID) ?: return
        if (chatId.isNotBlank()) {
            pendingOpenChatId = chatId
        }
        intent.removeExtra(PushNotificationHelper.EXTRA_OPEN_CHAT_ID)
    }

    private fun pipSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(9, 16))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    /** Pasang / cabut auto-enter PiP sesuai status video call (aktif hanya saat video call berlangsung). */
    private fun updatePipParams(eligible: Boolean) {
        if (!pipSupported()) return
        runCatching { setPictureInPictureParams(buildPipParams(eligible)) }
    }

    private fun enterVideoPipIfSupported() {
        if (!pipSupported() || isInPictureInPictureMode) return
        runCatching { enterPictureInPictureMode(buildPipParams(true)) }
    }
}
