package com.lnconnect.app.data.repo

import android.content.Context
import com.lnconnect.app.data.api.StatusFeedResponse
import com.lnconnect.app.data.api.StatusGroupDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Simpanan daftar status terakhir, supaya tab Status langsung tampil tanpa menunggu server. */
@Singleton
class StatusCache @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json
) {
    private val file = File(context.noBackupFilesDir, "status_cache.json")

    suspend fun read(): List<StatusGroupDto> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        runCatching { json.decodeFromString(StatusFeedResponse.serializer(), file.readText()).groups }
            .getOrDefault(emptyList())
            .map { g -> g.copy(items = g.items.filter { it.expiresAt > now }) }
            .filter { it.items.isNotEmpty() }
    }

    suspend fun write(groups: List<StatusGroupDto>) = withContext(Dispatchers.IO) {
        runCatching { file.writeText(json.encodeToString(StatusFeedResponse.serializer(), StatusFeedResponse(groups))) }
        Unit
    }

    fun clear() {
        file.delete()
    }
}
