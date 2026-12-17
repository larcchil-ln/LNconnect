package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.theme.LNTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AttachmentPickerSheet(
    onDismiss: () -> Unit,
    onPickGallery: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenVideoNote: () -> Unit,
    onPickDocument: () -> Unit,
    onPickAudio: () -> Unit,
    onPickRecent: (RecentFile) -> Unit
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    val recents = remember { RecentFiles.load(context) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortByName by remember { mutableStateOf(false) }
    var category by remember { mutableIntStateOf(0) }

    val shown = recents
        .filter { category == 0 || (category == 2) == it.isAudio }
        .filter { it.name.contains(query, ignoreCase = true) }
        .let { list -> if (sortByName) list.sortedBy { it.name.lowercase() } else list }

    fun pick(action: () -> Unit) {
        onDismiss()
        action()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                    }
                    if (searching) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Cari berkas") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            "File",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f).padding(start = 8.dp)
                        )
                    }
                    IconButton(onClick = { searching = !searching; query = "" }) {
                        Icon(Icons.Rounded.Search, "Cari", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { sortByName = !sortByName }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            if (sortByName) "Urutkan menurut waktu" else "Urutkan menurut nama",
                            tint = colors.textPrimary
                        )
                    }
                }
                HorizontalDivider(color = colors.outline)

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        SourceRow(Icons.Rounded.Storage, "Telusuri dokumen", "Pilih file berukuran maksimum 45 MB", "attach_document") {
                            pick(onPickDocument)
                        }
                        SourceRow(Icons.Rounded.PhotoLibrary, "Pilih dari galeri", "Pilih foto atau video", "attach_gallery") {
                            pick(onPickGallery)
                        }
                        SourceRow(Icons.Rounded.DocumentScanner, "Pindai dokumen", "Ambil foto dokumen", "attach_camera") {
                            pick(onOpenCamera)
                        }
                        SourceRow(Icons.Rounded.Headphones, "Jelajahi audio", "Pilih file audio atau musik", "attach_audio") {
                            pick(onPickAudio)
                        }
                        SourceRow(Icons.Rounded.RadioButtonChecked, "Catatan video", "Rekam video bulat", "attach_video_note") {
                            pick(onOpenVideoNote)
                        }
                        HorizontalDivider(color = colors.outline)
                        Text(
                            "Terbaru",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp)
                        )
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Semua", "Dokumen", "Musik").forEachIndexed { index, label ->
                                FilterChip(
                                    selected = category == index,
                                    onClick = { category = index },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                if (query.isBlank()) "Berkas yang kamu pilih akan muncul di sini." else "Tidak ada berkas yang cocok.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    items(shown, key = { it.uri.toString() }) { file ->
                        RecentRow(file) { pick { onPickRecent(file) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, subtitle: String, tag: String, onClick: () -> Unit) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Icon(icon, null, tint = colors.iconPrimary, modifier = Modifier.size(28.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun RecentRow(file: RecentFile, onClick: () -> Unit) {
    val colors = LNTheme.colors
    val ext = file.name.substringAfterLast('.', "").uppercase(Locale.US).ifBlank { "FILE" }
    val badge = when {
        ext == "PDF" -> Color(0xFFD50032)
        file.isAudio -> Color(0xFFFF6634)
        else -> Color(0xFF6B7478)
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier.size(36.dp, 42.dp).background(badge, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(ext.take(4), style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(MediaHelper.formatFileSize(file.size), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Text(
                    SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(file.time)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
