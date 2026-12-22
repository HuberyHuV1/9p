package com.watch.app.core.download

import android.content.Context
import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.DownloadRecord
import com.watch.app.core.storage.WatchDatabase
import com.watch.app.source.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class WatchDownloadManager(
    private val context: Context,
    private val http: HttpClientFactory,
    private val db: WatchDatabase
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private fun downloadDir(): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "videos")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun startDownload(item: VideoItem, streamUrl: String) {
        val key = "${item.siteId.name}:${item.id}"
        if (activeJobs[key]?.isActive == true) return

        val safeName = "${item.siteId.name}_${item.id}".replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".mp4"
        val targetFile = File(downloadDir(), safeName)

        activeJobs[key] = scope.launch {
            val now = System.currentTimeMillis()
            val initial = DownloadRecord(
                id = item.id,
                siteId = item.siteId,
                title = item.title,
                coverUrl = item.coverUrl,
                localPath = targetFile.absolutePath,
                status = DownloadRecord.STATUS_DOWNLOADING,
                progress = 0,
                totalBytes = 0L,
                createdAt = now
            )
            db.upsertDownload(initial)

            try {
                val request = Request.Builder().url(streamUrl).get().build()
                http.okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                    val body = resp.body ?: throw Exception("Empty response")
                    val total = body.contentLength()
                    var downloaded = 0L
                    var lastProgress = -1

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                                if (pct != lastProgress && pct % 2 == 0) {
                                    lastProgress = pct
                                    db.upsertDownload(
                                        initial.copy(
                                            progress = pct,
                                            totalBytes = if (total > 0) total else downloaded
                                        )
                                    )
                                }
                            }
                        }
                    }

                    db.upsertDownload(
                        initial.copy(
                            status = DownloadRecord.STATUS_COMPLETED,
                            progress = 100,
                            totalBytes = targetFile.length()
                        )
                    )
                }
            } catch (_: Exception) {
                db.upsertDownload(
                    initial.copy(status = DownloadRecord.STATUS_FAILED)
                )
            } finally {
                activeJobs.remove(key)
            }
        }
    }

    fun removeDownload(record: DownloadRecord) {
        val key = "${record.siteId.name}:${record.id}"
        activeJobs.remove(key)?.cancel()
        scope.launch {
            runCatching { File(record.localPath).delete() }
            db.deleteDownload(record.siteId, record.id)
        }
    }
}
