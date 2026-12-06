package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.DisplayMetrics
import com.example.data.cache.OfflineCacheManager
import com.example.data.catalog.CuratedCatalog
import com.example.data.model.WallpaperItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object WidgetBitmapHelper {

    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        val dm: DisplayMetrics = context.resources.displayMetrics
        val screenCap = 6L * dm.widthPixels.toLong() * dm.heightPixels.toLong()
        // Keep well below system RemoteViews cap even across display/foldable transitions
        return minOf(screenCap, 6L * 1024L * 1024L)
    }

    fun decodeDownsampledWidgetBitmap(
        context: Context,
        sourceFile: File,
        distinctImageCount: Int,
        maxWidthDp: Int,
        maxHeightDp: Int,
        config: Bitmap.Config = Bitmap.Config.RGB_565,
    ): Bitmap? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null

        val density = context.resources.displayMetrics.density
        val targetWidthPx = max(64, (maxWidthDp * density).roundToInt())
        val targetHeightPx = max(64, (maxHeightDp * density).roundToInt())

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val bytesPerPixel = if (config == Bitmap.Config.RGB_565) 2L else 4L
        val perImageBudgetBytes = max(
            128L * 1024L,
            calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
        )

        var inSampleSize = 1
        while (true) {
            val w = bounds.outWidth / inSampleSize
            val h = bounds.outHeight / inSampleSize
            val estBytes = w.toLong() * h.toLong() * bytesPerPixel
            val fitsDimensions = w <= targetWidthPx && h <= targetHeightPx
            val fitsMemory = estBytes <= perImageBudgetBytes
            if ((fitsDimensions && fitsMemory) || w <= 64 || h <= 64) {
                break
            }
            inSampleSize *= 2
        }

        return try {
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = config
            }
            BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun widgetCacheDir(context: Context): File =
        File(context.filesDir, "widget_cache").apply { if (!exists()) mkdirs() }

    fun getSlotFile(context: Context, slotIndex: Int): File =
        File(widgetCacheDir(context), "slot_$slotIndex.jpg")

    suspend fun writeWallpaperToSlot(
        context: Context,
        wallpaper: WallpaperItem,
        slotIndex: Int,
    ): File? = withContext(Dispatchers.IO) {
        try {
            val target = getSlotFile(context, slotIndex)
            val cacheManager = OfflineCacheManager(context)
            val offline = cacheManager.getOfflineFile(wallpaper.id)
            if (offline != null) {
                offline.copyTo(target, overwrite = true)
                return@withContext target
            }

            val bitmap = cacheManager.loadBitmapForWallpaper(wallpaper)
                ?: CuratedCatalog.resolveDrawableRes(wallpaper.drawableKey)?.let {
                    BitmapFactory.decodeResource(context.resources, it)
                }
                ?: return@withContext null

            val scaled = scaleBitmapForWidgetStorage(bitmap, maxEdge = 720)
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            target
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmapForWidgetStorage(source: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = max(source.width, source.height)
        if (maxDim <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxDim.toFloat()
        val w = max(1, (source.width * scale).roundToInt())
        val h = max(1, (source.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    suspend fun ensureDefaultWidgetSnapshots(context: Context): List<WallpaperItem> {
        val defaults = CuratedCatalog.starterWallpapers.take(4)
        defaults.take(3).forEachIndexed { index, item ->
            val slot = getSlotFile(context, index)
            if (!slot.exists() || slot.length() == 0L) {
                writeWallpaperToSlot(context, item, index)
            }
        }
        return defaults
    }
}
