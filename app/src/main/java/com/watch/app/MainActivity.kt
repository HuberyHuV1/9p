package com.watch.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.watch.app.core.storage.AppSettings
import com.watch.app.source.ForumPost
import com.watch.app.source.SiteId
import com.watch.app.source.VideoItem
import com.watch.app.ui.auth.WebAuthScreen
import com.watch.app.ui.feed.VideoFeedScreen
import com.watch.app.ui.forum.ForumDetailScreen
import com.watch.app.ui.forum.ForumScreen
import com.watch.app.ui.library.LibraryScreen
import com.watch.app.ui.player.VideoPlayerScreen
import com.watch.app.ui.settings.SettingsScreen
import com.watch.app.ui.theme.WatchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WatchApplication).container
        setContent {
            val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())
            WatchTheme(themeMode = settings.themeMode) {
                WatchAppRoot(container = container)
            }
        }
    }
}

private sealed interface OverlayRoute {
    data class Player(val item: VideoItem, val localPath: String? = null) : OverlayRoute
    data class ForumDetail(val post: ForumPost) : OverlayRoute
    data class WebAuth(val siteId: SiteId) : OverlayRoute
}

@Composable
private fun WatchAppRoot(container: AppContainer) {
    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf<OverlayRoute?>(null) }

    BackHandler(enabled = overlay != null) {
        overlay = null
    }

    when (val active = overlay) {
        is OverlayRoute.Player -> {
            VideoPlayerScreen(
                container = container,
                initialItem = active.item,
                localFilePath = active.localPath,
                onBack = { overlay = null },
                onOpenAuth = { overlay = OverlayRoute.WebAuth(it) },
                onSelectVideo = { overlay = OverlayRoute.Player(it) }
            )
        }
        is OverlayRoute.ForumDetail -> {
            ForumDetailScreen(
                container = container,
                post = active.post,
                onBack = { overlay = null }
            )
        }
        is OverlayRoute.WebAuth -> {
            WebAuthScreen(
                container = container,
                siteId = active.siteId,
                onBack = { overlay = null }
            )
        }
        null -> {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = { currentTab = 0 },
                            icon = { Icon(Icons.Rounded.Whatshot, contentDescription = "视频") },
                            label = { Text("视频") }
                        )
                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = { currentTab = 1 },
                            icon = { Icon(Icons.Rounded.Forum, contentDescription = "论坛") },
                            label = { Text("论坛") }
                        )
                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = { currentTab = 2 },
                            icon = { Icon(Icons.Rounded.VideoLibrary, contentDescription = "片库") },
                            label = { Text("片库") }
                        )
                        NavigationBarItem(
                            selected = currentTab == 3,
                            onClick = { currentTab = 3 },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = "设置") },
                            label = { Text("设置") }
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        0 -> VideoFeedScreen(
                            container = container,
                            onVideoClick = { overlay = OverlayRoute.Player(it) },
                            onOpenAuth = { overlay = OverlayRoute.WebAuth(it) }
                        )
                        1 -> ForumScreen(
                            container = container,
                            onPostClick = { overlay = OverlayRoute.ForumDetail(it) }
                        )
                        2 -> LibraryScreen(
                            container = container,
                            onVideoClick = { overlay = OverlayRoute.Player(it) },
                            onLocalVideoClick = { item, path -> overlay = OverlayRoute.Player(item, path) }
                        )
                        3 -> SettingsScreen(
                            container = container,
                            onOpenAuth = { overlay = OverlayRoute.WebAuth(it) }
                        )
                    }
                }
            }
        }
    }
}
