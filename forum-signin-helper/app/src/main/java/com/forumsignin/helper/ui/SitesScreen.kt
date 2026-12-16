@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forumsignin.helper.ui

import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

@Composable
fun SitesScreen(vm: MainViewModel) {
    val sites by vm.sites.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val loggedInCodes by vm.loggedInCodes.collectAsStateWithLifecycle()
    val moods by vm.moods.collectAsStateWithLifecycle()
    val says by vm.says.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var cookieDialogSite by remember { mutableStateOf<SiteConfig?>(null) }

    // 应用内登录页：返回后刷新 Cookie 状态
    val loginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            vm.refreshCookies()
            Toast.makeText(context, "登录态已更新", Toast.LENGTH_SHORT).show()
        }
    }

    /** 打开登录页；relogin=true 时先清除该域 Cookie，显示干净登录表单 */
    fun openLogin(site: SiteConfig, relogin: Boolean) {
        if (relogin) {
            // 1) 清 App 内保存的 Cookie
            vm.clearCookie(site.code)
            // 2) 清 WebView CookieManager 中该域 Cookie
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("站点管理", fontSize = 34.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("首批已实测站点 · 支持应用内登录 / Cookie 登录", fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))

        sites.forEach { site ->
            val loggedIn = site.code in loggedInCodes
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
                        // 状态徽章校准：未登录时不再显示误导性的 NEED_LOGIN 红标
                        val badge = when {
                            site.state == SignState.NEED_LOGIN && !loggedIn -> "未登录"
                            else -> site.state.label
                        }
                        Pill(badge, when (site.state) {
                            SignState.SIGNED, SignState.ALREADY -> MaterialTheme.colorScheme.primary
                            SignState.NEED_LOGIN, SignState.MANUAL_REQUIRED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.secondary
                        })
                    }
                    Spacer(Modifier.height(10.dp))
                    Pill(if (loggedIn) "● 已登录" else "○ 未登录",
                        if (loggedIn) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant)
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

                    // 自动签到输入：心情选择 + 今天想说什么（仅非滑块站点有意义）
                    if (!site.hasSlider) {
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
                        Text("⚠ 本站含滑块验证，固定「自己选」，需在登录页手动完成。",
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
