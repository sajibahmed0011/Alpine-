package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.luminaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumina_prefs")

data class LocalAppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoCacheFavorites: Boolean = true,
    val autoRotateEnabled: Boolean = false,
    val autoRotateHours: Int = 24,
    val trendingAlertsEnabled: Boolean = true,
    val featuredWallpaperId: String = "aurora_fjord",
    val lastNotifiedWallpaperId: String = "",
    val localFavoriteIds: Set<String> = emptySet(),
)

class LocalPreferencesManager(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_CACHE_FAVORITES = booleanPreferencesKey("auto_cache_favorites")
        val AUTO_ROTATE_ENABLED = booleanPreferencesKey("auto_rotate_enabled")
        val AUTO_ROTATE_HOURS = intPreferencesKey("auto_rotate_hours")
        val TRENDING_ALERTS_ENABLED = booleanPreferencesKey("trending_alerts_enabled")
        val FEATURED_WALLPAPER_ID = stringPreferencesKey("featured_wallpaper_id")
        val LAST_NOTIFIED_WALLPAPER_ID = stringPreferencesKey("last_notified_wallpaper_id")
        val LOCAL_FAVORITE_IDS = stringSetPreferencesKey("local_favorite_ids")
    }

    val settingsFlow: Flow<LocalAppSettings> = context.luminaPrefsDataStore.data.map { prefs ->
        LocalAppSettings(
            themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
            autoCacheFavorites = prefs[Keys.AUTO_CACHE_FAVORITES] ?: true,
            autoRotateEnabled = prefs[Keys.AUTO_ROTATE_ENABLED] ?: false,
            autoRotateHours = (prefs[Keys.AUTO_ROTATE_HOURS] ?: 24).coerceIn(1, 168),
            trendingAlertsEnabled = prefs[Keys.TRENDING_ALERTS_ENABLED] ?: true,
            featuredWallpaperId = prefs[Keys.FEATURED_WALLPAPER_ID] ?: "aurora_fjord",
            lastNotifiedWallpaperId = prefs[Keys.LAST_NOTIFIED_WALLPAPER_ID] ?: "",
            localFavoriteIds = prefs[Keys.LOCAL_FAVORITE_IDS] ?: emptySet(),
        )
    }

    suspend fun getSnapshot(): LocalAppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.luminaPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoCacheFavorites(enabled: Boolean) {
        context.luminaPrefsDataStore.edit { it[Keys.AUTO_CACHE_FAVORITES] = enabled }
    }

    suspend fun setAutoRotate(enabled: Boolean, hours: Int) {
        context.luminaPrefsDataStore.edit {
            it[Keys.AUTO_ROTATE_ENABLED] = enabled
            it[Keys.AUTO_ROTATE_HOURS] = hours.coerceIn(1, 168)
        }
    }

    suspend fun setTrendingAlertsEnabled(enabled: Boolean) {
        context.luminaPrefsDataStore.edit { it[Keys.TRENDING_ALERTS_ENABLED] = enabled }
    }

    suspend fun setFeaturedWallpaperId(wallpaperId: String) {
        context.luminaPrefsDataStore.edit { it[Keys.FEATURED_WALLPAPER_ID] = wallpaperId }
    }

    suspend fun setLastNotifiedWallpaperId(wallpaperId: String) {
        context.luminaPrefsDataStore.edit { it[Keys.LAST_NOTIFIED_WALLPAPER_ID] = wallpaperId }
    }

    suspend fun toggleLocalFavorite(wallpaperId: String): Boolean {
        var added = false
        context.luminaPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.LOCAL_FAVORITE_IDS] ?: emptySet()
            val updated = if (current.contains(wallpaperId)) {
                added = false
                current - wallpaperId
            } else {
                added = true
                current + wallpaperId
            }
            prefs[Keys.LOCAL_FAVORITE_IDS] = updated
        }
        return added
    }
}
