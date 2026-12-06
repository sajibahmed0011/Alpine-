package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.data.catalog.CuratedCatalog

class WallpaperStripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WallpaperStripWidget()
}

class WallpaperStripWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetBitmapHelper.ensureDefaultWidgetSnapshots(context)
        val bitmaps = (0..2).map { idx ->
            WidgetBitmapHelper.decodeDownsampledWidgetBitmap(
                context = context,
                sourceFile = WidgetBitmapHelper.getSlotFile(context, idx),
                distinctImageCount = 3,
                maxWidthDp = 120,
                maxHeightDp = 140,
                config = Bitmap.Config.RGB_565,
            )
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val defaults = CuratedCatalog.starterWallpapers
            val ids = listOf(
                prefs[WidgetKeys.KEY_SLOT0_ID] ?: defaults[0].id,
                prefs[WidgetKeys.KEY_SLOT1_ID] ?: defaults[1].id,
                prefs[WidgetKeys.KEY_SLOT2_ID] ?: defaults[2].id,
            )
            val titles = listOf(
                prefs[WidgetKeys.KEY_SLOT0_TITLE] ?: defaults[0].title,
                prefs[WidgetKeys.KEY_SLOT1_TITLE] ?: defaults[1].title,
                prefs[WidgetKeys.KEY_SLOT2_TITLE] ?: defaults[2].title,
            )

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(22.dp)
                        .background(ColorProvider(Color(0xFF141820)))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Alpine Gallery",
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(ColorProvider(Color(0xFF252B38)))
                                .clickable(actionRunCallback<NextWidgetWallpaperAction>())
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Shuffle",
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFFE6A15C)),
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(8.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight()
                    ) {
                        for (i in 0..2) {
                            val bmp = bitmaps.getOrNull(i)
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .fillMaxHeight()
                                    .cornerRadius(14.dp)
                                    .background(ColorProvider(Color(0xFF1E2430)))
                                    .clickable(actionStartActivity(createOpenWallpaperIntent(context, ids[i])))
                            ) {
                                if (bmp != null) {
                                    Image(
                                        provider = ImageProvider(bmp),
                                        contentDescription = titles[i],
                                        contentScale = ContentScale.Crop,
                                        modifier = GlanceModifier.fillMaxSize().cornerRadius(14.dp)
                                    )
                                }
                            }
                            if (i < 2) {
                                Spacer(modifier = GlanceModifier.width(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Alpine Strip unavailable")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(250.dp, 130.dp),
            DpSize(320.dp, 180.dp),
        )
    }
}
