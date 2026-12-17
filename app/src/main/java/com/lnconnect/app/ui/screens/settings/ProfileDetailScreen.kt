package com.lnconnect.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.screens.home.HomeUiState
import com.lnconnect.app.ui.theme.LNTheme

private enum class ProfileField { NAME, ABOUT }

/**
 * Halaman "Profil" layar penuh, muncul saat kartu/bar profil di Pengaturan diketuk.
 * Foto besar dengan badge kamera, lalu baris Nama, Tentang, dan Nama pengguna.
 */
@Composable
fun ProfileDetailScreen(
    uiState: HomeUiState,
    onBack: () -> Unit,
    onChangeAvatar: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    settingsViewModel: SettingsViewModel
) {
    val colors = LNTheme.colors
    val user = uiState.user
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var editing by remember { mutableStateOf<ProfileField?>(null) }

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("profile_detail_screen"),
            color = colors.background
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("profile_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                    }
                    Text(
                        text = "Profil",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }

                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(20.dp))

                    Box(
                        modifier = Modifier
                            .size(168.dp)
                            .clickable(enabled = !uiState.isUploadingAvatar) { onChangeAvatar() }
                            .testTag("profile_detail_avatar"),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            name = user?.displayName ?: "LNConnect",
                            avatarKey = user?.avatarKey,
                            size = 168.dp,
                            showOnlineDot = false
                        )
                        if (uiState.isUploadingAvatar) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(32.dp),
                                    strokeWidth = 3.dp
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.iconPrimary)
                                    .border(3.dp, colors.background, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Ganti foto profil",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    val about = user?.bio.orEmpty().trim()
                    ProfileInfoRow(
                        icon = Icons.Outlined.Person,
                        title = "Nama",
                        value = user?.displayName.orEmpty(),
                        valueIsAction = false,
                        onClick = { editing = ProfileField.NAME },
                        testTag = "profile_row_name"
                    )
                    ProfileInfoRow(
                        icon = Icons.Outlined.Info,
                        title = "Tentang",
                        value = about.ifBlank { "Atur isi Tentang" },
                        valueIsAction = about.isBlank(),
                        onClick = { editing = ProfileField.ABOUT },
                        testTag = "profile_row_about"
                    )
                    ProfileInfoRow(
                        icon = Icons.Outlined.AlternateEmail,
                        title = "Nama pengguna",
                        value = user?.username?.let { "@$it" }.orEmpty(),
                        valueIsAction = false,
                        onClick = {
                            user?.username?.let {
                                clipboard.setText(AnnotatedString(it))
                                onShowSnackbar("Nama pengguna disalin")
                            }
                        },
                        testTag = "profile_row_username"
                    )
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }

    editing?.let { field ->
        var draft by remember(field, user?.displayName, user?.bio) {
            mutableStateOf(if (field == ProfileField.NAME) user?.displayName.orEmpty() else user?.bio.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (field == ProfileField.NAME) "Edit Nama" else "Edit Tentang") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        val max = if (field == ProfileField.NAME) 40 else 160
                        if (it.length <= max) draft = it
                    },
                    label = { Text(if (field == ProfileField.NAME) "Nama Tampilan" else "Tentang") },
                    singleLine = field == ProfileField.NAME,
                    maxLines = if (field == ProfileField.NAME) 1 else 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = if (field == ProfileField.NAME) draft else user?.displayName.orEmpty()
                    val bio = if (field == ProfileField.ABOUT) draft else user?.bio.orEmpty()
                    settingsViewModel.updateProfile(name, bio) { editing = null }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun ProfileInfoRow(
    icon: ImageVector,
    title: String,
    value: String,
    valueIsAction: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, contentDescription = null, tint = colors.iconSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (valueIsAction) colors.iconPrimary else colors.textSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
