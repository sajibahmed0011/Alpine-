package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.cache.OfflineCacheManager
import com.example.data.catalog.CuratedCatalog
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import java.io.File

@Composable
fun WallpaperAsyncImage(
    wallpaper: WallpaperItem,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val offlineFile: File? = remember(wallpaper.id) {
        OfflineCacheManager(context).getOfflineFile(wallpaper.id)
    }
    val drawableRes = remember(wallpaper.drawableKey) {
        CuratedCatalog.resolveDrawableRes(wallpaper.drawableKey)
    }
    val fallbackTint = remember(wallpaper.paletteHex) {
        runCatching { Color(android.graphics.Color.parseColor(wallpaper.paletteHex)) }
            .getOrDefault(Color(0xFF1F2430))
    }

    Box(modifier = modifier.background(fallbackTint)) {
        when {
            offlineFile != null -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(offlineFile)
                        .crossfade(true)
                        .build(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            drawableRes != null -> {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(wallpaper.imageUrl)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .crossfade(true)
                        .build(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun WallpaperMasonryCard(
    wallpaper: WallpaperItem,
    isFavorite: Boolean,
    isOfflineCached: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ratio = wallpaper.aspectRatio.toFloat().coerceIn(0.52f, 0.88f)
    val heartScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.15f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "heartScale"
    )
    val heartTint by animateColorAsState(
        targetValue = if (isFavorite) Color(0xFFFF5C77) else Color.White,
        label = "heartTint"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("wallpaper_card_${wallpaper.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
        ) {
            WallpaperAsyncImage(
                wallpaper = wallpaper,
                contentDescription = wallpaper.title,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x33000000),
                                Color.Transparent,
                                Color(0x99080A0E),
                                Color(0xE6080A0E),
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = Color(0x990E1117),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = if (wallpaper.trending) "TRENDING" else "4K",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (wallpaper.trending) Color(0xFFE8A86B) else Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (isOfflineCached) {
                        Surface(
                            color = Color(0xAA0C2B22),
                            shape = CircleShape,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = "Cached offline",
                                tint = Color(0xFF67D4B6),
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("favorite_toggle_${wallpaper.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x880E1117)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove from favorites" else "Save to favorites",
                            tint = heartTint,
                            modifier = Modifier
                                .size(19.dp)
                                .scale(heartScale)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Text(
                    text = wallpaper.category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE8A86B),
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = wallpaper.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = wallpaper.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD0D5E0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PublishWallpaperSheet(
    onDismiss: () -> Unit,
    onPublish: (
        title: String,
        artist: String,
        category: WallpaperCategory,
        imageUrl: String,
        isPublic: Boolean,
        trending: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var imageUrl by remember {
        mutableStateOf("https://images.unsplash.com/photo-1579546929518-9e396f3cc809?auto=format&fit=crop&w=1440&q=90")
    }
    var selectedCategory by remember { mutableStateOf(WallpaperCategory.ABSTRACT) }
    var isPublic by remember { mutableStateOf(true) }
    var isTrending by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val presets = remember {
        listOf(
            "Prism Mesh" to "https://images.unsplash.com/photo-1579546929518-9e396f3cc809?auto=format&fit=crop&w=1440&q=90",
            "Alpine Peak" to "https://images.unsplash.com/photo-1519681393784-d120267933ba?auto=format&fit=crop&w=1440&q=90",
            "Neon Arch" to "https://images.unsplash.com/photo-1550684848-fac1c5b4e853?auto=format&fit=crop&w=1440&q=90",
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Publish Cloud Wallpaper",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            Text(
                text = "Sync a new dynamic wallpaper entry to Firestore cloud catalog and trigger trending alerts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80); validationError = null },
                label = { Text("Wallpaper Title") },
                placeholder = { Text("e.g. Velvet Twilight") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_title_input")
            )

            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it.take(80); validationError = null },
                label = { Text("Artist / Creator") },
                placeholder = { Text("e.g. Studio Alpine") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_artist_input")
            )

            OutlinedTextField(
                value = imageUrl,
                onValueChange = { imageUrl = it.take(1000); validationError = null },
                label = { Text("Cloud Image HTTPS URL") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_url_input")
            )

            Text(
                text = "Quick High-Res Presets",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (label, url) ->
                    OutlinedButton(
                        onClick = {
                            imageUrl = url
                            if (title.isBlank()) title = label
                            if (artist.isBlank()) artist = "Cloud Studio"
                        }
                    ) {
                        Text(label)
                    }
                }
            }

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WallpaperCategory.uploadCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Public Cloud Catalog", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Visible in dynamic cloud updates for all users",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = isPublic, onCheckedChange = { isPublic = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mark as Trending Drop", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Triggers rich trending upload notification",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = isTrending, onCheckedChange = { isTrending = it })
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanArtist = artist.trim()
                    val cleanUrl = imageUrl.trim()
                    when {
                        cleanTitle.isEmpty() -> validationError = "Please enter a title."
                        cleanArtist.isEmpty() -> validationError = "Please enter an artist name."
                        !cleanUrl.startsWith("https://") -> validationError = "URL must start with https://"
                        else -> onPublish(cleanTitle, cleanArtist, selectedCategory, cleanUrl, isPublic, isTrending)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("publish_submit_button")
            ) {
                Text("Publish to Cloud", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
