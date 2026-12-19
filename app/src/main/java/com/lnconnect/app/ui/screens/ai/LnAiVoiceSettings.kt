package com.lnconnect.app.ui.screens.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.api.AiModelDto
import com.lnconnect.app.data.api.AiVoiceDto

private val SheetBg = Color(0xFF07160F)
private val SheetMint = Color(0xFF4ADE80)

/**
 * Panel pengaturan mode suara: model suara Leo, model AI yang menjawab, dan bahasa.
 * Pilihan berlaku langsung (tanpa tombol simpan).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LnAiVoiceSettingsSheet(
    voices: List<AiVoiceDto>,
    selectedVoice: String,
    onSelectVoice: (String) -> Unit,
    models: List<AiModelDto>,
    selectedModel: String,
    onSelectModel: (String) -> Unit,
    languages: List<Pair<String, String>>,
    selectedLang: String,
    onSelectLang: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetBg,
        contentColor = Color.White
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp)
        ) {
            Text("Pengaturan suara", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))

            SectionTitle(Icons.Rounded.GraphicEq, "Model suara")
            voices.forEach { v ->
                OptionRow(v.label, v.note, v.id == selectedVoice) { onSelectVoice(v.id) }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(Icons.Rounded.AutoAwesome, "Model AI")
            models.forEach { m ->
                OptionRow(m.label, m.note, m.id == selectedModel) { onSelectModel(m.id) }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle(Icons.Rounded.Translate, "Bahasa")
            // Bahasa sebagai chip yang membungkus ke baris berikutnya.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                languages.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (tag, label) ->
                            val selected = tag == selectedLang
                            Surface(
                                onClick = { onSelectLang(tag) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) SheetMint.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.07f),
                                border = BorderStroke(1.dp, if (selected) SheetMint else Color.White.copy(alpha = 0.18f))
                            ) {
                                Text(
                                    label,
                                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = SheetMint, modifier = Modifier.size(18.dp))
        Text(
            "  $title",
            color = Color.White.copy(alpha = 0.9f),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun OptionRow(title: String, note: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape)
            .background(if (selected) SheetMint.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (note.isNotBlank()) {
                Text(note, color = Color.White.copy(alpha = 0.62f), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (selected) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(SheetMint), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "Dipilih", tint = Color(0xFF053D29), modifier = Modifier.size(16.dp))
            }
        }
    }
}
