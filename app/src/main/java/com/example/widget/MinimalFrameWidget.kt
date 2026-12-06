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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.data.catalog.CuratedCatalog

class MinimalFrameWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MinimalFrameWidget()
}

class MinimalFrameWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetBitmapHelper.ensureDefaultWidgetSnapshots(context)
        val bitmap = WidgetBitmapHelper.decodeDownsampledWidgetBitmap(
            context = context,
            sourceFile = WidgetBitmapHelper.getSlotFile(context, 0),
            distinctImageCount = 1,
            maxWidthDp = 220,
            maxHeightDp = 220,
            config = Bitmap.Config.RGB_565,
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val fallback = CuratedCatalog.starterWallpapers.first()
            val wallpaperId = prefs[WidgetKeys.KEY_WALLPAPER_ID] ?: fallback.id
            val title = prefs[WidgetKeys.KEY_TITLE] ?: fallback.title

            GlanceTheme {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(24.dp)
                        .background(ColorProvider(Color(0xFF0E1117)))
                        .clickable(actionStartActivity(createOpenWallpaperIntent(context, wallpaperId))),
                    contentAlignment = Alignment.BottomStart
                ) {
                    if (bitmap != null) {
                        Image(
                            provider = ImageProvider(bitmap),
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.fillMaxSize().cornerRadius(24.dp)
                        )
                    }
                    Column(
                        modifier = GlanceModifier.padding(10.dp)
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(ColorProvider(Color(0xAA0E1117)))
                                .clickable(actionRunCallback<NextWidgetWallpaperAction>())
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = title,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontWeight = FontWeight.Medium
                                )
                            )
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
            setTextViewText(android.R.id.text1, "Alpine Frame unavailable")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(120.dp, 120.dp),
            DpSize(220.dp, 220.dp),
        )
    }
}
