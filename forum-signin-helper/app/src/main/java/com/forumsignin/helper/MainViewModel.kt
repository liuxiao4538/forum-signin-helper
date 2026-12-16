package com.forumsignin.helper

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    // 已登录（有 Cookie）的站点代号集合
    private val _loggedInCodes = MutableStateFlow<Set<String>>(emptySet())
    val loggedInCodes: StateFlow<Set<String>> = _loggedInCodes.asStateFlow()

    private val _sites = MutableStateFlow(SiteRepository.sites.toList())
    val sites: StateFlow<List<SiteConfig>> = _sites.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    init {
        // 载入用户保存的每站模式
        viewModelScope.launch {
            siteModes.collect { map ->
                map.forEach { (code, modeName) ->
                    SiteRepository.find(code)?.mode = SignMode.from(modeName)
                }
                refresh()
            }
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

    fun setAuto(v: Boolean) = viewModelScope.launch { settingsStore.setAutoSignIn(v) }
    fun setText(v: String) = viewModelScope.launch { settingsStore.setSignText(v) }
    fun setDigits(v: Int) = viewModelScope.launch { settingsStore.setDigits(v) }
    fun setFill(v: Boolean) = viewModelScope.launch { settingsStore.setFillEnabled(v) }
    fun setUnlock(v: Boolean) = viewModelScope.launch { settingsStore.setUnlock(v) }

    /** 执行单个站点签到 */
    fun signIn(site: SiteConfig) = viewModelScope.launch {
        _busy.value = true
        val result = engine.signIn(site)
        site.state = result.state
        site.lastResult = result.message
        if (result.state == SignState.SIGNED) {
            site.continuousDays += 1
        }
        refresh()
        _busy.value = false
        _toast.value = "${site.name}：${result.message}"
    }

    /** 批量自动签到（首页按钮）：只跑非手动站点 */
    fun signInAllAuto() = viewModelScope.launch {
        _busy.value = true
        var count = 0
        SiteRepository.sites.filter { !SiteRepository.requiresManual(it) }.forEach { site ->
            val result = engine.signIn(site)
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
