package com.watch.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watch.app.AppContainer
import com.watch.app.core.storage.AppSettings
import com.watch.app.source.SiteId
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenAuth: (SiteId) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())

    var porn9Url by remember(settings.porn9VideoUrl) { mutableStateOf(settings.porn9VideoUrl) }
    var forumUrl by remember(settings.porn9ForumUrl) { mutableStateOf(settings.porn9ForumUrl) }
    var axgleUrl by remember(settings.axgleUrl) { mutableStateOf(settings.axgleUrl) }
    var pxgavUrl by remember(settings.pxgavUrl) { mutableStateOf(settings.pxgavUrl) }
    var kedouwoUrl by remember(settings.kedouwoUrl) { mutableStateOf(settings.kedouwoUrl) }

    var proxyEnabled by remember(settings.proxyEnabled) { mutableStateOf(settings.proxyEnabled) }
    var proxyHost by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPort by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }

    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 账号与会话
        item {
            SectionCard("账号与反爬验证") {
                val userLabel = if (settings.porn9UserName.isNotBlank()) "已登录：${settings.porn9UserName}" else "未登录（点击通过网页滑块登录）"
                Text(userLabel, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onOpenAuth(SiteId.PORN9_VIDEO) }) {
                        Text("91登录 / 过验证")
                    }
                    OutlinedButton(onClick = {
                        container.cookieStore.clearAll()
                        scope.launch { container.settingsStore.updatePorn9UserName("") }
                        Toast.makeText(context, "已清空全部 Cookie", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("清空 Cookie")
                    }
                }
            }
        }

        // 5 站点域名配置
        item {
            SectionCard("核心站点地址（5 站点）") {
                OutlinedTextField(
                    value = porn9Url,
                    onValueChange = { porn9Url = it },
                    label = { Text("91视频 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = forumUrl,
                    onValueChange = { forumUrl = it },
                    label = { Text("91论坛 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = axgleUrl,
                    onValueChange = { axgleUrl = it },
                    label = { Text("Axgle API 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pxgavUrl,
                    onValueChange = { pxgavUrl = it },
                    label = { Text("Pxgav 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = kedouwoUrl,
                    onValueChange = { kedouwoUrl = it },
                    label = { Text("KeDouWo 地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        scope.launch {
                            container.settingsStore.updateSiteUrls(
                                porn9Video = porn9Url,
                                porn9Forum = forumUrl,
                                axgle = axgleUrl,
                                pxgav = pxgavUrl,
                                kedouwo = kedouwoUrl
                            )
                            Toast.makeText(context, "站点地址已保存", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存站点地址")
                }
            }
        }

        // HTTP 代理设置
        item {
            SectionCard("HTTP 代理") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用 HTTP 代理")
                    Switch(checked = proxyEnabled, onCheckedChange = { proxyEnabled = it })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it },
                        label = { Text("主机 / IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = proxyPort,
                        onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("端口") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        scope.launch {
                            container.settingsStore.updateProxy(
                                enabled = proxyEnabled,
                                host = proxyHost,
                                port = proxyPort.toIntOrNull() ?: 7890
                            )
                            Toast.makeText(context, "代理配置已生效", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存代理设置")
                }
            }
        }

        // 外观与配置备份
        item {
            SectionCard("外观与配置导入导出") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AppSettings.THEME_DARK to "深色",
                        AppSettings.THEME_LIGHT to "浅色",
                        AppSettings.THEME_SYSTEM to "跟随系统"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { container.settingsStore.updateThemeMode(mode) } },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            val json = container.settingsStore.exportJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("watch_config", json))
                            Toast.makeText(context, "配置 JSON 已复制到剪贴板", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("导出配置")
                    }
                    OutlinedButton(onClick = { showImportDialog = true }) {
                        Text("导入配置")
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("导入配置 JSON") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("粘贴之前导出的 JSON...") },
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { container.settingsStore.importJson(importText) }
                            .onSuccess {
                                Toast.makeText(context, "导入成功", Toast.LENGTH_SHORT).show()
                                showImportDialog = false
                            }
                            .onFailure {
                                Toast.makeText(context, "JSON 格式错误：${it.message}", Toast.LENGTH_SHORT).show()
                            }
                    }
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
