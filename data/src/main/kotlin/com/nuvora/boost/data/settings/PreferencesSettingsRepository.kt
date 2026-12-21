package com.nuvora.boost.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.ThemeMode
import com.nuvora.boost.domain.model.UserSettings
import com.nuvora.boost.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nuvoraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nuvora_boost_settings"
)

class PreferencesSettingsRepository(
    private val appContext: Context
) : SettingsRepository {

    private object Keys {
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_SCAN_TS = longPreferencesKey("last_scan_ts")
        val LAST_OPTIMIZE_TS = longPreferencesKey("last_optimize_ts")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val LARGE_FILE_MB = intPreferencesKey("large_file_threshold_mb")
        val THERMAL_ALERT_C = floatPreferencesKey("thermal_alert_celsius")
        val SHOW_SYSTEM_APPS = booleanPreferencesKey("show_system_apps")
    }

    override val settingsFlow: Flow<UserSettings> = appContext.nuvoraDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> mapPreferences(prefs) }

    override suspend fun getSettings(): UserSettings = settingsFlow.first()

    override suspend fun setActiveProfile(profile: PerformanceProfile) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROFILE] = profile.name
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    override suspend fun recordLastScanTimestamp(timestampMillis: Long) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_TS] = timestampMillis
        }
    }

    override suspend fun recordLastOptimizeTimestamp(timestampMillis: Long) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.LAST_OPTIMIZE_TS] = timestampMillis
        }
    }

    override suspend fun setSafTreeUri(uriString: String?) {
        appContext.nuvoraDataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(Keys.SAF_TREE_URI)
            } else {
                prefs[Keys.SAF_TREE_URI] = uriString
            }
        }
    }

    override suspend fun setLargeFileThresholdMb(megabytes: Int) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.LARGE_FILE_MB] = megabytes.coerceIn(10, 1024)
        }
    }

    override suspend fun setThermalAlertCelsius(celsius: Float) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.THERMAL_ALERT_C] = celsius.coerceIn(36f, 46f)
        }
    }

    override suspend fun setShowSystemAppsByDefault(show: Boolean) {
        appContext.nuvoraDataStore.edit { prefs ->
            prefs[Keys.SHOW_SYSTEM_APPS] = show
        }
    }

    private fun mapPreferences(prefs: Preferences): UserSettings {
        val profileName = prefs[Keys.ACTIVE_PROFILE]
        val profile = PerformanceProfile.entries.firstOrNull { it.name == profileName }
            ?: PerformanceProfile.BALANCED
        val themeName = prefs[Keys.THEME_MODE]
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName }
            ?: ThemeMode.SYSTEM

        return UserSettings(
            activeProfile = profile,
            themeMode = themeMode,
            lastScanTimestampMillis = prefs[Keys.LAST_SCAN_TS],
            lastOptimizeTimestampMillis = prefs[Keys.LAST_OPTIMIZE_TS],
            safTreeUriString = prefs[Keys.SAF_TREE_URI],
            largeFileThresholdMb = prefs[Keys.LARGE_FILE_MB] ?: 50,
            thermalAlertCelsius = prefs[Keys.THERMAL_ALERT_C] ?: 40.0f,
            showSystemAppsByDefault = prefs[Keys.SHOW_SYSTEM_APPS] ?: false
        )
    }
}
