package com.lnconnect.app.ui.screens.ai

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lnconnect.app.ui.screens.chatroom.MarkdownText
import com.lnconnect.app.ui.theme.AppColors
import com.lnconnect.app.ui.theme.LNTheme
import java.io.ByteArrayInputStream

/**
 * Balasan LN AI bisa berisi widget interaktif (animasi/diagram) di dalam blok ```ln-widget ... ```.
 * Objek ini memisahkan teks biasa dan widget agar masing-masing bisa ditampilkan dengan benar.
 */
object LnAiRich {
    sealed interface Part {
        data class Text(val text: String) : Part
        data class Widget(val html: String, val complete: Boolean) : Part
        /** Kartu informasi native (ln-card): [json] mentah dari model, [complete] false bila masih ditulis/terpotong. */
        data class Card(val json: String, val complete: Boolean) : Part
        /** File yang dibuat LN AI (blok ````ln-file nama.ext ... ````): [name] nama file, [content] isi mentah (teks/markdown/CSV). */
        data class File(val name: String, val content: String, val complete: Boolean) : Part
    }

    /** Batas ukuran kode widget; yang lebih besar dianggap tidak valid. */
    const val MAX_WIDGET_CHARS = 40_000
    const val MAX_CARD_CHARS = 12_000

    private val fence = Regex("""```ln-(widget|card)[ \t]*\r?\n?([\s\S]*?)(```|\z)""", RegexOption.IGNORE_CASE)

    /** Widget harus HTML. Model kadang salah menulis JSON (mis. {"type":"animation"}) yang hanya tampil sebagai teks. */
    fun looksLikeHtml(body: String): Boolean =
        Regex("<\\s*(div|svg|canvas|style|script|p|span|button|input|b|h[1-6])\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    /** Pagar 3 atau lebih tanda ` lalu "ln-file nama.ext"; penutupnya harus pagar yang sama panjang. */
    private val fileFence = Regex("""(`{3,})ln-file[ \t]+([^\r\n]+?)[ \t]*\r?\n([\s\S]*?)(\r?\n\1(?!`)|\z)""", RegexOption.IGNORE_CASE)

    private fun cleanFileName(raw: String): String =
        raw.trim().removePrefix("nama=").removePrefix("name=").removePrefix("file=").trim().trim('"', '\'', '`', '*')

    fun parse(content: String): List<Part> {
        val parts = mutableListOf<Part>()
        var last = 0
        for (m in fileFence.findAll(content)) {
            parts += parseWidgets(content.substring(last, m.range.first))
            val name = cleanFileName(m.groupValues[2])
            val body = m.groupValues[3].trim('\n', '\r')
            parts += Part.File(name, body, complete = m.groupValues[4].isNotEmpty() && body.isNotBlank())
            last = m.range.last + 1
        }
        parts += parseWidgets(content.substring(last))
        return parts
    }

    private fun parseWidgets(content: String): List<Part> {
        val parts = mutableListOf<Part>()
        var last = 0
        for (m in fence.findAll(content)) {
            val before = content.substring(last, m.range.first).trim()
            if (before.isNotEmpty()) parts += Part.Text(before)
            val isCard = m.groupValues[1].equals("card", ignoreCase = true)
            val body = m.groupValues[2].trim()
            val closed = m.groupValues[3] == "```"
            parts += if (isCard) Part.Card(body, complete = closed && body.isNotEmpty() && body.length <= MAX_CARD_CHARS)
            else Part.Widget(body, complete = closed && body.isNotEmpty() && body.length <= MAX_WIDGET_CHARS && looksLikeHtml(body))
            last = m.range.last + 1
        }
        val rest = content.substring(last).trim()
        if (rest.isNotEmpty()) parts += Part.Text(rest)
        return parts
    }

    /** Teks tanpa kode widget, untuk disalin atau dibacakan. */
    fun plainText(content: String): String =
        parse(content).filterIsInstance<Part.Text>().joinToString("\n\n") { it.text }
}

@Composable
fun LnAiRichContent(
    content: String,
    onSaveFile: ((name: String, content: String) -> Unit)? = null,
    onShareFile: ((name: String, content: String) -> Unit)? = null
) {
    val parts = remember(content) { LnAiRich.parse(content) }
    val colors = LNTheme.colors
    // Seluruh teks jawaban (paragraf, daftar, kartu) bisa ditahan lama lalu dipilih / disalin.
    SelectionContainer {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEach { part ->
            when (part) {
                is LnAiRich.Part.Text -> MarkdownText(part.text)
                is LnAiRich.Part.File -> LnAiFileCard(part.name, part.content, onSaveFile, onShareFile)
                is LnAiRich.Part.Card ->
                    if (part.complete) LnAiInfoCardView(part.json) else LnAiInfoCardSkeleton()
                is LnAiRich.Part.Widget ->
                    if (part.complete) LnAiWidgetCard(part.html)
                    else Text(
                        "Animasinya gagal dibuat atau terpotong. Coba minta lagi, misalnya “buat animasinya lebih sederhana”.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
            }
        }
    }
    }
}

@Composable
fun LnAiWidgetCard(html: String) {
    val colors = LNTheme.colors
    var fullscreen by remember { mutableStateOf(false) }
    Surface(
        color = colors.surface.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.8.dp, colors.outline),
        modifier = Modifier.fillMaxWidth().testTag("ln_ai_widget")
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "🎬 Animasi interaktif",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { fullscreen = true }, modifier = Modifier.size(40.dp).testTag("ln_ai_widget_fullscreen")) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = "Layar penuh", tint = colors.textSecondary)
                }
            }
            LnAiWidgetWebView(html = html, fill = false, modifier = Modifier.fillMaxWidth())
        }
    }
    if (fullscreen) {
        Dialog(onDismissRequest = { fullscreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
                LnAiWidgetWebView(html = html, fill = true, modifier = Modifier.fillMaxSize().padding(top = 48.dp))
                IconButton(onClick = { fullscreen = false }, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.textPrimary)
                }
            }
        }
    }
}

private fun cssHex(c: Color): String = String.format("#%06X", 0xFFFFFF and c.toArgb())

/**
 * Bungkus potongan HTML dari AI dengan CSP ketat: tanpa jaringan, tanpa gambar luar, hanya script/style inline.
 * Variabel warna mengikuti tema aplikasi supaya widget cocok di mode terang maupun gelap.
 */
internal fun buildWidgetPage(widgetHtml: String, colors: AppColors): String = """
<!DOCTYPE html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; connect-src 'none'; form-action 'none'; base-uri 'none'">
<style>
:root{--ink:${cssHex(colors.textPrimary)};--mute:${cssHex(colors.textSecondary)};--line:${cssHex(colors.outline)};--card:${cssHex(colors.surface)};--accent:${cssHex(colors.primaryEnd)};--accent2:${cssHex(colors.primaryStart)};color-scheme:${if (colors.isDark) "dark" else "light"}}
*{box-sizing:border-box}
html,body{margin:0;background:transparent}
body{padding:6px 12px 14px;color:var(--ink);font:15px/1.45 system-ui,-apple-system,sans-serif;-webkit-text-size-adjust:100%;overflow-x:hidden}
svg{max-width:100%;height:auto}
button{font:inherit;min-height:40px;padding:6px 14px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--ink)}
input[type=range]{width:100%;accent-color:var(--accent)}
</style></head><body>
$widgetHtml
</body></html>
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LnAiWidgetWebView(html: String, fill: Boolean, modifier: Modifier = Modifier) {
    val colors = LNTheme.colors
    val page = remember(html, colors.isDark, colors.textPrimary, colors.primaryEnd) { buildWidgetPage(html, colors) }
    var heightDp by remember(page) { mutableStateOf(280) }
    val holder = remember(page) { arrayOfNulls<WebView>(1) }

    DisposableEffect(page) {
        onDispose {
            holder[0]?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
            holder[0] = null
        }
    }

    AndroidView(
        modifier = if (fill) modifier else modifier.height(heightDp.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                holder[0] = this
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                settings.apply {
                    // JavaScript dibutuhkan untuk animasi. Semua yang lain dikunci.
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    setGeolocationEnabled(false)
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    mediaPlaybackRequiresUserGesture = true
                }
                // Tanpa addJavascriptInterface: kode dari AI tidak punya jalur ke aplikasi.
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val scheme = request?.url?.scheme
                        return if (scheme == "data" || scheme == "about") null
                        else WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (fill || view == null) return
                        // Sesuaikan tinggi kartu dengan isi widget (dibaca dari aplikasi, bukan dikirim oleh halaman).
                        val measure = Runnable {
                            view.evaluateJavascript("(function(){return Math.ceil(document.documentElement.scrollHeight)})()") { v ->
                                v?.trim('"')?.toIntOrNull()?.let { heightDp = it.coerceIn(160, 640) }
                            }
                        }
                        view.postDelayed(measure, 250)
                        view.postDelayed(measure, 1200)
                    }
                }
                loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
            }
        }
    )
}
