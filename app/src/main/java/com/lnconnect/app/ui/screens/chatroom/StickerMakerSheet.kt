package com.lnconnect.app.ui.screens.chatroom

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.media.StickerShape
import com.lnconnect.app.ui.theme.LNTheme

private val StickerAccentPalette = listOf(
    0xFF059669.toInt() to Color(0xFF059669),
    0xFF0D9488.toInt() to Color(0xFF0D9488),
    0xFF15803D.toInt() to Color(0xFF15803D),
    0xFFE11D48.toInt() to Color(0xFFE11D48),
    0xFFF59E0B.toInt() to Color(0xFFF59E0B),
    0xFF2563EB.toInt() to Color(0xFF2563EB)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerMakerSheet(
    onDismiss: () -> Unit,
    onSaveOnly: (Uri, String, StickerShape, Int) -> Unit,
    onSaveAndSend: (Uri, String, StickerShape, Int) -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }
    var shape by remember { mutableStateOf(StickerShape.DIE_CUT) }
    var selectedColorArgb by remember { mutableIntStateOf(StickerAccentPalette.first().first) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedUri = uri
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = spacing.xl, vertical = spacing.base),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.iconPrimary)
                    Text(
                        text = "Buat Stiker Sendiri",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.textSecondary)
                }
            }

            // Live sticker preview canvas
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val previewShape = when (shape) {
                    StickerShape.CIRCLE -> CircleShape
                    StickerShape.SQUARE -> RoundedCornerShape(22.dp)
                    StickerShape.DIE_CUT -> RoundedCornerShape(40.dp)
                }
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(previewShape)
                        .background(colors.elevated)
                        .border(4.dp, Color.White, previewShape)
                        .border(2.dp, Color(selectedColorArgb), previewShape)
                        .clickable {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("sticker_maker_pick_image"),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedUri != null) {
                        AsyncImage(
                            model = selectedUri,
                            contentDescription = "Pratinjau stiker",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (caption.isNotBlank()) {
                            Surface(
                                color = Color(selectedColorArgb),
                                shape = LNTheme.shapes.pill,
                                border = BorderStroke(2.dp, Color.White),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = caption.take(18),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = colors.iconPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Pilih Foto",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Shape selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    StickerShape.DIE_CUT to "Potong Halus",
                    StickerShape.CIRCLE to "Bulat",
                    StickerShape.SQUARE to "Kotak"
                ).forEach { (itemShape, label) ->
                    FilterChip(
                        selected = shape == itemShape,
                        onClick = { shape = itemShape },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Accent border color palette
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aksen",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                StickerAccentPalette.forEach { (argb, composeColor) ->
                    val isSelected = selectedColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(composeColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) colors.textPrimary else Color.White.copy(alpha = 0.6f),
                                shape = CircleShape
                            )
                            .clickable { selectedColorArgb = argb }
                    )
                }
            }

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(18) },
                label = { Text("Teks Stiker (opsional)") },
                placeholder = { Text("Misal: MANTAP!", color = colors.textMuted) },
                singleLine = true,
                shape = LNTheme.shapes.input,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.elevated,
                    unfocusedContainerColor = colors.elevated,
                    focusedBorderColor = colors.primaryEnd,
                    unfocusedBorderColor = colors.outline,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sticker_maker_caption_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        selectedUri?.let { uri ->
                            onSaveOnly(uri, caption, shape, selectedColorArgb)
                        }
                    },
                    enabled = selectedUri != null,
                    shape = LNTheme.shapes.pill,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simpan Saja")
                }
                Button(
                    onClick = {
                        selectedUri?.let { uri ->
                            onSaveAndSend(uri, caption, shape, selectedColorArgb)
                        }
                    },
                    enabled = selectedUri != null,
                    shape = LNTheme.shapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryStart),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sticker_maker_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan & Kirim")
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
