package com.forumsignin.helper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "forum_signin_settings")

/** 全局设置（D1/D2） */
data class AppSettings(
    val autoSignIn: Boolean = true,        // 打开 App 自动签到
    val signTextTemplate: String = "每日签到",  // D2 填字模板
    val randomDigits: Int = 3,             // D2 随机位数
    val fillTextEnabled: Boolean = true,   // D2 是否启用填字
    val requireUnlockForExport: Boolean = true  // 导出凭据校验（默认建议）
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTO = booleanPreferencesKey("auto_signin")
        val TEXT = stringPreferencesKey("sign_text_template")
        val DIGITS = intPreferencesKey("random_digits")
        val FILL = booleanPreferencesKey("fill_text_enabled")
        val UNLOCK = booleanPreferencesKey("require_unlock_export")
        // 每站模式：mode_S1 / mode_S2 ...
        fun mode(code: String) = stringPreferencesKey("mode_$code")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            autoSignIn = p[Keys.AUTO] ?: true,
            signTextTemplate = p[Keys.TEXT] ?: "每日签到",
            randomDigits = p[Keys.DIGITS] ?: 3,
            fillTextEnabled = p[Keys.FILL] ?: true,
            requireUnlockForExport = p[Keys.UNLOCK] ?: true
        )
    }

    suspend fun setAutoSignIn(v: Boolean) = edit { it[Keys.AUTO] = v }
    suspend fun setSignText(v: String) = edit { it[Keys.TEXT] = v }
    suspend fun setDigits(v: Int) = edit { it[Keys.DIGITS] = v }
    suspend fun setFillEnabled(v: Boolean) = edit { it[Keys.FILL] = v }
    suspend fun setUnlock(v: Boolean) = edit { it[Keys.UNLOCK] = v }

    suspend fun setSiteMode(code: String, mode: SignMode) = edit { it[Keys.mode(code)] = mode.name }
    fun siteModes(): Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site ->
            site.code to (p[Keys.mode(site.code)] ?: site.defaultMode.name)
        }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
