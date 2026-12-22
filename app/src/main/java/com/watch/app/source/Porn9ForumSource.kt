package com.watch.app.source

import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.io.IOException

class Porn9ForumSource(
    private val http: HttpClientFactory,
    private val settingsStore: SettingsStore
) {
    val boards: List<CategoryTab> = listOf(
        CategoryTab("index", "首页精选"),
        CategoryTab("19", "自拍达人"),
        CategoryTab("21", "原创人生"),
        CategoryTab("17", "情色文学"),
        CategoryTab("4", "性爱技巧"),
        CategoryTab("22", "海外风情")
    )

    private suspend fun baseUrl(): String {
        val url = settingsStore.current().porn9ForumUrl
        if (url.isBlank()) throw IOException("请先在设置中配置 91论坛 地址")
        return if (url.endsWith("/")) url else "$url/"
    }

    suspend fun fetchBoard(boardId: String, page: Int): PagedResult<ForumPost> {
        val base = baseUrl()
        if (boardId == "index") {
            val html = http.getText("${base}index.php")
            return PagedResult(parseIndex(html), 1, false)
        }
        val html = http.getText("${base}forumdisplay.php?fid=$boardId&page=$page")
        return parseForumList(html, page)
    }

    suspend fun fetchPostDetail(post: ForumPost): ForumDetail {
        val base = baseUrl()
        val html = http.getText("${base}viewthread.php?tid=${post.tid}")
        return parseContent(html, post, base)
    }

    private fun parseIndex(html: String): List<ForumPost> {
        val doc = Jsoup.parse(html)
        val result = mutableListOf<ForumPost>()
        doc.getElementsByAttributeValue("background", "images/listbg.gif").forEach { td ->
            val anchors = td.select("a")
            val firstTitle = anchors.firstOrNull()?.attr("title").orEmpty()
            val section = when {
                firstTitle.contains("最新精华") -> "最新精华"
                firstTitle.contains("最新回复") -> "最新回复"
                else -> "本周热门"
            }
            anchors.forEach { a ->
                val info = a.attr("title").replace("\n", "")
                val title = info.substringAfter("主题标题:", a.text()).substringBefore("主题作者:").trim()
                val author = info.substringAfter("主题作者:", "").substringBefore("发表时间:").trim()
                val publishTime = info.substringAfter("发表时间:", "").substringBefore("浏览次数:").trim()
                val views = info.substringAfter("浏览次数:", "").substringBefore("回复次数:").replace("次", "").trim().toLongOrNull() ?: 0L
                val replies = info.substringAfter("回复次数:", "").substringBefore("最后回复:").replace("次", "").trim().toLongOrNull() ?: 0L
                val tid = a.attr("href").substringAfter("tid=", "").substringBefore("&").toLongOrNull() ?: return@forEach
                result.add(
                    ForumPost(
                        tid = tid,
                        title = title,
                        author = author,
                        publishTime = publishTime,
                        replyCount = replies,
                        viewCount = views,
                        section = section
                    )
                )
            }
        }
        return result
    }

    private fun parseForumList(html: String, page: Int): PagedResult<ForumPost> {
        val doc = Jsoup.parse(html)
        val table = doc.getElementsByClass("datatable").first() ?: return PagedResult(emptyList(), page, false)
        val posts = mutableListOf<ForumPost>()
        var started = page > 1

        table.select("tbody").forEach { tbody ->
            val th = tbody.selectFirst("th") ?: return@forEach
            if (!started) {
                if (th.text().contains("版块主题")) started = true
                return@forEach
            }
            val a = th.selectFirst("a") ?: return@forEach
            val title = a.text().trim()
            val tid = a.attr("href").substringAfter("tid=", "").substringBefore("&").toLongOrNull() ?: return@forEach
            val author = tbody.selectFirst("td.author a")?.text().orEmpty()
            val time = tbody.selectFirst("td.author em")?.text().orEmpty()
            val replies = tbody.selectFirst("td.nums strong")?.text()?.toLongOrNull() ?: 0L
            val views = tbody.selectFirst("td.nums em")?.text()?.toLongOrNull() ?: 0L

            posts.add(
                ForumPost(
                    tid = tid,
                    title = title,
                    author = author,
                    publishTime = time,
                    replyCount = replies,
                    viewCount = views
                )
            )
        }
        return PagedResult(posts, page, posts.isNotEmpty())
    }

    private fun parseContent(html: String, post: ForumPost, baseUrl: String): ForumDetail {
        val doc = Jsoup.parse(html)
        var effectiveBase = baseUrl
        val href = doc.selectFirst("link")?.attr("href").orEmpty()
        if (href.contains("archiver")) {
            val candidate = href.substringBefore("archiver")
            if (candidate.toHttpUrlOrNull() != null) effectiveBase = candidate
        }

        val content = doc.getElementsByClass("t_msgfontfix").first()
            ?: return ForumDetail(post.tid, post.title, listOf("暂不支持解析该帖子或帖子已被封禁"), emptyList())

        content.getElementsByClass("imgtitle").remove()

        val images = mutableListOf<String>()
        content.select("img").forEach { img ->
            val fileAttr = img.attr("file")
            val srcAttr = img.attr("src")
            val candidate = when {
                fileAttr.isNotBlank() -> fileAttr
                srcAttr.endsWith(".jpg", true) || srcAttr.endsWith(".png", true) || srcAttr.endsWith(".webp", true) -> srcAttr
                else -> ""
            }
            if (candidate.isNotBlank()) {
                val full = if (candidate.startsWith("http")) candidate else effectiveBase + candidate.removePrefix("/")
                images.add(full)
            }
        }

        val paragraphs = content.text()
            .split(Regex("\\s{2,}|\\n+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return ForumDetail(
            tid = post.tid,
            title = post.title,
            textParagraphs = paragraphs.ifEmpty { listOf("(无文字内容)") },
            images = images.distinct()
        )
    }
}
