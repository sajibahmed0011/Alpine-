package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.data.catalog.CuratedCatalog
import com.example.data.local.LocalPreferencesManager
import com.example.data.model.WallpaperItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WidgetKeys {
    val KEY_REVISION = intPreferencesKey("widget_revision")
    val KEY_INDEX = intPreferencesKey("widget_index")
    val KEY_WALLPAPER_ID = stringPreferencesKey("widget_wallpaper_id")
    val KEY_TITLE = stringPreferencesKey("widget_title")
    val KEY_ARTIST = stringPreferencesKey("widget_artist")
    val KEY_CATEGORY = stringPreferencesKey("widget_category")

    val KEY_SLOT0_TITLE = stringPreferencesKey("slot0_title")
    val KEY_SLOT1_TITLE = stringPreferencesKey("slot1_title")
    val KEY_SLOT2_TITLE = stringPreferencesKey("slot2_title")
    val KEY_SLOT0_ID = stringPreferencesKey("slot0_id")
    val KEY_SLOT1_ID = stringPreferencesKey("slot1_id")
    val KEY_SLOT2_ID = stringPreferencesKey("slot2_id")

    const val EXTRA_WALLPAPER_ID = "extra_wallpaper_id"
}

fun createOpenWallpaperIntent(context: Context, wallpaperId: String): Intent {
    return Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(WidgetKeys.EXTRA_WALLPAPER_ID, wallpaperId)
    }
}

object WidgetSyncHelper {

    suspend fun syncAllWidgets(
        context: Context,
        featuredWallpaper: WallpaperItem? = null,
        stripWallpapers: List<WallpaperItem> = emptyList(),
        advanceIndex: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val pool = if (stripWallpapers.isNotEmpty()) stripWallpapers else CuratedCatalog.starterWallpapers
        val prefsManager = LocalPreferencesManager(context)
        val settings = prefsManager.getSnapshot()

        val activeItem = featuredWallpaper
            ?: pool.firstOrNull { it.id == settings.featuredWallpaperId }
            ?: pool.first()

        val currentIdx = pool.indexOfFirst { it.id == activeItem.id }.coerceAtLeast(0)
        val nextItem = if (advanceIndex && pool.size > 1) {
            pool[(currentIdx + 1) % pool.size]
        } else {
            activeItem
        }

        prefsManager.setFeaturedWallpaperId(nextItem.id)
        WidgetBitmapHelper.writeWallpaperToSlot(context, nextItem, 0)

        val stripItems = buildList {
            add(nextItem)
            pool.filter { it.id != nextItem.id }.take(2).forEach { add(it) }
        }
        stripItems.forEachIndexed { idx, item ->
            WidgetBitmapHelper.writeWallpaperToSlot(context, item, idx)
        }

        val manager = GlanceAppWidgetManager(context)

        val spotlightWidget = FeaturedSpotlightWidget()
        for (glanceId in manager.getGlanceIds(FeaturedSpotlightWidget::class.java)) {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WidgetKeys.KEY_REVISION] = (prefs[WidgetKeys.KEY_REVISION] ?: 0) + 1
                prefs[WidgetKeys.KEY_INDEX] = (currentIdx + if (advanceIndex) 1 else 0) % pool.size
                prefs[WidgetKeys.KEY_WALLPAPER_ID] = nextItem.id
                prefs[WidgetKeys.KEY_TITLE] = nextItem.title
                prefs[WidgetKeys.KEY_ARTIST] = nextItem.artist
                prefs[WidgetKeys.KEY_CATEGORY] = nextItem.category
            }
            spotlightWidget.update(context, glanceId)
        }

        val frameWidget = MinimalFrameWidget()
        for (glanceId in manager.getGlanceIds(MinimalFrameWidget::class.java)) {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WidgetKeys.KEY_REVISION] = (prefs[WidgetKeys.KEY_REVISION] ?: 0) + 1
                prefs[WidgetKeys.KEY_WALLPAPER_ID] = nextItem.id
                prefs[WidgetKeys.KEY_TITLE] = nextItem.title
                prefs[WidgetKeys.KEY_CATEGORY] = nextItem.category
            }
            frameWidget.update(context, glanceId)
        }

        val stripWidget = WallpaperStripWidget()
        for (glanceId in manager.getGlanceIds(WallpaperStripWidget::class.java)) {
            updateAppWidgetState(context, glanceId) { prefs ->
                prefs[WidgetKeys.KEY_REVISION] = (prefs[WidgetKeys.KEY_REVISION] ?: 0) + 1
                prefs[WidgetKeys.KEY_SLOT0_ID] = stripItems.getOrNull(0)?.id ?: "aurora_fjord"
                prefs[WidgetKeys.KEY_SLOT0_TITLE] = stripItems.getOrNull(0)?.title ?: "Aurora"
                prefs[WidgetKeys.KEY_SLOT1_ID] = stripItems.getOrNull(1)?.id ?: "prism_arches"
                prefs[WidgetKeys.KEY_SLOT1_TITLE] = stripItems.getOrNull(1)?.title ?: "Prism"
                prefs[WidgetKeys.KEY_SLOT2_ID] = stripItems.getOrNull(2)?.id ?: "solstice_dunes"
                prefs[WidgetKeys.KEY_SLOT2_TITLE] = stripItems.getOrNull(2)?.title ?: "Dunes"
            }
            stripWidget.update(context, glanceId)
        }
    }
}

class SyncWidgetsWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val advance = inputData.getBoolean("advance", false)
        WidgetSyncHelper.syncAllWidgets(applicationContext, advanceIndex = advance)
        return Result.success()
    }
}

class NextWidgetWallpaperAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val request = OneTimeWorkRequestBuilder<SyncWidgetsWorker>()
            .setInputData(workDataOf("advance" to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "lumina_widget_next",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

class RefreshWidgetsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val request = OneTimeWorkRequestBuilder<SyncWidgetsWorker>()
            .setInputData(workDataOf("advance" to false))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "lumina_widget_refresh",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
