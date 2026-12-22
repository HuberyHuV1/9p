package com.watch.app.source

import android.util.Base64
import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.regex.Pattern

class Porn9VideoSource(
    private val http: HttpClientFactory,
    private val settingsStore: SettingsStore
) : VideoSource {

    override val siteId: SiteId = SiteId.PORN9_VIDEO
    override val supportsSearch: Boolean = true

    override val categories: List<CategoryTab> = listOf(
        CategoryTab("index", "主页"),
        CategoryTab("hot", "当前最热"),
        CategoryTab("rf", "最近加精"),
        CategoryTab("long", "10分钟+"),
        CategoryTab("md", "本月讨论"),
        CategoryTab("tf", "本月收藏"),
        CategoryTab("top", "本月最热"),
        CategoryTab("hd", "高清")
    )

    private suspend fun baseUrl(): String {
        val url = settingsStore.current().porn9VideoUrl
        if (url.isBlank()) throw IOException("请先在设置中配置 91视频 地址")
        return if (url.endsWith("/")) url else "$url/"
    }

    override suspend fun fetchFeed(categoryId: String, page: Int): PagedResult<VideoItem> {
        val base = baseUrl()
        val url = when (categoryId) {
            "index" -> if (page == 1) "${base}index.php" else "${base}v.php?next=watch&page=$page"
            else -> "${base}v.php?category=$categoryId&viewtype=basic&page=$page"
        }
        val html = http.getText(url, mapOf("Referer" to "${base}index.php"))
        return parseVideoList(html, base, page)
    }

    override suspend fun search(query: String, page: Int): PagedResult<VideoItem> {
        val base = baseUrl()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "${base}search_result.php?viewtype=basic&page=$page&search_type=search_videos&search_id=$encoded&sort=addate"
        val html = http.getText(
            url,
            mapOf(
                "Referer" to "${base}index.php",
                "X-Forwarded-For" to http.randomIp()
            )
        )
        return parseSearchList(html, base, page)
    }

    override suspend fun fetchDetail(item: VideoItem): VideoDetail {
        val base = baseUrl()
        val playPageUrl = when {
            item.pageUrl.startsWith("http") -> item.pageUrl
            item.id.contains("=") -> "${base}view_video.php?${item.id}"
            else -> "${base}view_video.php?viewkey=${item.id}"
        }
        val html = http.getText(playPageUrl, mapOf("Referer" to "${base}index.php"))
        return parseVideoDetail(html, item, base)
    }

    override suspend fun fetchComments(detail: VideoDetail, page: Int): List<VideoComment> {
        if (detail.videoId.isBlank()) return emptyList()
        val base = baseUrl()
        val url = "${base}show_comments2.php?VID=${detail.videoId}&start=$page&comment_per_page=20"
        val html = http.getText(
            url,
            mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to "${base}index.php"
            )
        )
        return parseComments(html)
    }

    companion object {
        fun parseVideoList(html: String, baseUrl: String, page: Int): PagedResult<VideoItem> {
            if (html.contains("email_verify.php") || html.contains("verify your email address", ignoreCase = true)) {
                throw IOException("当前登录账号需要完成邮箱验证：请点击「验证/登录」完成验证，或在设置中「清空 Cookie」以游客身份浏览")
            }
            val doc = Jsoup.parse(html)
            val body = doc.getElementById("wrapper")
            val container = body?.selectFirst("div.container")
            val items = mutableListOf<VideoItem>()

            val cards = container?.select("div.row>div.col-sm-12>div.row>div") ?: emptyList()
            for (card in cards) {
                val a = card.selectFirst("a") ?: continue
                val title = readVideoTitle(a)
                if (title.isBlank()) continue

                val img = a.selectFirst("img.img-responsive")?.attr("src").orEmpty()
                val duration = a.selectFirst("span.duration")?.text()?.trim().orEmpty().ifBlank { "00:00" }
                val href = a.attr("href")
                val queryIdx = href.indexOf('?')
                val viewKey = if (queryIdx >= 0) href.substring(queryIdx + 1) else href
                val fullUrl = if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

                val allInfo = card.text()
                val metaStart = indexOfAny(allInfo, "添加时间:", "添加時間:", "Added:", "热度:")
                val meta = if (metaStart >= 0) allInfo.substring(metaStart).take(80) else ""

                items.add(
                    VideoItem(
                        id = viewKey.ifBlank { title.hashCode().toString() },
                        siteId = SiteId.PORN9_VIDEO,
                        title = title,
                        coverUrl = img,
                        duration = duration,
                        pageUrl = fullUrl,
                        meta = meta
                    )
                )
            }

            var totalPage = page
            val pagingLinks = body?.getElementById("paging")?.select("a")
            if (pagingLinks != null && pagingLinks.size > 2) {
                val text = pagingLinks[pagingLinks.size - 2].text().trim()
                totalPage = text.toIntOrNull() ?: totalPage
            }
            return PagedResult(items = items, page = page, hasMore = items.isNotEmpty() && page < maxOf(totalPage, page + 1))
        }

        private fun parseSearchList(html: String, baseUrl: String, page: Int): PagedResult<VideoItem> {
            val doc = Jsoup.parse(html)
            val body = doc.getElementById("fullside")
            if (body == null) {
                return parseVideoList(html, baseUrl, page)
            }
            val items = mutableListOf<VideoItem>()
            body.getElementsByClass("listchannel").forEach { el ->
                val a = el.selectFirst("a") ?: return@forEach
                val href = a.attr("href")
                val viewKey = href.substringAfter("?", "").substringBefore("&")
                val img = a.selectFirst("img")?.attr("src").orEmpty()
                val title = el.select("span.title").text().ifBlank { a.selectFirst("img")?.attr("title").orEmpty() }
                if (title.isBlank()) return@forEach
                val duration = el.select("span.duration").text()
                val fullUrl = if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")
                items.add(
                    VideoItem(
                        id = viewKey.ifBlank { title.hashCode().toString() },
                        siteId = SiteId.PORN9_VIDEO,
                        title = title,
                        coverUrl = img,
                        duration = duration,
                        pageUrl = fullUrl
                    )
                )
            }
            return PagedResult(items = items, page = page, hasMore = items.isNotEmpty())
        }

        fun parseVideoDetail(html: String, item: VideoItem, baseUrl: String): VideoDetail {
            if (html.contains("你每天只可观看10个视频")) {
                return VideoDetail(item = item, streamUrl = "", isOutOfWatchLimit = true)
            }
            val doc = Jsoup.parse(html)
            var streamUrl = doc.selectFirst("video source")?.attr("src").orEmpty()
            if (streamUrl.isBlank()) {
                streamUrl = decodeVideoUrl(html)
            }
            if (streamUrl.isBlank()) {
                if (html.contains("找不到页面") || html.contains("can not found")) {
                    throw IOException("视频页面不存在，请尝试切换地址")
                }
                if (isMemberOnlyPage(html)) {
                    throw IOException("最新视频仅限登录用户观看，请点击右上角「登录/验证」")
                }
                throw IOException("未能解析到视频流地址，可能需要先通过人机验证或登录")
            }

            val videoId = extractVideoId(streamUrl)
            val ownerLink = doc.selectFirst("a[href*=UID]")
            val authorName = ownerLink?.text()?.trim().orEmpty()
            val poster = doc.getElementById("player_one")?.attr("poster").orEmpty()

            var title = item.title
            var addDate = ""
            doc.getElementsByClass("videodetails-yakov").forEach { el ->
                val h4 = el.selectFirst("h4.login_register_header")?.text()?.trim().orEmpty()
                when {
                    h4.contains("视频信息") || h4.contains("Video Information") -> {
                        val txt = el.text()
                        val idx = txt.indexOf("添加时间")
                        val authorIdx = txt.indexOf("作者")
                        if (idx >= 0 && authorIdx > idx) {
                            addDate = txt.substring(idx, authorIdx).trim()
                        }
                    }
                    h4.isNotBlank() && !h4.contains("留言") && !h4.lowercase().contains("comment") -> {
                        title = h4
                    }
                }
            }

            return VideoDetail(
                item = item.copy(title = title, coverUrl = poster.ifBlank { item.coverUrl }),
                streamUrl = streamUrl,
                videoId = videoId,
                authorName = authorName,
                publishDate = addDate,
                headers = mapOf("Referer" to baseUrl)
            )
        }

        fun decodeVideoUrl(html: String): String {
            val encoded = Pattern.compile("strencode2\\(\"([^\"]+)\"\\)").matcher(html)
            if (encoded.find()) {
                val raw = encoded.group(1)?.replace("+", "%2B").orEmpty()
                val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault("")
                val src = Jsoup.parse(decoded).selectFirst("source")?.attr("src").orEmpty()
                if (src.isNotBlank()) return src
            }

            val m = Pattern.compile("document\\.write\\(strencode\\(\"(.+)\",\"(.+)\",\"(.+)\"+\\)\\);").matcher(html)
            if (m.find()) {
                var p1 = m.group(1).orEmpty()
                var p2 = m.group(2).orEmpty()
                val p3 = m.group(3).orEmpty()
                if (p3.endsWith("2")) {
                    val tmp = p1; p1 = p2; p2 = tmp
                }
                val b1 = String(Base64.decode(p1, Base64.DEFAULT))
                val sb = StringBuilder()
                for (i in b1.indices) {
                    val k = i % p2.length
                    sb.append((b1.codePointAt(i) xor p2.codePointAt(k)).toChar())
                }
                val decodedHtml = String(Base64.decode(sb.toString(), Base64.DEFAULT))
                return Jsoup.parse(decodedHtml).selectFirst("source")?.attr("src").orEmpty()
            }
            return ""
        }

        private fun parseComments(html: String): List<VideoComment> {
            val doc = Jsoup.parse(html)
            val list = mutableListOf<VideoComment>()
            doc.select("table.comment-divider").forEach { table ->
                val author = table.selectFirst("a")?.text()?.trim().orEmpty()
                val time = table.selectFirst("span.comment-info")?.text()?.trim().orEmpty()
                val content = table.selectFirst("div.comment-body")?.text()?.trim().orEmpty()
                if (content.isNotBlank()) {
                    list.add(VideoComment(author = author.ifBlank { "匿名" }, time = time, content = content))
                }
            }
            return list
        }

        private fun readVideoTitle(anchor: Element): String {
            anchor.getElementsByClass("video-title").first()?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
            anchor.selectFirst("bdi")?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
            return ""
        }

        private fun indexOfAny(text: String, vararg markers: String): Int {
            markers.forEach { m ->
                val idx = text.indexOf(m)
                if (idx >= 0) return idx
            }
            return -1
        }

        private fun isMemberOnlyPage(html: String): Boolean =
            html.contains("最新视频仅限登录用户观看") ||
                html.contains("logged-in members only") ||
                html.contains("older than 3 days") ||
                html.contains("游客只能")

        private fun extractVideoId(videoUrl: String): String {
            val mp4 = videoUrl.indexOf(".mp4")
            if (mp4 > 0) {
                val slash = videoUrl.substring(0, mp4).lastIndexOf('/')
                return videoUrl.substring(slash + 1, mp4)
            }
            return videoUrl.substringAfterLast('/').substringBefore('?')
        }
    }
}
