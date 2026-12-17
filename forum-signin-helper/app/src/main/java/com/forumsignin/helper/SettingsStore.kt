package com.forumsignin.helper

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "forum_signin_settings")

/** 全局设置（D2：填字；D3：导出校验） */
data class AppSettings(
    val autoSignIn: Boolean = true,
    val signTextTemplate: String = "每日签到",
    val randomDigits: Int = 3,
    val fillTextEnabled: Boolean = true,
    val requireUnlockForExport: Boolean = false  // 测试版默认关，方便导出 Cookie 调试
)

/** 单站签到存档：状态 + 日期 + 积分。跨天由 loadSignArchive 重置签到态。 */
data class SignArchive(
    val state: SignState = SignState.IDLE,
    val date: String = "",        // yyyy-MM-dd，最后签到日期
    val continuousDays: Int = 0,
    val totalPoints: Int = 0,
    val todayGain: Int = 0
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTO = booleanPreferencesKey("auto_signin")
        val TEXT = stringPreferencesKey("sign_text_template")
        val DIGITS = intPreferencesKey("random_digits")
        val FILL = booleanPreferencesKey("fill_text_enabled")
        val UNLOCK = booleanPreferencesKey("require_unlock_export")
        val HIDDEN = stringSetPreferencesKey("hidden_sites")
        // 每站自定义显示名
        fun name(code: String) = stringPreferencesKey("cname_$code")
        // 每站签到方式标签（逗号分隔；null/空串=用内置 defaultTags）
        fun tags(code: String) = stringPreferencesKey("tags_$code")
        // 每站签到存档：arc_S1 = "状态|日期|连续|累计积分|今日积分"
        fun arc(code: String) = stringPreferencesKey("arc_$code")
        // 每站心情/留言（保留，D1 模式键已弃用不再读写）
        fun mood(code: String) = stringPreferencesKey("mood_$code")
        fun say(code: String) = stringPreferencesKey("say_$code")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            autoSignIn = p[Keys.AUTO] ?: true,
            signTextTemplate = p[Keys.TEXT] ?: "每日签到",
            randomDigits = p[Keys.DIGITS] ?: 3,
            fillTextEnabled = p[Keys.FILL] ?: true,
            requireUnlockForExport = p[Keys.UNLOCK] ?: false
        )
    }

    suspend fun setAutoSignIn(v: Boolean) = edit { it[Keys.AUTO] = v }
    suspend fun setSignText(v: String) = edit { it[Keys.TEXT] = v }
    suspend fun setDigits(v: Int) = edit { it[Keys.DIGITS] = v }
    suspend fun setFillEnabled(v: Boolean) = edit { it[Keys.FILL] = v }
    suspend fun setUnlock(v: Boolean) = edit { it[Keys.UNLOCK] = v }

    /** 隐藏站点代号集合 */
    val hiddenCodes: Flow<Set<String>> = context.dataStore.data.map { p ->
        p[Keys.HIDDEN] ?: emptySet()
    }
    suspend fun setHiddenCodes(codes: Set<String>) = edit { it[Keys.HIDDEN] = codes }
    suspend fun setSiteHidden(code: String, hidden: Boolean) = edit { p ->
        val cur = p[Keys.HIDDEN] ?: emptySet()
        p[Keys.HIDDEN] = if (hidden) cur + code else cur - code
    }

    /** 每站自定义显示名（空串=用默认名） */
    val siteNames: Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site -> site.code to (p[Keys.name(site.code)] ?: "") }
    }
    suspend fun setSiteName(code: String, value: String) = edit { it[Keys.name(code)] = value }

    /** 每站签到方式标签（原始逗号串，空串=恢复默认标签） */
    val siteTags: Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site -> site.code to (p[Keys.tags(site.code)] ?: "") }
    }
    suspend fun setSiteTags(code: String, value: String) = edit { it[Keys.tags(code)] = value }

    /** 签到存档（原始字符串），ViewModel 负责解析与跨天重置 */
    val signArchives: Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site -> site.code to (p[Keys.arc(site.code)] ?: "") }
    }
    suspend fun saveArchive(code: String, raw: String) = edit { it[Keys.arc(code)] = raw }

    suspend fun setSiteMood(code: String, mood: String) = edit { it[Keys.mood(code)] = mood }
    fun siteMoods(): Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site -> site.code to (p[Keys.mood(site.code)] ?: "kx") }
    }

    suspend fun setSiteSay(code: String, say: String) = edit { it[Keys.say(code)] = say }
    fun siteSays(): Flow<Map<String, String>> = context.dataStore.data.map { p ->
        SiteRepository.sites.associate { site -> site.code to (p[Keys.say(site.code)] ?: "") }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
