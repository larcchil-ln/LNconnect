package com.lnconnect.app.di

import okhttp3.Dispatcher
import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.lnconnect.app.BuildConfig
import com.lnconnect.app.data.api.AiApi
import com.lnconnect.app.data.api.AuthApi
import com.lnconnect.app.data.api.AuthHeaderInterceptor
import com.lnconnect.app.data.api.ChatApi
import com.lnconnect.app.data.api.E2eeApi
import com.lnconnect.app.data.api.DynamicBaseUrlInterceptor
import com.lnconnect.app.data.api.TokenRefreshAuthenticator
import com.lnconnect.app.data.db.ChatDao
import com.lnconnect.app.data.db.LNConnectDatabase
import com.lnconnect.app.data.db.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** DNS-over-HTTPS Cloudflare, dengan cadangan DNS bawaan HP. */
object LnDns : Dns {
    private val doh: Dns by lazy {
        DnsOverHttps.Builder()
            .client(OkHttpClient())
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> =
        runCatching { doh.lookup(hostname) }
            .getOrElse { Dns.SYSTEM.lookup(hostname) }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        dynamicBaseUrlInterceptor: DynamicBaseUrlInterceptor,
        authHeaderInterceptor: AuthHeaderInterceptor,
        tokenRefreshAuthenticator: TokenRefreshAuthenticator,
        mediaCache: com.lnconnect.app.data.media.MediaCache
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // Never log headers/bodies to keep tokens and passwords out of logs
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .dns(LnDns)
            // Bawaan OkHttp hanya 5 request sekaligus per server: unduhan foto bisa bikin API antre
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 })
            .addInterceptor(mediaCache)
            .addInterceptor(dynamicBaseUrlInterceptor)
            .addInterceptor(authHeaderInterceptor)
            .authenticator(tokenRefreshAuthenticator)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            // LN AI mode belajar menulis jawaban panjang + kode animasi, jadi butuh waktu baca lebih lama.
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): ImageLoader {
        return ImageLoader.Builder(context)
            .okHttpClient(okHttpClient)
            .diskCache(null) // MediaCache sudah menyimpan di disk
            .respectCacheHeaders(false)
            .components {
                add(VideoFrameDecoder.Factory())
                if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory())
                else add(coil.decode.GifDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://placeholder.lnconnect.invalid/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideAiApi(retrofit: Retrofit): AiApi = retrofit.create(AiApi::class.java)

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideChatApi(retrofit: Retrofit): ChatApi = retrofit.create(ChatApi::class.java)

    @Provides
    @Singleton
    fun provideE2eeApi(retrofit: Retrofit): E2eeApi = retrofit.create(E2eeApi::class.java)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LNConnectDatabase {
        return Room.databaseBuilder(
            context,
            LNConnectDatabase::class.java,
            "lnconnect.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    @Provides
    fun provideUserDao(database: LNConnectDatabase): UserDao = database.userDao()

    @Provides
    fun provideChatDao(database: LNConnectDatabase): ChatDao = database.chatDao()
}
