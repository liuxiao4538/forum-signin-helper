@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forumsignin.helper.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateListOf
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
import com.forumsignin.helper.SignTags
import com.forumsignin.helper.SiteConfig

/** 积分 / 记录页 */
@Composable
fun RecordsScreen(vm: MainViewModel) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    var addFor by remember { mutableStateOf<String?>(null) }

    addFor?.let { code ->
        val site = sites.find { it.code == code }
        AddPointsDialog(
            title = site?.displayName ?: code,
            onDismiss = { addFor = null },
            onAdd = { n -> vm.addPoints(code, n); addFor = null }
        )
    }

    // 今日统计：已签站数 / 积分合计 / 金钱合计；抓不到的站不计入合计并单独标注
    val signedCount = sites.count { it.state == SignState.SIGNED || it.state == SignState.ALREADY }
    val hasFetched = sites.any { it.pointsFetched || it.lastCheckAt.isNotBlank() }
    val pointSum = sites.filter { it.pointsFetched }.sumOf { it.todayGain }
    val moneyVals = sites.mapNotNull { it.money }
    val moneySum = if (moneyVals.isNotEmpty()) moneyVals.sum() else null

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("签到记录", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("实时抓取各站签到状态与积分/金钱", fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        // 实时抓取按钮
        Button(
            onClick = { vm.refreshAllStatus() }, enabled = !checking,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (checking) "正在抓取各站…" else "⟳ 实时抓取今日数据") }
        Spacer(Modifier.height(8.dp))
        Text("带 Cookie 只读打开各站签到页抓取，不提交签到。抓不到的显示「—」，不编造数值。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        // 今日统计条
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("今日已签", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$signedCount 站", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text("今日积分", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (hasFetched) "+$pointSum" else "—", fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text("今日金钱", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(moneySum?.toString() ?: "—", fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("积分/金钱合计仅统计成功抓取的站点；各站货币名称不同（KFB/金币/酱油等）。",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))

        sites.forEach { site ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(site, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(site.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface)
                        val gainText = if (site.pointsFetched) "今日 +${site.todayGain} 分" else "今日积分 —"
                        val moneyText = site.money?.let { " · 金钱 $it" } ?: ""
                        Text("$gainText$moneyText · 累计 ${site.points} 分", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val src = if (site.lastCheckAt.isNotBlank()) "抓取于 ${site.lastCheckAt}" else "未抓取/手动记录"
                        Text("连续 ${site.continuousDays} 天 · ${site.state.label} · $src", fontSize = 11.sp,
                            color = if (site.state == SignState.SIGNED || site.state == SignState.ALREADY)
                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { addFor = site.code }) { Text("+分") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("注：签到状态与积分已持久化到本机，跨天自动重置签到态与今日积分。抓取结果以网站为准，会覆盖手动标记。",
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
fun SettingsScreen(vm: MainViewModel, onAbout: () -> Unit = {}) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle(initialValue = com.forumsignin.helper.AppSettings())
    val sites by vm.sites.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCodes.collectAsStateWithLifecycle(emptySet())
    var tagEditSite by remember { mutableStateOf<SiteConfig?>(null) }

    tagEditSite?.let { site ->
        TagEditDialog(
            site = site,
            onDismiss = { tagEditSite = null },
            onSave = { tags -> vm.setSiteTags(site.code, tags); tagEditSite = null },
            onReset = { vm.resetSiteTags(site.code); tagEditSite = null }
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("设置", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(16.dp))

        // 关于与版本入口（醒目，避免藏在首页底部）
        AppCard(Modifier.fillMaxWidth().clickable { onAbout() }) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("关于与版本", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("v2.5 · 源码 / Releases / 免责声明", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(16.dp))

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
        Text("关闭的站点不会出现在首页与站点列表，数据仍保留。开关变灰=已隐藏，属正常显示。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        sites.forEach { site ->
            val isHidden = site.code in hidden
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${site.code} · ${site.displayName}", fontSize = 14.sp,
                        color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface)
                    if (isHidden) {
                        Text("已隐藏", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
                Switch(checked = !isHidden,
                    onCheckedChange = { vm.setSiteHidden(site.code, !it) })
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("签到方式标签", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("按站点签到方式标注：表情 / 文字 / 滑块 / 一键 / 验证；也可自定义。标签仅作提示，不影响签到。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        sites.forEach { site ->
            Row(Modifier.fillMaxWidth().clickable { tagEditSite = site }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${site.code} · ${site.displayName}", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(if (site.tags.isEmpty()) "（无标签）" else site.tags.joinToString("  ") { SignTags.display(it) },
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("编辑 ›", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("凭据与备份（测试版）", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Button(onClick = {
            val name = vm.saveCookiesToDownload()
            val msg = if (name.startsWith("失败")) name else "已导出到 下载/$name"
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }, modifier = Modifier.fillMaxWidth()) {
            Text("导出 Cookie 到下载文件夹（测试版·明文 txt）")
        }
        Text("明文 txt 保存到本机「下载」文件夹，供你上传到电脑做站点分析；含登录凭据，请勿外发。正式公开版会移除此功能。",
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

/** 签到方式标签编辑：标准标签点击增删 + 自定义文字标签 */
@Composable
private fun TagEditDialog(
    site: SiteConfig,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit
) {
    val selected = remember { mutableStateListOf(*site.tags.toTypedArray()) }
    var custom by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("签到方式标签 · ${site.displayName}") },
        text = {
            Column {
                Text("点击切换内置标签；下方可添加自定义标签。仅作提示，不影响签到。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text("内置标签：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    SignTags.STANDARD.forEach { tag ->
                        val on = tag.code in selected
                        TextButton(onClick = {
                            if (on) selected.remove(tag.code) else selected.add(tag.code)
                        }) {
                            Text((if (on) "✓ " else "+ ") + SignTags.display(tag.code),
                                color = if (on) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("当前标签（点 × 删除）：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    selected.forEach { tag ->
                        TextButton(onClick = { selected.remove(tag) }) {
                            Text(SignTags.display(tag) + " ×",
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (selected.isEmpty()) {
                        Text("（无）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = custom, onValueChange = { custom = it },
                    label = { Text("自定义标签") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    val v = custom.trim()
                    if (v.isNotBlank() && v !in selected) { selected.add(v); custom = "" }
                }) { Text("添加自定义标签") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selected.toList()) }) { Text("保存") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("恢复默认") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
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
                Text("版本与更新", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text("当前版本：v2.5（测试版 · debug）", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("源码与更新：github.com/liuxiao4538/forum-signin-helper",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("下载更新：该仓库 Releases 页面（ForumSignIn-v*.apk）",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
