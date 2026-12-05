package com.fantasylibrary.android.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.libraryDataStore: DataStore<Preferences> by preferencesDataStore(name = "library_settings")
const val DEFAULT_LIBRARY_ADDRESS = "https://library.fantasyshelf.com.de"

enum class ThemePreference(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色模式"), DARK("深色模式")
}

data class AppSettings(
    val baseUrl: String = "",
    val lastProbeOk: Boolean = false,
    val lastProbeSummary: String = "",
    val lastProbeAt: Long = 0L,
    val theme: ThemePreference = ThemePreference.SYSTEM,
) {
    val configured: Boolean get() = baseUrl.isNotBlank()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val baseUrl = stringPreferencesKey("server.base_url")
        val probeOk = booleanPreferencesKey("server.last_probe_ok")
        val probeSummary = stringPreferencesKey("server.last_probe_summary")
        val probeAt = longPreferencesKey("server.last_probe_at")
        val theme = stringPreferencesKey("appearance.theme")
    }

    val settings: Flow<AppSettings> = context.libraryDataStore.data.map { prefs ->
        AppSettings(
            baseUrl = prefs[Keys.baseUrl].orEmpty(),
            lastProbeOk = prefs[Keys.probeOk] ?: false,
            lastProbeSummary = prefs[Keys.probeSummary].orEmpty(),
            lastProbeAt = prefs[Keys.probeAt] ?: 0L,
            theme = ThemePreference.entries.firstOrNull { it.name == prefs[Keys.theme] } ?: ThemePreference.SYSTEM,
        )
    }

    suspend fun saveBaseUrl(baseUrl: String) {
        context.libraryDataStore.edit { prefs ->
            val normalized = baseUrl.trim().trimEnd('/')
            if (prefs[Keys.baseUrl] != normalized) {
                prefs[Keys.baseUrl] = normalized
                prefs.remove(Keys.probeOk)
                prefs.remove(Keys.probeSummary)
                prefs.remove(Keys.probeAt)
            }
        }
    }

    suspend fun saveTheme(theme: ThemePreference) {
        context.libraryDataStore.edit { it[Keys.theme] = theme.name }
    }

    suspend fun recordProbe(ok: Boolean, summary: String) {
        context.libraryDataStore.edit { prefs ->
            prefs[Keys.probeOk] = ok
            prefs[Keys.probeSummary] = summary
            prefs[Keys.probeAt] = System.currentTimeMillis()
        }
    }

    suspend fun clearBaseUrl() {
        context.libraryDataStore.edit { prefs ->
            prefs.remove(Keys.baseUrl)
            prefs.remove(Keys.probeOk)
            prefs.remove(Keys.probeSummary)
            prefs.remove(Keys.probeAt)
        }
    }
}
