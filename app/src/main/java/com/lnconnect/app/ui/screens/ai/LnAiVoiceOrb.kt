package com.lnconnect.app.ui.screens.ai

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val OrbGreen = Color(0xFF4ADE80)
private val OrbCyan = Color(0xFF22D3EE)
private val OrbMint = Color(0xFFB9F6D5)
private val OrbGold = Color(0xFFFBBF24)
private val OrbRed = Color(0xFFF87171)
private val OrbDim = Color(0xFF6EE7B7)
private val OrbTeal = Color(0xFF2DD4BF)
private val OrbIndigo = Color(0xFF818CF8)
private val OrbViolet = Color(0xFFA78BFA)
private val OrbOrange = Color(0xFFFB923C)
private val OrbRose = Color(0xFFFB7185)

private const val TWO_PI = (2.0 * PI).toFloat()
private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val BLOB_POINTS = 72

/**
 * Membangun kontur "blob" organik (bentuk cair) di [path]. Jari-jari berubah menurut tiga harmonik
 * sinus sehingga bentuknya terus mengalir. Semua suku waktu memakai kelipatan bulat dari [t] (0..2π)
 * agar animasi berulang mulus tanpa lompatan.
 */
private fun buildBlob(
    path: Path, pts: FloatArray,
    cx: Float, cy: Float, baseR: Float, rot: Float, t: Float,
    a2: Float, a3: Float, a5: Float, phase: Float
) {
    val n = BLOB_POINTS
    for (i in 0 until n) {
        val th = i.toFloat() / n * TWO_PI
        val rr = baseR * (1f +
            a2 * sin(2f * th + t + phase) +
            a3 * sin(3f * th - 2f * t + phase * 1.7f) +
            a5 * sin(5f * th + 3f * t + phase * 0.6f))
        val a = th + rot
        pts[2 * i] = cx + cos(a) * rr
        pts[2 * i + 1] = cy + sin(a) * rr
    }
    path.reset()
    path.moveTo((pts[2 * (n - 1)] + pts[0]) / 2f, (pts[2 * (n - 1) + 1] + pts[1]) / 2f)
    for (i in 0 until n) {
        val nx = (i + 1) % n
        path.quadraticTo(
            pts[2 * i], pts[2 * i + 1],
            (pts[2 * i] + pts[2 * nx]) / 2f, (pts[2 * i + 1] + pts[2 * nx + 1]) / 2f
        )
    }
    path.close()
}

/**
 * Orb Leo versi modern: tiga gumpalan cahaya cair yang saling melebur, inti kaca (glass) dengan kilau,
 * dan kontur riak tipis di sekelilingnya. Bentuk berdenyut mengikuti [level] (suara mikrofon saat
 * mendengar, suara AI saat bicara). Warna berganti sesuai [phase].
 */
@Composable
fun LnAiVoiceOrb(phase: VoicePhase, level: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "spin"
    )
    val clock by transition.animateFloat(
        initialValue = 0f, targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "clock"
    )
    val lv by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "level"
    )
    val accent by animateColorAsState(
        targetValue = when (phase) {
            VoicePhase.Listening -> OrbGreen
            VoicePhase.Thinking -> OrbCyan
            VoicePhase.Speaking -> OrbMint
            VoicePhase.Error -> OrbRed
            else -> OrbDim
        },
        animationSpec = tween(500), label = "accent"
    )
    val second by animateColorAsState(
        targetValue = when (phase) {
            VoicePhase.Thinking -> OrbIndigo
            VoicePhase.Error -> OrbOrange
            else -> OrbCyan
        },
        animationSpec = tween(500), label = "second"
    )
    val third by animateColorAsState(
        targetValue = when (phase) {
            VoicePhase.Listening -> OrbTeal
            VoicePhase.Thinking -> OrbViolet
            VoicePhase.Speaking -> OrbGold
            VoicePhase.Error -> OrbRose
            else -> OrbGreen
        },
        animationSpec = tween(500), label = "third"
    )
    val intensity by animateFloatAsState(
        targetValue = when (phase) {
            VoicePhase.Listening, VoicePhase.Speaking -> 1f
            VoicePhase.Thinking -> 0.9f
            VoicePhase.Error -> 0.75f
            else -> 0.5f
        },
        animationSpec = tween(500), label = "intensity"
    )

    val pts = remember { FloatArray(BLOB_POINTS * 2) }
    val path = remember { Path() }

    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val c = center
        val r = size.minDimension / 2f
        val t = clock
        val breathe = 0.5f + 0.5f * sin(t)
        val listening = phase == VoicePhase.Listening
        val speaking = phase == VoicePhase.Speaking
        val thinking = phase == VoicePhase.Thinking
        val drive = when {
            listening || speaking -> lv
            thinking -> 0.20f + 0.12f * breathe
            else -> 0.05f * breathe
        }
        val rotBase = spin * DEG_TO_RAD

        // 1) Cahaya ambien lembut
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to accent.copy(alpha = ((0.16f + 0.28f * drive) * intensity).coerceIn(0f, 1f)),
                0.6f to accent.copy(alpha = (0.05f * intensity).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = c, radius = r
            ),
            radius = r, center = c
        )

        // 2) Kontur riak tipis (garis halus yang ikut bergelombang)
        for (i in 0 until 3) {
            val rr = r * (0.68f + 0.135f * i) * (1f + 0.035f * drive * (i + 1))
            val amp = 0.015f + 0.045f * drive + 0.01f * i
            buildBlob(
                path, pts, c.x, c.y, rr,
                rot = if (i % 2 == 0) rotBase else -rotBase,
                t = t, a2 = amp, a3 = amp * 0.8f, a5 = amp * 0.5f, phase = i * 1.3f
            )
            drawPath(
                path = path,
                color = accent.copy(alpha = ((0.36f - 0.09f * i) * intensity).coerceIn(0f, 1f)),
                style = Stroke(width = r * 0.006f)
            )
        }

        // 3) Tiga gumpalan cahaya cair yang melebur (additive)
        val base = r * 0.46f * (1f + 0.10f * drive + 0.02f * breathe)
        val amp = when {
            listening || speaking -> 0.05f + 0.17f * drive
            thinking -> 0.08f + 0.04f * breathe
            else -> 0.025f
        }
        val blobColors = arrayOf(accent, second, third)
        val blobPhase = floatArrayOf(0f, 2.1f, 4.2f)
        val blobRot = floatArrayOf(rotBase, -rotBase * 1.3f, rotBase * 0.7f)
        val blobScale = floatArrayOf(1.00f, 0.96f, 0.92f)
        for (i in 0 until 3) {
            buildBlob(
                path, pts, c.x, c.y, base * blobScale[i],
                rot = blobRot[i], t = t,
                a2 = amp, a3 = amp * 0.85f, a5 = amp * 0.55f, phase = blobPhase[i]
            )
            val off = Offset(
                cos(blobPhase[i] + t) * base * 0.18f,
                sin(blobPhase[i] + t) * base * 0.18f
            )
            drawPath(
                path = path,
                brush = Brush.radialGradient(
                    0.0f to blobColors[i].copy(alpha = (0.62f * intensity).coerceIn(0f, 1f)),
                    1.0f to blobColors[i].copy(alpha = (0.12f * intensity).coerceIn(0f, 1f)),
                    center = c + off, radius = base * 1.3f
                ),
                blendMode = BlendMode.Plus
            )
        }

        // 4) Inti kaca: isian gradien, tepi berkilau, dan titik pantul
        val coreR = base * 0.62f
        buildBlob(
            path, pts, c.x, c.y, coreR, rot = -rotBase, t = t,
            a2 = amp * 0.5f, a3 = amp * 0.4f, a5 = amp * 0.25f, phase = 0.7f
        )
        val hi = Offset(c.x - coreR * 0.30f, c.y - coreR * 0.34f)
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                0.0f to Color.White.copy(alpha = (0.92f * intensity).coerceIn(0f, 1f)),
                0.5f to lerp(accent, Color.White, 0.35f).copy(alpha = (0.70f * intensity).coerceIn(0f, 1f)),
                1.0f to accent.copy(alpha = (0.28f * intensity).coerceIn(0f, 1f)),
                center = hi, radius = coreR * 1.6f
            )
        )
        drawPath(
            path = path,
            brush = Brush.sweepGradient(
                0.00f to Color.White.copy(alpha = 0.15f),
                0.40f to Color.White.copy(alpha = 0.05f),
                0.55f to Color.White.copy(alpha = 0.55f),
                0.625f to Color.White.copy(alpha = 0.95f),
                0.70f to Color.White.copy(alpha = 0.55f),
                0.85f to Color.White.copy(alpha = 0.08f),
                1.00f to Color.White.copy(alpha = 0.15f),
                center = c
            ),
            style = Stroke(width = r * 0.008f)
        )
        val spec = Offset(c.x - coreR * 0.36f, c.y - coreR * 0.46f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.White.copy(alpha = (0.65f * intensity).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = spec, radius = coreR * 0.30f
            ),
            radius = coreR * 0.30f, center = spec
        )

        // 5) Busur cahaya berputar: berpikir (warna aksen) dan berbicara (emas)
        if (thinking) {
            val rt = r * 0.93f
            rotate(degrees = t / TWO_PI * 360f, pivot = c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.60f to Color.Transparent,
                        1.0f to accent,
                        center = c
                    ),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = Offset(c.x - rt, c.y - rt), size = Size(rt * 2f, rt * 2f),
                    style = Stroke(width = r * 0.014f, cap = StrokeCap.Round)
                )
            }
        }
        if (speaking) {
            val rg = r * 0.96f
            rotate(degrees = -t / TWO_PI * 360f, pivot = c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.80f to Color.Transparent,
                        1.0f to OrbGold.copy(alpha = (0.35f + 0.55f * lv).coerceIn(0f, 1f)),
                        center = c
                    ),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = Offset(c.x - rg, c.y - rg), size = Size(rg * 2f, rg * 2f),
                    style = Stroke(width = r * 0.014f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

/** Tombol bulat bergaya kaca (atau berwarna penuh bila [solid] diisi). */
/** Tombol ikon bulat kecil bergaya kaca untuk header layar suara. */
@Composable
private fun VoiceHeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun VoiceRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    size: androidx.compose.ui.unit.Dp,
    solid: Color? = null,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val fill = if (solid != null) Brush.linearGradient(listOf(solid, solid))
        else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)))
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(fill)
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.50f), Color.White.copy(alpha = 0.08f))),
                    CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size * 0.45f))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * Layar penuh mode suara dengan latar kaca buram (glass). Chat LN AI di belakangnya di-blur oleh
 * layar induk (Android 12+) dan tetap samar terlihat. Orb diketuk untuk menyela AI atau melanjutkan mendengar.
 */
@Composable
fun LnAiVoiceModeScreen(
    controller: LnAiVoiceMode,
    voices: List<com.lnconnect.app.data.api.AiVoiceDto>,
    selectedVoice: String,
    onSelectVoice: (String) -> Unit,
    models: List<com.lnconnect.app.data.api.AiModelDto>,
    selectedModel: String,
    onSelectModel: (String) -> Unit,
    languages: List<Pair<String, String>>,
    selectedLang: String,
    onSelectLang: (String) -> Unit,
    onClose: () -> Unit,
    /** True bila panggilan "Hei Leo" aktif: ditampilkan sebagai petunjuk saat mode suara dijeda. */
    wakeHint: Boolean = false
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val level by controller.level.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)
    var settingsOpen by remember { mutableStateOf(false) }
    var creditOpen by remember { mutableStateOf(false) }

    val status = when (state.phase) {
        VoicePhase.Listening -> "Mendengarkan…"
        VoicePhase.Thinking -> "Berpikir…"
        VoicePhase.Speaking -> "Berbicara · ketuk orb untuk menyela"
        VoicePhase.Paused ->
            if (wakeHint) "Dijeda · ucapkan \"Hei Leo\" atau ketuk orb" else "Dijeda · ketuk orb untuk bicara"
        VoicePhase.Idle -> "Ketuk orb untuk mulai"
        VoicePhase.Error -> state.message ?: "Terjadi kesalahan. Ketuk orb untuk mencoba lagi."
    }
    val captionText = when (state.phase) {
        VoicePhase.Listening, VoicePhase.Thinking -> state.userText
        VoicePhase.Speaking -> state.aiText
        else -> ""
    }

    // Di Android 12+ chat di belakang sudah di-blur, jadi tint cukup tipis agar tetap tembus pandang.
    // Di Android 11 ke bawah tidak ada blur, jadi tint dibuat lebih pekat supaya teks tetap terbaca.
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val tintTop = if (canBlur) 0.45f else 0.84f
    val tintMid = if (canBlur) 0.36f else 0.78f
    val tintBot = if (canBlur) 0.55f else 0.88f

    Box(
        Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color(0xFF020C08).copy(alpha = tintTop),
                    0.5f to Color(0xFF04170F).copy(alpha = tintMid),
                    1.0f to Color(0xFF064E33).copy(alpha = tintBot)
                )
            )
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Ikon info: ketuk untuk melihat "Created by Leo".
                Box {
                    VoiceHeaderIconButton(Icons.Rounded.Info, "Tentang Leo") { creditOpen = true }
                    DropdownMenu(expanded = creditOpen, onDismissRequest = { creditOpen = false }) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("Created by Leo", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("Suara & asisten LN AI", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                // Ikon pengaturan: model suara, model AI, dan bahasa.
                VoiceHeaderIconButton(Icons.Rounded.Tune, "Pengaturan suara dan model AI") { settingsOpen = true }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(300.dp).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controller.onOrbTap() },
                contentAlignment = Alignment.Center
            ) {
                LnAiVoiceOrb(phase = state.phase, level = level, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(20.dp))
            // Putih penuh + bayangan tipis supaya terbaca jelas di atas latar hijau terang maupun gelap.
            Text(
                status,
                color = if (state.phase == VoicePhase.Error) Color(0xFFFFE4E9) else Color.White,
                style = MaterialTheme.typography.titleMedium.copy(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 8f)
                ),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.TopCenter) {
                if (captionText.isNotBlank()) {
                    val cardShape = RoundedCornerShape(24.dp)
                    Box(
                        Modifier.fillMaxWidth().clip(cardShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.06f))
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.06f))
                                ),
                                cardShape
                            )
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Text(
                            captionText,
                            color = Color.White.copy(alpha = if (state.phase == VoicePhase.Speaking) 0.96f else 0.72f),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            state.voiceNote?.let { note ->
                Text(
                    note,
                    color = OrbGold.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.Top) {
                val micOn = state.phase == VoicePhase.Listening
                VoiceRoundButton(
                    icon = if (micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    label = if (micOn) "Jeda" else "Bicara",
                    size = 60.dp,
                    onClick = { controller.toggleMic() }
                )
                VoiceRoundButton(
                    icon = Icons.Rounded.Close,
                    label = "Akhiri",
                    size = 60.dp,
                    solid = Color(0xFFE11D48),
                    onClick = onClose
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (settingsOpen) {
        LnAiVoiceSettingsSheet(
            voices = voices, selectedVoice = selectedVoice, onSelectVoice = onSelectVoice,
            models = models, selectedModel = selectedModel, onSelectModel = onSelectModel,
            languages = languages, selectedLang = selectedLang, onSelectLang = onSelectLang,
            onDismiss = { settingsOpen = false }
        )
    }
}
