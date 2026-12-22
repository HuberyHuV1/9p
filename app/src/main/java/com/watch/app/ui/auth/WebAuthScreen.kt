package com.watch.app.ui.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.watch.app.AppContainer
import com.watch.app.source.SiteId
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAuthScreen(
    container: AppContainer,
    siteId: SiteId,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var targetUrl by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var syncedSuccess by remember { mutableStateOf(false) }

    LaunchedEffect(siteId) {
        val s = container.settingsStore.current()
        targetUrl = when (siteId) {
            SiteId.PORN9_VIDEO -> {
                val emailVerified = container.cookieStore.getCookieValue(s.porn9VideoUrl, "EMAILVERIFIED")
                if (emailVerified.equals("no", ignoreCase = true)) {
                    s.porn9VideoUrl + "email_verify.php"
                } else {
                    s.porn9VideoUrl + "login.php"
                }
            }
            SiteId.PORN9_FORUM -> s.porn9ForumUrl
            SiteId.AXGLE -> s.axgleUrl
            SiteId.PXGAV -> s.pxgavUrl
            SiteId.KEDOUWO -> s.kedouwoUrl
        }
    }

    fun syncCurrentCookies(url: String) {
        val cm = CookieManager.getInstance()
        cm.flush()
        val cookies = cm.getCookie(url)
        if (!cookies.isNullOrBlank()) {
            container.cookieStore.syncFromWebView(url, cookies)
            if (targetUrl.isNotBlank()) {
                container.cookieStore.syncFromWebView(targetUrl, cookies)
            }
            if (siteId == SiteId.PORN9_VIDEO) {
                val userName = container.cookieStore.getCookieValue(url, "USERNAME")
                if (userName.isNotBlank() && !syncedSuccess) {
                    syncedSuccess = true
                    scope.launch {
                        container.settingsStore.updatePorn9UserName("91账号已登录")
                    }
                    Toast.makeText(context, "登录会话已同步", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("${siteId.displayName} 登录 / 验证", fontSize = 16.sp) },
            navigationIcon = {
                IconButton(onClick = {
                    if (targetUrl.isNotBlank()) syncCurrentCookies(targetUrl)
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
            },
            actions = {
                IconButton(onClick = {
                    if (targetUrl.isNotBlank()) syncCurrentCookies(targetUrl)
                    Toast.makeText(context, "会话 Cookie 已同步", Toast.LENGTH_SHORT).show()
                    onBack()
                }) {
                    Icon(Icons.Rounded.Check, contentDescription = "完成并同步")
                }
            }
        )

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (targetUrl.isNotBlank()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    syncCurrentCookies(url)
                                }
                            }
                        }
                        loadUrl(targetUrl)
                    }
                }
            )
        }
    }
}
