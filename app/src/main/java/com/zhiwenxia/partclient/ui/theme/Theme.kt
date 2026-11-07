package com.zhiwenxia.partclient.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WeChatColors = lightColorScheme(
    primary = Color(0xFF07B75A),
    onPrimary = Color.White,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF191919),
    surface = Color.White,
    onSurface = Color(0xFF191919),
    surfaceVariant = Color(0xFFF5F5F5),
    outline = Color(0xFFE5E5E5)
)

@Composable
fun PartClientTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WeChatColors, typography = Typography, content = content)
}
