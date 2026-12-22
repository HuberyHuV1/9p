package com.watch.app.core.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "watch_settings")

data class AppSettings(
    val porn9VideoUrl: String = "https://91porn.com/",
    val porn9ForumUrl: String = "https://f.wonderfulday28.live/",
    val axgleUrl: String = "https://api.avgle.com/",
    val pxgavUrl: String = "https://pigav.com/",
    val kedouwoUrl: String = "https://www.kedou.xxx/",
    val proxyEnabled: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 7890,
    val themeMode: Int = THEME_DARK, // 0=system, 1=light, 2=dark
    val defaultSpeed: Float = 1.0f,
    val porn9UserName: String = ""
) {
    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val PORN9_VIDEO = stringPreferencesKey("porn9_video_url")
        val PORN9_FORUM = stringPreferencesKey("porn9_forum_url")
        val AXGLE = stringPreferencesKey("axgle_url")
        val PXGAV = stringPreferencesKey("pxgav_url")
        val KEDOUWO = stringPreferencesKey("kedouwo_url")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val PORN9_USERNAME = stringPreferencesKey("porn9_username")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val defaults = AppSettings()
        AppSettings(
            porn9VideoUrl = prefs[Keys.PORN9_VIDEO] ?: defaults.porn9VideoUrl,
            porn9ForumUrl = prefs[Keys.PORN9_FORUM] ?: defaults.porn9ForumUrl,
            axgleUrl = prefs[Keys.AXGLE] ?: defaults.axgleUrl,
            pxgavUrl = prefs[Keys.PXGAV] ?: defaults.pxgavUrl,
            kedouwoUrl = prefs[Keys.KEDOUWO] ?: defaults.kedouwoUrl,
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: defaults.proxyEnabled,
            proxyHost = prefs[Keys.PROXY_HOST] ?: defaults.proxyHost,
            proxyPort = prefs[Keys.PROXY_PORT] ?: defaults.proxyPort,
            themeMode = prefs[Keys.THEME_MODE] ?: defaults.themeMode,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: defaults.defaultSpeed,
            porn9UserName = prefs[Keys.PORN9_USERNAME] ?: defaults.porn9UserName
        )
    }

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun updateSiteUrls(
        porn9Video: String? = null,
        porn9Forum: String? = null,
        axgle: String? = null,
        pxgav: String? = null,
        kedouwo: String? = null
    ) {
        val helper = AppSettings()
        context.dataStore.edit { prefs ->
            porn9Video?.let { prefs[Keys.PORN9_VIDEO] = helper.normalizeUrl(it) }
            porn9Forum?.let { prefs[Keys.PORN9_FORUM] = helper.normalizeUrl(it) }
            axgle?.let { prefs[Keys.AXGLE] = helper.normalizeUrl(it) }
            pxgav?.let { prefs[Keys.PXGAV] = helper.normalizeUrl(it) }
            kedouwo?.let { prefs[Keys.KEDOUWO] = helper.normalizeUrl(it) }
        }
    }

    suspend fun updateProxy(enabled: Boolean, host: String, port: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PROXY_ENABLED] = enabled
            prefs[Keys.PROXY_HOST] = host.trim()
            prefs[Keys.PROXY_PORT] = port
        }
    }

    suspend fun updateThemeMode(mode: Int) {
        context.dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode }
    }

    suspend fun updateDefaultSpeed(speed: Float) {
        context.dataStore.edit { prefs -> prefs[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun updatePorn9UserName(userName: String) {
        context.dataStore.edit { prefs -> prefs[Keys.PORN9_USERNAME] = userName }
    }

    suspend fun exportJson(): String {
        val s = current()
        return JSONObject().apply {
            put("porn9VideoUrl", s.porn9VideoUrl)
            put("porn9ForumUrl", s.porn9ForumUrl)
            put("axgleUrl", s.axgleUrl)
            put("pxgavUrl", s.pxgavUrl)
            put("kedouwoUrl", s.kedouwoUrl)
            put("proxyEnabled", s.proxyEnabled)
            put("proxyHost", s.proxyHost)
            put("proxyPort", s.proxyPort)
            put("themeMode", s.themeMode)
            put("defaultSpeed", s.defaultSpeed.toDouble())
        }.toString(2)
    }

    suspend fun importJson(raw: String) {
        val obj = JSONObject(raw)
        updateSiteUrls(
            porn9Video = obj.optString("porn9VideoUrl").takeIf { it.isNotBlank() },
            porn9Forum = obj.optString("porn9ForumUrl").takeIf { it.isNotBlank() },
            axgle = obj.optString("axgleUrl").takeIf { it.isNotBlank() },
            pxgav = obj.optString("pxgavUrl").takeIf { it.isNotBlank() },
            kedouwo = obj.optString("kedouwoUrl").takeIf { it.isNotBlank() }
        )
        if (obj.has("proxyEnabled")) {
            updateProxy(
                enabled = obj.optBoolean("proxyEnabled", false),
                host = obj.optString("proxyHost", ""),
                port = obj.optInt("proxyPort", 7890)
            )
        }
        if (obj.has("themeMode")) {
            updateThemeMode(obj.optInt("themeMode", AppSettings.THEME_DARK))
        }
        if (obj.has("defaultSpeed")) {
            updateDefaultSpeed(obj.optDouble("defaultSpeed", 1.0).toFloat())
        }
    }
}
