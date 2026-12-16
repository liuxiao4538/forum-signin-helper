package com.forumsignin.helper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forumsignin.helper.SiteConfig

/** 彩色站点图标（云析账号页风格：彩色圆形 + 首字） */
@Composable
fun SiteAvatar(site: SiteConfig, size: Int = 44) {
    val color = runCatching { Color(android.graphics.Color.parseColor(site.colorHex)) }
        .getOrDefault(MaterialTheme.colorScheme.primary)
    Box(
        modifier = Modifier
            .size(size.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = site.name.take(1),
            color = color,
            fontSize = (size / 2.2f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** 药丸状态标签 */
@Composable
fun Pill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.16f), androidx.compose.foundation.shape.RoundedCornerShape(50)),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}
