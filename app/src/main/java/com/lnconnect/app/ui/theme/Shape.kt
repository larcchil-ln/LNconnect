package com.lnconnect.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

@Immutable
data class LNShapes(
    val small: RoundedCornerShape = RoundedCornerShape(12.dp),
    val input: RoundedCornerShape = RoundedCornerShape(18.dp),
    val medium: RoundedCornerShape = RoundedCornerShape(20.dp),
    val card: RoundedCornerShape = RoundedCornerShape(24.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(50)
)

val AppShapes = LNShapes()

val MaterialAppShapes = Shapes(
    extraSmall = AppShapes.small,
    small = AppShapes.input,
    medium = AppShapes.medium,
    large = AppShapes.card,
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalAppShapes = staticCompositionLocalOf { AppShapes }
