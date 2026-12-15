package com.lnconnect.app.data.api

import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.local.PreferencesStore
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class ServerNotConfiguredException : IOException("Server belum dihubungkan.")

@Singleton
class DynamicBaseUrlInterceptor @Inject constructor(
    private val preferencesStore: PreferencesStore
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val configuredBase = preferencesStore.getServerBaseUrlFast()
        if (configuredBase.isBlank()) {
            throw ServerNotConfiguredException()
        }
        val baseHttpUrl = configuredBase.toHttpUrlOrNull() ?: throw ServerNotConfiguredException()

        val encodedPath = original.url.encodedPath
        val newUrlBuilder = original.url.newBuilder()
            .scheme(baseHttpUrl.scheme)
            .host(baseHttpUrl.host)
            .port(baseHttpUrl.port)

        // Preserve any base path prefix if the user deployed under a subpath
        val baseSegments = baseHttpUrl.encodedPathSegments.filter { it.isNotEmpty() }
        if (baseSegments.isNotEmpty()) {
            val cleanPath = encodedPath.trimStart('/')
            newUrlBuilder.encodedPath("/" + (baseSegments + cleanPath).joinToString("/"))
        }

        val updatedRequest = original.newBuilder()
            .url(newUrlBuilder.build())
            .build()
        return chain.proceed(updatedRequest)
    }
}

@Singleton
class AuthHeaderInterceptor @Inject constructor(
    private val tokenStore: CryptoTokenStore
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val skipAuth = path.endsWith("/api/auth/login") ||
            path.endsWith("/api/auth/register") ||
            path.endsWith("/api/auth/refresh") ||
            path.endsWith("/api/auth/recover") ||
            path.endsWith("/api/auth/name-available") ||
            path.endsWith("/api/health")

        if (skipAuth || original.header("Authorization") != null) {
            return chain.proceed(original)
        }

        val token = tokenStore.getAccessTokenFast()
        val request = if (!token.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}
