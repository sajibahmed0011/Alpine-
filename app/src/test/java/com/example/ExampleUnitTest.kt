package com.example

import com.example.data.catalog.CuratedCatalog
import com.example.data.model.ThemeMode
import com.example.data.model.WallpaperCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun curatedCatalog_hasValidEntries() {
    assertTrue(CuratedCatalog.starterWallpapers.isNotEmpty())
    assertTrue(CuratedCatalog.starterWallpapers.all { item ->
      item.id.isNotBlank() &&
        item.title.isNotBlank() &&
        (CuratedCatalog.resolveDrawableRes(item.drawableKey) != null ||
          item.imageUrl.startsWith("https://"))
    })
  }

  @Test
  fun categoriesAndThemeModes_roundTripSafely() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromRaw("UNKNOWN"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromRaw("DARK"))
    assertTrue(WallpaperCategory.uploadCategories.isNotEmpty())
  }
}
