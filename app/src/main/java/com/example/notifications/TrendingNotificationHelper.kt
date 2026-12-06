package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.WallpaperItem
import com.example.widget.createOpenWallpaperIntent

object TrendingNotificationHelper {

    const val CHANNEL_ID = "trending_uploads"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Trending Wallpaper Drops",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when new trending high-resolution wallpapers arrive in the cloud catalog."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showTrendingWallpaperNotification(
        context: Context,
        wallpaper: WallpaperItem,
        bitmap: Bitmap?,
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val intent = createOpenWallpaperIntent(context, wallpaper.id)
        val pendingIntent = PendingIntent.getActivity(
            context,
            wallpaper.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lumina)
            .setContentTitle("Trending Upload: ${wallpaper.title}")
            .setContentText("${wallpaper.category} • By ${wallpaper.artist} (${wallpaper.resolution})")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        var scaledBitmap: Bitmap? = null
        if (bitmap != null && !bitmap.isRecycled) {
            scaledBitmap = scaleForNotification(bitmap)
            if (scaledBitmap != null) {
                builder.setLargeIcon(scaledBitmap)
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(scaledBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText("Tap to preview & apply ${wallpaper.title}")
                )
            }
        }

        return try {
            NotificationManagerCompat.from(context).notify(wallpaper.id.hashCode(), builder.build())
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        } finally {
            if (scaledBitmap != null && scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    private fun scaleForNotification(source: Bitmap): Bitmap? {
        return try {
            val maxW = 640
            val maxH = 360
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return null
            val ratio = minOf(maxW.toFloat() / w, maxH.toFloat() / h, 1f)
            val targetW = (w * ratio).toInt().coerceAtLeast(1)
            val targetH = (h * ratio).toInt().coerceAtLeast(1)
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }
            if (scaled.config != Bitmap.Config.RGB_565) {
                scaled.copy(Bitmap.Config.RGB_565, false)?.also {
                    if (scaled !== source && !scaled.isRecycled) scaled.recycle()
                } ?: scaled
            } else {
                scaled
            }
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}
