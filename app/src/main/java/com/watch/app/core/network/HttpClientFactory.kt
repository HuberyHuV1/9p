package com.watch.app.core.network

import android.content.Context
import android.webkit.WebSettings
import com.watch.app.core.storage.AppSettings
import com.watch.app.core.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class HttpClientFactory(
    context: Context,
    val cookieStore: CookieStore,
    private val settingsStore: SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    val userAgent: String = runCatching {
        WebSettings.getDefaultUserAgent(context)
    }.getOrDefault(
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    )

    init {
        scope.launch {
            settingsStore.settingsFlow.collectLatest { latestSettings = it }
        }
    }

    private val dynamicProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            val s = latestSettings
            if (s.proxyEnabled && s.proxyHost.isNotBlank() && s.proxyPort in 1..65535) {
                return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(s.proxyHost, s.proxyPort)))
            }
            return listOf(Proxy.NO_PROXY)
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieStore)
        .proxySelector(dynamicProxySelector)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", userAgent)
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
                .build()
            chain.proceed(req)
        }
        .build()

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code == 403 && body.contains("cloudflare", ignoreCase = true)) {
                throw CloudflareChallengeException(url, "触发 Cloudflare 验证，请点击右上角「验证/登录」通过人机校验")
            }
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${resp.message}")
            }
            body
        }
    }

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val formBody = FormBody.Builder().apply {
            form.forEach { (k, v) -> add(k, v) }
        }.build()
        val builder = Request.Builder().url(url).post(formBody)
        headers.forEach { (k, v) -> builder.header(k, v) }
        okHttpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${resp.message}")
            resp.body?.string().orEmpty()
        }
    }

    suspend fun resolveRedirectLocation(url: String): String = withContext(Dispatchers.IO) {
        val noRedirectClient = okHttpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        noRedirectClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            resp.header("Location") ?: url
        }
    }

    fun randomIp(): String =
        "${Random.nextInt(1, 254)}.${Random.nextInt(0, 255)}.${Random.nextInt(0, 255)}.${Random.nextInt(1, 254)}"
}

class CloudflareChallengeException(val url: String, message: String) : IOException(message)
