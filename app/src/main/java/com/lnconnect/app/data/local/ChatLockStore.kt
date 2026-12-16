package com.lnconnect.app.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Daftar obrolan terkunci (tersimpan hanya di perangkat ini). */
object ChatLockStore {
    private const val KEY = "locked_chats"
    private const val RELOCK_AFTER_MS = 60_000L

    private var prefs: SharedPreferences? = null
    private val _locked = MutableStateFlow<Set<String>>(emptySet())
    val locked: StateFlow<Set<String>> = _locked.asStateFlow()

    private val _unlocked = MutableStateFlow<Set<String>>(emptySet())
    val unlocked: StateFlow<Set<String>> = _unlocked.asStateFlow()

    private var backgroundAt = 0L

    fun init(context: Context) {
        val p = context.getSharedPreferences("chat_lock", Context.MODE_PRIVATE)
        prefs = p
        _locked.value = p.getStringSet(KEY, emptySet()).orEmpty().toSet()
    }

    fun isLocked(chatId: String): Boolean = chatId in _locked.value

    /** Terkunci dan belum dibuka: isinya tidak boleh tampil atau ditandai dibaca. */
    fun isHidden(chatId: String): Boolean = isLocked(chatId) && chatId !in _unlocked.value

    fun setLocked(chatId: String, value: Boolean) {
        _unlocked.value = if (value) _unlocked.value + chatId else _unlocked.value - chatId
        _locked.value = if (value) _locked.value + chatId else _locked.value - chatId
        prefs?.edit()?.putStringSet(KEY, _locked.value)?.apply()
    }

    fun unlock(chatId: String) {
        _unlocked.value = _unlocked.value + chatId
    }

    fun relockAll() {
        _unlocked.value = emptySet()
    }

    fun onAppBackground() {
        backgroundAt = SystemClock.elapsedRealtime()
    }

    fun onAppForeground() {
        if (backgroundAt > 0L && SystemClock.elapsedRealtime() - backgroundAt > RELOCK_AFTER_MS) relockAll()
        backgroundAt = 0L
    }
}
