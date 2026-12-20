package com.example.castplayer

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.castplayer.screens.CastPlayerScreen
import com.example.castplayer.screens.Home
import com.example.castplayer.screens.DownloadsScreen
import com.example.castplayer.data.DownloadManager
import com.example.castplayer.screens.PlayerScreen
import com.example.castplayer.screens.Sample
import com.example.castplayer.ui.theme.CastAccent
import com.example.castplayer.ui.theme.CastBackground
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.ui.theme.CastPlayerTheme
import com.example.castplayer.ui.theme.CastSurface

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CastPlayerTheme {
                CastPlayerApp()
            }
        }
    }
}

@Composable
fun CastPlayerApp() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute == "home" || currentRoute == "sample" || currentRoute == "downloads"

    fun navigateToPlayer(uri: Uri) {
        navController.navigate("player?uri=${Uri.encode(uri.toString())}")
    }

    fun navigateToCast(uri: Uri, startPositionMs: Long = 0L) {
        navController.navigate("cast?uri=${Uri.encode(uri.toString())}&pos=$startPositionMs")
    }

    fun navigateToDownloadedPlayer(uri: Uri, downloadId: String) {
        navController.navigate("downloadPlayer?uri=${Uri.encode(uri.toString())}&downloadId=${Uri.encode(downloadId)}")
    }

    fun switchTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = CastBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = CastSurface,
                    contentColor = Color.White
                ) {
                    NavigationBarItem(
                        selected = currentRoute == "home",
                        onClick = { switchTab("home") },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Browse"
                            )
                        },
                        label = { Text("Browse") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CastAccent,
                            selectedTextColor = CastAccent,
                            indicatorColor = CastAccent.copy(alpha = 0.16f),
                            unselectedIconColor = CastOnSurfaceMuted,
                            unselectedTextColor = CastOnSurfaceMuted
                        )
                    )

                    NavigationBarItem(
                        selected = currentRoute == "downloads",
                        onClick = { switchTab("downloads") },
                        icon = { Icon(Icons.Default.Download, contentDescription = "Downloads") },
                        label = { Text("Downloads") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CastAccent,
                            selectedTextColor = CastAccent,
                            indicatorColor = CastAccent.copy(alpha = 0.16f),
                            unselectedIconColor = CastOnSurfaceMuted,
                            unselectedTextColor = CastOnSurfaceMuted
                        )
                    )

                    NavigationBarItem(
                        selected = currentRoute == "sample",
                        onClick = { switchTab("sample") },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = "Streams"
                            )
                        },
                        label = { Text("Streams") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = CastAccent,
                            selectedTextColor = CastAccent,
                            indicatorColor = CastAccent.copy(alpha = 0.16f),
                            unselectedIconColor = CastOnSurfaceMuted,
                            unselectedTextColor = CastOnSurfaceMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = if (showBottomBar) Modifier.padding(innerPadding) else Modifier.fillMaxSize()
        ) {
            composable(
                route = "home",
                popEnterTransition = {
                    slideInHorizontally(initialOffsetX = { -it / 12 }, animationSpec = tween(280)) +
                        fadeIn(animationSpec = tween(220))
                }
            ) {
                Home(
                    onVideoSelected = { uri -> navigateToPlayer(uri) },
                    onCastSelected = { uri -> navigateToCast(uri) }
                )
            }

            composable("sample") {
                Sample(
                    onPlayUrl = { uri -> navigateToPlayer(uri) },
                    onCastUrl = { uri -> navigateToCast(uri) }
                )
            }

            composable("downloads") {
                DownloadsScreen(onPlay = { uri, id -> navigateToDownloadedPlayer(uri, id) })
            }

            composable(
                route = "player?uri={uri}",
                arguments = listOf(navArgument("uri") { type = NavType.StringType }),
                enterTransition = {
                    slideInHorizontally(initialOffsetX = { it / 14 }, animationSpec = tween(280)) +
                        fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutHorizontally(targetOffsetX = { it / 12 }, animationSpec = tween(280)) +
                        fadeOut(animationSpec = tween(220))
                }
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri")
                if (uriString != null) {
                    val videoUri = Uri.parse(uriString)
                    PlayerScreen(
                        videoUri = videoUri,
                        onBack = { navController.popBackStack() },
                        onCastClick = { posMs -> navigateToCast(videoUri, posMs) }
                    )
                }
            }

            composable(
                route = "downloadPlayer?uri={uri}&downloadId={downloadId}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType },
                    navArgument("downloadId") { type = NavType.StringType }
                ),
                enterTransition = {
                    slideInHorizontally(initialOffsetX = { it / 14 }, animationSpec = tween(280)) +
                        fadeIn(animationSpec = tween(220))
                },
                popExitTransition = {
                    slideOutHorizontally(targetOffsetX = { it / 12 }, animationSpec = tween(280)) +
                        fadeOut(animationSpec = tween(220))
                }
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri")
                val downloadId = backStackEntry.arguments?.getString("downloadId")
                if (uriString != null && downloadId != null) {
                    PlayerScreen(
                        videoUri = Uri.parse(uriString),
                        onBack = { navController.popBackStack() },
                        onCastClick = { posMs -> navigateToCast(Uri.parse(uriString), posMs) },
                        onSeekCommitted = { positionMs, durationMs ->
                            DownloadManager.prioritizeSeek(downloadId, positionMs, durationMs)
                        }
                    )
                }
            }

            composable(
                route = "cast?uri={uri}&pos={pos}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType },
                    navArgument("pos") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri")
                val startPos = backStackEntry.arguments?.getLong("pos") ?: 0L
                if (uriString != null) {
                    val videoUri = Uri.parse(uriString)
                    CastPlayerScreen(
                        videoUri = videoUri,
                        startPositionMs = startPos,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
