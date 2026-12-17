package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Tahan di mana saja pada pesan (foto, video, suara, dokumen, link) untuk memilihnya.
 * Memakai pass Initial supaya menang dari clickable milik isi pesan.
 */
fun Modifier.holdToSelect(onHold: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(onHold)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Sedikit lebih cepat dari long press bawaan agar tidak terpanggil dua kali
            val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis - 50) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed ||
                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) break
                }
                true
            }
            if (cancelled == null) {
                current()
                // Telan sisa gesture supaya lepas jari tidak membuka media
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}
