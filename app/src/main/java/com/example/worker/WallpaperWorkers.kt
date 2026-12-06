package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.cache.OfflineCacheManager
import com.example.data.catalog.CuratedCatalog
import com.example.data.local.LocalPreferencesManager
import com.example.data.model.WallpaperTarget
import com.example.data.repository.WallpaperRepository
import com.example.data.wallpaper.WallpaperApplier
import com.example.notifications.TrendingNotificationHelper
import com.example.widget.WidgetSyncHelper
import java.util.concurrent.TimeUnit

class AutoRotateWallpaperWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = LocalPreferencesManager(applicationContext)
        val settings = prefs.getSnapshot()
        if (!settings.autoRotateEnabled) return Result.success()

        val repo = WallpaperRepository(applicationContext)
        val cloudItems = repo.fetchPublicTrendingOneShot().getOrNull().orEmpty()
        val combined = (cloudItems + CuratedCatalog.starterWallpapers).distinctBy { it.id }
        if (combined.isEmpty()) return Result.success()

        val currentIdx = combined.indexOfFirst { it.id == settings.featuredWallpaperId }.coerceAtLeast(0)
        val next = combined[(currentIdx + 1) % combined.size]

        WallpaperApplier(applicationContext).applyWallpaper(next, WallpaperTarget.HOME)
        WidgetSyncHelper.syncAllWidgets(applicationContext, featuredWallpaper = next, stripWallpapers = combined)
        return Result.success()
    }
}

class TrendingSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = LocalPreferencesManager(applicationContext)
        val settings = prefs.getSnapshot()
        val repo = WallpaperRepository(applicationContext)
        val cloudTrending = repo.fetchPublicTrendingOneShot().getOrNull().orEmpty()
        val combined = (cloudTrending + CuratedCatalog.starterWallpapers).distinctBy { it.id }

        WidgetSyncHelper.syncAllWidgets(applicationContext, stripWallpapers = combined)

        if (settings.trendingAlertsEnabled) {
            val newestTrending = cloudTrending.firstOrNull { it.id != settings.lastNotifiedWallpaperId }
                ?: combined.firstOrNull { it.trending && it.id != settings.lastNotifiedWallpaperId }
            if (newestTrending != null) {
                val bmp = OfflineCacheManager(applicationContext).loadBitmapForWallpaper(newestTrending)
                val posted = TrendingNotificationHelper.showTrendingWallpaperNotification(
                    applicationContext,
                    newestTrending,
                    bmp
                )
                if (posted) {
                    prefs.setLastNotifiedWallpaperId(newestTrending.id)
                }
            }
        }
        return Result.success()
    }
}

object WallpaperWorkScheduler {

    private const val TRENDING_WORK_NAME = "lumina_trending_sync"
    private const val ROTATE_WORK_NAME = "lumina_auto_rotate"

    fun scheduleTrendingSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<TrendingSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            TRENDING_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun updateAutoRotateSchedule(context: Context, enabled: Boolean, intervalHours: Int) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(ROTATE_WORK_NAME)
            return
        }
        val hours = intervalHours.coerceIn(1, 168).toLong()
        val request = PeriodicWorkRequestBuilder<AutoRotateWallpaperWorker>(hours, TimeUnit.HOURS)
            .build()
        manager.enqueueUniquePeriodicWork(
            ROTATE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
