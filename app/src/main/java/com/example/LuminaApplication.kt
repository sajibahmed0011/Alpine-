package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.notifications.TrendingNotificationHelper
import com.example.worker.WallpaperWorkScheduler

class LuminaApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        TrendingNotificationHelper.ensureChannel(this)
        WallpaperWorkScheduler.scheduleTrendingSync(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("lumina_image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
