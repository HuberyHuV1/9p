package com.watch.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.watch.app.core.storage.AppSettings

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF5E7E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4A1826),
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = Color(0xFF7CC6FE),
    onSecondary = Color(0xFF002438),
    background = Color(0xFF0E0F13),
    onBackground = Color(0xFFECEEF4),
    surface = Color(0xFF15171E),
    onSurface = Color(0xFFECEEF4),
    surfaceVariant = Color(0xFF1F222C),
    onSurfaceVariant = Color(0xFFA2A8B8),
    outline = Color(0xFF2D313F)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFE03A5C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF3E0015),
    secondary = Color(0xFF006494),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF16181F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16181F),
    surfaceVariant = Color(0xFFEBEEF5),
    onSurfaceVariant = Color(0xFF565D6E),
    outline = Color(0xFFD5DAE5)
)

@Composable
fun WatchTheme(
    themeMode: Int = AppSettings.THEME_DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppSettings.THEME_LIGHT -> false
        AppSettings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content
    )
}
