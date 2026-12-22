package com.watch.app.core.network

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

class CookieStore(context: Context) : CookieJar {

    private val prefs = context.getSharedPreferences("watch_cookies", Context.MODE_PRIVATE)
    private val store = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostMap = store.getOrPut(url.host) { ConcurrentHashMap() }
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            if (cookie.expiresAt < now) {
                hostMap.remove(cookieKey(cookie))
            } else {
                hostMap[cookieKey(cookie)] = cookie
            }
        }
        persistToPrefs()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        store.forEach { (_, map) ->
            val iterator = map.entries.iterator()
            while (iterator.hasNext()) {
                val cookie = iterator.next().value
                if (cookie.expiresAt < now) {
                    iterator.remove()
                } else if (cookie.matches(url)) {
                    result.add(cookie)
                }
            }
        }
        return result
    }

    fun syncFromWebView(address: String, cookieHeader: String?) {
        if (address.isBlank() || cookieHeader.isNullOrBlank()) return
        val url = address.toHttpUrlOrNull() ?: return
        val list = mutableListOf<Cookie>()
        cookieHeader.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx <= 0 || idx >= part.length - 1) return@forEach
            val name = part.substring(0, idx).trim()
            val value = part.substring(idx + 1).trim()
            if (name.isEmpty() || value.isEmpty()) return@forEach
            runCatching {
                val builder = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(url.host)
                    .path("/")
                    .expiresAt(System.currentTimeMillis() + 30L * 24 * 3600 * 1000)
                if (url.isHttps) builder.secure()
                list.add(builder.build())
            }
        }
        if (list.isNotEmpty()) {
            saveFromResponse(url, list)
        }
    }

    fun getCookieValue(address: String, name: String): String {
        val url = address.toHttpUrlOrNull() ?: return ""
        val cookie = loadForRequest(url).firstOrNull { it.name == name } ?: return ""
        return runCatching { URLDecoder.decode(cookie.value, "UTF-8") }.getOrDefault(cookie.value)
    }

    fun clearAll() {
        store.clear()
        prefs.edit().clear().apply()
        runCatching {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.domain}|${cookie.path}|${cookie.name}"

    private fun persistToPrefs() {
        val array = JSONArray()
        store.values.forEach { map ->
            map.values.forEach { c ->
                array.put(
                    JSONObject().apply {
                        put("name", c.name)
                        put("value", c.value)
                        put("domain", c.domain)
                        put("path", c.path)
                        put("expiresAt", c.expiresAt)
                        put("secure", c.secure)
                        put("httpOnly", c.httpOnly)
                        put("hostOnly", c.hostOnly)
                    }
                )
            }
        }
        prefs.edit().putString("cookies_json", array.toString()).apply()
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString("cookies_json", null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val expiresAt = obj.optLong("expiresAt", 0L)
                if (expiresAt < now) continue
                val domain = obj.optString("domain")
                val builder = Cookie.Builder()
                    .name(obj.getString("name"))
                    .value(obj.getString("value"))
                    .path(obj.optString("path", "/"))
                    .expiresAt(expiresAt)
                if (obj.optBoolean("hostOnly", false)) {
                    builder.hostOnlyDomain(domain)
                } else {
                    builder.domain(domain)
                }
                if (obj.optBoolean("secure", false)) builder.secure()
                if (obj.optBoolean("httpOnly", false)) builder.httpOnly()
                val cookie = builder.build()
                val hostMap = store.getOrPut(domain) { ConcurrentHashMap() }
                hostMap[cookieKey(cookie)] = cookie
            }
        }
    }
}
