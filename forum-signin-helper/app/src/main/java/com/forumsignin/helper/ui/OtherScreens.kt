@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forumsignin.helper.ui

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("签到记录", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("各站点签到状态与积分概览", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        if (sites.isEmpty()) {
            Text("暂无记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        sites.forEach { site ->
            Card(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteAvatar(site, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(site.name, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("连续签到 ${site.continuousDays} 天 · 积分 ${site.points}", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("状态：${site.state.label}", fontSize = 11.sp,
                            color = if (site.state == SignState.SIGNED || site.state == SignState.ALREADY)
                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("注：换设备可通过「设置 → 数据备份」还原位点与配置（导出文件强制加密）。",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 设置页 */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle(initialValue = com.forumsignin.helper.AppSettings())
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("设置", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(20.dp))

        SettingSwitch("打开 App 自动签到", "免交互站点自动执行", s.autoSignIn, { vm.setAuto(it) })
        SettingSwitch("导出凭据时校验", "查看/导出 Cookie 时需解锁（建议开启）",
            s.requireUnlockForExport, { vm.setUnlock(it) })
        SettingSwitch("启用填字", "需发言站点填字（D2）", s.fillTextEnabled, { vm.setFill(it) })

        Spacer(Modifier.height(12.dp))
        Text("签名文本模板（D2）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = s.signTextTemplate,
            onValueChange = { vm.setText(it) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("默认：每日签到") }
        )
        Text("将追加 ${s.randomDigits} 位随机数字（如「每日签到 537」）。随机后缀只防内容重复，不承诺绕过站点风控。",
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
        Text("凭据与备份", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("账号密码 / Cookie 加密落库，仅存本机，不上传。Cookie 可逐站导入导出、全 App 数据可整体备份还原（导出强制加密、禁止明文）。",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp))
        Row(modifier = Modifier.padding(top = 8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { /* TODO: 导入备份 */ }) { Text("导入备份") }
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.OutlinedButton(onClick = { /* TODO: 导出备份 */ }) { Text("导出备份") }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.material3.Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

/** 关于页（云析关于页风格：安全条 + 技术栈 chips + 基石 + 免责声明） */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        TextButton(onClick = onBack) { Text("← 返回") }
        Text("关于", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))) {
            Text("账号 / Cookie 加密落库，仅存本机。所有签到在你自己的站点、自己的账号完成。",
                Modifier.padding(16.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))

        AboutCard("技术栈") {
            val chips = listOf("Kotlin", "Compose", "Material 3", "OkHttp", "Coil", "DataStore", "WebView")
            androidx.compose.foundation.layout.FlowRow {
                chips.forEach { Pill(it, MaterialTheme.colorScheme.secondary) }
            }
        }
        Spacer(Modifier.height(12.dp))
        AboutCard("开发基石（最高约束）") {
            listOf(
                "1. 只做论坛积分/点数的签到与领取",
                "2. 只解析网站代码实现签到逻辑",
                "3. 成人广告一律无视，交给广告屏蔽插件",
                "4. 功能克制，不扩展非签到功能"
            ).forEach { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 3.dp)) }
        }
        Spacer(Modifier.height(12.dp))
        AboutCard("免责声明") {
            Text("个人学习交流用途，风险自担。滑块/验证码不做自动绕过；自动点广告刷积分可能违反论坛规则，是否使用由你决定。",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(20.dp))
        Text("论坛签到助手 v1.0（ForumSignIn 1.0）", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("首批站点：S1 天使动漫 · S2 ZMX · S5 老王", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
