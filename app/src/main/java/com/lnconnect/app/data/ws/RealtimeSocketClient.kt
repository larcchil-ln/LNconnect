package com.lnconnect.app.data.ws

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.lnconnect.app.data.api.MessageDto
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.local.PreferencesStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class SocketState {
    Disconnected,
    Connecting,
    Connected
}

sealed interface WsEvent {
    data object Connected : WsEvent
    data object Disconnected : WsEvent
    data object AuthUnauthorized : WsEvent
    data class MessageNew(val message: MessageDto) : WsEvent
    data class ReceiptUpdate(
        val chatId: String,
        val messageIds: List<String>,
        val status: String
    ) : WsEvent
    data class TypingUpdate(
        val chatId: String,
        val userId: String,
        val activity: String
    ) : WsEvent
    data class PresenceUpdate(
        val userId: String,
        val online: Boolean,
        val lastSeen: Long
    ) : WsEvent
}

@Singleton
class RealtimeSocketClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStore: CryptoTokenStore,
    private val preferencesStore: PreferencesStore,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wsClient: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _socketState = MutableStateFlow(SocketState.Disconnected)
    val socketState: StateFlow<SocketState> = _socketState.asStateFlow()

    private val _isNetworkAvailable = MutableStateFlow(true)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<WsEvent> = _events.asSharedFlow()

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var shouldRun = false

    private var connectLoopJob: Job? = null
    private var heartbeatJob: Job? = null
    private var attemptCount = 0
    private var lastTypingSentMs = 0L

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isNetworkAvailable.value = true
            if (shouldRun && _socketState.value == SocketState.Disconnected) {
                attemptCount = 0
                restartConnectLoop()
            }
        }

        override fun onLost(network: Network) {
            _isNetworkAvailable.value = checkHasValidatedNetwork()
        }
    }

    init {
        _isNetworkAvailable.value = checkHasValidatedNetwork()
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
        }
    }

    private fun checkHasValidatedNetwork(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun start() {
        if (shouldRun) return
        shouldRun = true
        attemptCount = 0
        restartConnectLoop()
    }

    fun stop() {
        shouldRun = false
        connectLoopJob?.cancel()
        heartbeatJob?.cancel()
        activeSocket?.close(1000, "User signed out")
        activeSocket = null
        _socketState.value = SocketState.Disconnected
    }

    fun reconnectNow() {
        if (!shouldRun) return
        attemptCount = 0
        activeSocket?.close(1000, "Reconnect")
        activeSocket = null
        restartConnectLoop()
    }

    fun sendTyping(chatId: String, activity: String) {
        val ws = activeSocket ?: return
        val now = System.currentTimeMillis()
        if (activity != "idle" && now - lastTypingSentMs < 1_800L) return
        lastTypingSentMs = now
        val payload = buildJsonObject {
            put("type", "typing")
            put("chat_id", chatId)
            put("activity", activity)
        }.toString()
        ws.send(payload)
    }

    private fun restartConnectLoop() {
        connectLoopJob?.cancel()
        connectLoopJob = scope.launch {
            while (shouldRun && isActive) {
                if (_socketState.value == SocketState.Connected) {
                    delay(5_000)
                    continue
                }
                val base = preferencesStore.getServerBaseUrl()
                val tokens = tokenStore.getTokens()
                if (base.isBlank() || tokens == null) {
                    _socketState.value = SocketState.Disconnected
                    delay(4_000)
                    continue
                }

                val wsUrl = buildWsUrl(base)
                _socketState.value = SocketState.Connecting

                val request = Request.Builder()
                    .url(wsUrl)
                    .header("Authorization", "Bearer ${tokens.accessToken}")
                    .build()

                val socket = wsClient.newWebSocket(request, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        attemptCount = 0
                        _socketState.value = SocketState.Connected
                        startHeartbeat(webSocket)
                        _events.tryEmit(WsEvent.Connected)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handleIncomingText(text)
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (activeSocket === webSocket) {
                            activeSocket = null
                            heartbeatJob?.cancel()
                            _socketState.value = SocketState.Disconnected
                            _events.tryEmit(WsEvent.Disconnected)
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (activeSocket === webSocket) {
                            activeSocket = null
                            heartbeatJob?.cancel()
                            _socketState.value = SocketState.Disconnected
                            if (response?.code == 401) {
                                _events.tryEmit(WsEvent.AuthUnauthorized)
                            } else {
                                _events.tryEmit(WsEvent.Disconnected)
                            }
                        }
                    }
                })
                activeSocket = socket

                // Wait until disconnected or stopped
                while (shouldRun && activeSocket === socket && isActive) {
                    delay(1_000)
                }

                if (!shouldRun) break
                val backoffMs = (1_000L shl attemptCount.coerceAtMost(5)).coerceAtMost(30_000L)
                attemptCount++
                delay(backoffMs)
            }
        }
    }

    private fun startHeartbeat(socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (shouldRun && activeSocket === socket && isActive) {
                delay(24_000)
                if (activeSocket === socket) {
                    socket.send("""{"type":"ping"}""")
                }
            }
        }
    }

    private fun buildWsUrl(httpBase: String): String {
        val clean = httpBase.trimEnd('/')
        return when {
            clean.startsWith("https://") -> "wss://${clean.removePrefix("https://")}/api/ws"
            clean.startsWith("http://") -> "ws://${clean.removePrefix("http://")}/api/ws"
            else -> "wss://$clean/api/ws"
        }
    }

    private fun handleIncomingText(text: String) {
        runCatching {
            val obj = json.parseToJsonElement(text).jsonObject
            when (obj["type"]?.jsonPrimitive?.content) {
                "message.new" -> {
                    val msgEl = obj["message"] ?: return
                    val dto = json.decodeFromJsonElement<MessageDto>(msgEl)
                    _events.tryEmit(WsEvent.MessageNew(dto))
                }
                "receipt" -> {
                    val chatId = obj["chat_id"]?.jsonPrimitive?.content ?: return
                    val status = obj["status"]?.jsonPrimitive?.content ?: return
                    val ids = obj["message_ids"]?.jsonArray?.mapNotNull {
                        it.jsonPrimitive.content
                    }.orEmpty()
                    if (ids.isNotEmpty()) {
                        _events.tryEmit(WsEvent.ReceiptUpdate(chatId, ids, status))
                    }
                }
                "typing" -> {
                    val chatId = obj["chat_id"]?.jsonPrimitive?.content ?: return
                    val userId = obj["user_id"]?.jsonPrimitive?.content ?: return
                    val activity = obj["activity"]?.jsonPrimitive?.content ?: "idle"
                    _events.tryEmit(WsEvent.TypingUpdate(chatId, userId, activity))
                }
                "presence" -> {
                    val userId = obj["user_id"]?.jsonPrimitive?.content ?: return
                    val online = obj["online"]?.jsonPrimitive?.booleanOrNull ?: false
                    val lastSeen = obj["last_seen"]?.jsonPrimitive?.longOrNull ?: 0L
                    _events.tryEmit(WsEvent.PresenceUpdate(userId, online, lastSeen))
                }
            }
        }
    }
}
