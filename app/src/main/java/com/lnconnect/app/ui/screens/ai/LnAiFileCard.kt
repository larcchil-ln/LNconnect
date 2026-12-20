package com.lnconnect.app.ui.screens.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.media.AiFileKinds
import com.lnconnect.app.data.media.AiFileKinds.Kind
import com.lnconnect.app.ui.theme.LNTheme

/**
 * Kartu file buatan LN AI (PDF, Word, Excel, PowerPoint, HTML, teks/kode) dengan tombol Simpan dan Bagikan.
 * File baru dibuat saat tombol ditekan, jadi kartu ringan walau isinya panjang.
 */
@Composable
fun LnAiFileCard(
    name: String,
    content: String,
    onSave: ((name: String, content: String) -> Unit)?,
    onShare: ((name: String, content: String) -> Unit)?
) {
    val colors = LNTheme.colors
    val safe = remember(name) { AiFileKinds.sanitize(name) }
    val kind = AiFileKinds.kind(safe)
    val icon = when (kind) {
        Kind.PDF -> Icons.Rounded.PictureAsPdf
        Kind.DOCX -> Icons.Rounded.Description
        Kind.XLSX -> Icons.Rounded.TableChart
        Kind.PPTX -> Icons.Rounded.Slideshow
        Kind.TEXT -> if (AiFileKinds.extension(safe) in setOf("txt", "md", "markdown")) Icons.Rounded.Description else Icons.Rounded.Code
    }
    val sizeLabel = remember(content) {
        val kb = content.length / 1024
        if (kb >= 1) "~$kb KB" else "${content.length} karakter"
    }
    Surface(
        color = colors.primaryStart.copy(alpha = 0.10f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(colors.primaryStart),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        safe,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${AiFileKinds.label(safe)} · $sizeLabel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (kind == Kind.TEXT) {
                val preview = remember(content) { AiFileKinds.unwrapFence(content).trim().lines().take(6).joinToString("\n") }
                if (preview.isNotBlank()) {
                    Text(
                        preview,
                        modifier = Modifier.padding(top = 8.dp),
                        color = colors.textSecondary,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onSave != null || onShare != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onSave != null) {
                        TextButton(onClick = { onSave(safe, content) }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                            Text("  Simpan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (onShare != null) {
                        TextButton(onClick = { onShare(safe, content) }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryStart, modifier = Modifier.size(18.dp))
                            Text("  Kirim / Bagikan", color = colors.primaryStart, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
