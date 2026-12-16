package com.lnconnect.app.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    onAccountDeleted: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showChangePassDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadPrivacy()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    AuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { PillSnackbarHost(snackbarHostState) },
            topBar = {
                Surface(
                    color = colors.surface.copy(alpha = 0.92f),
                    border = BorderStroke(0.5.dp, colors.outline)
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("privacy_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = colors.textPrimary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Privasi & Keamanan",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                        }
                        if (uiState.isLoadingPrivacy || uiState.isBusy) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primaryEnd
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.base, vertical = spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.base)
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Text(
                            text = "Kontrol Visibilitas",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )

                        PrivacyOptionSelector(
                            title = "Terakhir Dilihat & Status Online",
                            subtitle = "Atur siapa yang bisa melihat status online Anda",
                            selectedValue = uiState.privacy.lastSeen,
                            options = listOf("everyone" to "Semua Orang", "nobody" to "Tidak Ada"),
                            onSelect = { next ->
                                viewModel.updatePrivacy(uiState.privacy.copy(lastSeen = next))
                            }
                        )

                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Laporan Dibaca (Centang Biru)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Kirim tanda centang biru saat membaca pesan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                            Switch(
                                checked = uiState.privacy.readReceipts,
                                onCheckedChange = { checked ->
                                    viewModel.updatePrivacy(uiState.privacy.copy(readReceipts = checked))
                                },
                                modifier = Modifier.testTag("switch_read_receipts")
                            )
                        }

                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))

                        PrivacyOptionSelector(
                            title = "Panggilan Suara & Video Masuk",
                            subtitle = "Atur siapa yang dapat menelepon Anda",
                            selectedValue = uiState.privacy.calls,
                            options = listOf("everyone" to "Semua Orang", "nobody" to "Tidak Ada"),
                            onSelect = { next ->
                                viewModel.updatePrivacy(uiState.privacy.copy(calls = next))
                            }
                        )
                    }
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Text(
                            text = "Kata Sandi Akun",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Ganti kata sandi secara berkala untuk menjaga keamanan akun Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { showChangePassDialog = true },
                            shape = LNTheme.shapes.input,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("change_password_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.iconPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Ubah Kata Sandi", color = colors.textPrimary)
                        }
                    }
                }

                // Danger Zone: Account deletion
                Surface(
                    shape = LNTheme.shapes.card,
                    color = colors.danger.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.base),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Text(
                            text = "Zona Berbahaya",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.danger
                        )
                        Text(
                            text = "Menghapus akun akan menghapus permanen profil, semua pesan yang dikirim, status, riwayat panggilan, dan file media di server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { showDeleteAccountDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.danger,
                                contentColor = Color.White
                            ),
                            shape = LNTheme.shapes.input,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("delete_account_button")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Hapus Akun Permanen")
                        }
                    }
                }
            }
        }
    }

    if (showChangePassDialog) {
        var currentPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var localErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePassDialog = false },
            title = { Text("Ubah Kata Sandi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPass,
                        onValueChange = { currentPass = it; localErr = null },
                        label = { Text("Kata sandi saat ini") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it; localErr = null },
                        label = { Text("Kata sandi baru (min. 8 karakter)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it; localErr = null },
                        label = { Text("Konfirmasi kata sandi baru") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!localErr.isNullOrBlank()) {
                        Text(
                            text = localErr.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.danger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isBusy,
                    onClick = {
                        when {
                            currentPass.isBlank() -> localErr = "Masukkan kata sandi saat ini."
                            newPass.length < 8 -> localErr = "Kata sandi baru minimal 8 karakter."
                            newPass != confirmPass -> localErr = "Konfirmasi kata sandi tidak cocok."
                            else -> viewModel.changePassword(currentPass, newPass) {
                                showChangePassDialog = false
                            }
                        }
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePassDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        var passwordInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Konfirmasi Hapus Akun", color = colors.danger) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tindakan ini tidak dapat dibatalkan. Masukkan kata sandi Anda untuk menghapus akun selamanya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Kata sandi") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isBusy && passwordInput.isNotBlank(),
                    onClick = {
                        viewModel.deleteAccount(passwordInput) {
                            showDeleteAccountDialog = false
                            onAccountDeleted()
                        }
                    }
                ) {
                    Text("Hapus Selamanya", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun PrivacyOptionSelector(
    title: String,
    subtitle: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    val colors = LNTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, label) ->
                val selected = selectedValue == value
                val chipBg by animateColorAsState(
                    targetValue = if (selected) colors.primaryStart.copy(alpha = 0.22f) else colors.elevated,
                    animationSpec = tween(200),
                    label = "privacy_chip_bg_$value"
                )
                val chipBorder by animateColorAsState(
                    targetValue = if (selected) colors.primaryEnd else colors.outline,
                    animationSpec = tween(200),
                    label = "privacy_chip_border_$value"
                )
                Surface(
                    onClick = { onSelect(value) },
                    shape = LNTheme.shapes.small,
                    color = chipBg,
                    border = BorderStroke(1.dp, chipBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.textPrimary else colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
