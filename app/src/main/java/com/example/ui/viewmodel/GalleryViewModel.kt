package com.example.ui.viewmodel

import android.content.Context
import android.text.format.Formatter
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cache.OfflineCacheManager
import com.example.data.catalog.CuratedCatalog
import com.example.data.local.LocalAppSettings
import com.example.data.local.LocalPreferencesManager
import com.example.data.model.FavoriteItem
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import com.example.data.repository.WallpaperRepository
import com.example.data.wallpaper.WallpaperApplier
import com.example.notifications.TrendingNotificationHelper
import com.example.widget.WidgetSyncHelper
import com.example.worker.WallpaperWorkScheduler
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(
    private val repository: WallpaperRepository,
    private val offlineCache: OfflineCacheManager,
    private val localPrefs: LocalPreferencesManager,
    private val applier: WallpaperApplier,
    private val appContext: Context,
    private val currentUserId: String?,
) : ViewModel() {

    private val isSignedIn: Boolean = !currentUserId.isNullOrBlank()

    private val _selectedCategory = MutableStateFlow(WallpaperCategory.ALL)
    val selectedCategory: StateFlow<WallpaperCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isApplying = MutableStateFlow(false)
    val isApplying: StateFlow<Boolean> = _isApplying.asStateFlow()

    private val _isCachingId = MutableStateFlow<String?>(null)
    val isCachingId: StateFlow<String?> = _isCachingId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _cacheSizeBytes = MutableStateFlow(offlineCache.getTotalCacheSizeBytes())
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    val cachedIds: StateFlow<Set<String>> = offlineCache.cachedIds

    val localSettings: StateFlow<LocalAppSettings> = localPrefs.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LocalAppSettings()
        )

    private val cloudPublicFlow: StateFlow<UiState<List<WallpaperItem>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observePublicWallpapers()
                .map<List<WallpaperItem>, UiState<List<WallpaperItem>>> { list -> UiState.Success(list) }
                .catch { error ->
                    val firestoreError = generateSequence<Throwable>(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing public wallpapers", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to sync cloud catalog"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        } else {
            flowOf<UiState<List<WallpaperItem>>>(UiState.Success(emptyList())).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Success(emptyList())
            )
        }

    private val myUploadsFlow: StateFlow<List<WallpaperItem>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observeMyUploads(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence<Throwable>(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing user uploads", firestoreError ?: error)
                    emit(emptyList())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList()
                )
        } else {
            flowOf(emptyList<WallpaperItem>()).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )
        }

    val favoritesState: StateFlow<UiState<List<FavoriteItem>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observeFavorites(currentUserId)
                .map<List<FavoriteItem>, UiState<List<FavoriteItem>>> { items ->
                    UiState.Success(items.sortedByDescending { it.createdAt ?: Timestamp(0, 0) })
                }
                .catch { error ->
                    val firestoreError = generateSequence<Throwable>(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing favorites", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load favorites"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        } else {
            localPrefs.settingsFlow
                .map<LocalAppSettings, UiState<List<FavoriteItem>>> { prefs ->
                    val lookup = CuratedCatalog.starterWallpapers.associateBy { it.id }
                    val items = prefs.localFavoriteIds.mapNotNull { id ->
                        lookup[id]?.let { w ->
                            FavoriteItem(
                                id = w.id,
                                wallpaperId = w.id,
                                title = w.title,
                                artist = w.artist,
                                category = w.category,
                                imageUrl = w.imageUrl,
                                drawableKey = w.drawableKey,
                                paletteHex = w.paletteHex,
                                resolution = w.resolution,
                            )
                        }
                    }
                    UiState.Success(items)
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        }

    val favoriteIds: StateFlow<Set<String>> = favoritesState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.map { it.wallpaperId }.toSet()
                else -> emptySet()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val allWallpapers: StateFlow<List<WallpaperItem>> = combine(
        cloudPublicFlow,
        myUploadsFlow
    ) { cloudState, uploads ->
        val cloudItems = (cloudState as? UiState.Success)?.data.orEmpty()
        (uploads + cloudItems + CuratedCatalog.starterWallpapers)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CuratedCatalog.starterWallpapers
    )

    val filteredWallpapers: StateFlow<List<WallpaperItem>> = combine(
        allWallpapers,
        _selectedCategory,
        _searchQuery
    ) { items, category, query ->
        val q = query.trim()
        items.filter { item ->
            val matchesCategory = when (category) {
                WallpaperCategory.ALL -> true
                WallpaperCategory.TRENDING -> item.trending
                else -> item.category.equals(category.label, ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.artist.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CuratedCatalog.starterWallpapers
    )

    val cloudSyncError: StateFlow<String?> = cloudPublicFlow
        .map { (it as? UiState.Error)?.message }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    init {
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.observeUserPreferences(currentUserId)
                    .catch { error ->
                        val firestoreError = generateSequence<Throwable>(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                    }
                    .collect { cloudPrefs ->
                        if (cloudPrefs != null) {
                            localPrefs.setThemeMode(ThemeMode.fromRaw(cloudPrefs.themeMode))
                            localPrefs.setAutoRotate(cloudPrefs.autoRotateEnabled, cloudPrefs.autoRotateHours.toInt())
                            localPrefs.setTrendingAlertsEnabled(cloudPrefs.trendingAlertsEnabled)
                            localPrefs.setFeaturedWallpaperId(cloudPrefs.featuredWallpaperId)
                        }
                    }
            }
        }
    }

    fun selectCategory(category: WallpaperCategory) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun findWallpaperById(id: String): WallpaperItem? =
        allWallpapers.value.firstOrNull { it.id == id }
            ?: CuratedCatalog.starterWallpapers.firstOrNull { it.id == id }

    fun toggleFavorite(wallpaper: WallpaperItem) {
        val isFav = favoriteIds.value.contains(wallpaper.id)
        viewModelScope.launch {
            if (!currentUserId.isNullOrBlank()) {
                val result = repository.toggleFavorite(currentUserId, wallpaper, isFav)
                result.onSuccess { added ->
                    if (added && localSettings.value.autoCacheFavorites) {
                        offlineCache.cacheWallpaperOffline(wallpaper)
                        refreshCacheStats()
                    }
                    _snackbarEvents.tryEmit(
                        if (added) "Saved \"${wallpaper.title}\" to Favorites" else "Removed from Favorites"
                    )
                }.onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Unable to update favorite")
                }
            } else {
                val added = localPrefs.toggleLocalFavorite(wallpaper.id)
                if (added && localSettings.value.autoCacheFavorites) {
                    offlineCache.cacheWallpaperOffline(wallpaper)
                    refreshCacheStats()
                }
                _snackbarEvents.tryEmit(
                    if (added) "Saved \"${wallpaper.title}\" to Favorites" else "Removed from Favorites"
                )
            }
        }
    }

    fun cacheWallpaperOffline(wallpaper: WallpaperItem) {
        viewModelScope.launch {
            _isCachingId.value = wallpaper.id
            val result = offlineCache.cacheWallpaperOffline(wallpaper)
            _isCachingId.value = null
            refreshCacheStats()
            result.onSuccess {
                _snackbarEvents.tryEmit("Cached \"${wallpaper.title}\" for offline use")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Offline caching failed")
            }
        }
    }

    fun removeOfflineCache(wallpaper: WallpaperItem) {
        viewModelScope.launch {
            offlineCache.removeOfflineWallpaper(wallpaper.id)
            refreshCacheStats()
            _snackbarEvents.tryEmit("Removed offline copy of \"${wallpaper.title}\"")
        }
    }

    fun cacheAllFavoritesOffline() {
        viewModelScope.launch {
            val favIds = favoriteIds.value
            val targets = allWallpapers.value.filter { it.id in favIds }
            var cachedCount = 0
            targets.forEach { item ->
                if (!offlineCache.isCachedOffline(item.id)) {
                    if (offlineCache.cacheWallpaperOffline(item).isSuccess) {
                        cachedCount++
                    }
                }
            }
            refreshCacheStats()
            _snackbarEvents.tryEmit(
                if (cachedCount > 0) "Cached $cachedCount favorite wallpapers offline"
                else "All favorites are already cached offline"
            )
        }
    }

    fun clearAllCaches() {
        viewModelScope.launch {
            offlineCache.clearAllCaches()
            refreshCacheStats()
            _snackbarEvents.tryEmit("Cleared offline vault & image cache")
        }
    }

    fun applyWallpaper(wallpaper: WallpaperItem, target: WallpaperTarget) {
        viewModelScope.launch {
            _isApplying.value = true
            val result = applier.applyWallpaper(wallpaper, target)
            _isApplying.value = false
            result.onSuccess {
                _snackbarEvents.tryEmit("Applied \"${wallpaper.title}\" to ${target.label}")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to apply wallpaper")
            }
        }
    }

    fun pinWallpaperToWidgets(wallpaper: WallpaperItem) {
        viewModelScope.launch {
            localPrefs.setFeaturedWallpaperId(wallpaper.id)
            WidgetSyncHelper.syncAllWidgets(
                context = appContext,
                featuredWallpaper = wallpaper,
                stripWallpapers = allWallpapers.value
            )
            syncCurrentPrefsToCloud()
            _snackbarEvents.tryEmit("Updated Home Screen widgets with \"${wallpaper.title}\"")
        }
    }

    fun syncWidgetsNext() {
        viewModelScope.launch {
            WidgetSyncHelper.syncAllWidgets(
                context = appContext,
                stripWallpapers = allWallpapers.value,
                advanceIndex = true
            )
            _snackbarEvents.tryEmit("Cycled Home Screen widgets to next drop")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            localPrefs.setThemeMode(mode)
            syncCurrentPrefsToCloud()
        }
    }

    fun setAutoCacheFavorites(enabled: Boolean) {
        viewModelScope.launch {
            localPrefs.setAutoCacheFavorites(enabled)
        }
    }

    fun setAutoRotate(enabled: Boolean, intervalHours: Int) {
        viewModelScope.launch {
            localPrefs.setAutoRotate(enabled, intervalHours)
            WallpaperWorkScheduler.updateAutoRotateSchedule(appContext, enabled, intervalHours)
            syncCurrentPrefsToCloud()
            _snackbarEvents.tryEmit(
                if (enabled) "Auto-rotate scheduled every ${intervalHours}h" else "Auto-rotate paused"
            )
        }
    }

    fun setTrendingAlerts(enabled: Boolean) {
        viewModelScope.launch {
            localPrefs.setTrendingAlertsEnabled(enabled)
            syncCurrentPrefsToCloud()
        }
    }

    fun publishCloudWallpaper(
        title: String,
        artist: String,
        category: WallpaperCategory,
        imageUrl: String,
        isPublic: Boolean,
        trending: Boolean,
    ) {
        val uid = currentUserId
        if (uid.isNullOrBlank()) {
            _snackbarEvents.tryEmit("Sign in with Google in Settings to publish to the cloud")
            return
        }
        viewModelScope.launch {
            val result = repository.publishCloudWallpaper(
                userId = uid,
                title = title,
                artist = artist,
                category = category,
                imageUrl = imageUrl,
                visibility = if (isPublic) "public" else "private",
                trending = trending
            )
            result.onSuccess { docId ->
                _snackbarEvents.tryEmit("Published \"$title\" to cloud catalog")
                if (trending && localSettings.value.trendingAlertsEnabled) {
                    val tempItem = WallpaperItem(
                        id = docId,
                        uploaderId = uid,
                        title = title,
                        artist = artist,
                        category = category.label,
                        imageUrl = imageUrl,
                        trending = true
                    )
                    val bmp = offlineCache.loadBitmapForWallpaper(tempItem)
                    TrendingNotificationHelper.showTrendingWallpaperNotification(appContext, tempItem, bmp)
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to publish wallpaper")
            }
        }
    }

    fun deleteMyWallpaper(wallpaper: WallpaperItem) {
        val uid = currentUserId ?: return
        viewModelScope.launch {
            repository.deleteWallpaper(uid, wallpaper.id)
                .onSuccess { _snackbarEvents.tryEmit("Deleted \"${wallpaper.title}\" from cloud") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed") }
        }
    }

    fun sendTrendingAlertPreview() {
        viewModelScope.launch {
            val trendingItem = allWallpapers.value.firstOrNull { it.trending }
                ?: CuratedCatalog.starterWallpapers.first()
            val bmp = offlineCache.loadBitmapForWallpaper(trendingItem)
            val sent = TrendingNotificationHelper.showTrendingWallpaperNotification(
                appContext,
                trendingItem,
                bmp
            )
            _snackbarEvents.tryEmit(
                if (sent) "Trending upload alert sent for \"${trendingItem.title}\""
                else "Enable notification permission to receive trending alerts"
            )
        }
    }

    fun formatCacheSize(bytes: Long): String = Formatter.formatShortFileSize(appContext, bytes)

    private fun refreshCacheStats() {
        _cacheSizeBytes.value = offlineCache.getTotalCacheSizeBytes()
    }

    private fun syncCurrentPrefsToCloud() {
        val uid = currentUserId
        if (!isSignedIn || uid.isNullOrBlank()) return
        viewModelScope.launch {
            val snap = localPrefs.getSnapshot()
            repository.syncPreferencesToCloud(
                userId = uid,
                themeMode = snap.themeMode,
                autoRotateEnabled = snap.autoRotateEnabled,
                autoRotateHours = snap.autoRotateHours,
                trendingAlertsEnabled = snap.trendingAlertsEnabled,
                featuredWallpaperId = snap.featuredWallpaperId
            )
        }
    }

    private companion object {
        const val TAG = "GalleryVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
