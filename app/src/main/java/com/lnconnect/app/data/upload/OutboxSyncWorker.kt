package com.lnconnect.app.data.upload

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class OutboxSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun chatRepository(): ChatRepository
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java
        )
        val repo = entryPoint.chatRepository()
        val allSent = repo.flushOutbox()
        return if (allSent) Result.success() else Result.retry()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "lnconnect_outbox_sync"
    }
}
