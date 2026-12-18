package com.lnconnect.app.ui.screens.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun LnAiScreen(
    onBack: () -> Unit,
    viewModel: LnAiViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBack)
    val colors = LNTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("") }
    val suggestions = listOf(
        Triple(Icons.Rounded.Lightbulb, "Jelaskan sesuatu", "Bantu aku memahami topik yang sulit."),
        Triple(Icons.Rounded.CalendarMonth, "Susun rencana", "Bantu aku membuat rencana kegiatan."),
        Triple(Icons.Rounded.Translate, "Terjemahkan teks", "Terjemahkan kalimat ini ke bahasa Inggris.")
    )

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(colors.primaryStart, colors.primaryEnd)))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp))
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text("LN AI", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Asisten Pintar LNConnect", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = { viewModel.newConversation(); prompt = "" }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Percakapan baru", tint = Color.White)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.messages.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(92.dp).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Color(0xFFB9F6D5), colors.primaryStart, colors.primaryEnd))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Halo, Teman! 👋", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("Ada yang bisa kubantu hari ini?", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, textAlign = TextAlign.Center)
                    }
                }
                item {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.4f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryStart)
                                Text("  Coba tanyakan:", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            suggestions.forEach { (icon, title, example) ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { prompt = example },
                                    color = colors.background,
                                    shape = RoundedCornerShape(15.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.3f))
                                ) {
                                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(icon, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(23.dp))
                                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                            Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(example, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            itemsIndexed(state.messages) { _, message ->
                val isUser = message.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
                    Surface(
                        color = if (isUser) colors.primaryStart else colors.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = if (isUser) null else androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        Text(
                            message.content,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                            color = if (isUser) Color.White else colors.textPrimary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            if (state.isSending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primaryStart)
                        Text("LN AI sedang berpikir...", color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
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

        Surface(color = colors.surface, shadowElevation = 8.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis pesan...") },
                    shape = RoundedCornerShape(25.dp),
                    maxLines = 4,
                    enabled = !state.isSending
                )
                IconButton(
                    onClick = {
                        viewModel.sendMessage(prompt)
                        prompt = ""
                    },
                    enabled = prompt.isNotBlank() && !state.isSending,
                    modifier = Modifier.padding(start = 5.dp).size(50.dp).clip(CircleShape).background(colors.primaryStart)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim", tint = Color.White)
                }
            }
            Text(
                "LN AI • Asisten pintar",
                Modifier.fillMaxWidth().padding(bottom = 9.dp),
                textAlign = TextAlign.Center,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
