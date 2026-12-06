package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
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
import androidx.compose.ui.graphics.Color
import com.example.data.catalog.CuratedCatalog

class FeaturedSpotlightWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FeaturedSpotlightWidget()
}

class FeaturedSpotlightWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetBitmapHelper.ensureDefaultWidgetSnapshots(context)
        val slotFile = WidgetBitmapHelper.getSlotFile(context, 0)
        val sharedBitmap = WidgetBitmapHelper.decodeDownsampledWidgetBitmap(
            context = context,
            sourceFile = slotFile,
            distinctImageCount = 1,
            maxWidthDp = 240,
            maxHeightDp = 200,
            config = Bitmap.Config.RGB_565,
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val fallback = CuratedCatalog.starterWallpapers.first()
            val wallpaperId = prefs[WidgetKeys.KEY_WALLPAPER_ID] ?: fallback.id
            val title = prefs[WidgetKeys.KEY_TITLE] ?: fallback.title
            val artist = prefs[WidgetKeys.KEY_ARTIST] ?: fallback.artist
            val category = prefs[WidgetKeys.KEY_CATEGORY] ?: fallback.category
            val size = LocalSize.current
            val isWide = size.width >= 220.dp

            GlanceTheme {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(22.dp)
                        .background(ColorProvider(Color(0xFF12151C)))
                        .clickable(actionStartActivity(createOpenWallpaperIntent(context, wallpaperId)))
                ) {
                    if (isWide) {
                        Row(
                            modifier = GlanceModifier.fillMaxSize().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sharedBitmap != null) {
                                Image(
                                    provider = ImageProvider(sharedBitmap),
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier
                                        .width(104.dp)
                                        .fillMaxHeight()
                                        .cornerRadius(16.dp)
                                )
                            }
                            Spacer(modifier = GlanceModifier.width(12.dp))
                            Column(
                                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = category.uppercase(),
                                    style = TextStyle(
                                        color = ColorProvider(Color(0xFFE6A15C)),
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = GlanceModifier.height(4.dp))
                                Text(
                                    text = title,
                                    maxLines = 2,
                                    style = TextStyle(
                                        color = ColorProvider(Color.White),
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = artist,
                                    maxLines = 1,
                                    style = TextStyle(color = ColorProvider(Color(0xFFA7B0C0)))
                                )
                                Spacer(modifier = GlanceModifier.height(8.dp))
                                Box(
                                    modifier = GlanceModifier
                                        .cornerRadius(12.dp)
                                        .background(ColorProvider(Color(0xFF232936)))
                                        .clickable(actionRunCallback<NextWidgetWallpaperAction>())
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Next Drop",
                                        style = TextStyle(
                                            color = ColorProvider(Color.White),
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = GlanceModifier.fillMaxSize().padding(10.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (sharedBitmap != null) {
                                Image(
                                    provider = ImageProvider(sharedBitmap),
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .defaultWeight()
                                        .cornerRadius(14.dp)
                                )
                            }
                            Spacer(modifier = GlanceModifier.height(6.dp))
                            Text(
                                text = title,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(Color.White),
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(10.dp)
                                    .background(ColorProvider(Color(0xFF232936)))
                                    .clickable(actionRunCallback<NextWidgetWallpaperAction>())
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Next",
                                    style = TextStyle(color = ColorProvider(Color(0xFFE6A15C)))
                                )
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
            setTextViewText(android.R.id.text1, "Alpine Spotlight unavailable")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(140.dp, 140.dp),
            DpSize(250.dp, 120.dp),
            DpSize(280.dp, 180.dp),
        )
    }
}
