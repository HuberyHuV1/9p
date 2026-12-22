package com.watch.app.core.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.watch.app.source.SiteId
import com.watch.app.source.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class HistoryRecord(
    val id: String,
    val siteId: SiteId,
    val title: String,
    val coverUrl: String,
    val duration: String,
    val pageUrl: String,
    val meta: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
) {
    fun toVideoItem(): VideoItem = VideoItem(
        id = id,
        siteId = siteId,
        title = title,
        coverUrl = coverUrl,
        duration = duration,
        pageUrl = pageUrl,
        meta = meta
    )
}

data class DownloadRecord(
    val id: String,
    val siteId: SiteId,
    val title: String,
    val coverUrl: String,
    val localPath: String,
    val status: Int, // 0=downloading, 1=completed, 2=failed
    val progress: Int,
    val totalBytes: Long,
    val createdAt: Long
) {
    companion object {
        const val STATUS_DOWNLOADING = 0
        const val STATUS_COMPLETED = 1
        const val STATUS_FAILED = 2
    }
}

class WatchDatabase(context: Context) : SQLiteOpenHelper(context, "watch_v2.db", null, 1) {

    private val _favorites = MutableStateFlow<List<VideoItem>>(emptyList())
    val favorites: StateFlow<List<VideoItem>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryRecord>>(emptyList())
    val history: StateFlow<List<HistoryRecord>> = _history.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloads: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

    init {
        refreshAll()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE favorites (
                key TEXT PRIMARY KEY,
                id TEXT NOT NULL,
                site_id TEXT NOT NULL,
                title TEXT NOT NULL,
                cover_url TEXT NOT NULL,
                duration TEXT NOT NULL,
                page_url TEXT NOT NULL,
                meta TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE history (
                key TEXT PRIMARY KEY,
                id TEXT NOT NULL,
                site_id TEXT NOT NULL,
                title TEXT NOT NULL,
                cover_url TEXT NOT NULL,
                duration TEXT NOT NULL,
                page_url TEXT NOT NULL,
                meta TEXT NOT NULL,
                position_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE downloads (
                key TEXT PRIMARY KEY,
                id TEXT NOT NULL,
                site_id TEXT NOT NULL,
                title TEXT NOT NULL,
                cover_url TEXT NOT NULL,
                local_path TEXT NOT NULL,
                status INTEGER NOT NULL,
                progress INTEGER NOT NULL,
                total_bytes INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun itemKey(siteId: SiteId, id: String) = "${siteId.name}:$id"

    fun isFavorite(siteId: SiteId, id: String): Boolean =
        _favorites.value.any { it.siteId == siteId && it.id == id }

    fun getLastPositionMs(siteId: SiteId, id: String): Long =
        _history.value.firstOrNull { it.siteId == siteId && it.id == id }?.positionMs ?: 0L

    suspend fun toggleFavorite(item: VideoItem): Boolean = withContext(Dispatchers.IO) {
        val key = itemKey(item.siteId, item.id)
        val exists = isFavorite(item.siteId, item.id)
        if (exists) {
            writableDatabase.delete("favorites", "key = ?", arrayOf(key))
        } else {
            val cv = ContentValues().apply {
                put("key", key)
                put("id", item.id)
                put("site_id", item.siteId.name)
                put("title", item.title)
                put("cover_url", item.coverUrl)
                put("duration", item.duration)
                put("page_url", item.pageUrl)
                put("meta", item.meta)
                put("created_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        refreshFavorites()
        !exists
    }

    suspend fun upsertHistory(item: VideoItem, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("key", itemKey(item.siteId, item.id))
            put("id", item.id)
            put("site_id", item.siteId.name)
            put("title", item.title)
            put("cover_url", item.coverUrl)
            put("duration", item.duration)
            put("page_url", item.pageUrl)
            put("meta", item.meta)
            put("position_ms", positionMs)
            put("duration_ms", durationMs)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        refreshHistory()
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        writableDatabase.delete("history", null, null)
        refreshHistory()
    }

    suspend fun upsertDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("key", itemKey(record.siteId, record.id))
            put("id", record.id)
            put("site_id", record.siteId.name)
            put("title", record.title)
            put("cover_url", record.coverUrl)
            put("local_path", record.localPath)
            put("status", record.status)
            put("progress", record.progress)
            put("total_bytes", record.totalBytes)
            put("created_at", record.createdAt)
        }
        writableDatabase.insertWithOnConflict("downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        refreshDownloads()
    }

    suspend fun deleteDownload(siteId: SiteId, id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("downloads", "key = ?", arrayOf(itemKey(siteId, id)))
        refreshDownloads()
    }

    private fun refreshAll() {
        refreshFavorites()
        refreshHistory()
        refreshDownloads()
    }

    private fun refreshFavorites() {
        val list = mutableListOf<VideoItem>()
        readableDatabase.query("favorites", null, null, null, null, null, "created_at DESC").use { c ->
            while (c.moveToNext()) {
                val site = runCatching { SiteId.valueOf(c.getString(c.getColumnIndexOrThrow("site_id"))) }
                    .getOrDefault(SiteId.PORN9_VIDEO)
                list.add(
                    VideoItem(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        siteId = site,
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        coverUrl = c.getString(c.getColumnIndexOrThrow("cover_url")),
                        duration = c.getString(c.getColumnIndexOrThrow("duration")),
                        pageUrl = c.getString(c.getColumnIndexOrThrow("page_url")),
                        meta = c.getString(c.getColumnIndexOrThrow("meta"))
                    )
                )
            }
        }
        _favorites.value = list
    }

    private fun refreshHistory() {
        val list = mutableListOf<HistoryRecord>()
        readableDatabase.query("history", null, null, null, null, null, "updated_at DESC", "200").use { c ->
            while (c.moveToNext()) {
                val site = runCatching { SiteId.valueOf(c.getString(c.getColumnIndexOrThrow("site_id"))) }
                    .getOrDefault(SiteId.PORN9_VIDEO)
                list.add(
                    HistoryRecord(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        siteId = site,
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        coverUrl = c.getString(c.getColumnIndexOrThrow("cover_url")),
                        duration = c.getString(c.getColumnIndexOrThrow("duration")),
                        pageUrl = c.getString(c.getColumnIndexOrThrow("page_url")),
                        meta = c.getString(c.getColumnIndexOrThrow("meta")),
                        positionMs = c.getLong(c.getColumnIndexOrThrow("position_ms")),
                        durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        _history.value = list
    }

    private fun refreshDownloads() {
        val list = mutableListOf<DownloadRecord>()
        readableDatabase.query("downloads", null, null, null, null, null, "created_at DESC").use { c ->
            while (c.moveToNext()) {
                val site = runCatching { SiteId.valueOf(c.getString(c.getColumnIndexOrThrow("site_id"))) }
                    .getOrDefault(SiteId.PORN9_VIDEO)
                list.add(
                    DownloadRecord(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        siteId = site,
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        coverUrl = c.getString(c.getColumnIndexOrThrow("cover_url")),
                        localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
                        status = c.getInt(c.getColumnIndexOrThrow("status")),
                        progress = c.getInt(c.getColumnIndexOrThrow("progress")),
                        totalBytes = c.getLong(c.getColumnIndexOrThrow("total_bytes")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        _downloads.value = list
    }
}
