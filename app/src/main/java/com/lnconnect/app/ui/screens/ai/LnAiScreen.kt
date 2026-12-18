package com.lnconnect.app.ui.screens.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun LnAiScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val colors = LNTheme.colors
    var prompt by remember { mutableStateOf("") }
    val suggestions = listOf(
        Triple(Icons.Rounded.Lightbulb, "Jelaskan sesuatu", "Bantu aku memahami topik yang sulit."),
        Triple(Icons.Rounded.CalendarMonth, "Susun rencana", "Bantu aku membuat rencana kegiatan."),
        Triple(Icons.Rounded.Translate, "Terjemahkan teks", "Terjemahkan kalimat ini ke bahasa Inggris.")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(colors.primaryStart, colors.primaryEnd)))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp))
            }
            Column(modifier = Modifier.weight(1f).padding(start = 11.dp)) {
                Text("LN AI", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Asisten Pintar LNConnect", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = { }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = Color.White)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFFB9F6D5), colors.primaryStart, colors.primaryEnd))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("Halo, Teman! 👋", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ada yang bisa kubantu hari ini?",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(24.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.45f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryStart)
                            Text("  Coba tanyakan:", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        suggestions.forEach { (icon, title, example) ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { prompt = example },
                                color = colors.background,
                                shape = RoundedCornerShape(17.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(24.dp))
                                    Column(Modifier.weight(1f).padding(start = 13.dp)) {
                                        Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(example, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Surface(color = colors.surface, shape = RoundedCornerShape(18.dp)) {
                    Text(
                        "LN AI sedang disiapkan. Hubungan ke layanan AI akan diaktifkan pada tahap backend berikutnya.",
                        modifier = Modifier.padding(16.dp),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Surface(color = colors.surface, shadowElevation = 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis pesan...") },
                    shape = RoundedCornerShape(26.dp),
                    maxLines = 4,
                    enabled = false
                )
                IconButton(onClick = { }, enabled = false, modifier = Modifier.padding(start = 4.dp).size(50.dp).clip(CircleShape).background(colors.primaryStart)) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim", tint = Color.White)
                }
            }
            Text(
                "LN AI • Asisten pintar",
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                textAlign = TextAlign.Center,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
