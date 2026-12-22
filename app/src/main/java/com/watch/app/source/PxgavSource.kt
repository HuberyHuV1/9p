package com.watch.app.source

import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.IOException

class PxgavSource(
    private val http: HttpClientFactory,
    private val settingsStore: SettingsStore
) : VideoSource {

    override val siteId: SiteId = SiteId.PXGAV

    override val categories: List<CategoryTab> = listOf(
        CategoryTab("", "首页最新"),
        CategoryTab("category/日本av/", "日本AV"),
        CategoryTab("category/国产自拍/", "国产自拍"),
        CategoryTab("category/欧美无码/", "欧美无码")
    )

    private suspend fun baseUrl(): String {
        val url = settingsStore.current().pxgavUrl
        if (url.isBlank()) throw IOException("请先在设置中配置 Pxgav 地址")
        return if (url.endsWith("/")) url else "$url/"
    }

    override suspend fun fetchFeed(categoryId: String, page: Int): PagedResult<VideoItem> {
        val base = baseUrl()
        val url = if (page <= 1) {
            base + categoryId
        } else {
            "${base}${categoryId}page/$page/"
        }
        val html = http.getText(url)
        val items = parseArticles(html)
        return PagedResult(items, page, items.isNotEmpty())
    }

    override suspend fun fetchDetail(item: VideoItem): VideoDetail {
        val html = http.getText(item.pageUrl)
        val doc = Jsoup.parse(html)
        val wrapper = doc.getElementsByClass("penci-entry-content entry-content").first()
            ?: throw IOException("无法解析 Pxgav 播放页")
        val videoHtml = wrapper.html()
        val start = videoHtml.indexOf("setup(")
        var streamUrl = ""
        if (start >= 0) {
            val end = videoHtml.indexOf(");", start)
            if (end > start) {
                val jsonStr = videoHtml.substring(start + 6, end)
                runCatching {
                    val obj = JSONObject(jsonStr)
                    streamUrl = obj.optString("file")
                    if (streamUrl.isBlank()) {
                        val sources = obj.optJSONArray("sources")
                        if (sources != null && sources.length() > 0) {
                            streamUrl = sources.getJSONObject(0).optString("file")
                        }
                    }
                }
            }
        }
        if (streamUrl.isBlank()) {
            streamUrl = Regex("(https?://[^\"'\\s]+\\.(?:m3u8|mp4)[^\"'\\s]*)").find(videoHtml)?.groupValues?.get(1).orEmpty()
        }
        if (streamUrl.isBlank()) throw IOException("未能解析到 Pxgav 视频地址")

        return VideoDetail(
            item = item,
            streamUrl = streamUrl,
            related = parseArticles(html)
        )
    }

    private fun parseArticles(html: String): List<VideoItem> {
        val doc = Jsoup.parse(html)
        val container = doc.getElementsByClass("penci-block_content").first() ?: doc
        val list = mutableListOf<VideoItem>()
        container.select("article").forEach { article ->
            val a = article.selectFirst("a") ?: return@forEach
            val title = a.attr("title").ifBlank { article.text().trim() }
            val href = a.attr("href")
            if (title.isBlank() || href.isBlank()) return@forEach

            val style = a.attr("style")
            val rawImg = if (style.contains("url(")) {
                style.substringAfter("url(").substringBefore(")").trim('\'', '"')
            } else {
                a.selectFirst("img")?.attr("src").orEmpty()
            }
            list.add(
                VideoItem(
                    id = href.hashCode().toString(),
                    siteId = SiteId.PXGAV,
                    title = title,
                    coverUrl = rawImg,
                    pageUrl = href
                )
            )
        }
        return list
    }
}
