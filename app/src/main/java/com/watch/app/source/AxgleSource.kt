package com.watch.app.source

import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

class AxgleSource(
    private val http: HttpClientFactory,
    private val settingsStore: SettingsStore
) : VideoSource {

    override val siteId: SiteId = SiteId.AXGLE
    override val supportsSearch: Boolean = true

    override val categories: List<CategoryTab> = listOf(
        CategoryTab("mr", "最新"),
        CategoryTab("mv", "最多观看"),
        CategoryTab("tr", "最高评分"),
        CategoryTab("tf", "最多收藏"),
        CategoryTab("lg", "最长时长")
    )

    private suspend fun baseUrl(): String {
        val url = settingsStore.current().axgleUrl
        if (url.isBlank()) throw IOException("请先在设置中配置 Axgle API 地址")
        return if (url.endsWith("/")) url else "$url/"
    }

    override suspend fun fetchFeed(categoryId: String, page: Int): PagedResult<VideoItem> {
        val apiPage = (page - 1).coerceAtLeast(0)
        val url = "${baseUrl()}v1/videos/$apiPage?o=$categoryId&t=a&limit=20"
        val json = http.getText(url)
        return parseVideosJson(json, page)
    }

    override suspend fun search(query: String, page: Int): PagedResult<VideoItem> {
        val apiPage = (page - 1).coerceAtLeast(0)
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "${baseUrl()}v1/search/$encoded/$apiPage"
        val json = http.getText(url)
        return parseVideosJson(json, page)
    }

    override suspend fun fetchDetail(item: VideoItem): VideoDetail {
        if (item.pageUrl.isBlank()) throw IOException("缺少视频播放页地址")
        val html = http.getText(item.pageUrl)
        val m3u8 = Regex("(https?://[^\"'\\s]+\\.m3u8[^\"'\\s]*)").find(html)?.groupValues?.get(1)
            ?: Regex("(https?://[^\"'\\s]+\\.mp4[^\"'\\s]*)").find(html)?.groupValues?.get(1)
            ?: throw IOException("未能从播放页解析到视频流，请尝试使用网页查看或更新 API 地址")
        return VideoDetail(item = item, streamUrl = m3u8)
    }

    private fun parseVideosJson(raw: String, page: Int): PagedResult<VideoItem> {
        val root = JSONObject(raw)
        val response = root.optJSONObject("response") ?: return PagedResult(emptyList(), page, false)
        val arr = response.optJSONArray("videos") ?: return PagedResult(emptyList(), page, false)
        val list = mutableListOf<VideoItem>()
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            val vid = v.optString("vid")
            val title = v.optString("title")
            val cover = v.optString("preview_url").ifBlank { v.optString("embedded_url") }
            val seconds = v.optDouble("duration", 0.0).toInt()
            val durationStr = String.format("%02d:%02d", seconds / 60, seconds % 60)
            val views = v.optLong("viewnumber", 0L)
            list.add(
                VideoItem(
                    id = vid.ifBlank { i.toString() },
                    siteId = SiteId.AXGLE,
                    title = title,
                    coverUrl = cover,
                    duration = durationStr,
                    pageUrl = v.optString("video_url").ifBlank { v.optString("embedded_url") },
                    meta = "观看 $views"
                )
            )
        }
        return PagedResult(list, page, response.optBoolean("has_more", false))
    }
}
