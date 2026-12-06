package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.cache.OfflineCacheManager
import com.example.data.catalog.CuratedCatalog
import com.example.notifications.TrendingNotificationHelper
import com.example.widget.WidgetBitmapHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name is Alpine across Android versions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Alpine", appName)
  }

  @Test
  fun `offline cache and widget bitmap downsampling work safely`(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wallpaper = CuratedCatalog.starterWallpapers.first()
    val cacheManager = OfflineCacheManager(context)

    val cachedResult = cacheManager.cacheWallpaperOffline(wallpaper)
    assertTrue(cachedResult.isSuccess)
    val cachedFile = cachedResult.getOrNull()
    assertNotNull(cachedFile)

    val widgetBmp = WidgetBitmapHelper.decodeDownsampledWidgetBitmap(
      context = context,
      sourceFile = cachedFile!!,
      distinctImageCount = 3,
      maxWidthDp = 160,
      maxHeightDp = 160,
      config = Bitmap.Config.RGB_565
    )
    assertNotNull(widgetBmp)
  }

  @Test
  fun `trending notification channel and helper handle bitmaps safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wallpaper = CuratedCatalog.starterWallpapers.first()
    TrendingNotificationHelper.ensureChannel(context)
    val largeBitmap = Bitmap.createBitmap(2160, 3840, Bitmap.Config.ARGB_8888)
    // Should not throw TransactionTooLargeException or SecurityException
    TrendingNotificationHelper.showTrendingWallpaperNotification(context, wallpaper, largeBitmap)
  }
}
