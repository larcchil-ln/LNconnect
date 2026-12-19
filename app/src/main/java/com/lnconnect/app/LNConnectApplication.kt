package com.lnconnect.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil.ImageLoader
import com.lnconnect.app.data.local.ChatLockStore
import coil.ImageLoaderFactory
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.repo.SessionStatus
import com.lnconnect.app.data.ws.RealtimeSocketClient
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class LNConnectApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var coilImageLoader: ImageLoader

    @Inject
    lateinit var chatRepository: ChatRepository

    @Inject
    lateinit var socketClient: RealtimeSocketClient

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var callManager: CallManager

    private val presenceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var startedActivities = 0
    private var backgroundJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ChatLockStore.init(this)
        setupPresenceTracking()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(chatRepository.activeChatsFlow, ChatLockStore.locked) { chats, locked ->
                chats.filter { it.id !in locked }.take(4)
            }
                .distinctUntilChanged { a, b -> a.map { it.id to it.title } == b.map { it.id to it.title } }
                .collect { ShareShortcuts.publish(this@LNConnectApplication, it) }
        }
    }

    /**
     * Status "online" di server = ada WebSocket terbuka. Supaya tidak online terus saat app
     * di background, socket ditutup setelah app tidak terlihat beberapa detik dan dibuka lagi
     * begitu app dibuka. Panggilan masuk & pesan baru tetap sampai lewat push FCM.
     */
    private fun setupPresenceTracking() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                backgroundJob?.cancel()
                if (authRepository.sessionStatus.value is SessionStatus.Authenticated) {
                    socketClient.start()
                }
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0 && !activity.isChangingConfigurations) {
                    scheduleBackgroundDisconnect()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        // Proses bisa dibangunkan push tanpa membuka layar: socket tidak boleh tetap hidup.
        presenceScope.launch {
            authRepository.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated && startedActivities == 0) {
                    scheduleBackgroundDisconnect()
                }
            }
        }
    }

    private fun scheduleBackgroundDisconnect() {
        backgroundJob?.cancel()
        backgroundJob = presenceScope.launch {
            delay(BACKGROUND_GRACE_MS)
            while (startedActivities == 0) {
                // Selama panggilan berlangsung socket dipakai untuk signaling, jangan ditutup.
                if (callManager.activeCall.value == null) {
                    socketClient.stop()
                    break
                }
                delay(CALL_RECHECK_MS)
            }
        }
    }

    override fun newImageLoader(): ImageLoader = coilImageLoader

    private companion object {
        const val BACKGROUND_GRACE_MS = 15_000L
        const val CALL_RECHECK_MS = 10_000L
    }
}
