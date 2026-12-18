package com.lnconnect.app.ui.screens.ai

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.ui.theme.LNTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AiGreenTop = Color(0xFF053D29)
private val AiGreenMid = Color(0xFF0B6B45)
private val AiAccent = Color(0xFF4ADE80)

private fun formatTime(millis: Long): String =
    SimpleDateFormat("HH.mm", Locale.getDefault()).format(Date(millis))

@Composable
fun LnAiScreen(
    onBack: () -> Unit,
    viewModel: LnAiViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBack)
    val colors = LNTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val firstName by viewModel.firstName.collectAsStateWithLifecycle("Teman")
    var prompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var imageMode by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var shareImagePath by remember { mutableStateOf<String?>(null) }
    var pickedChats by remember { mutableStateOf(setOf<String>()) }
    val context = LocalContext.current
    val chats by viewModel.chats.collectAsStateWithLifecycle(emptyList())
    val lockedChats by ChatLockStore.locked.collectAsStateWithLifecycle()
    val greetingTime = remember { System.currentTimeMillis() }
    val clipboard = LocalClipboardManager.current
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.proofreadPdf(it) }
    }
    var viewerPath by remember { mutableStateOf<String?>(null) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                if (viewModel.uiState.value.autoSpeak) viewModel.sendMessage(spoken) else prompt = spoken
            }
        }
    }
    fun startMic() {
        viewModel.stopSpeaking()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, viewModel.uiState.value.voiceLang)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Silakan bicara...")
        }
        try { micLauncher.launch(intent) } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Pengenalan suara tidak tersedia di HP ini.", Toast.LENGTH_LONG).show()
        }
    }
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val pending = pendingExport
        if (uri != null && pending != null) viewModel.savePdf(uri, pending.first, pending.second)
        pendingExport = null
    }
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
        Triple(Icons.Rounded.Lightbulb, "Jelaskan bagaimana cara kerja AI.", "Jelaskan bagaimana cara kerja AI."),
        Triple(Icons.Rounded.CalendarMonth, "Bantu aku membuat rencana kegiatan.", "Bantu aku membuat rencana kegiatan."),
        Triple(Icons.Rounded.Translate, "Terjemahkan kalimat ini ke bahasa Inggris.", "Terjemahkan kalimat ini ke bahasa Inggris.")
    )

    Box(Modifier.fillMaxSize().background(colors.background)) {
        // Latar hijau yang memudar ke warna dasar tema
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to AiGreenTop,
                    0.30f to AiGreenMid,
                    0.62f to AiGreenMid.copy(alpha = 0.28f),
                    0.85f to Color.Transparent
                )
            )
        )
        Column(Modifier.fillMaxSize().imePadding()) {
            // ===== Header =====
            Row(
                modifier = Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                }
                Box(
                    Modifier.size(50.dp)
                        .shadow(10.dp, CircleShape, ambientColor = AiAccent, spotColor = AiAccent)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF0E7A4E), Color(0xFF064E33))))
                        .border(1.5.dp, AiAccent.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = Color(0xFFB9F6D5), modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("LN AI", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Asisten Pintar LNConnect", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Percakapan baru") },
                            onClick = { menuOpen = false; viewModel.newConversation(); prompt = "" }
                        )
                        DropdownMenuItem(
                            text = { Text(if (state.autoSpeak) "✓ Balas dengan suara" else "Balas dengan suara") },
                            onClick = { viewModel.toggleAutoSpeak() }
                        )
                        Text(
                            "Bahasa suara",
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LnAiVoiceLanguages.forEach { (tag, label) ->
                            DropdownMenuItem(
                                text = { Text(if (state.voiceLang == tag) "✓ $label" else label) },
                                onClick = { viewModel.setVoiceLanguage(tag); menuOpen = false }
                            )
                        }
                    }
                }
            }

            // ===== Isi percakapan =====
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            LnAiMascot(size = 214.dp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Halo, $firstName! 👋",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Ada yang bisa kubantu hari ini?",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.88f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    item {
                        Surface(
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(26.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    Text("  Coba tanyakan:", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                                suggestions.forEach { (icon, label, example) ->
                                    SuggestionRow(icon, label) { prompt = example }
                                }
                                SuggestionRow(Icons.Rounded.Spellcheck, "Koreksi file PDF-ku dan simpan jadi PDF baru.") {
                                    pdfPicker.launch(arrayOf("application/pdf"))
                                }
                                SuggestionRow(Icons.Rounded.Image, "Buat gambar dan kirim hasilnya ke chat.") {
                                    imageMode = true
                                    prompt = "Kucing oranye memakai helm astronot di bulan, gaya kartun"
                                }
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.Top) {
                            AiAvatar()
                            Column(Modifier.padding(start = 10.dp)) {
                                Surface(
                                    color = colors.surface,
                                    shape = RoundedCornerShape(20.dp),
                                    shadowElevation = 3.dp
                                ) {
                                    Text(
                                        "Aku di sini, siap membantu kamu! Tanyakan apa saja, ya 😊",
                                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                Text(
                                    formatTime(greetingTime),
                                    Modifier.padding(start = 6.dp, top = 4.dp),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
                itemsIndexed(state.messages) { index, message ->
                    val isUser = message.role == "user"
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Top
                    ) {
                        if (!isUser) {
                            AiAvatar()
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(
                            Modifier.fillMaxWidth(if (isUser) 0.82f else 0.8f),
                            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                        ) {
                            Surface(
                                color = if (isUser) colors.primaryStart else colors.surface,
                                shape = RoundedCornerShape(20.dp),
                                shadowElevation = if (isUser) 0.dp else 3.dp
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        message.content,
                                        color = if (isUser) Color.White else colors.textPrimary,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    message.docText?.let { doc ->
                                        val baseName = (message.docName ?: "dokumen").removeSuffix(".pdf").removeSuffix(".PDF")
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            if (doc.length > 420) doc.take(420).trimEnd() + "…" else doc,
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row {
                                            TextButton(onClick = {
                                                pendingExport = baseName to doc
                                                exportLauncher.launch("${baseName}_dikoreksi.pdf")
                                            }) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                Text("  Simpan PDF", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                            }
                                            TextButton(onClick = {
                                                clipboard.setText(AnnotatedString(doc))
                                                Toast.makeText(context, "Teks disalin", Toast.LENGTH_SHORT).show()
                                            }) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                Text("  Salin", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    message.imagePath?.let { path ->
                                        Spacer(Modifier.height(10.dp))
                                        AsyncImage(
                                            model = File(path),
                                            contentDescription = "Gambar buatan LN AI",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                                .clickable { viewerPath = path }
                                        )
                                        Row {
                                            TextButton(onClick = { pickedChats = emptySet(); shareImagePath = path }) {
                                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                Text("  Kirim", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                            }
                                            TextButton(onClick = { viewModel.saveImage(path) }) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                Text("  Simpan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    formatTime(message.time),
                                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                if (!isUser && message.imagePath == null && message.docText == null) {
                                    val speaking = state.speakingIndex == index
                                    IconButton(onClick = { viewModel.toggleSpeak(index) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            if (speaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                            contentDescription = if (speaking) "Hentikan suara" else "Bacakan",
                                            tint = colors.primaryStart,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(onClick = { viewModel.saveVoice(index) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Simpan suara",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.isSending) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AiAvatar()
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primaryStart)
                            Text(state.progress ?: if (state.isGeneratingImage) "LN AI sedang membuat gambar..." else "LN AI sedang berpikir...", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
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

            // ===== Kolom input =====
            Column(Modifier.navigationBarsPadding().padding(horizontal = 14.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                        color = colors.surface,
                        shadowElevation = 4.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                enabled = !state.isSending,
                                modifier = Modifier.padding(start = 4.dp).size(40.dp)
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Lampirkan PDF untuk dikoreksi", tint = colors.textSecondary)
                            }
                            IconButton(
                                onClick = { imageMode = !imageMode },
                                enabled = !state.isSending,
                                modifier = Modifier.size(40.dp).clip(CircleShape)
                                    .background(if (imageMode) colors.primaryStart else Color.Transparent)
                            ) {
                                Icon(
                                    Icons.Rounded.Image,
                                    contentDescription = if (imageMode) "Mode gambar aktif" else "Mode gambar",
                                    tint = if (imageMode) Color.White else colors.textSecondary
                                )
                            }
                            TextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(if (imageMode) "Deskripsikan gambar..." else "Tulis pesan...") },
                                maxLines = 4,
                                enabled = !state.isSending,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent
                                )
                            )
                        }
                    }
                    val showMic = prompt.isBlank() && !imageMode
                    val canSend = (prompt.isNotBlank() || showMic) && !state.isSending
                    IconButton(
                        onClick = {
                            if (showMic) startMic()
                            else {
                                if (imageMode) viewModel.generateImage(prompt) else viewModel.sendMessage(prompt)
                                prompt = ""
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier.padding(start = 10.dp).size(54.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                if (canSend) Brush.linearGradient(listOf(colors.primaryEnd, colors.primaryStart))
                                else Brush.linearGradient(listOf(colors.primaryStart.copy(alpha = 0.55f), colors.primaryStart.copy(alpha = 0.55f)))
                            )
                    ) {
                        if (showMic) Icon(Icons.Rounded.Mic, contentDescription = "Bicara", tint = Color.White)
                        else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim", tint = Color.White)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = colors.primaryEnd, modifier = Modifier.size(16.dp))
                    Text(
                        " Powered by LN AI",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }

    viewerPath?.let { path ->
        Dialog(onDismissRequest = { viewerPath = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = File(path),
                    contentDescription = "Gambar buatan LN AI",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale; scaleY = scale
                            translationX = offset.x; translationY = offset.y
                        }
                )
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewerPath = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { pickedChats = emptySet(); shareImagePath = path; viewerPath = null }) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim ke chat", tint = Color.White)
                    }
                    IconButton(onClick = { viewModel.saveImage(path) }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Simpan ke galeri", tint = Color.White)
                    }
                }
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

@Composable
private fun SuggestionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            Text(
                label,
                Modifier.weight(1f).padding(horizontal = 14.dp),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun AiAvatar() {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF0E6B45), Color(0xFF053D29))))
            .border(1.dp, AiAccent.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.requiredSize(78.dp).offset(y = (-7).dp)) {
            LnAiMascot(size = 78.dp, animated = false, showOrbit = false)
        }
    }
}
