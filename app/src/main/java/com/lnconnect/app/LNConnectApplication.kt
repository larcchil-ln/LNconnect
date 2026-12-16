package com.lnconnect.app

import android.app.Application
import coil.ImageLoader
import com.lnconnect.app.data.local.ChatLockStore
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LNConnectApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var coilImageLoader: ImageLoader

    override fun onCreate() {
        super.onCreate()
        ChatLockStore.init(this)
    }

    override fun newImageLoader(): ImageLoader = coilImageLoader
}
