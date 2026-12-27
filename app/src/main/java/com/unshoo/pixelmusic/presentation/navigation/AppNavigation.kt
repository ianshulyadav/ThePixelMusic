package com.unshoo.pixelmusic.presentation.navigation

import com.unshoo.pixelmusic.presentation.screens.DelimiterConfigScreen
import com.unshoo.pixelmusic.presentation.screens.WordDelimiterConfigScreen
import com.unshoo.pixelmusic.presentation.screens.FilterKeywordsConfigScreen
import android.annotation.SuppressLint
import androidx.annotation.OptIn
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.unshoo.pixelmusic.ui.theme.ExpressiveSprings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.R
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.data.preferences.NavBarStyle
import com.unshoo.pixelmusic.data.preferences.LaunchTab
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.presentation.screens.AlbumDetailScreen
import com.unshoo.pixelmusic.presentation.screens.AccountsScreen
import com.unshoo.pixelmusic.presentation.screens.ArtistDetailScreen
import com.unshoo.pixelmusic.presentation.screens.ArtistSettingsScreen
import com.unshoo.pixelmusic.presentation.screens.DailyMixScreen
import com.unshoo.pixelmusic.presentation.screens.EditTransitionScreen
import com.unshoo.pixelmusic.presentation.screens.EasterEggScreen
import com.unshoo.pixelmusic.presentation.screens.LicensesScreen
import com.unshoo.pixelmusic.presentation.screens.ExperimentalSettingsScreen
import com.unshoo.pixelmusic.presentation.screens.HomeScreen
import com.unshoo.pixelmusic.presentation.screens.ExploreScreen
import com.unshoo.pixelmusic.presentation.screens.LibraryScreen
import com.unshoo.pixelmusic.presentation.screens.MashupScreen
import com.unshoo.pixelmusic.presentation.screens.NavBarCornerRadiusScreen
import com.unshoo.pixelmusic.presentation.screens.PaletteStyleSettingsScreen
import com.unshoo.pixelmusic.presentation.screens.BlurSettingsScreen
import com.unshoo.pixelmusic.presentation.screens.PlaylistDetailScreen
import com.unshoo.pixelmusic.presentation.screens.FeedPlaylistDetailScreen
import com.unshoo.pixelmusic.presentation.screens.RecentlyPlayedScreen
import com.unshoo.pixelmusic.presentation.screens.QuickPicksAllScreen
import com.unshoo.pixelmusic.presentation.screens.SmartMixScreen

import com.unshoo.pixelmusic.presentation.screens.AboutScreen
import com.unshoo.pixelmusic.presentation.screens.ArtistAlbumsAllScreen
import com.unshoo.pixelmusic.presentation.screens.ArtistSongsAllScreen
import com.unshoo.pixelmusic.presentation.screens.SearchScreen
import com.unshoo.pixelmusic.presentation.screens.StatsScreen
import com.unshoo.pixelmusic.presentation.screens.wrapped.WrappedScreen
import com.unshoo.pixelmusic.presentation.screens.wrapped.WrappedHubScreen
import com.unshoo.pixelmusic.presentation.screens.SettingsScreen
import com.unshoo.pixelmusic.presentation.screens.SettingsCategoryScreen
import com.unshoo.pixelmusic.presentation.screens.EqualizerScreen
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import kotlinx.coroutines.flow.first
import com.unshoo.pixelmusic.presentation.components.ScreenWrapper
import com.unshoo.pixelmusic.presentation.navigation.popBackStackSafely

@OptIn(UnstableApi::class)
@SuppressLint("UnrememberedGetBackStackEntry")
@Composable
fun AppNavigation(
    playerViewModel: PlayerViewModel,
    navController: NavHostController,
    paddingValues: PaddingValues,
    userPreferencesRepository: UserPreferencesRepository,
    onSearchBarActiveChange: (Boolean) -> Unit,
    onOpenSidebar: () -> Unit
) {
    var startDestination by remember { mutableStateOf<String?>(null) }
    val navBarStyle by playerViewModel.navBarStyle.collectAsStateWithLifecycle()
    val isFloatingPill = navBarStyle == NavBarStyle.FLOATING_PILL
    val performanceModeEnabled = com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current

    // In Performance Mode keep smooth, lightweight GPU-only fade + small slide tweens (no hard
    // cuts and no full-screen scale resampling or long oscillating springs).
    fun enterTransition(): EnterTransition = if (performanceModeEnabled) {
        slideInHorizontally(
            animationSpec = tween(durationMillis = 170, easing = EmphasizedDecelerateEasing),
            initialOffsetX = { (it * 0.05f).toInt() }
        ) + fadeIn(animationSpec = tween(durationMillis = 160, easing = EmphasizedDecelerateEasing))
    } else {
        com.unshoo.pixelmusic.presentation.navigation.enterTransition()
    }

    fun exitTransition(): ExitTransition = if (performanceModeEnabled) {
        slideOutHorizontally(
            animationSpec = tween(durationMillis = 140, easing = EmphasizedAccelerateEasing),
            targetOffsetX = { -(it * 0.04f).toInt() }
        ) + fadeOut(animationSpec = tween(durationMillis = 120, easing = EmphasizedAccelerateEasing))
    } else {
        com.unshoo.pixelmusic.presentation.navigation.exitTransition()
    }

    fun popEnterTransition(): EnterTransition = if (performanceModeEnabled) {
        slideInHorizontally(
            animationSpec = tween(durationMillis = 170, easing = EmphasizedDecelerateEasing),
            initialOffsetX = { -(it * 0.04f).toInt() }
        ) + fadeIn(animationSpec = tween(durationMillis = 160, easing = EmphasizedDecelerateEasing))
    } else {
        com.unshoo.pixelmusic.presentation.navigation.popEnterTransition()
    }

    fun popExitTransition(): ExitTransition = if (performanceModeEnabled) {
        slideOutHorizontally(
            animationSpec = tween(durationMillis = 140, easing = EmphasizedAccelerateEasing),
            targetOffsetX = { (it * 0.05f).toInt() }
        ) + fadeOut(animationSpec = tween(durationMillis = 120, easing = EmphasizedAccelerateEasing))
    } else {
        com.unshoo.pixelmusic.presentation.navigation.popExitTransition()
    }

    LaunchedEffect(Unit) {
        val launchRoute = launchTabToRoute(userPreferencesRepository.launchTabFlow.first())
        // Local Mode has no Explore tab; fall back to Home.
        startDestination = if (launchRoute == Screen.Explore.route &&
            userPreferencesRepository.localModeEnabledFlow.first()
        ) Screen.Home.route else launchRoute
    }

    startDestination?.let { initialRoute ->
        NavHost(
            navController = navController,
            startDestination = initialRoute
        ) {
            composable(
                Screen.Home.route,
                enterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = enterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                exitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = exitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popEnterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popEnterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popExitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popExitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    HomeScreen(
                        navController = navController, 
                        paddingValuesParent = paddingValues, 
                        playerViewModel = playerViewModel,
                        onOpenSidebar = onOpenSidebar
                    )
                }
            }
            composable(
                Screen.Explore.route,
                enterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = enterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                exitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = exitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popEnterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popEnterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popExitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popExitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ExploreScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        paddingValuesParent = paddingValues
                    )
                }
            }
            composable(
                Screen.Search.route,
                enterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = enterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                exitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = exitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popEnterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popEnterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popExitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popExitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    SearchScreen(
                        paddingValues = paddingValues,
                        playerViewModel = playerViewModel,
                        navController = navController,
                        onSearchBarActiveChange = onSearchBarActiveChange
                    )
                }
            }
            composable(
                Screen.Library.route,
                enterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = enterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                exitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = exitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popEnterTransition = {
                    mainRootEnterTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popEnterTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
                popExitTransition = {
                    mainRootExitTransition(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        fallback = popExitTransition(),
                        isFloatingPill = isFloatingPill,
                        performanceModeEnabled = performanceModeEnabled
                    )
                },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    LibraryScreen(navController = navController, playerViewModel = playerViewModel)
                }
            }
            composable(
                Screen.Settings.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    SettingsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        onNavigationIconClick = {
                            navController.popBackStackSafely()
                        }
                    )
                }
            }
            composable(
                Screen.Accounts.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AccountsScreen(
                        onBackClick = { navController.popBackStackSafely() },
                        onOpenYoutubeAuth = {
                            navController.navigateSafely(Screen.YoutubeAuth.route)
                        },
                        onOpenListenBrainzSettings = {
                            navController.navigateSafely(Screen.SettingsCategory.createRoute("listenbrainz"))
                        }
                    )
                }
            }
            composable(
                route = Screen.SettingsCategory.route,
                arguments = listOf(
                    navArgument("categoryId") { type = NavType.StringType },
                    navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    val categoryId = backStackEntry.arguments?.getString("categoryId")
                    if (categoryId != null) {
                        androidx.compose.runtime.key(categoryId) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                com.unshoo.pixelmusic.presentation.screens.LocalSettingsHighlight provides
                                    backStackEntry.arguments?.getString("highlight")
                            ) {
                                SettingsCategoryScreen(
                                    categoryId = categoryId,
                                    navController = navController,
                                    playerViewModel = playerViewModel,
                                    onBackClick = { navController.popBackStackSafely() }
                                )
                            }
                        }
                    }
                }
            }
            composable(
                Screen.PaletteStyle.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    PaletteStyleSettingsScreen(
                        playerViewModel = playerViewModel,
                        onBackClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.CustomizeHome.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.CustomizeHomeScreen(
                        onBackClick = { navController.popBackStackSafely() },
                        onRegenerateDailyMix = { playerViewModel.forceUpdateDailyMix() }
                    )
                }
            }
            composable(
                Screen.WidgetStudio.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.WidgetStudioScreen(
                        playerViewModel = playerViewModel,
                        onBackClick = { navController.popBackStackSafely() },
                        onAddWidgetClick = {
                            navController.navigateSafely(Screen.WidgetEditor.createRoute())
                        },
                        onEditWidgetClick = { id ->
                            navController.navigateSafely(Screen.WidgetEditor.createRoute(id))
                        }
                    )
                }
            }
            composable(
                route = Screen.WidgetEditor.route,
                arguments = listOf(
                    navArgument("widgetId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.WidgetEditorScreen(
                        widgetId = backStackEntry.arguments?.getString("widgetId"),
                        playerViewModel = playerViewModel,
                        onBackClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.BlurSettings.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    BlurSettingsScreen(
                        playerViewModel = playerViewModel,
                        onBackClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.Experimental.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ExperimentalSettingsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.DailyMixScreen.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    DailyMixScreen(
                        playerViewModel = playerViewModel,
                        navController = navController
                    )
                }
            }
            composable(
                Screen.SmartMix.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    SmartMixScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                Screen.RecentlyPlayed.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    RecentlyPlayedScreen(
                        playerViewModel = playerViewModel,
                        navController = navController
                    )
                }
            }
            composable(
                Screen.QuickPicksAll.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    QuickPicksAllScreen(
                        playerViewModel = playerViewModel,
                        navController = navController
                    )
                }
            }
            composable(
                Screen.Stats.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    StatsScreen(
                        navController = navController
                    )
                }
            }
            composable(
                Screen.ListeningInsights.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.ListeningInsightsScreen(
                        navController = navController
                    )
                }
            }
            composable(
                route = Screen.MostListened.route,
                arguments = listOf(
                    navArgument("kind") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("range") { type = NavType.StringType; defaultValue = "WEEK" }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val kind = backStackEntry.arguments?.getInt("kind") ?: 0
                val range = backStackEntry.arguments?.getString("range")
                    ?.let { name -> com.unshoo.pixelmusic.data.stats.StatsTimeRange.entries.firstOrNull { it.name == name } }
                    ?: com.unshoo.pixelmusic.data.stats.StatsTimeRange.WEEK
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.MostListenedScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        initialKind = kind,
                        range = range
                    )
                }
            }
            composable(
                route = Screen.ListenedCollection.route,
                arguments = listOf(
                    navArgument("artist") { type = NavType.BoolType; defaultValue = false },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("subtitle") { type = NavType.StringType; defaultValue = "" },
                    navArgument("image") { type = NavType.StringType; defaultValue = "" },
                    navArgument("avatar") { type = NavType.StringType; defaultValue = "" },
                    navArgument("ids") { type = NavType.StringType; defaultValue = "" }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val args = backStackEntry.arguments
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.ListenedCollectionScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        isArtist = args?.getBoolean("artist") ?: false,
                        title = args?.getString("title").orEmpty(),
                        subtitle = args?.getString("subtitle")?.takeIf { it.isNotBlank() },
                        image = args?.getString("image")?.takeIf { it.isNotBlank() },
                        avatar = args?.getString("avatar")?.takeIf { it.isNotBlank() },
                        songIds = args?.getString("ids").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    )
                }
            }
            composable(
                Screen.WrappedHub.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WrappedHubScreen(navController = navController)
                }
            }
            composable(
                Screen.Wrapped.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    // Reuse the PixelWrapped page's data when the story is opened from it.
                    val hubEntry = remember(it) {
                        runCatching { navController.getBackStackEntry(Screen.WrappedHub.route) }.getOrNull()
                    }
                    WrappedScreen(
                        navController = navController,
                        playerViewModel = playerViewModel,
                        viewModel = if (hubEntry != null) hiltViewModel(hubEntry) else hiltViewModel(),
                    )
                }
            }
            composable(
                route = Screen.PlaylistDetail.route,
                arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getString("playlistId")
                val playlistViewModel: PlaylistViewModel = hiltViewModel()
                if (playlistId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        PlaylistDetailScreen(
                            playlistId = playlistId,
                            playerViewModel = playerViewModel,
                            playlistViewModel = playlistViewModel,
                            onBackClick = { navController.popBackStackSafely() },
                            onDeletePlayListClick = { navController.popBackStackSafely() },
                            navController = navController
                        )
                    }
                }
            }

            composable(
                route = Screen.FeedPlaylistDetail.route,
                arguments = listOf(
                    navArgument("playlistId") { type = NavType.StringType },
                    navArgument("browseId") {
                        type = NavType.StringType
                        nullable = true
                    },
                    navArgument("browseParams") {
                        type = NavType.StringType
                        nullable = true
                    }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val encodedId = backStackEntry.arguments?.getString("playlistId")
                val playlistId = encodedId?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                if (playlistId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        FeedPlaylistDetailScreen(
                            playlistId = playlistId,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }

            composable(
                route = Screen.PodcastHome.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.podcast.PodcastHomeScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }

            composable(
                route = Screen.PodcastSearch.route,
                arguments = listOf(navArgument("query") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.podcast.PodcastSearchScreen(
                        initialQuery = backStackEntry.arguments?.getString("query"),
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }

            composable(
                route = Screen.PodcastCategory.route,
                arguments = listOf(navArgument("title") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val title = backStackEntry.arguments?.getString("title")
                if (title != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        com.unshoo.pixelmusic.presentation.screens.podcast.PodcastCategoryScreen(
                            title = title,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }

            composable(
                route = Screen.PodcastShow.route,
                arguments = listOf(navArgument("browseId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val browseId = backStackEntry.arguments?.getString("browseId")
                if (browseId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        com.unshoo.pixelmusic.presentation.screens.podcast.PodcastShowScreen(
                            browseId = browseId,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }

            composable(
                Screen.DJSpace.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    MashupScreen()
                }
            }

            composable(
                route = Screen.AlbumDetail.route,
                arguments = listOf(
                    navArgument("albumId") { type = NavType.StringType },
                    navArgument("editions") { type = NavType.StringType; defaultValue = "" }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val albumId = backStackEntry.arguments?.getString("albumId")
                if (albumId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        AlbumDetailScreen(
                            albumId = albumId,
                            editions = backStackEntry.arguments?.getString("editions").orEmpty(),
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }
            composable(
                route = Screen.ArtistDetail.route,
                arguments = listOf(navArgument("artistId") { type = NavType.StringType }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString("artistId")
                if (artistId != null) {
                    ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                        ArtistDetailScreen(
                            artistId = artistId,
                            navController = navController,
                            playerViewModel = playerViewModel
                        )
                    }
                }
            }
            composable(
                route = Screen.ArtistAlbumsAll.route,
                arguments = listOf(
                    navArgument("artistId") { type = NavType.StringType },
                    navArgument("type") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString("artistId") ?: return@composable
                val albumType = backStackEntry.arguments?.getString("type") ?: "albums"
                val artistEntry = remember(backStackEntry) {
                    runCatching { navController.getBackStackEntry(Screen.ArtistDetail.createRoute(artistId)) }.getOrNull()
                }
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ArtistAlbumsAllScreen(
                        viewModel = hiltViewModel(artistEntry ?: backStackEntry),
                        type = albumType,
                        navController = navController
                    )
                }
            }
            composable(
                route = Screen.ArtistSongsAll.route,
                arguments = listOf(
                    navArgument("artistId") { type = NavType.StringType }
                ),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString("artistId") ?: return@composable
                val artistEntry = remember(backStackEntry) {
                    runCatching { navController.getBackStackEntry(Screen.ArtistDetail.createRoute(artistId)) }.getOrNull()
                }
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ArtistSongsAllScreen(
                        viewModel = hiltViewModel(artistEntry ?: backStackEntry),
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                "nav_bar_corner_radius",
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    NavBarCornerRadiusScreen(navController)
                }
            }
            composable(
                route = Screen.EditTransition.route,
                arguments = listOf(navArgument("playlistId") {
                    type = NavType.StringType
                    nullable = true
                }),
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EditTransitionScreen(navController = navController)
                }
            }
            composable(
                Screen.About.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    AboutScreen(
                        navController = navController,
                        viewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.Licenses.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    LicensesScreen(
                        onNavigationIconClick = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.EasterEgg.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EasterEggScreen(
                        viewModel = playerViewModel,
                        onNavigationIconClick = { navController.popBackStackSafely() },
                    )
                }
            }
            composable(
                Screen.ArtistSettings.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    ArtistSettingsScreen(navController = navController)
                }
            }
            composable(
                Screen.DelimiterConfig.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    DelimiterConfigScreen(navController = navController)
                }
            }
            composable(
                Screen.WordDelimiterConfig.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    WordDelimiterConfigScreen(navController = navController)
                }
            }
            composable(
                Screen.FilterKeywordsConfig.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    FilterKeywordsConfigScreen(navController = navController)
                }
            }
            composable(
                Screen.Equalizer.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    EqualizerScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }
            composable(
                Screen.DeviceCapabilities.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.DeviceCapabilitiesScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }

            composable(
                Screen.YoutubeAuth.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.youtube.AuthScreen(
                        onBack = { navController.popBackStackSafely() }
                    )
                }
            }

            // ── Lossless sources: provider sign-in screens (ArchiveTune port) ──
            composable(
                Screen.TidalLogin.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.lossless.TidalLoginScreen(
                        onBack = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.DeezerLogin.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.lossless.DeezerLoginScreen(
                        onBack = { navController.popBackStackSafely() }
                    )
                }
            }
            composable(
                Screen.QobuzLogin.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.lossless.QobuzLoginScreen(
                        onBack = { navController.popBackStackSafely() }
                    )
                }
            }

            composable(
                Screen.CloudDownloads.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.CloudDownloadsScreen(
                        navController = navController,
                        playerViewModel = playerViewModel
                    )
                }
            }

            composable(
                Screen.SmartStorage.route,
                enterTransition = { enterTransition() },
                exitTransition = { exitTransition() },
                popEnterTransition = { popEnterTransition() },
                popExitTransition = { popExitTransition() },
            ) {
                ScreenWrapper(navController = navController, playerViewModel = playerViewModel) {
                    com.unshoo.pixelmusic.presentation.screens.storage.SmartStorageScreen(
                        navController = navController
                    )
                }
            }
        }
    }
}

private fun launchTabToRoute(tab: String): String = when (tab) {
    LaunchTab.EXPLORE -> Screen.Explore.route
    LaunchTab.SEARCH -> Screen.Search.route
    LaunchTab.LIBRARY -> Screen.Library.route
    else -> Screen.Home.route
}

private enum class MainRootDirection {
    FORWARD,
    BACKWARD
}

private fun mainRootDirection(
    fromRoute: String?,
    toRoute: String?,
    isFloatingPill: Boolean = false
): MainRootDirection? {
    val fromIndex = mainRootRouteIndex(fromRoute, isFloatingPill) ?: return null
    val toIndex = mainRootRouteIndex(toRoute, isFloatingPill) ?: return null
    if (fromIndex == toIndex) return null
    return if (toIndex > fromIndex) MainRootDirection.FORWARD else MainRootDirection.BACKWARD
}

private val RootEnterForwardTween = tween<IntOffset>(durationMillis = 280, easing = EmphasizedDecelerateEasing)
private val RootExitForwardTween = tween<IntOffset>(durationMillis = 180, easing = EmphasizedAccelerateEasing)
private val RootScaleEnterTween = tween<Float>(durationMillis = 280, easing = EmphasizedDecelerateEasing)
private val RootScaleExitTween = tween<Float>(durationMillis = 180, easing = EmphasizedAccelerateEasing)
private val RootFadeEnterTween = tween<Float>(durationMillis = 220, easing = EmphasizedDecelerateEasing)
private val RootFadeExitTween = tween<Float>(durationMillis = 140, easing = EmphasizedAccelerateEasing)

private val RootForwardEnter: EnterTransition =
    slideInHorizontally(animationSpec = RootEnterForwardTween, initialOffsetX = { (it * 0.06f).toInt() }) +
        scaleIn(animationSpec = RootScaleEnterTween, initialScale = 0.965f, transformOrigin = TransformOrigin.Center) +
        fadeIn(animationSpec = RootFadeEnterTween)

private val RootBackwardEnter: EnterTransition =
    slideInHorizontally(animationSpec = RootEnterForwardTween, initialOffsetX = { -(it * 0.06f).toInt() }) +
        scaleIn(animationSpec = RootScaleEnterTween, initialScale = 0.965f, transformOrigin = TransformOrigin.Center) +
        fadeIn(animationSpec = RootFadeEnterTween)

private val RootForwardExit: ExitTransition =
    slideOutHorizontally(animationSpec = RootExitForwardTween, targetOffsetX = { -(it * 0.06f).toInt() }) +
        scaleOut(animationSpec = RootScaleExitTween, targetScale = 0.965f, transformOrigin = TransformOrigin.Center) +
        fadeOut(animationSpec = RootFadeExitTween)

private val RootBackwardExit: ExitTransition =
    slideOutHorizontally(animationSpec = RootExitForwardTween, targetOffsetX = { (it * 0.06f).toInt() }) +
        scaleOut(animationSpec = RootScaleExitTween, targetScale = 0.965f, transformOrigin = TransformOrigin.Center) +
        fadeOut(animationSpec = RootFadeExitTween)

private fun mainRootEnterTransition(
    fromRoute: String?,
    toRoute: String?,
    fallback: EnterTransition,
    isFloatingPill: Boolean = false,
    performanceModeEnabled: Boolean = false
): EnterTransition {
    if (performanceModeEnabled) {
        return when (mainRootDirection(fromRoute, toRoute, isFloatingPill)) {
            MainRootDirection.FORWARD -> slideInHorizontally(
                animationSpec = tween(durationMillis = 160, easing = EmphasizedDecelerateEasing),
                initialOffsetX = { (it * 0.05f).toInt() }
            ) + fadeIn(animationSpec = tween(durationMillis = 150, easing = EmphasizedDecelerateEasing))
            MainRootDirection.BACKWARD -> slideInHorizontally(
                animationSpec = tween(durationMillis = 160, easing = EmphasizedDecelerateEasing),
                initialOffsetX = { -(it * 0.05f).toInt() }
            ) + fadeIn(animationSpec = tween(durationMillis = 150, easing = EmphasizedDecelerateEasing))
            null -> fallback
        }
    }
    return when (mainRootDirection(fromRoute, toRoute, isFloatingPill)) {
        MainRootDirection.FORWARD -> RootForwardEnter
        MainRootDirection.BACKWARD -> RootBackwardEnter
        null -> fallback
    }
}

private fun mainRootExitTransition(
    fromRoute: String?,
    toRoute: String?,
    fallback: ExitTransition,
    isFloatingPill: Boolean = false,
    performanceModeEnabled: Boolean = false
): ExitTransition {
    if (performanceModeEnabled) {
        return when (mainRootDirection(fromRoute, toRoute, isFloatingPill)) {
            MainRootDirection.FORWARD -> slideOutHorizontally(
                animationSpec = tween(durationMillis = 130, easing = EmphasizedAccelerateEasing),
                targetOffsetX = { -(it * 0.04f).toInt() }
            ) + fadeOut(animationSpec = tween(durationMillis = 110, easing = EmphasizedAccelerateEasing))
            MainRootDirection.BACKWARD -> slideOutHorizontally(
                animationSpec = tween(durationMillis = 130, easing = EmphasizedAccelerateEasing),
                targetOffsetX = { (it * 0.04f).toInt() }
            ) + fadeOut(animationSpec = tween(durationMillis = 110, easing = EmphasizedAccelerateEasing))
            null -> fallback
        }
    }
    return when (mainRootDirection(fromRoute, toRoute, isFloatingPill)) {
        MainRootDirection.FORWARD -> RootForwardExit
        MainRootDirection.BACKWARD -> RootBackwardExit
        null -> fallback
    }
}


