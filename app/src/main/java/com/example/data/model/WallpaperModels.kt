package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WallpaperCategory(val label: String) {
    ALL("All"),
    TRENDING("Trending"),
    ABSTRACT("Abstract"),
    NATURE("Nature"),
    ARCHITECTURE("Architecture"),
    MINIMAL("Minimal"),
    COSMOS("Cosmos"),
    AMOLED_DARK("Amoled Dark");

    companion object {
        val uploadCategories: List<WallpaperCategory> = listOf(
            ABSTRACT, NATURE, ARCHITECTURE, MINIMAL, COSMOS, AMOLED_DARK
        )

        fun fromLabel(raw: String?): WallpaperCategory =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: ABSTRACT
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class WallpaperTarget(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home & Lock")
}

@Keep
@IgnoreExtraProperties
data class WallpaperItem(
    @DocumentId val id: String = "",
    val uploaderId: String = "",
    val title: String = "",
    val artist: String = "",
    val category: String = WallpaperCategory.ABSTRACT.label,
    val imageUrl: String = "",
    val drawableKey: String = "",
    val paletteHex: String = "#1A2332",
    val resolution: String = "2160 x 3840",
    val aspectRatio: Double = 0.5625,
    val visibility: String = "public",
    val trending: Boolean = false,
    val downloadsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FavoriteItem(
    @DocumentId val id: String = "",
    val wallpaperId: String = "",
    val title: String = "",
    val artist: String = "",
    val category: String = "",
    val imageUrl: String = "",
    val drawableKey: String = "",
    val paletteHex: String = "#1A2332",
    val resolution: String = "2160 x 3840",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPreferencesDoc(
    @DocumentId val id: String = "",
    val themeMode: String = ThemeMode.SYSTEM.name,
    val autoRotateEnabled: Boolean = false,
    val autoRotateHours: Long = 24L,
    val trendingAlertsEnabled: Boolean = true,
    val featuredWallpaperId: String = "aurora_fjord",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
