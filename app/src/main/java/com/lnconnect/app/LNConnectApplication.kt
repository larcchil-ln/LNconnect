package com.lnconnect.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LNConnectApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var coilImageLoader: ImageLoader

    override fun newImageLoader(): ImageLoader = coilImageLoader
}
