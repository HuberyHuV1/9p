package com.watch.app.source

enum class SiteId(val displayName: String, val isForum: Boolean = false) {
    PORN9_VIDEO("91视频"),
    AXGLE("Axgle"),
    PXGAV("Pxgav"),
    KEDOUWO("KeDouWo"),
    PORN9_FORUM("91论坛", isForum = true)
}

data class CategoryTab(
    val id: String,
    val label: String
)

data class VideoItem(
    val id: String,
    val siteId: SiteId,
    val title: String,
    val coverUrl: String,
    val duration: String = "",
    val pageUrl: String = "",
    val meta: String = ""
)

data class VideoComment(
    val author: String,
    val time: String,
    val content: String
)

data class VideoDetail(
    val item: VideoItem,
    val streamUrl: String,
    val videoId: String = "",
    val authorName: String = "",
    val publishDate: String = "",
    val extraInfo: String = "",
    val related: List<VideoItem> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val isOutOfWatchLimit: Boolean = false
)

data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val hasMore: Boolean
)

data class ForumPost(
    val tid: Long,
    val title: String,
    val author: String,
    val publishTime: String,
    val replyCount: Long = 0L,
    val viewCount: Long = 0L,
    val section: String = ""
)

data class ForumDetail(
    val tid: Long,
    val title: String,
    val textParagraphs: List<String>,
    val images: List<String>
)

interface VideoSource {
    val siteId: SiteId
    val categories: List<CategoryTab>
    val supportsSearch: Boolean get() = false

    suspend fun fetchFeed(categoryId: String, page: Int): PagedResult<VideoItem>
    suspend fun search(query: String, page: Int): PagedResult<VideoItem> =
        PagedResult(emptyList(), page, false)
    suspend fun fetchDetail(item: VideoItem): VideoDetail
    suspend fun fetchComments(detail: VideoDetail, page: Int): List<VideoComment> = emptyList()
}
