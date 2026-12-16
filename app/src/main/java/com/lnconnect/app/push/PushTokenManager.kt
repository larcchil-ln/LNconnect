package com.lnconnect.app.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.lnconnect.app.data.api.AuthApi
import com.lnconnect.app.data.api.PushRegisterRequest
import com.lnconnect.app.data.api.PushUnregisterRequest
import com.lnconnect.app.data.local.CryptoTokenStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class PushTokenManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authApi: AuthApi,
    private val tokenStore: CryptoTokenStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastSyncedToken: String? = null

    fun syncCurrentToken() {
        scope.launch {
            if (tokenStore.getTokens() == null) return@launch
            val fcmToken = fetchFcmTokenIfConfigured() ?: return@launch
            uploadTokenInternal(fcmToken)
        }
    }

    fun uploadToken(token: String) {
        scope.launch {
            if (tokenStore.getTokens() == null) return@launch
            uploadTokenInternal(token)
        }
    }

    suspend fun unregisterToken() {
        val currentToken = lastSyncedToken ?: fetchFcmTokenIfConfigured()
        runCatching {
            authApi.unregisterPushToken(PushUnregisterRequest(token = currentToken))
        }
        lastSyncedToken = null
    }

    private suspend fun uploadTokenInternal(token: String) {
        if (token.isBlank() || token == lastSyncedToken) return
        runCatching {
            val resp = authApi.registerPushToken(PushRegisterRequest(token = token, platform = "android"))
            if (resp.isSuccessful) {
                lastSyncedToken = token
            }
        }
    }

    private suspend fun fetchFcmTokenIfConfigured(): String? {
        val hasFirebase = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        if (!hasFirebase) return null

        return suspendCancellableCoroutine { cont ->
            runCatching {
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        if (cont.isActive) cont.resume(token)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
    }
}
