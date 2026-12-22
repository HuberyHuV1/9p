package com.watch.app

import android.content.Context
import com.watch.app.core.download.WatchDownloadManager
import com.watch.app.core.network.CookieStore
import com.watch.app.core.network.HttpClientFactory
import com.watch.app.core.storage.SettingsStore
import com.watch.app.core.storage.WatchDatabase
import com.watch.app.source.AxgleSource
import com.watch.app.source.KeDouWoSource
import com.watch.app.source.Porn9ForumSource
import com.watch.app.source.Porn9VideoSource
import com.watch.app.source.PxgavSource
import com.watch.app.source.SiteId
import com.watch.app.source.VideoSource

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val settingsStore = SettingsStore(appContext)
    val cookieStore = CookieStore(appContext)
    val http = HttpClientFactory(appContext, cookieStore, settingsStore)
    val database = WatchDatabase(appContext)
    val downloadManager = WatchDownloadManager(appContext, http, database)

    val porn9VideoSource = Porn9VideoSource(http, settingsStore)
    val axgleSource = AxgleSource(http, settingsStore)
    val pxgavSource = PxgavSource(http, settingsStore)
    val kedouwoSource = KeDouWoSource(http, settingsStore)
    val porn9ForumSource = Porn9ForumSource(http, settingsStore)

    val videoSources: List<VideoSource> = listOf(
        porn9VideoSource,
        axgleSource,
        pxgavSource,
        kedouwoSource
    )

    fun videoSourceOf(siteId: SiteId): VideoSource = when (siteId) {
        SiteId.PORN9_VIDEO -> porn9VideoSource
        SiteId.AXGLE -> axgleSource
        SiteId.PXGAV -> pxgavSource
        SiteId.KEDOUWO -> kedouwoSource
        SiteId.PORN9_FORUM -> porn9VideoSource
    }
}
