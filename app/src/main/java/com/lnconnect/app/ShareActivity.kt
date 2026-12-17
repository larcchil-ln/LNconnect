package com.lnconnect.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.ui.theme.LNConnectTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Menerima teks/link/berkas dari aplikasi lain lalu mengirimnya ke chat pilihan. */
@AndroidEntryPoint
class ShareActivity : ComponentActivity() {
    @Inject lateinit var chatRepository: ChatRepository
    @Inject lateinit var mediaHelper: MediaHelper
    @Inject lateinit var tokenStore: CryptoTokenStore

    private var sending by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().trim()
        val streams = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        // Tolak file:// dan provider milik sendiri agar berkas privat tidak bisa dikirim
        val uris = streams.filter {
            it.scheme == "content" && it.authority?.startsWith(packageName) != true
        }.take(10)

        lifecycleScope.launch {
            if (tokenStore.getTokens() == null) {
                close("Masuk ke LNConnect dulu, lalu bagikan lagi.")
            } else if (text.isEmpty() && uris.isEmpty()) {
                close("Tidak ada yang bisa dibagikan.")
            } else {
                chatRepository.refreshChats()
            }
        }

        setContent {
            LNConnectTheme {
                val all by chatRepository.activeChatsFlow.collectAsStateWithLifecycle(emptyList())
                val locked by ChatLockStore.locked.collectAsStateWithLifecycle()
                // Kontak yang diketuk di menu Bagikan langsung tercentang
                var picked by remember {
                    mutableStateOf(setOfNotNull(intent.getStringExtra("android.intent.extra.shortcut.ID")))
                }

                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                        Text("Kirim ke...", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (uris.isEmpty()) text else "${uris.size} berkas",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        LazyColumn(Modifier.weight(1f)) {
                            items(all.filter { it.id !in locked }, key = { it.id }) { chat ->
                                fun toggle() {
                                    picked = if (chat.id in picked) picked - chat.id else picked + chat.id
                                }
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = !sending) { toggle() }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(chat.title, Modifier.weight(1f))
                                    Checkbox(checked = chat.id in picked, onCheckedChange = null)
                                }
                            }
                        }
                        Button(
                            onClick = { send(picked - locked, text, uris) },
                            enabled = picked.isNotEmpty() && !sending,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (sending) "Mengirim..." else "Kirim") }
                    }
                }
            }
        }
    }

    private fun send(chatIds: Set<String>, text: String, uris: List<Uri>) {
        sending = true
        lifecycleScope.launch {
            runCatching {
                val media = uris.map { uri ->
                    val mime = contentResolver.getType(uri).orEmpty()
                    when {
                        mime == "image/gif" -> "file" to mediaHelper.prepareDocument(uri)
                        mime.startsWith("image/") -> "image" to mediaHelper.prepareCompressedImage(uri)
                        mime.startsWith("video/") -> "video" to mediaHelper.prepareVideo(uri)
                        else -> "file" to mediaHelper.prepareDocument(uri)
                    }
                }
                chatIds.forEach { chatId ->
                    if (media.isEmpty()) {
                        chatRepository.sendTextMessage(chatId, text)
                    } else {
                        media.forEachIndexed { i, (type, prepared) ->
                            chatRepository.sendMediaMessage(
                                chatId, type, prepared, caption = if (i == 0) text else ""
                            )
                        }
                    }
                }
            }.onSuccess { close("Dikirim") }
                .onFailure {
                    sending = false
                    Toast.makeText(this@ShareActivity, it.message ?: "Gagal mengirim.", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun close(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
