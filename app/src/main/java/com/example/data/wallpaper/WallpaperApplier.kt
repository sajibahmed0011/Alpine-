package com.example.data.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import com.example.data.cache.OfflineCacheManager
import com.example.data.local.LocalPreferencesManager
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import com.example.widget.WidgetSyncHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WallpaperApplier(private val context: Context) {

    suspend fun applyWallpaper(
        wallpaper: WallpaperItem,
        target: WallpaperTarget,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cacheManager = OfflineCacheManager(context)
            val bitmap = cacheManager.loadBitmapForWallpaper(wallpaper)
                ?: return@withContext Result.failure(IllegalStateException("Could not decode wallpaper image"))

            val manager = WallpaperManager.getInstance(context)
            if (!manager.isWallpaperSupported ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !manager.isSetWallpaperAllowed)
            ) {
                return@withContext Result.failure(
                    IllegalStateException("Wallpaper changes are restricted on this device profile")
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                when (target) {
                    WallpaperTarget.HOME -> manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                    WallpaperTarget.LOCK -> manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                    WallpaperTarget.BOTH -> {
                        manager.setBitmap(
                            bitmap,
                            null,
                            true,
                            WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                        )
                    }
                }
            } else {
                manager.setBitmap(bitmap)
            }

            LocalPreferencesManager(context).setFeaturedWallpaperId(wallpaper.id)
            WidgetSyncHelper.syncAllWidgets(context, featuredWallpaper = wallpaper)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("Image too large for device memory", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
