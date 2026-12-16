package com.lnconnect.app.ui.screens.chatlist

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.theme.LNTheme

/** Kartu cepat saat foto profil di daftar chat diketuk: foto, call, video call, info. */
@Composable
fun ProfilePreviewDialog(
    chat: ChatEntity,
    onDismiss: () -> Unit,
    onCall: (isVideo: Boolean) -> Unit,
    onInfo: () -> Unit,
    onPermissionDenied: () -> Unit
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    var pendingVideo by remember { mutableStateOf(false) }

    fun permissionsFor(video: Boolean) = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (video) add(Manifest.permission.CAMERA)
    }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

    fun placeCall(video: Boolean) {
        onDismiss()
        onCall(video)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            placeCall(pendingVideo)
        } else {
            onDismiss()
            onPermissionDenied()
        }
    }

    fun requestCall(video: Boolean) {
        val missing = permissionsFor(video)
        if (missing.isEmpty()) {
            placeCall(video)
        } else {
            pendingVideo = video
            launcher.launch(missing.toTypedArray())
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = LNTheme.shapes.card, color = colors.surface, modifier = Modifier.width(280.dp)) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(colors.primaryBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = chat.title.trim().take(1).uppercase(),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                    chat.peerAvatarKey?.takeIf { it.isNotBlank() }?.let { key ->
                        AsyncImage(
                            model = MediaHelper.buildMediaRequestUrl(key),
                            contentDescription = "Foto profil ${chat.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = chat.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if (chat.type != "group" && chat.peerUserId != null) {
                        IconButton(onClick = { requestCall(false) }) {
                            Icon(Icons.Rounded.Call, contentDescription = "Panggilan suara", tint = colors.primaryEnd)
                        }
                        IconButton(onClick = { requestCall(true) }) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "Panggilan video", tint = colors.primaryEnd)
                        }
                    }
                    IconButton(onClick = {
                        onDismiss()
                        onInfo()
                    }) {
                        Icon(Icons.Rounded.Info, contentDescription = "Info", tint = colors.primaryEnd)
                    }
                }
            }
        }
    }
}
