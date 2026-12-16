package com.lnconnect.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lnconnect.app.R
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun LNConnectLogo(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    drawProgress: Float = 1f,
    fillAlpha: Float = 1f,
    glowAlpha: Float = 0.45f,
    contentDescriptionText: String = "Logo LNConnect"
) {
    val colors = LNTheme.colors
    val progress = drawProgress.coerceIn(0f, 1f)
    val contentAlpha = (0.35f + 0.65f * progress).coerceIn(0f, 1f) * (0.25f + 0.75f * fillAlpha.coerceIn(0f, 1f))
    val revealScale = 0.88f + 0.12f * progress
    val cornerRadius = size * 0.24f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (glowAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.26f)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = glowAlpha * 0.48f * progress),
                                colors.primaryEnd.copy(alpha = glowAlpha * 0.22f * progress),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Image(
            painter = painterResource(id = R.drawable.lnconnect_app_icon),
            contentDescription = contentDescriptionText,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .scale(revealScale)
                .alpha(contentAlpha)
                .clip(RoundedCornerShape(cornerRadius))
        )
    }
}
