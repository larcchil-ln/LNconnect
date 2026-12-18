package com.lnconnect.app.ui.screens.ai

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.local.ChatLockStore
import java.io.File
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun LnAiScreen(
    onBack: () -> Unit,
    viewModel: LnAiViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBack)
    val colors = LNTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var imageMode by remember { mutableStateOf(false) }
    var shareImagePath by remember { mutableStateOf<String?>(null) }
    var pickedChats by remember { mutableStateOf(setOf<String>()) }
    val context = LocalContext.current
    val chats by viewModel.chats.collectAsStateWithLifecycle(emptyList())
    val lockedChats by ChatLockStore.locked.collectAsStateWithLifecycle()
    LaunchedEffect(state.messages.size, state.isSending, state.error) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) listState.animateScrollToItem(total - 1)
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearNotice()
        }
    }
    val suggestions = listOf(
        Triple(Icons.Rounded.Lightbulb, "Jelaskan sesuatu", "Bantu aku memahami topik yang sulit."),
        Triple(Icons.Rounded.CalendarMonth, "Susun rencana", "Bantu aku membuat rencana kegiatan."),
        Triple(Icons.Rounded.Translate, "Terjemahkan teks", "Terjemahkan kalimat ini ke bahasa Inggris.")
    )

    Column(Modifier.fillMaxSize().background(colors.background).imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(colors.primaryStart, colors.primaryEnd)))
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp))
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text("LN AI", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Asisten Pintar LNConnect", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = { viewModel.newConversation(); prompt = "" }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Percakapan baru", tint = Color.White)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.messages.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(92.dp).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFFB9F6D5), colors.primaryStart, colors.primaryEnd))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Halo, Teman! 👋", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("Ada yang bisa kubantu hari ini?", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, textAlign = TextAlign.Center)
                    }
                }
                item {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryStart)
                                Text("  Coba tanyakan:", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            suggestions.forEach { (icon, title, example) ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { prompt = example },
                                    color = colors.background,
                                    shape = RoundedCornerShape(15.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.3f))
                                ) {
                                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(icon, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(23.dp))
                                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                            Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(example, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { imageMode = true; prompt = "Kucing oranye memakai helm astronot di bulan, gaya kartun" },
                                color = colors.background,
                                shape = RoundedCornerShape(15.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.3f))
                            ) {
                                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(23.dp))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text("Buat gambar", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                        Text("Deskripsikan gambar, lalu kirim hasilnya ke chat.", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            itemsIndexed(state.messages) { _, message ->
                val isUser = message.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
                    Surface(
                        color = if (isUser) colors.primaryStart else colors.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = if (isUser) null else androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                            Text(
                                message.content,
                                color = if (isUser) Color.White else colors.textPrimary,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            message.imagePath?.let { path ->
                                Spacer(Modifier.height(10.dp))
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = "Gambar buatan LN AI",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                )
                                TextButton(onClick = { pickedChats = emptySet(); shareImagePath = path }) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                    Text("  Kirim ke chat", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            if (state.isSending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primaryStart)
                        Text(if (state.isGeneratingImage) "LN AI sedang membuat gambar..." else "LN AI sedang berpikir...", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            state.error?.let { error ->
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
                        Text(error, Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        Surface(color = colors.surface, shadowElevation = 8.dp) {
            Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { imageMode = !imageMode },
                    enabled = !state.isSending,
                    modifier = Modifier.padding(end = 4.dp).size(44.dp).clip(CircleShape)
                        .background(if (imageMode) colors.primaryStart else colors.background)
                ) {
                    Icon(
                        Icons.Rounded.Image,
                        contentDescription = if (imageMode) "Mode gambar aktif" else "Mode gambar",
                        tint = if (imageMode) Color.White else colors.textSecondary
                    )
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (imageMode) "Deskripsikan gambar..." else "Tulis pesan...") },
                    shape = RoundedCornerShape(25.dp),
                    maxLines = 4,
                    enabled = !state.isSending
                )
                IconButton(
                    onClick = {
                        if (imageMode) viewModel.generateImage(prompt) else viewModel.sendMessage(prompt)
                        prompt = ""
                    },
                    enabled = prompt.isNotBlank() && !state.isSending,
                    modifier = Modifier.padding(start = 5.dp).size(50.dp).clip(CircleShape).background(colors.primaryStart)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim", tint = Color.White)
                }
            }
            Text(
                "LN AI • Asisten pintar",
                Modifier.fillMaxWidth().padding(bottom = 9.dp),
                textAlign = TextAlign.Center,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall
            )
            }
        }
    }

    shareImagePath?.let { path ->
        AlertDialog(
            onDismissRequest = { shareImagePath = null },
            title = { Text("Kirim ke chat") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                    items(chats.filter { it.id !in lockedChats }, key = { it.id }) { chat ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    pickedChats = if (chat.id in pickedChats) pickedChats - chat.id else pickedChats + chat.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(chat.title, Modifier.weight(1f))
                            Checkbox(checked = chat.id in pickedChats, onCheckedChange = null)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pickedChats.isNotEmpty(),
                    onClick = {
                        viewModel.sendImageToChats(path, pickedChats)
                        shareImagePath = null
                    }
                ) { Text("Kirim") }
            },
            dismissButton = { TextButton(onClick = { shareImagePath = null }) { Text("Batal") } }
        )
    }
}
