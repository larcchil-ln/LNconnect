package com.lnconnect.app.ui.screens.ai

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.lnconnect.app.data.media.PdfTools
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.rounded.GraphicEq
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.AiConversationDto
import com.lnconnect.app.ui.screens.chatroom.MarkdownText
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.ui.theme.LNTheme
import java.io.File
import com.lnconnect.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Subjudul bawaan header LN AI saat belum ada prompt. */
internal const val LN_AI_DEFAULT_SUBTITLE = "Asisten Pintar LNConnect"

/**
 * Judul header dari prompt pertama pengguna: ambil kalimat pertama, maksimal [maxWords] kata
 * (diakhiri "…" bila dipotong). Tanpa prompt -> subjudul bawaan.
 */
internal fun lnAiHeaderTitle(firstUserText: String?, maxWords: Int = 6): String {
    var text = firstUserText.orEmpty()
    // Mode belajar: baris pertama "📄 nama.pdf" bukan bagian prompt.
    if (text.startsWith("📄 ")) text = text.substringAfter('\n', "")
    val firstSentence = text.trim().split(Regex("(?<=[.?!])\\s+|\\n+")).firstOrNull().orEmpty()
    val words = firstSentence.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return LN_AI_DEFAULT_SUBTITLE
    val cutByWords = words.size > maxWords
    val hasMoreSentences = text.trim().length > firstSentence.trim().length
    val title = words.take(maxWords).joinToString(" ").trimEnd(',', ';', ':', '.', '?', '!')
    return if (cutByWords || hasMoreSentences) "$title…" else title
}

private val AiGreenTop = Color(0xFF053D29)
private val AiGreenMid = Color(0xFF0B6B45)
private val AiAccent = Color(0xFF4ADE80)

private fun formatTime(millis: Long): String =
    SimpleDateFormat("HH.mm", Locale.getDefault()).format(Date(millis))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LnAiScreen(
    onBack: () -> Unit,
    viewModel: LnAiViewModel = hiltViewModel()
) {
    // Font Poppins khusus layar LN AI: huruf bulat, lapang, dan jelas dibaca di layar HP.
    val typography = MaterialTheme.typography
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = remember(typography) { typography.withFamily(LnAiFontFamily) },
        shapes = MaterialTheme.shapes
    ) {
        LnAiScreenContent(onBack, viewModel)
    }
}

private val LnAiFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_bold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    // Isi chat sedikit lebih kecil & renggang dari bawaan karena Poppins lebih lebar.
    bodyLarge = bodyLarge.copy(fontFamily = family, fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = bodyMedium.copy(fontFamily = family, fontSize = 13.5.sp, lineHeight = 20.sp),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LnAiScreenContent(
    onBack: () -> Unit,
    viewModel: LnAiViewModel
) {
    BackHandler(onBack = onBack)
    val colors = LNTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val firstName by viewModel.firstName.collectAsStateWithLifecycle("Teman")
    var prompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var imageMode by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // Kategori menu titik tiga: 0 = Umum, 1 = Suara, 2 = Bahasa.
    var menuCategory by remember { mutableStateOf(0) }
    var shareImagePath by remember { mutableStateOf<String?>(null) }
    var pickedChats by remember { mutableStateOf(setOf<String>()) }
    val context = LocalContext.current
    val chats by viewModel.chats.collectAsStateWithLifecycle(emptyList())
    val lockedChats by ChatLockStore.locked.collectAsStateWithLifecycle()
    val greetingTime = remember { System.currentTimeMillis() }
    val clipboard = LocalClipboardManager.current
    var viewerPath by remember { mutableStateOf<String?>(null) }
    var pendingImage by remember { mutableStateOf<Uri?>(null) }
    // true bila file dipilih dari saran "Koreksi dokumenku": setelah file terbaca, koreksi langsung dijalankan.
    var proofreadAfterPick by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val thenProofread = proofreadAfterPick
        proofreadAfterPick = false
        if (uri != null) {
            // Foto yang dipilih lewat tombol "File" diperlakukan sebagai lampiran gambar.
            if (context.contentResolver.getType(uri)?.startsWith("image/") == true) { pendingImage = uri; imageMode = false }
            else viewModel.attachDocument(uri, thenProofread)
        }
    }
    var attachMenuOpen by remember { mutableStateOf(false) }
    var owlMsg by remember { mutableStateOf<String?>(null) }
    var owlTaps by remember { mutableStateOf(0) }
    LaunchedEffect(owlMsg) {
        if (owlMsg != null) { delay(1900); owlMsg = null }
    }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    // 0 = Percakapan, 1 = Semua prompt.
    var historyTab by remember { mutableStateOf(0) }
    var deleteTarget by remember { mutableStateOf<AiConversationDto?>(null) }
    // Edit pesan terkirim: indeks pesan yang diedit dan teks di kolom edit.
    var editIndex by remember { mutableStateOf<Int?>(null) }
    var editText by remember { mutableStateOf("") }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { pendingImage = uri; imageMode = false }
    }
    // ---- Mengetik dengan suara langsung di kolom teks (gelombang), tanpa dialog Google ----
    var dictating by remember { mutableStateOf(false) }
    var dictLevel by remember { mutableStateOf(0f) }
    var dictText by remember { mutableStateOf("") }
    var dictBase by remember { mutableStateOf("") }
    val dictation = remember {
        LnAiDictation(
            context = context,
            languageTag = { viewModel.uiState.value.voiceLang },
            onText = { dictText = it },
            onLevel = { dictLevel = it },
            onProblem = { msg ->
                dictating = false
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }
    DisposableEffect(Unit) { onDispose { dictation.cancel() } }
    fun beginDictation() {
        viewModel.stopSpeaking()
        dictBase = prompt
        dictText = ""
        dictLevel = 0f
        dictating = true
        dictation.start()
    }
    fun cancelDictation() {
        dictation.cancel()
        dictating = false
    }
    fun finishDictation() {
        val spoken = dictation.stop().ifBlank { dictText }.trim()
        dictating = false
        if (spoken.isBlank()) return
        val full = listOf(dictBase.trim(), spoken).filter { it.isNotEmpty() }.joinToString(" ")
        if (viewModel.uiState.value.autoSpeak) {
            viewModel.sendMessage(full, pendingImage)
            prompt = ""; pendingImage = null
        } else {
            prompt = full
        }
    }
    val dictPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginDictation()
        else Toast.makeText(context, "Izin mikrofon diperlukan untuk mengetik dengan suara.", Toast.LENGTH_LONG).show()
    }
    fun startMic() {
        if (dictating) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginDictation()
        else dictPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    val voiceOpen by viewModel.voiceMode.open.collectAsStateWithLifecycle()
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startVoiceMode()
        else Toast.makeText(context, "Izin mikrofon diperlukan untuk mode suara.", Toast.LENGTH_LONG).show()
    }
    fun openVoiceMode() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.startVoiceMode()
        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // ---- Panggilan "Leo": mendengar hanya saat layar ini terlihat, tidak sedang di mode suara aktif, dan AI tidak sedang bicara.
    val voicePaused by viewModel.voicePaused.collectAsStateWithLifecycle()
    var screenResumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        screenResumed = true
        onPauseOrDispose { screenResumed = false }
    }
    val shouldListenForLeo = state.wakeEnabled && screenResumed && (!voiceOpen || voicePaused) && state.speakingIndex < 0 && !dictating
    LaunchedEffect(shouldListenForLeo) {
        if (shouldListenForLeo) viewModel.startWakeWord() else viewModel.stopWakeWord()
    }
    DisposableEffect(Unit) { onDispose { viewModel.stopWakeWord() } }
    LaunchedEffect(screenResumed) { if (!screenResumed && dictating) finishDictation() }
    LaunchedEffect(voiceOpen) { if (voiceOpen && dictating) cancelDictation() }
    val wakePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setWakeWordEnabled(true)
        else Toast.makeText(context, "Izin mikrofon diperlukan untuk memanggil Leo.", Toast.LENGTH_LONG).show()
    }
    fun toggleWakeWord() {
        when {
            state.wakeEnabled -> viewModel.setWakeWordEnabled(false)
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                viewModel.setWakeWordEnabled(true)
            else -> wakePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    // true bila yang disimpan adalah jawaban AI biasa (markdown), false untuk hasil koreksi dokumen.
    var pendingExportMarkdown by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val pending = pendingExport
        if (uri != null && pending != null) viewModel.savePdf(uri, pending.first, pending.second, pendingExportMarkdown)
        pendingExport = null
    }
    // File buatan LN AI (Word, Excel, PowerPoint, PDF, HTML, teks/kode): nama + isi yang menunggu dipilih lokasinya.
    var pendingFile by remember { mutableStateOf<Pair<String, String>?>(null) }
    val fileExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val pending = pendingFile
        if (uri != null && pending != null) viewModel.saveGeneratedFile(uri, pending.first, pending.second)
        pendingFile = null
    }
    LaunchedEffect(state.messages.size, state.isSending, state.error) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) listState.animateScrollToItem(total - 1)
    }
    // Ikuti jawaban yang sedang mengalir selama pengguna masih berada di dasar percakapan.
    LaunchedEffect(state.streamingText.length / 30, state.steps.size, state.streamingCards.size) {
        if (!state.isSending) return@LaunchedEffect
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        if (last != null && last.index >= info.totalItemsCount - 1) listState.scrollBy(100_000f)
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

    // Saat mode suara terbuka, seluruh chat di belakang di-blur (Android 12+) lalu ditutup lapisan kaca tipis.
    val chatBlur = animateDpAsState(if (voiceOpen) 28.dp else 0.dp, tween(400), label = "chatBlur")
    Box(Modifier.fillMaxSize().background(colors.background)) {
      Box(
        Modifier.fillMaxSize().graphicsLayer {
            val px = chatBlur.value.toPx()
            if (px > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                renderEffect = BlurEffect(px, px, TileMode.Clamp)
            }
        }
      ) {
        // Latar polos mengikuti tema (bersih seperti Claude): jawaban AI tampil langsung di atasnya.
        Column(Modifier.fillMaxSize().imePadding()) {
            // ===== Header =====
            Row(
                modifier = Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = colors.textPrimary)
                }
                Spacer(Modifier.width(48.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // Kosong -> "LN AI"; setelah ada percakapan -> judul dari prompt pertama (seperti Claude).
                    val headerTitle = lnAiHeaderTitle(state.messages.firstOrNull { it.role == "user" }?.content)
                    val shownTitle = if (state.messages.isEmpty() || headerTitle == LN_AI_DEFAULT_SUBTITLE) "LN AI" else headerTitle
                    Crossfade(targetState = shownTitle, label = "aiHeaderTitle") { title ->
                        Text(
                            title,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { viewModel.loadConversations(); viewModel.loadPrompts(); historyOpen = true }) {
                    Icon(Icons.Rounded.History, contentDescription = "Riwayat", tint = colors.textPrimary)
                }
                Box {
                    IconButton(onClick = { menuCategory = 0; menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = colors.textPrimary)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.width(264.dp)
                    ) {
                        // Pilih kategori dulu, supaya isi menu pendek dan rapi.
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Umum", "Suara", "Bahasa").forEachIndexed { i, label ->
                                val selected = menuCategory == i
                                Box(
                                    Modifier.weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) colors.primaryStart else colors.primaryStart.copy(alpha = 0.10f))
                                        .clickable { menuCategory = i }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        when (menuCategory) {
                            0 -> {
                                DropdownMenuItem(
                                    text = { Text("Percakapan baru") },
                                    onClick = { menuOpen = false; viewModel.newConversation(); prompt = ""; pendingImage = null }
                                )
                                DropdownMenuItem(
                                    text = { Text("Riwayat percakapan") },
                                    onClick = { menuOpen = false; viewModel.loadConversations(); viewModel.loadPrompts(); historyTab = 0; historyOpen = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Semua prompt") },
                                    onClick = { menuOpen = false; viewModel.loadConversations(); viewModel.loadPrompts(); historyTab = 1; historyOpen = true }
                                )
                            }
                            1 -> {
                                DropdownMenuItem(
                                    text = { Text(if (state.autoSpeak) "✓ Balas dengan suara" else "Balas dengan suara") },
                                    onClick = { viewModel.toggleAutoSpeak() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (state.wakeEnabled) "✓ Panggil dengan \"Hei Leo\"" else "Panggil dengan \"Hei Leo\"") },
                                    onClick = { menuOpen = false; toggleWakeWord() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (state.bargeInEnabled) "✓ Sela Leo dengan suara" else "Sela Leo dengan suara") },
                                    onClick = { menuOpen = false; viewModel.toggleBargeIn() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Dikte suara (isi kolom ketik)") },
                                    onClick = { menuOpen = false; startMic() }
                                )
                            }
                            else -> {
                                LnAiVoiceLanguages.forEach { (tag, label) ->
                                    DropdownMenuItem(
                                        text = { Text(if (state.voiceLang == tag) "✓ $label" else label) },
                                        onClick = { viewModel.setVoiceLanguage(tag); menuOpen = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ===== Isi percakapan =====
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (state.isRestoring) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.primaryStart, strokeWidth = 3.dp)
                        }
                    }
                }
                if (state.messages.isEmpty() && !state.isRestoring) {
                    item {
                        val name = firstName.ifBlank { "Teman" }
                        val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
                        val greeting = when (hour) {
                            in 5..10 -> "Cerah nih, $name"
                            in 11..17 -> "Gimana siang ini, $name?"
                            in 18..23 -> "Malam, $name"
                            else -> "Begadang nih, $name"
                        }
                        val tapLines = listOf("Hehe, geli!", "Halo juga, $name!", "Ada yang bisa kubantu?", "Hoo hoo!")
                        Column(
                            Modifier.fillParentMaxSize().padding(bottom = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            LnAiOwl(size = 260.dp) {
                                owlMsg = tapLines[owlTaps % tapLines.size]
                                owlTaps++
                            }
                            Spacer(Modifier.height(8.dp))
                            Crossfade(targetState = owlMsg ?: greeting, label = "aiGreeting") { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                itemsIndexed(state.messages) { index, message ->
                    val isUser = message.role == "user"
                    // Animasi interaktif (WebView) memakai geser horizontal sendiri; balas lewat tombol saja untuk pesan itu.
                    SwipeToReply(enabled = !message.content.contains("ln-widget") && !message.content.contains("ln-card"), onReply = { viewModel.setReplyTarget(index) }) {
                    if (isUser) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Column(Modifier.fillMaxWidth(0.88f), horizontalAlignment = Alignment.End) {
                                // Foto bersih seperti di chat biasa: hanya gambarnya, tanpa frame/latar berwarna.
                                message.imagePath?.let { path ->
                                    LnAiUserPhoto(path) { viewerPath = path }
                                    Spacer(Modifier.height(6.dp))
                                }
                                Surface(color = colors.primaryStart, shape = RoundedCornerShape(22.dp)) {
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                        message.quote?.let { quote ->
                                            LnAiQuoteBlock(quote, onDark = true)
                                            Spacer(Modifier.height(8.dp))
                                        }
                                        // Teks prompt bisa ditahan lama lalu dipilih/disalin (sorotan putih di atas latar hijau).
                                        CompositionLocalProvider(
                                            LocalTextSelectionColors provides TextSelectionColors(
                                                handleColor = Color.White,
                                                backgroundColor = Color.White.copy(alpha = 0.35f)
                                            )
                                        ) {
                                            SelectionContainer {
                                                Text(message.content, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                            }
                                        }
                                    }
                                }
                                // Pesan mode belajar diawali baris "📄 nama.pdf"; yang disalin/diedit hanya isi pertanyaannya.
                                val promptText = if (message.content.startsWith("📄 ")) message.content.substringAfter('\n', message.content) else message.content
                                // Pil hijau di belakang ikon putih: tetap terbaca di atas latar gelap maupun terang.
                                Row(
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(AiGreenMid.copy(alpha = 0.92f))
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(promptText))
                                            Toast.makeText(context, "Prompt disalin", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin prompt", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                    if (!state.isSending && !state.isGeneratingImage && message.docText == null) {
                                        IconButton(
                                            onClick = {
                                                val photo = message.imagePath
                                                if (photo != null) {
                                                    // Pesan berfoto: muat ulang foto + prompt ke kolom ketik supaya bisa diubah lalu dikirim lagi.
                                                    prompt = promptText
                                                    pendingImage = Uri.fromFile(File(photo))
                                                    imageMode = state.messages.getOrNull(index + 1)?.let { it.role == "assistant" && it.imagePath != null } == true
                                                    Toast.makeText(context, "Foto dan prompt dimuat ke kolom ketik", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    editText = promptText
                                                    editIndex = index
                                                }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit pesan", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        formatTime(message.time),
                                        Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        color = Color.White.copy(alpha = 0.9f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    } else {
                        // Jawaban AI selebar layar (seperti Claude): tanpa avatar di samping, teks memakai seluruh lebar.
                        run {
                            Column(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AiAvatar(size = 30.dp)
                                    Text(
                                        "LN AI",
                                        Modifier.padding(start = 8.dp).weight(1f),
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        formatTime(message.time),
                                        color = colors.textSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                if (message.steps.isNotEmpty()) {
                                    LnAiStepsSummary(message.steps)
                                    Spacer(Modifier.height(10.dp))
                                }
                                LnAiRichContent(
                                    message.content,
                                    onSaveFile = { fileName, fileContent ->
                                        pendingFile = fileName to fileContent
                                        fileExportLauncher.launch(fileName)
                                    },
                                    onShareFile = { fileName, fileContent -> viewModel.shareGeneratedFile(fileName, fileContent) }
                                )
                                if (message.cards.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    message.cards.forEach { card ->
                                        LnAiCard(card)
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                                message.docText?.let { doc ->
                                    val baseName = (message.docName ?: "dokumen").removeSuffix(".pdf").removeSuffix(".PDF")
                                    Spacer(Modifier.height(8.dp))
                                    SelectionContainer {
                                        Text(
                                            if (doc.length > 420) doc.take(420).trimEnd() + "…" else doc,
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    FlowRow {
                                        TextButton(onClick = {
                                            pendingExport = baseName to doc
                                            pendingExportMarkdown = false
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
                                        TextButton(onClick = { viewModel.shareDocumentPdf(baseName, doc) }) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                            Text("  Bagikan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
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
                                    FlowRow {
                                        TextButton(onClick = { pickedChats = emptySet(); shareImagePath = path }) {
                                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                            Text("  Kirim", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                        }
                                        TextButton(onClick = { viewModel.saveImage(path) }) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                            Text("  Simpan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                        }
                                        TextButton(onClick = { viewModel.shareImageExternal(path) }) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                            Text("  Bagikan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                if (message.imagePath == null && message.docText == null && message.content.isNotBlank()) {
                                    // Pengguna minta PDF di pesan sebelumnya -> tampilkan kartu PDF yang jelas di bawah jawaban.
                                    val askedPdf = state.messages.getOrNull(index - 1)
                                        ?.takeIf { it.role == "user" }?.content
                                        ?.contains(Regex("\\b(pdf|\\.pdf)\\b", RegexOption.IGNORE_CASE)) == true
                                    val answerMd = remember(message.content) { LnAiRich.plainText(message.content) }
                                    val pdfTitle = remember(answerMd) { PdfTools.titleFromMarkdown(answerMd) }
                                    val hasFileCard = remember(message.content) { LnAiRich.parse(message.content).any { it is LnAiRich.Part.File } }
                                    if (askedPdf && !hasFileCard && !state.isSending) {
                                        Spacer(Modifier.height(8.dp))
                                        Surface(
                                            color = colors.primaryStart.copy(alpha = 0.10f),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(22.dp))
                                                    Text(
                                                        "  $pdfTitle.pdf",
                                                        color = colors.textPrimary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1
                                                    )
                                                }
                                                FlowRow {
                                                    TextButton(onClick = {
                                                        pendingExport = pdfTitle to answerMd
                                                        pendingExportMarkdown = true
                                                        exportLauncher.launch("${PdfTools.safeFileName(pdfTitle)}.pdf")
                                                    }) {
                                                        Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                        Text("  Simpan PDF", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                                    }
                                                    TextButton(onClick = { viewModel.shareAnswerPdf(pdfTitle, answerMd) }) {
                                                        Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                                        Text("  Kirim / Bagikan PDF", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (message.imagePath == null && message.docText == null) {
                                    val speaking = state.speakingIndex == index
                                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(LnAiRich.plainText(message.content)))
                                                Toast.makeText(context, "Jawaban disalin", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin", tint = colors.textSecondary, modifier = Modifier.size(19.dp))
                                        }
                                        IconButton(onClick = { viewModel.toggleSpeak(index) }, modifier = Modifier.size(34.dp)) {
                                            Icon(
                                                if (speaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                                contentDescription = if (speaking) "Hentikan suara" else "Bacakan",
                                                tint = colors.primaryStart,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(onClick = { viewModel.saveVoice(index) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Simpan suara", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { viewModel.setReplyTarget(index) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Balas", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val md = LnAiRich.plainText(message.content)
                                                viewModel.shareAnswerPdf(PdfTools.titleFromMarkdown(md), md)
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Jadikan PDF", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { viewModel.shareText(LnAiRich.plainText(message.content)) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
                if (state.isSending) {
                    item {
                        if (state.steps.isNotEmpty() || state.streamingText.isNotEmpty() || state.streamingCards.isNotEmpty()) {
                            LnAiLiveBlock(state)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AiAvatar()
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primaryStart)
                                Text(state.progress ?: if (state.isGeneratingImage) "LN AI sedang membuat gambar..." else "LN AI sedang berpikir...", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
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

            // ===== Kolom input: ramping satu baris saat kosong, meluas saat mengetik =====
            Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 8.dp, top = 6.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = colors.surface,
                    shadowElevation = 4.dp
                ) {
                    Column(Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                        pendingImage?.let { uri ->
                            Box(Modifier.padding(start = 8.dp, top = 6.dp, bottom = 4.dp)) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Gambar terlampir",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp))
                                )
                                IconButton(
                                    onClick = { pendingImage = null },
                                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp)
                                        .size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.65f))
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus gambar", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        state.studyDocName?.let { docName ->
                            Row(
                                Modifier.padding(start = 8.dp, top = 6.dp, bottom = 2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.primaryStart.copy(alpha = 0.14f))
                                    .padding(start = 10.dp, end = 2.dp)
                                    .testTag("ln_ai_study_chip"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(16.dp))
                                Text(
                                    if (state.studyDocInfo.isNotEmpty()) "  $docName · ${state.studyDocInfo}" else "  $docName",
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 220.dp)
                                )
                                IconButton(onClick = { viewModel.removeStudyPdf() }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Lepas file", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        state.replyTarget?.let { target ->
                            LnAiReplyPreview(target, onClose = { viewModel.clearReply() })
                        }
                        val hasText = prompt.isNotBlank()
                        val expanded = hasText || pendingImage != null || imageMode || state.studyDocName != null ||
                            state.replyTarget != null || state.isSending
                        val canSendNow = hasText || pendingImage != null
                        val showStop = state.isSending
                        val showMic = !showStop && !canSendNow && !imageMode
                        val enabledAction = showStop || showMic || canSendNow
                        if (dictating) {
                            LnAiDictationBar(
                                level = dictLevel,
                                liveText = dictText,
                                onCancel = { cancelDictation() },
                                onDone = { finishDictation() }
                            )
                        } else
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).animateContentSize()) {
                            BasicTextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier
                                    .align(if (expanded) Alignment.TopStart else Alignment.CenterStart)
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (expanded) 12.dp else 48.dp,
                                        end = if (expanded) 12.dp else 92.dp,
                                        bottom = if (expanded) 50.dp else 0.dp
                                    ),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.primaryStart),
                                minLines = 1,
                                maxLines = 8,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                decorationBox = { inner ->
                                    Box(
                                        Modifier.heightIn(min = 48.dp).padding(top = if (expanded) 4.dp else 0.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (prompt.isEmpty()) {
                                            Text(
                                                when {
                                                    imageMode && pendingImage != null -> "Tulis cara mengedit foto, mis. “jadikan karikatur”..."
                                                    imageMode -> "Deskripsikan gambar yang ingin dibuat..."
                                                    pendingImage != null -> "Tanya soal foto, atau minta diedit (mis. “ganti latar jadi pantai”)..."
                                                    state.studyDocName != null -> "Tanyakan isi file, mis. “hidrokel”, atau ketik “koreksi”..."
                                                    else -> "Tanya LN AI"
                                                },
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                            Row(
                                Modifier.align(if (expanded) Alignment.BottomStart else Alignment.CenterStart),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    IconButton(
                                        onClick = { attachMenuOpen = true },
                                        enabled = !state.isSending,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Lampirkan", tint = colors.textPrimary)
                                    }
                                    DropdownMenu(expanded = attachMenuOpen, onDismissRequest = { attachMenuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Foto") },
                                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                            onClick = {
                                                attachMenuOpen = false
                                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("File (PDF, Word, Excel, ZIP, dll)") },
                                            leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                                            onClick = {
                                                attachMenuOpen = false
                                                proofreadAfterPick = false
                                                filePicker.launch(arrayOf("*/*"))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Buat gambar") },
                                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                            onClick = {
                                                attachMenuOpen = false
                                                imageMode = true
                                            }
                                        )
                                    }
                                }
                                if (imageMode) {
                                    Row(
                                        Modifier.clip(RoundedCornerShape(50))
                                            .background(colors.primaryStart)
                                            .clickable(enabled = !state.isSending) { imageMode = false }
                                            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text(
                                            if (pendingImage != null) "  Edit gambar" else "  Buat gambar",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Icon(Icons.Rounded.Close, contentDescription = "Matikan mode gambar", tint = Color.White, modifier = Modifier.padding(start = 4.dp).size(14.dp))
                                    }
                                }
                            }
                            Row(
                                Modifier.align(if (expanded) Alignment.BottomEnd else Alignment.CenterEnd),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (expanded) {
                                    Box {
                                        val currentModel = state.models.firstOrNull { it.id == state.selectedModel } ?: state.models.first()
                                        Row(
                                            Modifier.clip(RoundedCornerShape(50))
                                                .clickable(enabled = !state.isSending) { modelMenuOpen = true }
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                                .alpha(if (imageMode) 0.5f else 1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                currentModel.label,
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 130.dp)
                                            )
                                            Icon(Icons.Rounded.ExpandMore, contentDescription = "Pilih model AI", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                        DropdownMenu(expanded = modelMenuOpen, onDismissRequest = { modelMenuOpen = false }) {
                                            state.models.forEach { model ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Column {
                                                            Text(model.label, style = MaterialTheme.typography.bodyLarge)
                                                            if (model.note.isNotBlank()) {
                                                                Text(model.note, color = colors.textSecondary, style = MaterialTheme.typography.labelSmall)
                                                            }
                                                        }
                                                    },
                                                    trailingIcon = {
                                                        if (model.id == state.selectedModel) {
                                                            Icon(Icons.Rounded.Check, contentDescription = "Dipilih", tint = colors.primaryStart)
                                                        }
                                                    },
                                                    onClick = { viewModel.selectModel(model.id); modelMenuOpen = false }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Mic kecil: ketik dengan suara langsung di kolom (gelombang).
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = !state.isSending) { startMic() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Mic,
                                            contentDescription = "Ketik dengan suara",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                // Tombol aksi utama: mode suara / kirim / berhenti. Ukuran tetap, ikon ganti dengan halus.
                                val actionKind = when {
                                    showStop -> 0
                                    showMic -> 1
                                    else -> 2
                                }
                                Box(
                                    Modifier
                                        .padding(start = 4.dp)
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (enabledAction) Brush.linearGradient(listOf(colors.primaryEnd, colors.primaryStart))
                                            else Brush.linearGradient(listOf(colors.primaryStart.copy(alpha = 0.4f), colors.primaryStart.copy(alpha = 0.4f)))
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                        .clickable(enabled = enabledAction) {
                                            when {
                                                showStop -> viewModel.stopGenerating()
                                                showMic -> openVoiceMode()
                                                imageMode -> { viewModel.generateImage(prompt, pendingImage); prompt = ""; pendingImage = null }
                                                else -> {
                                                    viewModel.sendMessage(prompt, pendingImage)
                                                    prompt = ""; pendingImage = null
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Crossfade(targetState = actionKind, label = "ai_action_icon") { kind ->
                                        when (kind) {
                                            0 -> Icon(Icons.Rounded.Stop, contentDescription = "Hentikan", tint = Color.White, modifier = Modifier.size(22.dp))
                                            1 -> Icon(Icons.Rounded.GraphicEq, contentDescription = "Mode suara", tint = Color.White, modifier = Modifier.size(22.dp))
                                            else -> Icon(Icons.Rounded.ArrowUpward, contentDescription = "Kirim", tint = Color.White, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    "LN AI bisa keliru. Periksa info penting.",
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    textAlign = TextAlign.Center,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
      }
        AnimatedVisibility(visible = voiceOpen, enter = fadeIn(), exit = fadeOut()) {
            LnAiVoiceModeScreen(
                controller = viewModel.voiceMode,
                voices = state.voices,
                selectedVoice = state.selectedVoice,
                onSelectVoice = viewModel::selectVoice,
                models = state.models,
                selectedModel = state.selectedModel,
                onSelectModel = viewModel::selectModel,
                languages = LnAiVoiceLanguages,
                selectedLang = state.voiceLang,
                onSelectLang = viewModel::setVoiceLanguage,
                wakeHint = state.wakeEnabled,
                onClose = { viewModel.stopVoiceMode() }
            )
        }
    }

    if (historyOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { historyOpen = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
                Text("Riwayat", color = colors.textPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(colors.primaryEnd, colors.primaryStart)))
                        .clickable {
                            viewModel.newConversation(); prompt = ""; pendingImage = null; historyOpen = false
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                    Text("  Percakapan baru", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Percakapan", "Semua prompt").forEachIndexed { i, label ->
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(if (historyTab == i) colors.primaryStart else Color.Transparent)
                                .border(1.dp, if (historyTab == i) Color.Transparent else colors.outline, RoundedCornerShape(50))
                                .clickable { historyTab = i }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                label,
                                color = if (historyTab == i) Color.White else colors.textSecondary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    historyTab == 1 ->
                        if (state.prompts.isEmpty()) {
                            Text("Belum ada prompt. Semua yang kamu ketik ke LN AI akan tercatat di sini.", color = colors.textSecondary, modifier = Modifier.padding(vertical = 24.dp))
                        } else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                            items(state.prompts, key = { it.id }) { item ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .clickable { viewModel.openConversation(item.conversationId); historyOpen = false }
                                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.text,
                                            color = colors.textPrimary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(item.createdAt)),
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(item.text))
                                        Toast.makeText(context, "Prompt disalin", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin prompt", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { prompt = item.text; historyOpen = false }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Pakai lagi", tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    state.historyLoading && state.conversations.isEmpty() ->
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.primaryStart)
                        }
                    state.conversations.isEmpty() ->
                        Text("Belum ada riwayat. Percakapanmu akan tersimpan di sini.", color = colors.textSecondary, modifier = Modifier.padding(vertical = 24.dp))
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                        items(state.conversations, key = { it.id }) { conversation ->
                            val current = conversation.id == state.conversationId
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(if (current) colors.primaryStart.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { viewModel.openConversation(conversation.id); historyOpen = false }
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        conversation.title.removePrefix("🖼️ "),
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(conversation.updatedAt)),
                                        color = colors.textSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = { deleteTarget = conversation }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editIndex?.let { index ->
        AlertDialog(
            onDismissRequest = { editIndex = null },
            title = { Text("Edit pesan") },
            text = {
                Column {
                    TextField(
                        value = editText,
                        onValueChange = { editText = it },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 8
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Jawaban LN AI untuk pesan ini dan pesan sesudahnya akan diganti dengan jawaban baru.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editText.isNotBlank(),
                    onClick = { viewModel.editAndResend(index, editText); editIndex = null }
                ) { Text("Kirim ulang") }
            },
            dismissButton = { TextButton(onClick = { editIndex = null }) { Text("Batal") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus percakapan?") },
            text = { Text("\"${target.title.removePrefix("🖼️ ").take(60)}\" akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteConversation(target.id); deleteTarget = null }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } }
        )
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
                    IconButton(onClick = { viewModel.shareImageExternal(path) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = Color.White)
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

/** Foto pesan pengguna tanpa frame (sama seperti foto di chat biasa): rasio asli, sudut membulat. */
@Composable
private fun LnAiUserPhoto(path: String, onClick: () -> Unit) {
    val ratio = remember(path) {
        runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) (bounds.outWidth.toFloat() / bounds.outHeight).coerceIn(0.62f, 1.65f) else 1f
        }.getOrDefault(1f)
    }
    AsyncImage(
        model = File(path),
        contentDescription = "Foto terlampir",
        contentScale = ContentScale.Crop,
        modifier = Modifier.width(240.dp).aspectRatio(ratio).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    )
}

@Composable
private fun SuggestionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = LNTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f))
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(26.dp))
            Text(
                label,
                Modifier.weight(1f).padding(horizontal = 14.dp),
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium
            )
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textSecondary)
        }
    }
}

@Composable
private fun AiAvatar(size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF0E6B45), Color(0xFF053D29))))
            .border(1.dp, AiAccent.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.requiredSize(size * 1.77f).offset(y = -(size * 0.16f))) {
            LnAiMascot(size = size * 1.77f, animated = false, showOrbit = false)
        }
    }
}


// ---------- Balas pesan (swipe / tombol) ----------

/** Geser gelembung ke kanan untuk membalas, seperti di WhatsApp. */
@Composable
private fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
    if (!enabled) { content(); return }
    val colors = LNTheme.colors
    val density = LocalDensity.current
    val trigger = with(density) { 64.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var fired by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { fired = false },
                onDragEnd = { scope.launch { offsetX.animateTo(0f) } },
                onDragCancel = { scope.launch { offsetX.animateTo(0f) } },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    val next = (offsetX.value + amount * 0.6f).coerceIn(0f, trigger * 1.25f)
                    scope.launch { offsetX.snapTo(next) }
                    if (!fired && next >= trigger) {
                        fired = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReply()
                    }
                }
            )
        }
    ) {
        val progress = (offsetX.value / trigger).coerceIn(0f, 1f)
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(34.dp)
                .graphicsLayer { alpha = progress; scaleX = 0.6f + 0.4f * progress; scaleY = 0.6f + 0.4f * progress }
                .clip(CircleShape).background(colors.primaryStart.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.offset { IntOffset(offsetX.value.roundToInt(), 0) }) { content() }
    }
}

/** Kutipan pesan yang dibalas, di dalam gelembung. */
@Composable
private fun LnAiQuoteBlock(quote: LnAiQuote, onDark: Boolean) {
    val colors = LNTheme.colors
    val bar = if (onDark) Color.White.copy(alpha = 0.85f) else colors.primaryStart
    val bg = if (onDark) Color.White.copy(alpha = 0.16f) else colors.primaryStart.copy(alpha = 0.10f)
    val textColor = if (onDark) Color.White.copy(alpha = 0.92f) else colors.textSecondary
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(bar))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                if (quote.role == "assistant") "LN AI" else "Kamu",
                color = bar, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium
            )
            Text(
                quote.text, color = textColor, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Pratinjau pesan yang akan dibalas, tampil di atas kolom input. */
@Composable
private fun LnAiReplyPreview(quote: LnAiQuote, onClose: () -> Unit) {
    val colors = LNTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(colors.primaryStart.copy(alpha = 0.10f))
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(colors.primaryStart))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                if (quote.role == "assistant") "Membalas LN AI" else "Membalas pesanmu",
                color = colors.primaryStart, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium
            )
            Text(
                quote.text, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Batalkan balasan", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------- Panel proses LN AI (langkah kerja + jawaban yang mengalir) ----------

/** Gelembung sementara selama LN AI bekerja: langkah, kartu data yang sudah tiba, dan teks jawaban yang sedang ditulis. */
@Composable
private fun LnAiLiveBlock(state: LnAiUiState) {
    val colors = LNTheme.colors
    run {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AiAvatar(size = 30.dp)
                Text(
                    "LN AI",
                    Modifier.padding(start = 8.dp).weight(1f),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (state.steps.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.steps.forEach { LnAiStepRow(it) }
                }
            }
            state.streamingCards.forEach { card ->
                Spacer(Modifier.height(10.dp))
                LnAiCard(card)
            }
            if (state.streamingText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                LnAiRichContent(lnAiStreamingDisplay(state.streamingText))
            }
        }
    }
}

@Composable
private fun LnAiStepRow(step: LnAiStep) {
    val colors = LNTheme.colors
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp).size(18.dp), contentAlignment = Alignment.Center) {
            if (step.done) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
            } else {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.primaryStart)
            }
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(
                step.label,
                color = if (step.done) colors.textSecondary else colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium
            )
            step.detail?.takeIf { it.isNotBlank() }?.let {
                Text("via $it", color = colors.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Ringkasan langkah yang sudah selesai di atas jawaban; ketuk untuk melihat rinciannya. */
@Composable
private fun LnAiStepsSummary(steps: List<LnAiStep>) {
    val colors = LNTheme.colors
    var open by remember { mutableStateOf(false) }
    val headline = steps.firstOrNull { it.id == "search" }?.label ?: "Selesai"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(colors.primaryStart.copy(alpha = 0.08f))
            .clickable { open = !open }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(16.dp))
            Text(
                "  $headline",
                Modifier.weight(1f),
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) "Sembunyikan langkah" else "Lihat langkah",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEach { LnAiStepRow(it.copy(done = true)) }
            }
        }
    }
}
