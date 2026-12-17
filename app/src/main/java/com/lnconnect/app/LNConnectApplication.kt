package com.lnconnect.app

import android.app.Application
import coil.ImageLoader
import com.lnconnect.app.data.local.ChatLockStore
import coil.ImageLoaderFactory
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class LNConnectApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var coilImageLoader: ImageLoader

    @Inject
    lateinit var chatRepository: ChatRepository

    override fun onCreate() {
        super.onCreate()
        ChatLockStore.init(this)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(chatRepository.activeChatsFlow, ChatLockStore.locked) { chats, locked ->
                chats.filter { it.id !in locked }.take(4)
            }
                .distinctUntilChanged { a, b -> a.map { it.id to it.title } == b.map { it.id to it.title } }
                .collect { ShareShortcuts.publish(this@LNConnectApplication, it) }
        }
    }

    override fun newImageLoader(): ImageLoader = coilImageLoader
}
