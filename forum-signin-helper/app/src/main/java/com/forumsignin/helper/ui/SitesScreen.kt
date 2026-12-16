@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forumsignin.helper.ui

import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.forumsignin.helper.LoginActivity
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.MOOD_OPTIONS
import com.forumsignin.helper.SignMode
import com.forumsignin.helper.SignState
import com.forumsignin.helper.SiteConfig
import com.forumsignin.helper.SiteRepository

@Composable
fun SitesScreen(vm: MainViewModel) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val loggedInCodes by vm.loggedInCodes.collectAsStateWithLifecycle()
    val moods by vm.moods.collectAsStateWithLifecycle()
    val says by vm.says.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var cookieDialogSite by remember { mutableStateOf<SiteConfig?>(null) }
    // 当前正在手动签到的站点代号（供 signLauncher 回调定位）
    var signTargetCode by remember { mutableStateOf<String?>(null) }
    // 每站展开状态：null 表示用默认值（已签到默认收起）
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    fun expanded(site: SiteConfig): Boolean {
        val signed = site.state == SignState.SIGNED || site.state == SignState.ALREADY
        return expandedMap[site.code] ?: !signed
    }
    fun toggle(site: SiteConfig) { expandedMap[site.code] = !expanded(site) }

    // 登录页返回：刷新 Cookie 状态
    val loginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            vm.refreshCookies()
            Toast.makeText(context, "登录态已更新", Toast.LENGTH_SHORT).show()
        }
    }

    // 手动签到页返回：若用户点了「标记已签」，把该站置为已签到
    val signLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val signDone = result.data?.getBooleanExtra(LoginActivity.EXTRA_SIGN_DONE, false) ?: false
            val code = signTargetCode
            if (signDone && code != null) {
                vm.markSigned(code)
            } else {
                vm.refreshCookies()
            }
        }
    }

    /** 打开登录页；relogin=true 时先清 Cookie，显示干净登录表单 */
    fun openLogin(site: SiteConfig, relogin: Boolean) {
        if (relogin) {
            vm.clearCookie(site.code)
            runCatching {
                val cm = CookieManager.getInstance()
                val raw = cm.getCookie(site.url) ?: ""
                raw.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { kv ->
                    val name = kv.substringBefore("=")
                    cm.setCookie(site.url, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                }
                cm.flush()
            }
        }
        loginLauncher.launch(
            LoginActivity.createIntent(context, site.code, site.name, site.url, relogin)
        )
    }

    /** 打开应用内手动签到页（滑块/验证码/选心情由用户在网页里完成） */
    fun openManualSign(site: SiteConfig) {
        signTargetCode = site.code
        signLauncher.launch(
            LoginActivity.createIntent(
                context, site.code, site.name, site.signinUrl,
                relogin = false, mode = LoginActivity.MODE_SIGN
            )
        )
    }

    cookieDialogSite?.let { site ->
        CookieInputDialog(
            site = site,
            hasSaved = vm.hasCookie(site.code),
            onDismiss = { cookieDialogSite = null },
            onSave = { text ->
                vm.importCookie(site.code, text)
                cookieDialogSite = null
            },
            onClear = if (vm.hasCookie(site.code)) {
                { vm.clearCookie(site.code); cookieDialogSite = null }
            } else null
        )
    }

    val readyCount = sites.count { it.ruleReady }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("站点管理", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("共 ${sites.size} 站 · $readyCount 站已实测规则 · 支持应用内登录 / Cookie 登录",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        sites.forEach { site ->
            val loggedIn = site.code in loggedInCodes
            val isOpen = expanded(site)
            // 已签到站点走主色徽章，待适配站点单独标注
            val badge = when {
                site.state == SignState.NEED_LOGIN && !loggedIn -> "未登录"
                !site.ruleReady && site.state == SignState.IDLE -> "待适配"
                else -> site.state.label
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    // —— 卡片头：点击整行收起/展开 ——
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { toggle(site) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SiteAvatar(site)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${site.code} · ${site.name}", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(site.system + " · " + site.template.label, fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Pill(badge, when (site.state) {
                            SignState.SIGNED, SignState.ALREADY -> MaterialTheme.colorScheme.primary
                            SignState.NEED_LOGIN, SignState.MANUAL_REQUIRED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.secondary
                        })
                        Spacer(Modifier.width(6.dp))
                        Text(if (isOpen) "▲" else "▼", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (isOpen) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill(if (loggedIn) "● 已登录" else "○ 未登录",
                                if (loggedIn) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            if (site.hasSlider) {
                                Pill("滑块", MaterialTheme.colorScheme.secondary)
                            }
                        }

                        // 待适配站点：明确说明规则未实测，不假装能签
                        if (!site.ruleReady) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "⚠ 签到规则待适配" + if (site.note.isNotBlank()) "：${site.note}" else "",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.error
                            )
                            Text("可先登录保存 Cookie，再点「手动签到」在内置网页里自行完成。",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // 已实测站点才显示一键/自己选开关与心情留言（滑块固定手动）
                        if (site.ruleReady && !site.hasSlider) {
                            Spacer(Modifier.height(12.dp))
                            Text("签到模式（D1 开关）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SignMode.entries.forEach { mode ->
                                    SegmentedButton(
                                        selected = site.mode == mode,
                                        onClick = { vm.setSiteMode(site, mode) },
                                        shape = RoundedCornerShape(50),
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("自动签到内容", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            MoodSelector(
                                selected = moods[site.code].orEmpty().ifBlank { "kx" },
                                onSelect = { vm.setSiteMood(site.code, it) }
                            )
                            Spacer(Modifier.height(8.dp))
                            TextField(
                                value = says[site.code].orEmpty(),
                                onValueChange = { vm.setSiteSay(site.code, it) },
                                label = { Text("今天想说的话（留空用全局模板）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (site.hasSlider) {
                            Spacer(Modifier.height(8.dp))
                            Text("⚠ 本站含滑块验证，固定「自己选」，需在内置网页手动完成。",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                        }
                        if (site.lastResult.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("上次：" + site.lastResult, fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(12.dp))

                        val canAuto = site.ruleReady && !SiteRepository.requiresManual(site)
                        Row {
                            Button(
                                onClick = { if (canAuto) vm.signIn(site) else openManualSign(site) },
                                enabled = !busy,
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) { Text(if (busy) "…" else if (canAuto) "立即签到" else "手动签到") }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { openLogin(site, relogin = loggedIn) },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(if (loggedIn) "重新登录" else "登录") }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { cookieDialogSite = site },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("使用 Cookie 登录") }
                    }
                }
            }
        }
    }
}

/** 心情下拉选择（dsu_paulsign 常见心情，值需按本站核实） */
@Composable
private fun MoodSelector(selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = MOOD_OPTIONS.find { it.first == selected }?.second ?: "开心"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        TextField(
            value = currentLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text("签到心情") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MOOD_OPTIONS.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { onSelect(value); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun CookieInputDialog(
    site: SiteConfig,
    hasSaved: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClear: (() -> Unit)?
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cookie 登录 · ${site.name}") },
        text = {
            Column {
                Text("粘贴该站点登录后浏览器中的 Cookie 字符串，加密保存于本机。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (hasSaved) {
                    Spacer(Modifier.height(6.dp))
                    Text("当前已有 Cookie（留空并保存不会覆盖）。",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Cookie 字符串") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text) }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onClear != null) TextButton(onClick = onClear) { Text("清除") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}
