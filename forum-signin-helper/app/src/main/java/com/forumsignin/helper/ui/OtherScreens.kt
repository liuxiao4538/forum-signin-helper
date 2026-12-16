@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forumsignin.helper.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.SignState

/** 积分 / 记录页 */
@Composable
fun RecordsScreen(vm: MainViewModel) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val todayGain by vm.todayGain.collectAsStateWithLifecycle()
    val totalPoints by vm.totalPoints.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var addFor by remember { mutableStateOf<String?>(null) }

    addFor?.let { code ->
        val site = sites.find { it.code == code }
        AddPointsDialog(
            title = site?.name ?: code,
            onDismiss = { addFor = null },
            onAdd = { n -> vm.addPoints(code, n); addFor = null }
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("签到记录", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("积分概览与逐站状态", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))) {
            Row(Modifier.fillMaxWidth().padding(20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("今日领取", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$todayGain", fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text("累计拥有", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$totalPoints", fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("签到成功的站点会自动解析积分；滑块站解析不到时，点站点右侧「+分」手动补录。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))

        sites.forEach { site ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(site, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(site.name, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("今日 +${site.todayGain} 分 · 累计 ${site.points} 分", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("连续 ${site.continuousDays} 天 · ${site.state.label}", fontSize = 11.sp,
                            color = if (site.state == SignState.SIGNED || site.state == SignState.ALREADY)
                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { addFor = site.code }) { Text("+分") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("注：签到状态与积分已持久化到本机，跨天自动重置签到态与今日积分。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AddPointsDialog(title: String, onDismiss: () -> Unit, onAdd: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("补录积分 · $title") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("本次获得积分（数字）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val n = text.toIntOrNull() ?: 0
                if (n > 0) onAdd(n)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/** 设置页 */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle(initialValue = com.forumsignin.helper.AppSettings())
    val sites by vm.sites.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCodes.collectAsStateWithLifecycle(emptySet())
    var showExport by remember { mutableStateOf(false) }
    val exportedText by remember(showExport) {
        mutableStateOf(
            if (showExport) {
                val map = vm.exportCookiesPlain()
                if (map.isEmpty()) "（本机暂无已保存的 Cookie）"
                else map.entries.joinToString("\n\n") { "${it.key}:\n${it.value}" }
            } else ""
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text("导出 Cookie · 测试版（明文）") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("⚠ 仅用于本机开发调试，明文显示，公开版将移除此功能。请勿外发。",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Text(exportedText, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.exportCookiesPlain() // 触发读取，实际内容显示于上方
                    Toast.makeText(context, "内容已显示，请长按复制", Toast.LENGTH_SHORT).show()
                }) { Text("知道了") }
            },
            dismissButton = { TextButton(onClick = { showExport = false }) { Text("关闭") } }
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("设置", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(20.dp))

        SettingSwitch("打开 App 自动签到", "免交互站点自动执行", s.autoSignIn, { vm.setAuto(it) })
        SettingSwitch("启用填字", "需发言站点填字（D2）", s.fillTextEnabled, { vm.setFill(it) })

        Spacer(Modifier.height(12.dp))
        Text("签名文本模板（D2）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = s.signTextTemplate, onValueChange = { vm.setText(it) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("默认：每日签到") })
        Text("将追加 ${s.randomDigits} 位随机数字。随机后缀只防内容重复，不承诺绕过风控。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(8.dp))
        Text("随机数字位数：${s.randomDigits}", fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row {
            listOf(0, 3, 4, 5).forEach { n ->
                TextButton(onClick = { vm.setDigits(n) }) { Text(if (n == s.randomDigits) "[$n]" else "$n") }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("显示 / 隐藏站点", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("关闭的站点不会出现在首页与站点列表，数据仍保留。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        sites.forEach { site ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("${site.code} · ${site.name}", Modifier.weight(1f), fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface)
                Switch(checked = site.code !in hidden,
                    onCheckedChange = { vm.setSiteHidden(site.code, !it) })
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("凭据与备份（测试版）", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Button(onClick = { showExport = true }, modifier = Modifier.fillMaxWidth()) {
            Text("导出 Cookie（测试版·明文）")
        }
        Text("手机端仍为测试阶段，导出功能用于开发调试；正式公开版会移除并恢复加密校验。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun SettingSwitch(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** 关于页 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("关于", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text("论坛签到助手 · ForumSignIn", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text("一个 App 管理多个论坛的每日签到。半自动工作台：滑块/验证码由你在内置网页手动完成，程序不自动绕过。",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text("免责声明", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text("仅限管理你本人账号与站点；Cookie 仅存本机、不上传。请遵守各站点规则，自行承担使用风险。测试版含明文导出 Cookie 功能，公开版将移除。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack, Modifier.fillMaxWidth()) { Text("返回") }
    }
}
