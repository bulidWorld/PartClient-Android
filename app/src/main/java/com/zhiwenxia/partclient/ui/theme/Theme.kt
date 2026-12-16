package com.zhiwenxia.partclient.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WeChatColors = lightColorScheme(
    primary = Color(0xFF398C77),
    secondary = Color(0xFF2C7965),
    primaryContainer = Color(0xFFE7F4EF),
    onPrimaryContainer = Color(0xFF2C7965),
    secondaryContainer = Color(0xFFE7F4EF),
    onSecondaryContainer = Color(0xFF2C7965),
    tertiary = Color(0xFF646B75),
    onTertiary = Color.White,
    onPrimary = Color.White,
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF20252E),
    surface = Color.White,
    onSurface = Color(0xFF20252E),
    surfaceVariant = Color(0xFFF0F2F5),
    onSurfaceVariant = Color(0xFF646B75),
    outline = Color(0xFFE6E9ED)
)

@Composable
fun PartClientTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WeChatColors, typography = Typography, content = content)
}
