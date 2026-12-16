package com.forumsignin.helper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.SignState

@Composable
fun HomeScreen(vm: MainViewModel, onGoSites: () -> Unit, onAbout: () -> Unit) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle(initialValue = com.forumsignin.helper.AppSettings())
    val busy by vm.busy.collectAsStateWithLifecycle()

    val signed = sites.count { it.state == SignState.SIGNED || it.state == SignState.ALREADY }
    val needManual = sites.count { com.forumsignin.helper.SiteRepository.requiresManual(it) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        // 大标题（云析 Display 风格）
        Text("论坛签到助手", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("一个 App，管理你的论坛每日签到", fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        // 今日概览渐变卡片
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )))
                    .padding(20.dp)
            ) {
                Column {
                    Text("今日概览", fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$signed", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("/ ${sites.size} 站已签", fontSize = 15.sp, color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("其中 $needManual 站需手动完成（滑块 / 验证码 / 自选心情）",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // 自动签到按钮
        Button(
            onClick = { vm.signInAllAuto() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (busy) "签到中…" else "⚡ 一键自动签到（免交互站点）", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text("说明：滑块 / 验证码站点不会被自动处理，请到「站点」页手动签到。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))

        // 站点预览
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的站点（${sites.size}）", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onGoSites) { Text("管理 →") }
        }
        sites.forEach { site ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(site)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(site.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text(site.state.label + " · " + site.template.label, fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Pill(site.defaultMode.label,
                        if (site.defaultMode.name == "AUTO") MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondary)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) {
            Text("关于 / 开发基石 / 免责声明")
        }
    }
}
