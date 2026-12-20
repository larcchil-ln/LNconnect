package com.lnconnect.app.push

/** Penanda sederhana: apakah layar app sedang terlihat (diatur oleh MainActivity). */
object AppForeground {
    @Volatile var isForeground: Boolean = false
}
