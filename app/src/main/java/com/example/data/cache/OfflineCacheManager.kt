package com.example.data.cache

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.catalog.CuratedCatalog
import com.example.data.model.WallpaperItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class OfflineCacheManager(private val context: Context) {

    private val offlineDir: File by lazy {
        File(context.filesDir, "offline_wallpapers").apply { if (!exists()) mkdirs() }
    }

    private val coilCacheDir: File by lazy {
        File(context.cacheDir, "lumina_image_cache")
    }

    private val _cachedIds = MutableStateFlow(scanCachedIds())
    val cachedIds: StateFlow<Set<String>> = _cachedIds.asStateFlow()

    private fun scanCachedIds(): Set<String> {
        val files = offlineDir.listFiles() ?: return emptySet()
        return files.filter { it.isFile && it.length() > 0L }
            .map { it.nameWithoutExtension }
            .toSet()
    }

    fun refreshIndex() {
        _cachedIds.value = scanCachedIds()
    }

    fun getOfflineFile(wallpaperId: String): File? {
        val safeId = wallpaperId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val file = File(offlineDir, "$safeId.jpg")
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun isCachedOffline(wallpaperId: String): Boolean = getOfflineFile(wallpaperId) != null

    suspend fun cacheWallpaperOffline(wallpaper: WallpaperItem): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val safeId = wallpaper.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                val targetFile = File(offlineDir, "$safeId.jpg")

                val drawableRes = CuratedCatalog.resolveDrawableRes(wallpaper.drawableKey)
                val bitmap: Bitmap? = if (drawableRes != null) {
                    decodeBoundedResource(drawableRes, maxEdge = 2880)
                } else if (wallpaper.imageUrl.isNotBlank()) {
                    val loader = Coil.imageLoader(context)
                    val request = ImageRequest.Builder(context)
                        .data(wallpaper.imageUrl)
                        .size(2160, 3840)
                        .allowHardware(false)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                    val result = loader.execute(request)
                    (result as? SuccessResult)?.drawable?.toBitmap()
                } else {
                    null
                }

                if (bitmap == null) {
                    return@withContext Result.failure(IllegalStateException("Unable to load wallpaper image for offline storage"))
                }

                FileOutputStream(targetFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
                }
                refreshIndex()
                Result.success(targetFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Result.failure(IllegalStateException("Device memory too low to cache image", e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun loadBitmapForWallpaper(wallpaper: WallpaperItem): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                getOfflineFile(wallpaper.id)?.let { file ->
                    decodeBoundedFile(file, maxEdge = 2880)?.let { return@withContext it }
                }
                val drawableRes = CuratedCatalog.resolveDrawableRes(wallpaper.drawableKey)
                if (drawableRes != null) {
                    return@withContext decodeBoundedResource(drawableRes, maxEdge = 2880)
                }
                if (wallpaper.imageUrl.isNotBlank()) {
                    val loader = Coil.imageLoader(context)
                    val request = ImageRequest.Builder(context)
                        .data(wallpaper.imageUrl)
                        .size(2160, 3840)
                        .allowHardware(false)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
                    val result = loader.execute(request)
                    return@withContext (result as? SuccessResult)?.drawable?.toBitmap()
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }

    private fun decodeBoundedFile(file: File, maxEdge: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun decodeBoundedResource(resId: Int, maxEdge: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeResource(context.resources, resId, opts)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        if (width <= 0 || height <= 0) return 1
        while ((width / inSampleSize) > maxEdge || (height / inSampleSize) > maxEdge) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    suspend fun removeOfflineWallpaper(wallpaperId: String) = withContext(Dispatchers.IO) {
        getOfflineFile(wallpaperId)?.delete()
        refreshIndex()
    }

    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        offlineDir.listFiles()?.forEach { it.delete() }
        coilCacheDir.deleteRecursively()
        Coil.imageLoader(context).memoryCache?.clear()
        refreshIndex()
    }

    fun getTotalCacheSizeBytes(): Long {
        val offlineBytes = offlineDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val coilBytes = if (coilCacheDir.exists()) {
            coilCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else 0L
        return offlineBytes + coilBytes
    }
}
