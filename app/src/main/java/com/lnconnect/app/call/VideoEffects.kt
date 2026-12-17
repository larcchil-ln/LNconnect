package com.lnconnect.app.call

/** Efek yang dibakar ke video kamera sebelum dikirim, jadi lawan bicara ikut melihatnya. */
data class VideoEffects(
    val warp: String = "",
    val color: String = "",
    val beauty: Boolean = false,
    val background: String = ""
) {
    val isOff: Boolean get() = warp.isEmpty() && color.isEmpty() && !beauty && background.isEmpty()
}
