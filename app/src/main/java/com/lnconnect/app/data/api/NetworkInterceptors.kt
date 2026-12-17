package com.lnconnect.app.data.api

import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.AuthRepository
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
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
        // Hanya alamat internal yang diarahkan ke server; situs luar (YouTube dll) dibiarkan
        if (original.url.host != "placeholder.lnconnect.invalid") return chain.proceed(original)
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
    private val tokenStore: CryptoTokenStore,
    private val preferencesStore: PreferencesStore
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

        // Token tidak boleh terkirim ke situs luar
        val serverHost = preferencesStore.getServerBaseUrlFast().toHttpUrlOrNull()?.host
        if (skipAuth || original.url.host != serverHost || original.header("Authorization") != null) {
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

/**
 * Memperbarui access token (masa berlaku 15 menit) secara otomatis saat server membalas 401,
 * lalu mengulang request yang sama. Berlaku untuk semua request OkHttp: API, upload avatar,
 * pemuatan gambar Coil, dan unduhan media.
 */
@Singleton
class TokenRefreshAuthenticator @Inject constructor(
    private val tokenStore: CryptoTokenStore,
    private val authRepository: dagger.Lazy<AuthRepository>,
    private val preferencesStore: PreferencesStore
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (AUTH_FREE_SUFFIXES.any { path.endsWith(it) }) return null
        if (responseCount(response) >= 2) return null
        val serverHost = preferencesStore.getServerBaseUrlFast().toHttpUrlOrNull()?.host
        if (response.request.url.host != serverHost) return null

        val sentToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()

        val freshToken: String? = synchronized(lock) {
            val current = runBlocking { tokenStore.getTokens() } ?: return@synchronized null
            if (!sentToken.isNullOrBlank() && current.accessToken != sentToken) {
                // Thread lain sudah memperbarui token; cukup ulangi dengan token baru.
                current.accessToken
            } else {
                val refreshed = runBlocking { authRepository.get().refreshAccessToken() }
                if (refreshed) runBlocking { tokenStore.getTokens() }?.accessToken else null
            }
        }

        if (freshToken.isNullOrBlank()) return null
        return response.request.newBuilder()
            .header("Authorization", "Bearer $freshToken")
            .build()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private companion object {
        val AUTH_FREE_SUFFIXES = listOf(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/auth/recover",
            "/api/auth/name-available",
            "/api/health"
        )
    }
}
