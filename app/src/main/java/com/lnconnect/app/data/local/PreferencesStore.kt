package com.lnconnect.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lnconnect.app.BuildConfig
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.prefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lnconnect_prefs")

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val serverBaseUrl: String = BuildConfig.API_BASE,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPreset: AccentPreset = AccentPreset.FOREST_EMERALD,
    val dynamicColor: Boolean = false,
    val showNotificationPreview: Boolean = true
)

@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val keyOnboardingDone = booleanPreferencesKey("onboarding_done")
    private val keyServerBaseUrl = stringPreferencesKey("server_base_url")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyAccentPreset = stringPreferencesKey("accent_preset")
    private val keyDynamicColor = booleanPreferencesKey("dynamic_color")
    private val keyShowNotifPreview = booleanPreferencesKey("show_notif_preview")

    @Volatile
    private var cachedServerUrl: String = normalizeBaseUrl(BuildConfig.API_BASE)

    val preferencesFlow: Flow<UserPreferences> = context.prefsDataStore.data.map { prefs ->
        val customUrl = prefs[keyServerBaseUrl].orEmpty()
        val effectiveUrl = normalizeBaseUrl(customUrl.ifBlank { BuildConfig.API_BASE })
        cachedServerUrl = effectiveUrl
        UserPreferences(
            onboardingCompleted = prefs[keyOnboardingDone] ?: false,
            serverBaseUrl = effectiveUrl,
            themeMode = prefs[keyThemeMode]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.LIGHT,
            accentPreset = AccentPreset.fromKey(prefs[keyAccentPreset]),
            dynamicColor = prefs[keyDynamicColor] ?: false,
            showNotificationPreview = prefs[keyShowNotifPreview] ?: true
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.prefsDataStore.edit { it[keyOnboardingDone] = completed }
    }

    suspend fun isOnboardingCompleted(): Boolean =
        context.prefsDataStore.data.first()[keyOnboardingDone] ?: false

    suspend fun setServerBaseUrl(rawUrl: String) {
        val normalized = normalizeBaseUrl(rawUrl)
        cachedServerUrl = normalized
        context.prefsDataStore.edit { it[keyServerBaseUrl] = normalized }
    }

    suspend fun getServerBaseUrl(): String {
        val stored = context.prefsDataStore.data.first()[keyServerBaseUrl].orEmpty()
        val normalized = normalizeBaseUrl(stored.ifBlank { BuildConfig.API_BASE })
        cachedServerUrl = normalized
        return normalized
    }

    fun getServerBaseUrlFast(): String = cachedServerUrl

    suspend fun setThemeMode(mode: ThemeMode) {
        context.prefsDataStore.edit { it[keyThemeMode] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.prefsDataStore.edit { it[keyAccentPreset] = preset.key }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.prefsDataStore.edit { it[keyDynamicColor] = enabled }
    }

    suspend fun setShowNotificationPreview(enabled: Boolean) {
        context.prefsDataStore.edit { it[keyShowNotifPreview] = enabled }
    }

    suspend fun isNotificationPreviewEnabled(): Boolean =
        context.prefsDataStore.data.first()[keyShowNotifPreview] ?: true

    companion object {
        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
