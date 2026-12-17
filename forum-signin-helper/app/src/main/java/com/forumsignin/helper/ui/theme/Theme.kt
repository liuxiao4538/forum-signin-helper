package com.forumsignin.helper.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 云析风格：深蓝黑底 + 蓝色主色 + 一抹冷紫做层次
private val DarkColors = darkColorScheme(
    primary = Color(0xFF6AA6FF),
    onPrimary = Color(0xFF0B0D12),
    secondary = Color(0xFF8FB8FF),
    onSecondary = Color(0xFF0B0D12),
    tertiary = Color(0xFFA792F5),
    onTertiary = Color(0xFF0B0D12),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF171920),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF22252E),
    onSurfaceVariant = Color(0xFF9AA0AC),
    outline = Color(0xFF2F3340),
    error = Color(0xFFFF6B6B)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF356FE0),
    onPrimary = Color.White,
    secondary = Color(0xFF5B8DEF),
    onSecondary = Color.White,
    tertiary = Color(0xFF7C63D8),
    onTertiary = Color.White,
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF16181D),
    surface = Color.White,
    onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFEEF1F6),
    onSurfaceVariant = Color(0xFF616775),
    outline = Color(0xFFD5D9E2),
    error = Color(0xFFD32F2F)
)

@Composable
fun ForumSignInTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
