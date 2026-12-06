package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.example.data.local.LocalAppSettings
import com.example.data.model.WallpaperItem
import com.example.ui.components.WallpaperAsyncImage
import com.example.widget.FeaturedSpotlightWidget
import com.example.widget.FeaturedSpotlightWidgetReceiver
import com.example.widget.MinimalFrameWidget
import com.example.widget.MinimalFrameWidgetReceiver
import com.example.widget.WallpaperStripWidget
import com.example.widget.WallpaperStripWidgetReceiver
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetsScreen(
    allWallpapers: List<WallpaperItem>,
    settings: LocalAppSettings,
    onCycleWidgetsNext: () -> Unit,
    onUpdateAutoRotate: (enabled: Boolean, hours: Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val featured = remember(allWallpapers, settings.featuredWallpaperId) {
        allWallpapers.firstOrNull { it.id == settings.featuredWallpaperId }
            ?: allWallpapers.first()
    }
    val stripWallpapers = remember(allWallpapers, featured) {
        (listOf(featured) + allWallpapers.filter { it.id != featured.id }).take(3)
    }

    fun <T : GlanceAppWidgetReceiver> pinWidget(
        receiverClass: Class<T>,
        previewWidget: GlanceAppWidget,
        previewSize: DpSize,
        widgetName: String,
    ) {
        scope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ok = runCatching {
                    GlanceAppWidgetManager(context).requestPinGlanceAppWidget(
                        receiver = receiverClass,
                        preview = previewWidget,
                        previewState = previewSize
                    )
                }.getOrDefault(false)
                onShowMessage(
                    if (ok) "Follow the system prompt to place $widgetName on your Home Screen"
                    else "Long-press your Home Screen and choose Widgets -> Alpine to add $widgetName"
                )
            } else {
                onShowMessage("Long-press your Home Screen -> Widgets to add $widgetName")
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("widgets_screen")
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Home Widgets", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = "Personalize your Home Screen with live synced artwork",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onCycleWidgetsNext,
                    modifier = Modifier.testTag("cycle_widgets_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Next Drop")
                }
            }
        }

        // Personalized Auto-Rotate Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Personalized Auto-Rotate",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Refresh wallpaper & widgets in background",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.autoRotateEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateAutoRotate(enabled, settings.autoRotateHours)
                            },
                            modifier = Modifier.testTag("auto_rotate_switch")
                        )
                    }

                    Text(
                        text = "Rotation Interval",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1, 6, 12, 24, 72).forEach { hours ->
                            FilterChip(
                                selected = settings.autoRotateHours == hours,
                                onClick = {
                                    onUpdateAutoRotate(settings.autoRotateEnabled, hours)
                                },
                                label = { Text("${hours}h") }
                            )
                        }
                    }
                }
            }
        }

        // Widget 1: Featured Spotlight Widget
        item {
            WidgetShowcaseCard(
                title = "1. Alpine Spotlight (4×2)",
                description = "Displays your active featured wallpaper, artist credit, and a one-tap Next Drop button.",
                pinTestTag = "pin_spotlight_widget",
                onPinClick = {
                    pinWidget(
                        FeaturedSpotlightWidgetReceiver::class.java,
                        FeaturedSpotlightWidget(),
                        DpSize(260.dp, 130.dp),
                        "Alpine Spotlight"
                    )
                }
            ) {
                Surface(
                    color = Color(0xFF12151C),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WallpaperAsyncImage(
                            wallpaper = featured,
                            contentDescription = featured.title,
                            modifier = Modifier
                                .width(98.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = featured.category.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFE8A86B)
                            )
                            Text(
                                text = featured.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = featured.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFA7B0C0),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = Color(0xFF232936),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Next Drop",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Widget 2: Gallery Strip Widget
        item {
            WidgetShowcaseCard(
                title = "2. Gallery Strip (4×2)",
                description = "Three-panel horizon showcasing curated & trending wallpapers side by side.",
                pinTestTag = "pin_strip_widget",
                onPinClick = {
                    pinWidget(
                        WallpaperStripWidgetReceiver::class.java,
                        WallpaperStripWidget(),
                        DpSize(280.dp, 140.dp),
                        "Alpine Gallery Strip"
                    )
                }
            ) {
                Surface(
                    color = Color(0xFF141820),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(146.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Alpine Gallery",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            Surface(
                                color = Color(0xFF252B38),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Shuffle",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE8A86B),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            stripWallpapers.forEach { item ->
                                WallpaperAsyncImage(
                                    wallpaper = item,
                                    contentDescription = item.title,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Widget 3: Minimal Art Frame Widget
        item {
            WidgetShowcaseCard(
                title = "3. Minimal Art Frame (2×2)",
                description = "Edge-to-edge rounded artwork frame that turns your Home Screen into a miniature gallery.",
                pinTestTag = "pin_frame_widget",
                onPinClick = {
                    pinWidget(
                        MinimalFrameWidgetReceiver::class.java,
                        MinimalFrameWidget(),
                        DpSize(160.dp, 160.dp),
                        "Alpine Art Frame"
                    )
                }
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(24.dp))
                    ) {
                        WallpaperAsyncImage(
                            wallpaper = featured,
                            contentDescription = featured.title,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = Color(0xAA0E1117),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = featured.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetShowcaseCard(
    title: String,
    description: String,
    pinTestTag: String,
    onPinClick: () -> Unit,
    previewContent: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            previewContent()
            Button(
                onClick = onPinClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(pinTestTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pin to Home Screen")
            }
        }
    }
}
