package com.forumsignin.helper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 页面导航 */
sealed class Screen(val route: String) {
    object Home : Screen("home")       // 首页/总览
    object Sites : Screen("sites")     // 站点/签到列表
    object Records : Screen("records") // 积分/记录
    object Settings : Screen("settings")
    object About : Screen("about")
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsStore = SettingsStore(app)
    private val cookieStore = CookieStore(app)
    private val engine = SignInEngine()

    val settings = settingsStore.settings
    val siteModes = settingsStore.siteModes()
    val siteMoods = settingsStore.siteMoods()
    val siteSays = settingsStore.siteSays()

    // 已登录（有 Cookie）的站点代号集合
    private val _loggedInCodes = MutableStateFlow<Set<String>>(emptySet())
    val loggedInCodes: StateFlow<Set<String>> = _loggedInCodes.asStateFlow()

    private val _sites = MutableStateFlow(SiteRepository.sites.toList())
    val sites: StateFlow<List<SiteConfig>> = _sites.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    // 逐站心情 / 留言（从设置读取，UI 可改）
    private val _moods = MutableStateFlow<Map<String, String>>(emptyMap())
    val moods: StateFlow<Map<String, String>> = _moods.asStateFlow()
    private val _says = MutableStateFlow<Map<String, String>>(emptyMap())
    val says: StateFlow<Map<String, String>> = _says.asStateFlow()

    init {
        viewModelScope.launch {
            siteModes.collect { map ->
                map.forEach { (code, modeName) ->
                    SiteRepository.find(code)?.mode = SignMode.from(modeName)
                }
                refresh()
            }
        }
        viewModelScope.launch {
            siteMoods.collect { _moods.value = it }
        }
        viewModelScope.launch {
            siteSays.collect { _says.value = it }
        }
        refreshCookies()
    }

    private fun refresh() {
        _sites.value = SiteRepository.sites.toList()
    }

    /** 刷新已登录站点状态（登录页返回后调用） */
    fun refreshCookies() {
        _loggedInCodes.value = SiteRepository.sites
            .filter { cookieStore.has(it.code) }
            .map { it.code }
            .toSet()
        refresh()
    }

    fun hasCookie(code: String): Boolean = cookieStore.has(code)

    /** 手动导入 Cookie（用户从浏览器复制粘贴） */
    fun importCookie(code: String, cookie: String) {
        if (cookie.isBlank()) {
            _toast.value = "Cookie 不能为空"
            return
        }
        cookieStore.save(code, cookie.trim())
        refreshCookies()
        _toast.value = "Cookie 已加密保存"
    }

    /** 清除某站 Cookie */
    fun clearCookie(code: String) {
        cookieStore.remove(code)
        refreshCookies()
        _toast.value = "已清除登录态"
    }

    /** 导出全部 Cookie（供备份，调用方再加密） */
    fun exportCookies(): Map<String, String> =
        cookieStore.exportAll(SiteRepository.sites.map { it.code })

    fun setSiteMode(site: SiteConfig, mode: SignMode) {
        site.mode = mode
        refresh()
        viewModelScope.launch { settingsStore.setSiteMode(site.code, mode) }
    }

    fun setSiteMood(code: String, mood: String) {
        viewModelScope.launch { settingsStore.setSiteMood(code, mood) }
    }

    fun setSiteSay(code: String, say: String) {
        viewModelScope.launch { settingsStore.setSiteSay(code, say) }
    }

    fun setAuto(v: Boolean) = viewModelScope.launch { settingsStore.setAutoSignIn(v) }
    fun setText(v: String) = viewModelScope.launch { settingsStore.setSignText(v) }
    fun setDigits(v: Int) = viewModelScope.launch { settingsStore.setDigits(v) }
    fun setFill(v: Boolean) = viewModelScope.launch { settingsStore.setFillEnabled(v) }
    fun setUnlock(v: Boolean) = viewModelScope.launch { settingsStore.setUnlock(v) }

    /** 组装某站的最终结果文本：站点留言优先，空则用全局 D2 模板+随机后缀 */
    private fun finalSignText(code: String, globalTemplate: String, digits: Int, fill: Boolean): String {
        val perSite = _says.value[code].orEmpty()
        val template = if (perSite.isNotBlank()) perSite else globalTemplate
        return if (fill) buildSignText(template, digits) else template
    }

    /** 手动签到完成后标记该站为已签到（滑块等 WebView 手动站点回调） */
    fun markSigned(code: String) {
        val site = SiteRepository.find(code) ?: return
        site.state = SignState.SIGNED
        site.lastResult = "已完成签到（手动）"
        site.continuousDays += 1
        refreshCookies()
        _toast.value = "${site.name}：已标记为已签到"
    }

    /** 执行单个站点签到 */
    fun signIn(site: SiteConfig) = viewModelScope.launch {
        // 待适配站点：无实测规则，明确提示，不假装能签
        if (!site.ruleReady) {
            site.state = SignState.MANUAL_REQUIRED
            site.lastResult = "签到规则待适配：请到登录页手动完成，或提供该站签到页信息"
            refresh()
            _toast.value = "${site.name}：${site.lastResult}"
            return@launch
        }
        _busy.value = true
        val cookie = cookieStore.get(site.code)
        // 校准：本地没有 Cookie 却要签到，直接提示登录，不进引擎误判
        if (cookie.isBlank()) {
            site.state = SignState.NEED_LOGIN
            site.lastResult = "未登录：请先在本站完成登录并保存 Cookie"
            refresh()
            _busy.value = false
            _toast.value = "${site.name}：${site.lastResult}"
            return@launch
        }
        val st = settingsStore.settings.first()
        val mood = _moods.value[site.code].orEmpty().ifBlank { "kx" }
        val say = finalSignText(site.code, st.signTextTemplate, st.randomDigits, st.fillTextEnabled)
        val result = engine.signIn(site, cookie, mood, say)
        site.state = result.state
        site.lastResult = result.message
        if (result.state == SignState.SIGNED) site.continuousDays += 1
        refresh()
        _busy.value = false
        _toast.value = "${site.name}：${result.message}"
    }

    /** 批量自动签到（首页按钮）：只跑非手动站点 */
    fun signInAllAuto() = viewModelScope.launch {
        _busy.value = true
        var count = 0
        val st = settingsStore.settings.first()
        SiteRepository.sites.filter { it.ruleReady && !SiteRepository.requiresManual(it) }.forEach { site ->
            val cookie = cookieStore.get(site.code)
            if (cookie.isBlank()) {
                site.state = SignState.NEED_LOGIN
                site.lastResult = "未登录，跳过"
                return@forEach
            }
            val mood = _moods.value[site.code].orEmpty().ifBlank { "kx" }
            val say = finalSignText(site.code, st.signTextTemplate, st.randomDigits, st.fillTextEnabled)
            val result = engine.signIn(site, cookie, mood, say)
            site.state = result.state
            site.lastResult = result.message
            if (result.state == SignState.SIGNED) count++
        }
        refresh()
        _busy.value = false
        _toast.value = "自动签到完成：成功 $count 站"
    }

    fun clearToast() { _toast.value = null }
}
