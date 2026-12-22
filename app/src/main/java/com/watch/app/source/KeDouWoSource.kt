package com.watch.app.source

import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import org.jsoup.Jsoup
import org.jsoup.select.Elements
import java.io.IOException
import java.util.regex.Pattern

class KeDouWoSource(
    private val http: HttpClientFactory,
    private val settingsStore: SettingsStore
) : VideoSource {

    override val siteId: SiteId = SiteId.KEDOUWO

    override val categories: List<CategoryTab> = listOf(
        CategoryTab("latest-updates", "最新更新"),
        CategoryTab("top-rated", "最受欢迎"),
        CategoryTab("most-popular", "热门流行")
    )

    private suspend fun baseUrl(): String {
        val url = settingsStore.current().kedouwoUrl
        if (url.isBlank()) throw IOException("请先在设置中配置 KeDouWo 地址")
        return if (url.endsWith("/")) url else "$url/"
    }

    override suspend fun fetchFeed(categoryId: String, page: Int): PagedResult<VideoItem> {
        val url = "${baseUrl()}$categoryId/$page/"
        val html = http.getText(url)
        val doc = Jsoup.parse(html)
        val items = doc.selectFirst("div.list-videos")?.select(".item")?.let { parseItems(it) }.orEmpty()
        return PagedResult(items, page, items.isNotEmpty())
    }

    override suspend fun fetchDetail(item: VideoItem): VideoDetail {
        val html = http.getText(item.pageUrl, mapOf("X-Forwarded-For" to http.randomIp()))
        if (html.contains("您已超过观看限制")) {
            return VideoDetail(item = item, streamUrl = "", isOutOfWatchLimit = true)
        }
        val doc = Jsoup.parse(html)
        var rawUrl = ""
        val holder = doc.selectFirst("div.player-holder")?.data().orEmpty()
        val m = Pattern.compile("(video_url+):\\s?(.+)(\\?br=\\d+)").matcher(holder)
        if (m.find()) {
            val g = m.group()
            rawUrl = g.substringAfter("'").trim('\'', '"')
        }
        if (rawUrl.isBlank()) {
            rawUrl = doc.select("div.info").lastOrNull()
                ?.getElementsByClass("item")?.lastOrNull()
                ?.selectFirst("a")?.attr("href").orEmpty()
        }
        if (rawUrl.isBlank()) {
            rawUrl = doc.selectFirst("video source")?.attr("src").orEmpty()
        }
        if (rawUrl.isBlank()) throw IOException("未能解析到 KeDouWo 视频流地址")

        val finalUrl = runCatching { http.resolveRedirectLocation(rawUrl) }.getOrDefault(rawUrl)
        val related = doc.selectFirst("#list_videos_related_videos_items")?.select(".item")?.let { parseItems(it) }.orEmpty()

        return VideoDetail(
            item = item,
            streamUrl = finalUrl,
            related = related
        )
    }

    private fun parseItems(elements: Elements): List<VideoItem> {
        val list = mutableListOf<VideoItem>()
        for (el in elements) {
            val title = el.getElementsByClass("title").first()?.text()?.trim().orEmpty()
            val href = el.selectFirst("a")?.attr("href").orEmpty()
            if (title.isBlank() || href.isBlank()) continue
            val img = el.selectFirst("img")?.let {
                it.attr("data-original").ifBlank { it.attr("src") }
            }.orEmpty()
            val duration = el.getElementsByClass("duration").first()?.text()?.trim().orEmpty()
            val added = el.selectFirst(".added")?.text().orEmpty()
            val views = el.selectFirst(".views")?.text().orEmpty()
            val viewId = href.substringAfter("videos/", "").substringBefore("/").ifBlank { href.hashCode().toString() }
            list.add(
                VideoItem(
                    id = viewId,
                    siteId = SiteId.KEDOUWO,
                    title = title,
                    coverUrl = img,
                    duration = duration,
                    pageUrl = href,
                    meta = listOf(added, views).filter { it.isNotBlank() }.joinToString(" · ")
                )
            )
        }
        return list
    }
}
