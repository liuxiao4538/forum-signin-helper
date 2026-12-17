package com.forumsignin.helper

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 页面导航 */
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Sites : Screen("sites")
    object Records : Screen("records")
    object Settings : Screen("settings")
    object About : Screen("about")
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsStore = SettingsStore(app)
    private val cookieStore = CookieStore(app)
    private val engine = SignInEngine()

    val settings = settingsStore.settings
    val hiddenCodes = settingsStore.hiddenCodes
    val siteNames = settingsStore.siteNames
    val moods = settingsStore.siteMoods()
    val says = settingsStore.siteSays()

    private val _loggedInCodes = MutableStateFlow<Set<String>>(emptySet())
    val loggedInCodes: StateFlow<Set<String>> = _loggedInCodes.asStateFlow()

    private val _sites = MutableStateFlow(SiteRepository.sites.toList())
    val sites: StateFlow<List<SiteConfig>> = _sites.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _moods = MutableStateFlow<Map<String, String>>(emptyMap())
    val moodsState: StateFlow<Map<String, String>> = _moods.asStateFlow()
    private val _says = MutableStateFlow<Map<String, String>>(emptyMap())
    val saysState: StateFlow<Map<String, String>> = _says.asStateFlow()

    // 汇总积分：今日领取 / 累计拥有
    private val _todayGain = MutableStateFlow(0)
    val todayGain: StateFlow<Int> = _todayGain.asStateFlow()
    private val _totalPoints = MutableStateFlow(0)
    val totalPoints: StateFlow<Int> = _totalPoints.asStateFlow()

    init {
        // 恢复签到存档（含跨天重置）+ 心情/留言
        viewModelScope.launch {
            settingsStore.signArchives.collect { map ->
                val today = todayStr()
                map.forEach { (code, raw) ->
                    val site = SiteRepository.find(code) ?: return@forEach
                    val a = decodeArchive(raw)
                    if (a.date == today) {
                        site.state = a.state
                        site.continuousDays = a.continuousDays
                        site.points = a.totalPoints
                        site.todayGain = a.todayGain
                        site.lastResult = if (a.state == SignState.SIGNED || a.state == SignState.ALREADY)
                            "今日已完成" else ""
                    } else {
                        // 跨天：重置签到态与今日积分，保留累计积分与连续天数
                        site.state = SignState.IDLE
                        site.todayGain = 0
                        site.lastResult = ""
                    }
                }
                recalcPoints()
                refresh()
            }
        }
        viewModelScope.launch { moods.collect { _moods.value = it } }
        viewModelScope.launch { says.collect { _says.value = it } }
        viewModelScope.launch {
            settingsStore.siteTags.collect { map ->
                SiteRepository.sites.forEach { site ->
                    val raw = map[site.code].orEmpty()
                    site.tags = if (raw.isBlank()) site.defaultTags
                                else raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
                }
                refresh()
            }
        }
        viewModelScope.launch {
            settingsStore.siteNames.collect { map ->
                SiteRepository.sites.forEach { site ->
                    val custom = map[site.code].orEmpty()
                    site.displayName = if (custom.isBlank()) site.name else custom.trim()
                }
                refresh()
            }
        }
        refreshCookies()
    }

    private fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun decodeArchive(raw: String): SignArchive {
        if (raw.isBlank()) return SignArchive()
        val p = raw.split("|")
        if (p.size < 5) return SignArchive()
        return SignArchive(
            state = SignState.from(p[0]),
            date = p[1],
            continuousDays = p[2].toIntOrNull() ?: 0,
            totalPoints = p[3].toIntOrNull() ?: 0,
            todayGain = p[4].toIntOrNull() ?: 0
        )
    }

    private fun encodeArchive(site: SiteConfig): String = listOf(
        site.state.name, todayStr(), site.continuousDays, site.points, site.todayGain
    ).joinToString("|")

    /** 持久化单站存档 */
    private fun persist(site: SiteConfig) {
        viewModelScope.launch { settingsStore.saveArchive(site.code, encodeArchive(site)) }
    }

    private fun recalcPoints() {
        _todayGain.value = SiteRepository.sites.sumOf { it.todayGain }
        _totalPoints.value = SiteRepository.sites.sumOf { it.points }
    }

    private fun refresh() { _sites.value = SiteRepository.sites.toList() }

    fun refreshCookies() {
        _loggedInCodes.value = SiteRepository.sites
            .filter { cookieStore.has(it.code) }.map { it.code }.toSet()
        refresh()
    }

    fun hasCookie(code: String): Boolean = cookieStore.has(code)

    fun importCookie(code: String, cookie: String) {
        if (cookie.isBlank()) { _toast.value = "Cookie 不能为空"; return }
        cookieStore.save(code, cookie.trim())
        refreshCookies()
        _toast.value = "Cookie 已加密保存"
    }

    fun clearCookie(code: String) {
        cookieStore.remove(code)
        refreshCookies()
        _toast.value = "已清除登录态"
    }

    /** 测试版：导出全部 Cookie 明文（仅本机调试用，公开版应移除） */
    fun exportCookiesPlain(): Map<String, String> =
        cookieStore.exportAll(SiteRepository.sites.map { it.code })

    /**
     * 测试版：把 Cookie 按站点导出为 UTF-8 文本行，供用户上传到沙箱做站点分析。
     * 仅在本机生成字符串，不联网、不上传。格式：code|name|url|cookie（cookie 里不会有 |）。
     */
    fun exportCookiesAsTxt(): String {
        val map = cookieStore.exportAll(SiteRepository.sites.map { it.code })
        val sb = StringBuilder()
        sb.appendLine("# 论坛签到助手 Cookie 导出（测试版·明文）")
        sb.appendLine("# 格式: code|name|url|cookie")
        if (map.isEmpty()) {
            sb.appendLine("# 本机暂无已保存的 Cookie")
        } else {
            SiteRepository.sites.forEach { site ->
                val c = map[site.code] ?: return@forEach
                sb.appendLine(listOf(site.code, site.name, site.url, c).joinToString("|"))
            }
        }
        return sb.toString()
    }

    /**
     * 测试版：把 Cookie 导出为 txt 写入本机「下载/Download」文件夹。
     * 使用 MediaStore（兼容 targetSdk 35 的分区存储），无需存储权限、不联网。
     * 成功返回文件名，失败返回以「失败」开头的说明。
     */
    fun saveCookiesToDownload(): String {
        val content = exportCookiesAsTxt()
        val name = "forum_cookies_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.txt"
        return try {
            val resolver = getApplication<Application>().contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return "失败：无法创建下载文件"
                resolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    ?: return "失败：无法写入下载文件"
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                java.io.File(dir, name).writeText(content, Charsets.UTF_8)
            }
            name
        } catch (e: Exception) {
            "失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun setSiteHidden(code: String, hidden: Boolean) =
        viewModelScope.launch { settingsStore.setSiteHidden(code, hidden) }

    fun renameSite(code: String, value: String) = viewModelScope.launch {
        settingsStore.setSiteName(code, value.trim())
        val site = SiteRepository.find(code) ?: return@launch
        site.displayName = if (value.isBlank()) site.name else value.trim()
        refresh()
        _toast.value = "站点名称已更新"
    }

    fun setSiteTags(code: String, tags: List<String>) = viewModelScope.launch {
        val cleaned = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        settingsStore.setSiteTags(code, cleaned.joinToString(","))
        val site = SiteRepository.find(code) ?: return@launch
        site.tags = cleaned
        refresh()
        _toast.value = "签到标签已更新"
    }

    fun resetSiteTags(code: String) = viewModelScope.launch {
        settingsStore.setSiteTags(code, "")
        val site = SiteRepository.find(code) ?: return@launch
        site.tags = site.defaultTags
        refresh()
        _toast.value = "已恢复默认标签"
    }

    fun setSiteMood(code: String, mood: String) =
        viewModelScope.launch { settingsStore.setSiteMood(code, mood) }
    fun setSiteSay(code: String, say: String) =
        viewModelScope.launch { settingsStore.setSiteSay(code, say) }

    fun setAuto(v: Boolean) = viewModelScope.launch { settingsStore.setAutoSignIn(v) }
    fun setText(v: String) = viewModelScope.launch { settingsStore.setSignText(v) }
    fun setDigits(v: Int) = viewModelScope.launch { settingsStore.setDigits(v) }
    fun setFill(v: Boolean) = viewModelScope.launch { settingsStore.setFillEnabled(v) }
    fun setUnlock(v: Boolean) = viewModelScope.launch { settingsStore.setUnlock(v) }

    private fun finalSignText(code: String, tpl: String, digits: Int, fill: Boolean): String {
        val perSite = _says.value[code].orEmpty()
        val template = if (perSite.isNotBlank()) perSite else tpl
        return if (fill) buildSignText(template, digits) else template
    }

    /**
     * 手动切换「已签/未签」标记（站点卡片新键A）。
     * 纯本地状态，不涉及网络；再次点切回未签。
     */
    fun toggleSigned(code: String) {
        val site = SiteRepository.find(code) ?: return
        val wasSigned = site.state == SignState.SIGNED || site.state == SignState.ALREADY
        if (wasSigned) {
            site.state = SignState.IDLE
            site.lastResult = "已手动标记为未签到"
        } else {
            if (site.state != SignState.SIGNED && site.state != SignState.ALREADY) {
                site.continuousDays += 1
            }
            site.state = SignState.SIGNED
            site.lastResult = "已手动标记为已签到"
        }
        persist(site)
        recalcPoints()
        refresh()
        _toast.value = "${site.displayName}：${if (wasSigned) "已切回未签到" else "已标记为已签到"}"
    }

    /**
     * 只读抓取检测（站点卡片新键B）：带 Cookie GET 签到页，判断已签 + 抓积分/金钱。
     * 决策：抓取结果为准——以网站真实状态覆盖手动标记；抓不到的字段标 null，UI 显示「—」。
     */
    fun checkSiteStatus(code: String) = viewModelScope.launch {
        val site = SiteRepository.find(code) ?: return@launch
        val cookie = cookieStore.get(code)
        _checking.value = true
        val result = engine.checkStatus(site, cookie)
        // 抓取结果为准：覆盖状态
        site.state = if (result.signed) SignState.ALREADY else SignState.IDLE
        site.lastResult = "抓取检测：" + result.detail
        // 积分：抓到才覆盖并标记为抓取来源；抓不到置 null 让 UI 显示「—」（不编造）
        if (result.points != null) {
            site.todayGain = result.points
            site.pointsFetched = true
        } else {
            site.pointsFetched = false
        }
        site.money = result.money
        site.lastCheckAt = todayStr()
        persist(site)
        recalcPoints()
        _checking.value = false
        refresh()
        _toast.value = "${site.displayName}：${result.detail}" +
                "（积分${result.points?.toString() ?: "—"} / 金钱${result.money?.toString() ?: "—"}）"
    }

    /** 记录页批量抓取：逐个带 Cookie 只读检测，统计今日签到数/积分/金钱。 */
    fun refreshAllStatus() = viewModelScope.launch {
        if (_checking.value) return@launch
        _checking.value = true
        var signedCount = 0
        val hiddenSet = hiddenCodes.first()
        SiteRepository.sites.filterNot { it.code in hiddenSet }.forEach { site ->
            val cookie = cookieStore.get(site.code)
            val result = engine.checkStatus(site, cookie)
            site.state = if (result.signed) SignState.ALREADY else SignState.IDLE
            if (result.points != null) { site.todayGain = result.points; site.pointsFetched = true }
            else site.pointsFetched = false
            site.money = result.money
            site.lastCheckAt = todayStr()
            if (result.signed) signedCount++
            persist(site)
        }
        recalcPoints()
        _checking.value = false
        refresh()
        _toast.value = "抓取完成：今日已签 $signedCount 站（抓不到的显示「—」）"
    }

    /** 手动签到完成后标记（滑块 WebView 回调）。积分未知记为 0，可在记录页补录 */
    fun markSigned(code: String) {
        val site = SiteRepository.find(code) ?: return
        if (site.state != SignState.SIGNED && site.state != SignState.ALREADY) {
            site.continuousDays += 1
        }
        site.state = SignState.SIGNED
        site.lastResult = "已完成签到（手动）"
        persist(site)
        recalcPoints()
        refreshCookies()
        _toast.value = "${site.name}：已标记为已签到"
    }

    /** 用户手动补录积分（滑块站等引擎解析不到的场景） */
    fun addPoints(code: String, delta: Int) {
        val site = SiteRepository.find(code) ?: return
        site.points += delta
        site.todayGain += delta
        persist(site)
        recalcPoints()
        refresh()
        _toast.value = "${site.name}：已记录 +$delta 积分"
    }

    fun signIn(site: SiteConfig) = viewModelScope.launch {
        if (!site.ruleReady) {
            site.state = SignState.MANUAL_REQUIRED
            site.lastResult = "签到规则待适配：请到登录页手动完成"
            persist(site)
            refresh()
            _toast.value = "${site.name}：${site.lastResult}"
            return@launch
        }
        _busy.value = true
        val cookie = cookieStore.get(site.code)
        if (cookie.isBlank()) {
            site.state = SignState.NEED_LOGIN
            site.lastResult = "未登录：请先完成登录并保存 Cookie"
            persist(site)
            refresh()
            _busy.value = false
            _toast.value = "${site.name}：${site.lastResult}"
            return@launch
        }
        val st = settingsStore.settings.first()
        val mood = _moods.value[site.code].orEmpty().ifBlank { "kx" }
        val say = finalSignText(site.code, st.signTextTemplate, st.randomDigits, st.fillTextEnabled)
        val result = engine.signIn(site, cookie, mood, say)
        onSignResult(site, result)
        _busy.value = false
    }

    /** 批量签到：规则已适配 + 非滑块站点 */
    fun signInAllAuto() = viewModelScope.launch {
        _busy.value = true
        var count = 0
        val st = settingsStore.settings.first()
        SiteRepository.sites.filter { it.ruleReady && !SiteRepository.requiresManual(it) }.forEach { site ->
            val cookie = cookieStore.get(site.code)
            if (cookie.isBlank()) {
                site.state = SignState.NEED_LOGIN
                site.lastResult = "未登录，跳过"
                persist(site)
                return@forEach
            }
            val mood = _moods.value[site.code].orEmpty().ifBlank { "kx" }
            val say = finalSignText(site.code, st.signTextTemplate, st.randomDigits, st.fillTextEnabled)
            val result = engine.signIn(site, cookie, mood, say)
            onSignResult(site, result)
            if (result.state == SignState.SIGNED) count++
        }
        _busy.value = false
        _toast.value = "自动签到完成：成功 $count 站"
    }

    private fun onSignResult(site: SiteConfig, result: SignInEngine.Result) {
        site.state = result.state
        site.lastResult = result.message
        if (result.state == SignState.SIGNED) {
            site.continuousDays += 1
            site.points += result.points
            site.todayGain += result.points
        }
        persist(site)
        recalcPoints()
        refresh()
        _toast.value = "${site.name}：${result.message}"
    }

    fun clearToast() { _toast.value = null }
}
