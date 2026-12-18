package com.lnconnect.app.ui.screens.chatroom

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.components.AnimatedHeaderPhoto
import com.lnconnect.app.ui.components.CropDialog
import com.lnconnect.app.ui.components.HeaderStyle
import com.lnconnect.app.ui.components.PersonalWallpaper
import com.lnconnect.app.ui.theme.LNTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperSheet(
    chatId: String,
    hasWallpaper: Boolean,
    onSetWallpaper: (Uri) -> Unit,
    onRemoveWallpaper: () -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LNTheme.colors
    val screen = LocalConfiguration.current
    // 0 = berdua (semua anggota), 1 = pribadi (hanya HP ini), 2 = header
    var target by rememberSaveable { mutableStateOf(0) }
    var cropUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        cropUri = uri
    }
    fun pick(t: Int) {
        target = t
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val headerPhoto = HeaderStyle.chatPhotos[chatId]
    val personal = PersonalWallpaper.paths[chatId]
    LaunchedEffect(Unit) { PersonalWallpaper.load(context) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Wallpaper untuk saya", style = MaterialTheme.typography.titleMedium)
            Text("Hanya terlihat di HP kamu. Menimpa wallpaper berdua.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { pick(1) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (personal != null) "Ganti wallpaper pribadi" else "Pilih dari galeri")
            }
            if (personal != null) TextButton(onClick = { PersonalWallpaper.remove(context, chatId) }) {
                Text("Hapus wallpaper pribadi", color = colors.danger)
            }

            Text("Wallpaper untuk berdua", style = MaterialTheme.typography.titleMedium)
            Text("Terlihat oleh semua anggota chat ini.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { pick(0) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (hasWallpaper) "Ganti wallpaper berdua" else "Pilih dari galeri")
            }
            if (hasWallpaper) TextButton(onClick = onRemoveWallpaper) { Text("Hapus wallpaper berdua", color = colors.danger) }

            Text("Wallpaper header", style = MaterialTheme.typography.titleMedium)
            Text("Hanya di HP kamu.", style = MaterialTheme.typography.bodySmall)
            if (headerPhoto != null) {
                AnimatedHeaderPhoto(
                    headerPhoto, HeaderStyle.effect, colors.background.copy(alpha = 0.3f),
                    Modifier.fillMaxWidth().height(68.dp).clip(LNTheme.shapes.card)
                )
                Text("Efek animasi (berlaku untuk semua header)", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderStyle.effects.forEach { name ->
                        FilterChip(
                            selected = HeaderStyle.effect == name,
                            onClick = { HeaderStyle.chooseEffect(context, name) },
                            label = { Text(name) }
                        )
                    }
                }
            }
            OutlinedButton(onClick = { pick(2) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (headerPhoto != null) "Ganti foto header" else "Pilih dari galeri")
            }
            if (headerPhoto != null) TextButton(onClick = { HeaderStyle.removeChatPhoto(context, chatId) }) {
                Text("Hapus foto header", color = colors.danger)
            }
        }
    }

    cropUri?.let { source ->
        CropDialog(
            uri = source,
            aspect = if (target == 2) 5.2f else screen.screenWidthDp.toFloat() / screen.screenHeightDp,
            allowDim = true,
            onDismiss = { cropUri = null }
        ) { result ->
            cropUri = null
            when (target) {
                0 -> onSetWallpaper(result)
                1 -> if (!PersonalWallpaper.set(context, chatId, result)) onMessage("Foto gagal dimuat")
                else -> if (!HeaderStyle.setChatPhoto(context, chatId, result)) onMessage("Foto gagal dimuat")
            }
        }
    }
}
