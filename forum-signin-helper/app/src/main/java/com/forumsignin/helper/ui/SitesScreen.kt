@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forumsignin.helper.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.SignMode
import com.forumsignin.helper.SignState

@Composable
fun SitesScreen(vm: MainViewModel) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("站点管理", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("首批已实测站点 · 一键签 / 自己选 可随时切换", fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        sites.forEach { site ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SiteAvatar(site)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${site.code} · ${site.name}", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(site.system + " · " + site.template.label, fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Pill(site.state.label, when (site.state) {
                            SignState.SIGNED, SignState.ALREADY -> MaterialTheme.colorScheme.primary
                            SignState.NEED_LOGIN, SignState.MANUAL_REQUIRED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.secondary
                        })
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("签到模式（D1 开关）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SignMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = site.mode == mode,
                                onClick = { vm.setSiteMode(site, mode) },
                                shape = RoundedCornerShape(50),
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    if (site.hasSlider) {
                        Spacer(Modifier.height(8.dp))
                        Text("⚠ 本站含滑块验证，固定为「自己选」，WebView 手动完成。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                    if (site.lastResult.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("上次：" + site.lastResult, fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row {
                        Button(
                            onClick = { vm.signIn(site) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) { Text(if (busy) "…" else "立即签到") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { /* TODO: 打开 WebView 手动签到 / Cookie 登录 */ },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("手动 / 登录") }
                    }
                }
            }
        }
    }
}
