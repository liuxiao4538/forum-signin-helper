@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package com.forumsignin.helper.ui

import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forumsignin.helper.LoginActivity
import com.forumsignin.helper.MainViewModel
import com.forumsignin.helper.MOOD_OPTIONS
import com.forumsignin.helper.SignState
import com.forumsignin.helper.SignTags
import com.forumsignin.helper.SiteConfig
import com.forumsignin.helper.SiteRepository

@Composable
fun SitesScreen(vm: MainViewModel) {
    val allSites by vm.sites.collectAsStateWithLifecycle()
    val hidden by vm.hiddenCodes.collectAsStateWithLifecycle(emptySet())
    val sites = allSites.filterNot { it.code in hidden }
    val busy by vm.busy.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val loggedInCodes by vm.loggedInCodes.collectAsStateWithLifecycle()
    val moods by vm.moodsState.collectAsStateWithLifecycle()
    val says by vm.saysState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var cookieDialogSite by remember { mutableStateOf<SiteConfig?>(null) }
    var renameSite by remember { mutableStateOf<SiteConfig?>(null) }
    var webTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // code,name,url
    var viewMode by remember { mutableStateOf(false) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    fun expanded(site: SiteConfig): Boolean {
        val signed = site.state == SignState.SIGNED || site.state == SignState.ALREADY
        return expandedMap[site.code] ?: !signed
    }
    fun toggle(site: SiteConfig) { expandedMap[site.code] = !expanded(site) }

    // 登录 / 手动签到 / 查看签到 共用一个返回回调
    val webLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val signDone = result.data?.getBooleanExtra(LoginActivity.EXTRA_SIGN_DONE, false) ?: false
            val code = webTarget?.first
            when {
                viewMode -> vm.refreshCookies()               // 查看模式：只读，不改签到状态
                signDone && code != null -> vm.markSigned(code)
                else -> vm.refreshCookies()
            }
        }
    }

    fun openWeb(site: SiteConfig, url: String, mode: String, relogin: Boolean = false) {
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
        viewMode = mode == LoginActivity.MODE_VIEW
        webTarget = Triple(site.code, site.displayName, url)
        webLauncher.launch(
            LoginActivity.createIntent(context, site.code, site.displayName, url, relogin, mode)
        )
    }

    cookieDialogSite?.let { site ->
        CookieInputDialog(
            site = site,
            hasSaved = vm.hasCookie(site.code),
            onDismiss = { cookieDialogSite = null },
            onSave = { text -> vm.importCookie(site.code, text); cookieDialogSite = null },
            onClear = if (vm.hasCookie(site.code)) {
                { vm.clearCookie(site.code); cookieDialogSite = null }
            } else null
        )
    }
    renameSite?.let { site ->
        RenameDialog(
            current = site.displayName,
            onDismiss = { renameSite = null },
            onSave = { value -> vm.renameSite(site.code, value); renameSite = null },
            onReset = { vm.renameSite(site.code, ""); renameSite = null }
        )
    }

    val readyCount = sites.count { it.ruleReady }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        item(key = "header") {
            Text("站点管理", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
            Text("共 ${sites.size} 站 · $readyCount 站已适配 · 点站点名可改名",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
        }
        items(
            items = sites,
            // 复合 key：把影响 UI 的字段都带上，保证状态更新能重组对应卡片
            key = { s -> "${s.code}|${s.state.name}|${s.lastResult}|${s.todayGain}|${s.points}|${s.continuousDays}|${s.displayName}|${s.tags.joinToString(",")}|${s.code in loggedInCodes}" }
        ) { site -> SiteCard(
            site = site,
            loggedIn = site.code in loggedInCodes,
            isOpen = expanded(site),
            busy = busy,
            mood = moods[site.code].orEmpty().ifBlank { "kx" },
            say = says[site.code].orEmpty(),
            onToggle = { toggle(site) },
            onRename = { renameSite = site },
            onMood = { vm.setSiteMood(site.code, it) },
            onSay = { vm.setSiteSay(site.code, it) },
            onAutoSign = { vm.signIn(site) },
            onManualSign = { openWeb(site, site.signinUrl, LoginActivity.MODE_SIGN) },
            onView = { openWeb(site, site.signinUrl, LoginActivity.MODE_VIEW) },
            onLogin = { openWeb(site, site.url, LoginActivity.MODE_LOGIN, relogin = site.code in loggedInCodes) },
            onCookie = { cookieDialogSite = site },
            onToggleSigned = { vm.toggleSigned(site.code) },
            onCheck = { vm.checkSiteStatus(site.code) },
            checking = checking,
            signedManually = site.state == SignState.SIGNED || site.state == SignState.ALREADY
        ) }
    }
}

@Composable
private fun SiteCard(
    site: SiteConfig,
    loggedIn: Boolean,
    isOpen: Boolean,
    busy: Boolean,
    mood: String,
    say: String,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onMood: (String) -> Unit,
    onSay: (String) -> Unit,
    onAutoSign: () -> Unit,
    onManualSign: () -> Unit,
    onView: () -> Unit,
    onLogin: () -> Unit,
    onCookie: () -> Unit,
    onToggleSigned: () -> Unit,
    onCheck: () -> Unit,
    checking: Boolean,
    signedManually: Boolean
) {
    // 展开/收起高度过渡：内容高度变化时平滑动画，不再生硬跳变
    val arrowRotation by animateFloatAsState(
        targetValue = if (isOpen) 180f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "card_arrow"
    )
    Card(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .animateContentSize(animationSpec = tween(durationMillis = 250)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            // 卡片头：左站点名（可点改名），中间占位，右侧展开/收起（略往左留白）
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SiteAvatar(site)
                Spacer(Modifier.width(12.dp))
                Column(
                    Modifier.weight(1f).clickable { onRename() }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(site.displayName, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Edit, contentDescription = "改名",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(site.system + " · " + site.template.label, fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // 展开/收起：右侧留 8dp，避免贴最右
                Row(
                    Modifier.clickable { onToggle() }.padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▼", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(arrowRotation))
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 登录态统一以 Cookie 是否存在为准（loggedIn）：
                // 有 Cookie 时，残留的 NEED_LOGIN 状态徽章不再显示"需登录"，避免与"●已登录"矛盾。
                val effectiveState = if (loggedIn && site.state == SignState.NEED_LOGIN)
                    SignState.IDLE else site.state
                val badge = when {
                    !loggedIn && site.state == SignState.NEED_LOGIN -> "未登录"
                    !site.ruleReady && effectiveState == SignState.IDLE -> "待适配"
                    else -> effectiveState.label
                }
                Pill(badge, when (effectiveState) {
                    SignState.SIGNED, SignState.ALREADY -> MaterialTheme.colorScheme.primary
                    SignState.NEED_LOGIN, SignState.MANUAL_REQUIRED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.secondary
                })
                Spacer(Modifier.width(8.dp))
                Pill(if (loggedIn) "● 已登录" else "○ 未登录",
                    if (loggedIn) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
                site.tags.forEach { tag ->
                    Spacer(Modifier.width(6.dp))
                    Pill(SignTags.display(tag), MaterialTheme.colorScheme.secondary)
                }
            }

            if (isOpen) {
                if (!site.ruleReady) {
                    Spacer(Modifier.height(10.dp))
                    Text("⚠ 签到规则待适配" + if (site.note.isNotBlank()) "：${site.note}" else "",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    Text("可先登录保存 Cookie，再点「手动签到」在内置网页里自行完成。",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (site.ruleReady && !site.hasSlider) {
                    Spacer(Modifier.height(12.dp))
                    Text("自动签到内容", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    MoodSelector(selected = mood, onSelect = onMood)
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = say, onValueChange = onSay,
                        label = { Text("今天想说的话（留空用全局模板）") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                if (site.hasSlider) {
                    Spacer(Modifier.height(8.dp))
                    Text("⚠ 本站含滑块验证，需在内置网页手动完成。",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
                if (site.lastResult.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("上次：" + site.lastResult, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))

                val canAuto = site.ruleReady && !SiteRepository.requiresManual(site)
                val btnH = 44.dp
                // 主操作：自动签到（走引擎）/ 手动签到（跳网页自己点）—— 突出显示
                Row {
                    Button(
                        onClick = onAutoSign, enabled = !busy,
                        modifier = Modifier.weight(1f).height(btnH),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) { Text(if (busy) "…" else "自动签到", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = onManualSign, enabled = !busy,
                        modifier = Modifier.weight(1f).height(btnH),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("手动签到", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                // 次要操作：紧凑网格，减少误点、层次更清楚
                Spacer(Modifier.height(12.dp))
                Text("更多操作", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryAction(
                        label = if (signedManually) "✓ 已签" else "○ 标记已签",
                        active = signedManually, onClick = onToggleSigned
                    )
                    SecondaryAction(
                        label = if (checking) "抓取中…" else "抓取检测",
                        enabled = !checking && !busy, onClick = onCheck
                    )
                    SecondaryAction(label = "查看签到", onClick = onView)
                    SecondaryAction(
                        label = if (loggedIn) "重登·清Cookie" else "登录", onClick = onLogin
                    )
                    SecondaryAction(label = "使用 Cookie", onClick = onCookie)
                }
                if (!canAuto) {
                    Spacer(Modifier.height(8.dp))
                    Text("本站规则未适配：点「自动签到」会提示无法自动，可用手动签到或抓取检测。",
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** 次要操作小按钮：紧凑、图标感、出错色弱化 */
@Composable
private fun SecondaryAction(
    label: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            contentColor = if (active) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        modifier = Modifier.height(34.dp)
    ) { Text(label, fontSize = 12.sp) }
}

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
                DropdownMenuItem(text = { Text(label) },
                    onClick = { onSelect(value); expanded = false })
            }
        }
    }
}

@Composable
private fun RenameDialog(
    current: String, onDismiss: () -> Unit, onSave: (String) -> Unit, onReset: () -> Unit
) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义站点名称") },
        text = {
            Column {
                Text("只改 App 里显示的名字，站点网址不变。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = text, onValueChange = { text = it },
                    label = { Text("显示名称") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onSave(text) }) { Text("保存") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("恢复默认") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

@Composable
private fun CookieInputDialog(
    site: SiteConfig, hasSaved: Boolean,
    onDismiss: () -> Unit, onSave: (String) -> Unit, onClear: (() -> Unit)?
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cookie 登录 · ${site.displayName}") },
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
                TextField(value = text, onValueChange = { text = it },
                    label = { Text("Cookie 字符串") }, minLines = 3, maxLines = 5,
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onSave(text) }) { Text("保存") } },
        dismissButton = {
            Row {
                if (onClear != null) TextButton(onClick = onClear) { Text("清除") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}
