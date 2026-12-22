package com.watch.app.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.watch.app.AppContainer
import com.watch.app.source.SiteId
import com.watch.app.source.VideoComment
import com.watch.app.source.VideoDetail
import com.watch.app.source.VideoItem
import com.watch.app.ui.feed.VideoCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    container: AppContainer,
    initialItem: VideoItem,
    localFilePath: String? = null,
    onBack: () -> Unit,
    onOpenAuth: (SiteId) -> Unit,
    onSelectVideo: (VideoItem) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var currentItem by remember(initialItem) { mutableStateOf(initialItem) }
    var detail by remember(initialItem) { mutableStateOf<VideoDetail?>(null) }
    var comments by remember(initialItem) { mutableStateOf<List<VideoComment>>(emptyList()) }
    var isLoading by remember(initialItem) { mutableStateOf(localFilePath == null) }
    var errorMsg by remember(initialItem) { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }

    val settings by container.settingsStore.settingsFlow.collectAsState(initial = com.watch.app.core.storage.AppSettings())
    var speed by remember { mutableFloatStateOf(settings.defaultSpeed) }
    val favorites by container.database.favorites.collectAsState()
    val isFav = remember(favorites, currentItem) { container.database.isFavorite(currentItem.siteId, currentItem.id) }

    val okHttpDataSourceFactory = remember {
        OkHttpDataSource.Factory(container.http.okHttpClient)
            .setUserAgent(container.http.userAgent)
    }
    val dataSourceFactory = remember {
        DefaultDataSource.Factory(context, okHttpDataSourceFactory)
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build().apply {
                playWhenReady = true
            }
    }

    fun exitFullscreen() {
        isFullscreen = false
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    BackHandler(enabled = isFullscreen) {
        exitFullscreen()
    }

    DisposableEffect(Unit) {
        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            if (pos > 2000L) {
                scope.launch { container.database.upsertHistory(currentItem, pos, dur) }
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayer.release()
        }
    }

    // 定期保存播放进度
    LaunchedEffect(currentItem) {
        while (true) {
            delay(5000)
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            if (pos > 3000L) {
                container.database.upsertHistory(currentItem, pos, dur)
            }
        }
    }

    fun loadVideo() {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                if (localFilePath != null && File(localFilePath).exists()) {
                    val uri = Uri.fromFile(File(localFilePath))
                    exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                    exoPlayer.prepare()
                    detail = VideoDetail(item = currentItem, streamUrl = localFilePath)
                } else {
                    val src = container.videoSourceOf(currentItem.siteId)
                    val res = src.fetchDetail(currentItem)
                    if (res.isOutOfWatchLimit) {
                        errorMsg = "今日游客观看次数已达上限，请登录账号或切换代理后重试"
                    } else {
                        detail = res
                        currentItem = res.item
                        if (res.headers.isNotEmpty()) {
                            okHttpDataSourceFactory.setDefaultRequestProperties(res.headers)
                        }
                        exoPlayer.setMediaItem(MediaItem.fromUri(res.streamUrl))
                        exoPlayer.prepare()
                        val lastPos = container.database.getLastPositionMs(currentItem.siteId, currentItem.id)
                        if (lastPos > 5000L) {
                            exoPlayer.seekTo(lastPos)
                        }
                        exoPlayer.playbackParameters = PlaybackParameters(speed)
                        container.database.upsertHistory(currentItem, lastPos, 0L)
                        // 异步加载评论
                        launch {
                            runCatching { comments = src.fetchComments(res, 1) }
                        }
                    }
                }
            } catch (e: Exception) {
                errorMsg = e.message ?: "视频解析失败"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(currentItem, localFilePath) {
        loadVideo()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 播放器区域
        Box(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        setShowFastForwardButton(true)
                        setShowRewindButton(true)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // 左上返回 & 右上全屏
            IconButton(
                onClick = { if (isFullscreen) exitFullscreen() else onBack() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
            }

            IconButton(
                onClick = {
                    if (isFullscreen) {
                        exitFullscreen()
                    } else {
                        isFullscreen = true
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "全屏",
                    tint = Color.White
                )
            }

            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            if (errorMsg != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { loadVideo() }) {
                            Text("重试")
                        }
                        OutlinedButton(onClick = { onOpenAuth(currentItem.siteId) }) {
                            Text("登录/验证", color = Color.White)
                        }
                    }
                }
            }
        }

        if (!isFullscreen) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 标题与作者
                item {
                    Text(
                        text = currentItem.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    val sub = listOfNotNull(
                        currentItem.siteId.displayName,
                        detail?.authorName?.takeIf { it.isNotBlank() },
                        detail?.publishDate?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 快捷操作条
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val added = container.database.toggleFavorite(currentItem)
                                    Toast.makeText(context, if (added) "已加入收藏" else "已取消收藏", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isFav) "已收藏" else "收藏", fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val url = detail?.streamUrl
                                if (!url.isNullOrBlank() && url.startsWith("http")) {
                                    container.downloadManager.startDownload(currentItem, url)
                                    Toast.makeText(context, "已加入离线下载队列", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "等待视频解析完成后再下载", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("下载", fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = { loadVideo() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("刷新", fontSize = 13.sp)
                        }
                    }
                }

                // 倍速选择
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f)) { s ->
                                FilterChip(
                                    selected = speed == s,
                                    onClick = {
                                        speed = s
                                        exoPlayer.playbackParameters = PlaybackParameters(s)
                                    },
                                    label = { Text("${s}x", fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                // 相关推荐
                val related = detail?.related.orEmpty()
                if (related.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Text("相关推荐", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(related) { rel ->
                                Box(modifier = Modifier.width(180.dp)) {
                                    VideoCard(item = rel, onClick = { onSelectVideo(rel) })
                                }
                            }
                        }
                    }
                }

                // 评论区
                if (comments.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Text("热门评论 (${comments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    items(comments) { c ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(c.author, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(c.time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(c.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
