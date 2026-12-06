package com.example.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.cache.OfflineCacheManager
import com.example.data.local.LocalPreferencesManager
import com.example.data.repository.WallpaperRepository
import com.example.data.wallpaper.WallpaperApplier
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOut
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WallpaperDetailScreen
import com.example.ui.screens.WidgetsScreen
import com.example.ui.theme.LuminaTheme
import com.example.ui.viewmodel.GalleryViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object ExploreRoute

@Serializable
object FavoritesRoute

@Serializable
object WidgetsRoute

@Serializable
object SettingsRoute

@Serializable
data class WallpaperDetailRoute(val wallpaperId: String)

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@Composable
fun LuminaApp(
    deepLinkWallpaperId: String?,
    onDeepLinkConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val localPrefs = remember(context) { LocalPreferencesManager(context) }
    val localSettings by localPrefs.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.LocalAppSettings()
    )

    LuminaTheme(themeMode = localSettings.themeMode) {
        var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
        androidx.compose.runtime.DisposableEffect(Unit) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }

        // Silent background check for returning users without blocking startup
        LaunchedEffect(Unit) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }

        val user = currentUser
        val sessionKey = user?.uid ?: "guest"
        androidx.compose.runtime.key(sessionKey) {
            AuthenticatedLuminaShell(
                sessionKey = sessionKey,
                currentUserId = user?.uid,
                userDisplayName = user?.displayName ?: "Alpine Guest",
                userEmail = user?.email ?: "",
                deepLinkWallpaperId = deepLinkWallpaperId,
                onDeepLinkConsumed = onDeepLinkConsumed,
            )
        }
    }
}

@Composable
private fun AuthenticatedLuminaShell(
    sessionKey: String,
    currentUserId: String?,
    userDisplayName: String,
    userEmail: String,
    deepLinkWallpaperId: String?,
    onDeepLinkConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GalleryViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GalleryViewModel(
                    repository = WallpaperRepository(db),
                    offlineCache = OfflineCacheManager(app),
                    localPrefs = LocalPreferencesManager(app),
                    applier = WallpaperApplier(app),
                    appContext = app,
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val allWallpapers by viewModel.allWallpapers.collectAsStateWithLifecycle()
    val filteredWallpapers by viewModel.filteredWallpapers.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val cachedIds by viewModel.cachedIds.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val localSettings by viewModel.localSettings.collectAsStateWithLifecycle()
    val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
    val isApplying by viewModel.isApplying.collectAsStateWithLifecycle()
    val isCachingId by viewModel.isCachingId.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isDetailScreen = currentDestination?.hasRoute<WallpaperDetailRoute>() == true

    LaunchedEffect(deepLinkWallpaperId) {
        if (!deepLinkWallpaperId.isNullOrBlank()) {
            navController.navigate(WallpaperDetailRoute(deepLinkWallpaperId))
            onDeepLinkConsumed()
        }
    }

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = ExploreRoute,
                labelRes = R.string.nav_explore,
                selectedIcon = Icons.Filled.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                testTag = "nav_tab_explore",
            ),
            TopLevelDestination(
                route = FavoritesRoute,
                labelRes = R.string.nav_favorites,
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                testTag = "nav_tab_favorites",
            ),
            TopLevelDestination(
                route = WidgetsRoute,
                labelRes = R.string.nav_widgets,
                selectedIcon = Icons.Filled.Widgets,
                unselectedIcon = Icons.Outlined.Widgets,
                testTag = "nav_tab_widgets",
            ),
            TopLevelDestination(
                route = SettingsRoute,
                labelRes = R.string.nav_studio,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings",
            ),
        )
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !isDetailScreen

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isDetailScreen && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ExploreRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<ExploreRoute> {
                        ExploreScreen(
                            wallpapers = filteredWallpapers,
                            selectedCategory = selectedCategory,
                            searchQuery = searchQuery,
                            favoriteIds = favoriteIds,
                            cachedIds = cachedIds,
                            themeMode = localSettings.themeMode,
                            isSignedIn = !currentUserId.isNullOrBlank(),
                            cloudSyncError = cloudSyncError,
                            onSelectCategory = viewModel::selectCategory,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onOpenWallpaper = { item ->
                                navController.navigate(WallpaperDetailRoute(item.id))
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onCycleThemeMode = viewModel::setThemeMode,
                            onPublishCloudWallpaper = viewModel::publishCloudWallpaper,
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<FavoritesRoute> {
                        FavoritesScreen(
                            favoritesState = favoritesState,
                            allWallpapers = allWallpapers,
                            cachedIds = cachedIds,
                            onOpenWallpaper = { item ->
                                navController.navigate(WallpaperDetailRoute(item.id))
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onCacheAllOffline = viewModel::cacheAllFavoritesOffline,
                            onExploreClick = { navigateTopLevel(ExploreRoute) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<WidgetsRoute> {
                        WidgetsScreen(
                            allWallpapers = allWallpapers,
                            settings = localSettings,
                            onCycleWidgetsNext = viewModel::syncWidgetsNext,
                            onUpdateAutoRotate = viewModel::setAutoRotate,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            isSignedIn = !currentUserId.isNullOrBlank(),
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            settings = localSettings,
                            cacheSizeLabel = viewModel.formatCacheSize(cacheSizeBytes),
                            offlineCount = cachedIds.size,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleAutoCacheFavorites = viewModel::setAutoCacheFavorites,
                            onClearCache = viewModel::clearAllCaches,
                            onToggleTrendingAlerts = viewModel::setTrendingAlerts,
                            onTestTrendingAlert = viewModel::sendTrendingAlertPreview,
                            onSignOut = { signOut(credentialManager, scope) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable<WallpaperDetailRoute> { backStackEntry ->
                        val detailRoute = backStackEntry.toRoute<WallpaperDetailRoute>()
                        val wallpaper = viewModel.findWallpaperById(detailRoute.wallpaperId)
                        if (wallpaper != null) {
                            WallpaperDetailScreen(
                                wallpaper = wallpaper,
                                currentUserId = currentUserId,
                                isFavorite = favoriteIds.contains(wallpaper.id),
                                isOfflineCached = cachedIds.contains(wallpaper.id),
                                isCaching = isCachingId == wallpaper.id,
                                isApplying = isApplying,
                                onBack = { navController.popBackStack() },
                                onToggleFavorite = { viewModel.toggleFavorite(wallpaper) },
                                onToggleOfflineCache = {
                                    if (cachedIds.contains(wallpaper.id)) {
                                        viewModel.removeOfflineCache(wallpaper)
                                    } else {
                                        viewModel.cacheWallpaperOffline(wallpaper)
                                    }
                                },
                                onPinToWidgets = { viewModel.pinWallpaperToWidgets(wallpaper) },
                                onApplyWallpaper = { target ->
                                    viewModel.applyWallpaper(wallpaper, target)
                                },
                                onDeleteWallpaper = {
                                    viewModel.deleteMyWallpaper(wallpaper)
                                }
                            )
                        } else {
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .padding(24.dp),
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Wallpaper not found",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(8.dp))
                                androidx.compose.material3.Button(onClick = { navController.popBackStack() }) {
                                    Text("Back to Explore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
