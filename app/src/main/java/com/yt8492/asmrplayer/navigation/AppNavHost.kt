package com.yt8492.asmrplayer.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yt8492.asmrplayer.di.appContainer
import com.yt8492.asmrplayer.playback.model.PlaybackQueue
import com.yt8492.asmrplayer.playback.model.PlaybackRequest
import com.yt8492.asmrplayer.ui.common.MiniPlaybackController
import com.yt8492.asmrplayer.ui.common.PlaybackConnectionProvider
import com.yt8492.asmrplayer.ui.fileexplorer.FileExplorerRoute
import com.yt8492.asmrplayer.ui.player.PlayerRoute
import com.yt8492.asmrplayer.ui.playlist.PlaylistDetailRoute
import com.yt8492.asmrplayer.ui.playlist.PlaylistListRoute
import com.yt8492.asmrplayer.ui.settings.SettingsRoute

private const val ScreenFadeDurationMillis = 120

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    playbackDestination: PlaybackRequest? = null,
) {
    val context = LocalContext.current
    val settings = remember { context.appContainer().librarySettings }
    var setupComplete by remember { mutableStateOf(settings.isSetupComplete) }
    if (!setupComplete) {
        SettingsRoute(
            isInitialSetup = true,
            onCompleteSetup = {
                settings.completeSetup()
                setupComplete = true
            },
        )
        return
    }

    PlaybackConnectionProvider {
        LaunchedEffect(playbackDestination?.requestId) {
            val destination = playbackDestination ?: return@LaunchedEffect
            navController.openCurrentPlayer(destination)
        }

        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        var fileExplorerResetRequestKey by remember { mutableIntStateOf(0) }
        var playlistListResetRequestKey by remember { mutableIntStateOf(0) }
        val shouldShowMiniPlaybackController = currentRoute?.startsWith("player/") != true
        val bottomBar: @Composable () -> Unit = {
            Column {
                if (shouldShowMiniPlaybackController) {
                    MiniPlaybackController(
                        onOpenPlayer = navController::openCurrentPlayer,
                    )
                }
                MainNavigationBar(
                    currentRoute = currentRoute,
                    onNavigateToPlaylists = {
                        if (currentRoute == "playlist_list") {
                            playlistListResetRequestKey += 1
                        } else {
                            navController.navigate("playlist_list") {
                                launchSingleTop = true
                                popUpTo("file_explorer")
                            }
                        }
                    },
                    onNavigateToFiles = {
                        if (currentRoute == "file_explorer") {
                            fileExplorerResetRequestKey += 1
                        } else {
                            navController.navigate("file_explorer") {
                                launchSingleTop = true
                                popUpTo("file_explorer")
                            }
                        }
                    },
                )
            }
        }

        NavHost(
            navController = navController,
            startDestination = "file_explorer",
            modifier = modifier.background(MaterialTheme.colorScheme.scrim),
            enterTransition = {
                fadeIn(animationSpec = tween(durationMillis = ScreenFadeDurationMillis))
            },
            exitTransition = {
                fadeOut(animationSpec = tween(durationMillis = ScreenFadeDurationMillis))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(durationMillis = ScreenFadeDurationMillis))
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(durationMillis = ScreenFadeDurationMillis))
            },
        ) {
            composable("settings") {
                SettingsRoute(
                    onBack = { navController.popBackStack() },
                    bottomBar = bottomBar,
                )
            }
            composable("playlist_list") {
                PlaylistListRoute(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = bottomBar,
                    resetRequestKey = playlistListResetRequestKey,
                    onPlaylistClick = { playlist ->
                        val name = Uri.encode(playlist.name)
                        navController.navigate("playlist_detail/${playlist.id}?name=$name")
                    },
                )
            }
            composable("file_explorer") {
                FileExplorerRoute(
                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = bottomBar,
                    resetRequestKey = fileExplorerResetRequestKey,
                    onTrackClick = { directoryPath, directoryTitle, tracks, index ->
                        val trackId = tracks.getOrNull(index)?.id ?: return@FileExplorerRoute
                        navController.navigateToPlaybackRequest(PlaybackRequest(PlaybackQueue.Folder(directoryPath, directoryTitle), trackId))
                    },
                )
            }
            composable(
                route = "playlist_detail/{playlistId}?name={name}",
                arguments = listOf(
                    navArgument("playlistId") { type = NavType.LongType },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: return@composable
                val playlistName = backStackEntry.arguments?.getString("name").orEmpty()
                PlaylistDetailRoute(
                    playlistId = playlistId,
                    onBack = { navController.popBackStack() },
                    onTrackClick = { playlistTracks, index ->
                        val playlistTrack = playlistTracks.getOrNull(index) ?: return@PlaylistDetailRoute
                        val trackId = playlistTrack.track.id
                        navController.navigateToPlaybackRequest(PlaybackRequest(
                            queue = PlaybackQueue.Playlist(playlistId, playlistName), trackId = trackId,
                            playlistTrackId = playlistTrack.playlistTrackId, startIndex = index,
                        ))
                    },
                    bottomBar = bottomBar,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            composable(
                route = "player/playlist/{playlistId}/{trackId}?name={name}&playlistTrackId={playlistTrackId}&startIndex={startIndex}&openCurrent={openCurrent}",
                arguments = listOf(
                    navArgument("playlistId") { type = NavType.LongType },
                    navArgument("trackId") { type = NavType.LongType },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("playlistTrackId") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("startIndex") { type = NavType.IntType; defaultValue = -1 },
                    navArgument("openCurrent") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: return@composable
                val trackId = backStackEntry.arguments?.getLong("trackId") ?: return@composable
                val playlistName = backStackEntry.arguments?.getString("name").orEmpty()
                val playlistTrackId = backStackEntry.arguments
                    ?.getLong("playlistTrackId")
                    ?.takeIf { it >= 0 }
                val startIndex = backStackEntry.arguments
                    ?.getInt("startIndex")
                    ?.takeIf { it >= 0 }
                PlayerRoute(
                    queue = PlaybackQueue.Playlist(
                        playlistId = playlistId,
                        playlistName = playlistName,
                    ),
                    startTrackId = trackId,
                    startPlaylistTrackId = playlistTrackId,
                    startIndexHint = startIndex,
                    openCurrent = backStackEntry.arguments?.getBoolean("openCurrent") == true,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            composable(
                route = "player/folder/{trackId}?path={path}&title={title}&openCurrent={openCurrent}",
                arguments = listOf(
                    navArgument("trackId") { type = NavType.LongType },
                    navArgument("path") { type = NavType.StringType; defaultValue = "" },
                    navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    navArgument("openCurrent") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { backStackEntry ->
                val trackId = backStackEntry.arguments?.getLong("trackId") ?: return@composable
                val directoryPath = backStackEntry.arguments?.getString("path").orEmpty()
                val directoryTitle = backStackEntry.arguments?.getString("title").orEmpty()
                PlayerRoute(
                    queue = PlaybackQueue.Folder(
                        directoryPath = directoryPath,
                        directoryTitle = directoryTitle,
                    ),
                    startTrackId = trackId,
                    openCurrent = backStackEntry.arguments?.getBoolean("openCurrent") == true,
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun NavHostController.navigateToPlaybackRequest(destination: PlaybackRequest) {
    navigate(destination.toPlayerRoute()) { launchSingleTop = true }
}

private fun NavHostController.openCurrentPlayer(destination: PlaybackRequest) {
    if (currentDestination?.route?.startsWith("player/") == true) {
        return
    }
    navigate(destination.toPlayerRoute() + "&openCurrent=true") { launchSingleTop = true }
}

@Composable
private fun MainNavigationBar(
    currentRoute: String?,
    onNavigateToPlaylists: () -> Unit,
    onNavigateToFiles: () -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = androidx.compose.ui.unit.Dp.Hairline,
    ) {
        val itemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NavigationBarItem(
            selected = currentRoute == "file_explorer",
            onClick = onNavigateToFiles,
            icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
            label = { Text("ファイル") },
            colors = itemColors,
        )
        NavigationBarItem(
            selected = currentRoute == "playlist_list" ||
                currentRoute?.startsWith("playlist_detail/") == true,
            onClick = onNavigateToPlaylists,
            icon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null) },
            label = { Text("プレイリスト") },
            colors = itemColors,
        )
    }
}
