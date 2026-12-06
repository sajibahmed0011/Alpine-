package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.FavoriteItem
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferencesDoc
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class WallpaperRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePublicWallpapers(): Flow<List<WallpaperItem>> = flow {
        val uid = requireUserId()
        if (uid.isBlank()) throw IllegalStateException("Blank user ID")
        val path = "wallpapers"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WallpaperItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyUploads(userId: String): Flow<List<WallpaperItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "wallpapers"
        emitAll(
            db.collection(path)
                .whereEqualTo("uploaderId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WallpaperItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "users/$userId/favorites"
        emitAll(
            db.collection("users").document(userId).collection("favorites")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FavoriteItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserPreferences(userId: String): Flow<UserPreferencesDoc?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "users/$userId/settings/preferences"
        emitAll(
            db.collection("users").document(userId)
                .collection("settings").document("preferences")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferencesDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun toggleFavorite(
        userId: String,
        wallpaper: WallpaperItem,
        currentlyFavorite: Boolean,
    ): Result<Boolean> {
        val safeWallpaperId = wallpaper.id.trim()
        val path = "users/$userId/favorites/$safeWallpaperId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(safeWallpaperId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                "Invalid wallpaper ID"
            }

            val docRef = db.collection("users").document(userId)
                .collection("favorites").document(safeWallpaperId)

            if (currentlyFavorite) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = buildMap<String, Any> {
                    put("wallpaperId", safeWallpaperId)
                    put("title", wallpaper.title.trim().take(80).ifBlank { "Untitled" })
                    put("artist", wallpaper.artist.trim().take(80).ifBlank { "Alpine Artist" })
                    put("category", wallpaper.category.trim().take(40).ifBlank { "Abstract" })
                    put("imageUrl", wallpaper.imageUrl.trim().take(1000))
                    if (wallpaper.drawableKey.isNotBlank()) {
                        put("drawableKey", wallpaper.drawableKey.trim().take(80))
                    }
                    put("paletteHex", wallpaper.paletteHex.trim().take(16).ifBlank { "#1A2332" })
                    put("resolution", wallpaper.resolution.trim().take(32).ifBlank { "2160 x 3840" })
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlyFavorite) OperationType.DELETE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun publishCloudWallpaper(
        userId: String,
        title: String,
        artist: String,
        category: WallpaperCategory,
        imageUrl: String,
        paletteHex: String = "#3B82F6",
        resolution: String = "2160 x 3840",
        visibility: String = "public",
        trending: Boolean = true,
    ): Result<String> {
        val docId = "cloud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "wallpapers/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanTitle = title.trim()
            val cleanArtist = artist.trim()
            val cleanUrl = imageUrl.trim()
            require(cleanTitle.length in 1..80) { "Title must be 1 to 80 characters" }
            require(cleanArtist.length in 1..80) { "Artist must be 1 to 80 characters" }
            require(cleanUrl.startsWith("https://") && cleanUrl.length <= 1000) {
                "Image URL must be a valid HTTPS URL under 1000 chars"
            }
            val validCategory = WallpaperCategory.uploadCategories
                .firstOrNull { it == category }?.label ?: WallpaperCategory.ABSTRACT.label
            val cleanVisibility = if (visibility == "private") "private" else "public"

            val payload = mapOf<String, Any>(
                "uploaderId" to uid,
                "title" to cleanTitle,
                "artist" to cleanArtist,
                "category" to validCategory,
                "imageUrl" to cleanUrl,
                "paletteHex" to paletteHex.trim().take(16).ifBlank { "#3B82F6" },
                "resolution" to resolution.trim().take(32).ifBlank { "2160 x 3840" },
                "aspectRatio" to 0.5625,
                "visibility" to cleanVisibility,
                "trending" to trending,
                "downloadsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("wallpapers").document(docId).set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWallpaper(userId: String, wallpaperId: String): Result<Unit> {
        val path = "wallpapers/$wallpaperId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(wallpaperId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "Invalid ID" }
            db.collection("wallpapers").document(wallpaperId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPreferencesToCloud(
        userId: String,
        themeMode: ThemeMode,
        autoRotateEnabled: Boolean,
        autoRotateHours: Int,
        trendingAlertsEnabled: Boolean,
        featuredWallpaperId: String,
    ): Result<Unit> {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(userId)
                .collection("settings").document("preferences")
            val existing = docRef.get().await()
            val clampedHours = autoRotateHours.coerceIn(1, 168).toLong()
            val cleanFeatured = featuredWallpaperId.trim().take(128).ifBlank { "aurora_fjord" }

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "themeMode" to themeMode.name,
                        "autoRotateEnabled" to autoRotateEnabled,
                        "autoRotateHours" to clampedHours,
                        "trendingAlertsEnabled" to trendingAlertsEnabled,
                        "featuredWallpaperId" to cleanFeatured,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "themeMode" to themeMode.name,
                        "autoRotateEnabled" to autoRotateEnabled,
                        "autoRotateHours" to clampedHours,
                        "trendingAlertsEnabled" to trendingAlertsEnabled,
                        "featuredWallpaperId" to cleanFeatured,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchPublicTrendingOneShot(): Result<List<WallpaperItem>> {
        val path = "wallpapers"
        return try {
            if (auth.currentUser?.uid.isNullOrBlank()) {
                return Result.success(emptyList())
            }
            val snap = db.collection(path)
                .whereEqualTo("visibility", "public")
                .get()
                .await()
            val items = snap.toObjects(
                WallpaperItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).filter { it.trending }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }
}
