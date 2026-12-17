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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.SignState

@Composable
fun HomeScreen(vm: MainViewModel, onGoSites: () -> Unit, onAbout: () -> Unit) {
    val allSites by vm.sites.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCodes.collectAsStateWithLifecycle(emptySet())
    val sites = allSites.filterNot { it.code in hidden }
    val todayGain by vm.todayGain.collectAsStateWithLifecycle()
    val totalPoints by vm.totalPoints.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()

    val signed = sites.count { it.state == SignState.SIGNED || it.state == SignState.ALREADY }
    val needManual = sites.count { com.forumsignin.helper.SiteRepository.requiresManual(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        // 标题行 + 右上角关于入口
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("论坛签到助手", fontSize = 32.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
                Text("一个 App，管理你的论坛每日签到", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onAbout) {
                Icon(Icons.Filled.Info, contentDescription = "关于与版本",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(20.dp))

        // 今日概览：品牌渐变卡
        AppCard(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().background(brandGradient()).padding(20.dp)) {
                Column {
                    Text("今日概览", fontSize = 13.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$signed", fontSize = 44.sp, fontWeight = FontWeight.Bold,
                            color = androidx.compose.ui.graphics.Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("/ ${sites.size} 站已签", fontSize = 15.sp,
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("今日领取 $todayGain 分 · 累计 $totalPoints 分",
                        fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f))
                    Spacer(Modifier.height(2.dp))
                    Text("其中 $needManual 站需手动完成（滑块 / 待适配）",
                        fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Button(onClick = { vm.signInAllAuto() }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (busy) "签到中…" else "⚡ 一键自动签到（已适配站点）",
                fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text("说明：滑块 / 待适配站点不会被自动处理，请到「站点」页手动签到。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的站点（${sites.size}）", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onGoSites) { Text("管理 →") }
        }
        sites.forEach { site ->
            val siteSigned = site.state == SignState.SIGNED || site.state == SignState.ALREADY
            AppCard(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(site, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(site.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("${site.state.label} · 今日 +${site.todayGain} 分", fontSize = 12.sp,
                            color = if (siteSigned) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // 首页轻量签到（走引擎）/ 抓取检测（只读）
                    IconButton(onClick = { vm.signIn(site) }, enabled = !busy) {
                        Icon(Icons.Filled.Bolt, contentDescription = "签到",
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { vm.checkSiteStatus(site.code) }, enabled = !checking && !busy) {
                        Icon(Icons.Filled.Refresh, contentDescription = "抓取检测",
                            tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}
