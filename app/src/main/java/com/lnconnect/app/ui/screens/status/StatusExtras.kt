package com.lnconnect.app.ui.screens.status

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.StatusGroupDto
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StatusCard(group: StatusGroupDto?, label: String, onClick: () -> Unit, onAdd: (() -> Unit)? = null) {
    val colors = LNTheme.colors
    val item = group?.items?.lastOrNull()
    Box(Modifier.size(width = 108.dp, height = 180.dp).clip(LNTheme.shapes.medium).background(colors.elevated)
        .border(1.dp, colors.outline, LNTheme.shapes.medium).clickable(onClick = onClick)) {
        if (item?.mediaKey != null) {
            AsyncImage(MediaHelper.buildMediaRequestUrl(item.mediaKey), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (item != null) {
            Box(Modifier.fillMaxSize().background(statusBrushForKey(item.bg)).padding(8.dp), Alignment.Center) {
                Text(item.text.orEmpty(), color = Color.White, maxLines = 4, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (group != null) Box(Modifier.padding(8.dp)) {
            StatusRingAvatar(group.displayName, group.avatarKey, group.items.size, group.hasUnviewed, false, 40.dp)
        }
        if (onAdd != null) IconButton(onAdd, Modifier.align(Alignment.Center)) {
            Icon(Icons.Rounded.AddCircle, "Tambah status", tint = colors.primaryEnd, modifier = Modifier.size(40.dp))
        }
        Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
            color = if (item != null) Color.White else colors.textPrimary,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(if (item != null) Color.Black.copy(alpha = 0.45f) else Color.Transparent).padding(8.dp))
    }
}

private fun recentMedia(context: Context): List<Pair<Uri, Boolean>> = runCatching {
    val base = MediaStore.Files.getContentUri("external")
    val cols = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE)
    val out = mutableListOf<Pair<Uri, Boolean>>()
    context.contentResolver.query(base, cols, "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (1,3)", null,
        "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { c ->
        while (out.size < 120 && c.moveToNext()) {
            val video = c.getInt(1) == 3
            val root = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            out += ContentUris.withAppendedId(root, c.getLong(0)) to video
        }
    }
    out
}.getOrDefault(emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStatusSheet(onDismiss: () -> Unit, onText: () -> Unit, onCamera: () -> Unit, onGallery: () -> Unit, onPick: (Uri, Boolean) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableIntStateOf(0) }
    var media by remember { mutableStateOf(emptyList<Pair<Uri, Boolean>>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted++ }
    LaunchedEffect(Unit) {
        permission.launch(if (Build.VERSION.SDK_INT >= 33)
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
    }
    LaunchedEffect(granted) { media = withContext(Dispatchers.IO) { recentMedia(context) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(true), containerColor = LNTheme.colors.surface) {
        Text("Tambah status", style = MaterialTheme.typography.titleLarge, color = LNTheme.colors.textPrimary,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Action(Icons.Rounded.Create, "Teks", onText)
            Action(Icons.Rounded.PhotoCamera, "Kamera", onCamera)
            Action(Icons.Rounded.PhotoLibrary, "Galeri", onGallery)
        }
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().height(440.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(media) { (uri, video) ->
                Box(Modifier.aspectRatio(1f).clickable { onPick(uri, video) }, Alignment.Center) {
                    AsyncImage(uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (video) Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick, Modifier.size(56.dp)) { Icon(icon, label) }
        Text(label, color = LNTheme.colors.textPrimary, style = MaterialTheme.typography.labelMedium)
    }
}
