package com.forumsignin.helper

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Cookie 存储（D3 落地）。
 * - 默认加密落库、仅存本机，不上传任何服务器。
 * - 按站点代号分别保存，支持逐站导入导出与整体备份。
 * - 降级保护：极少数 ROM 上 EncryptedSharedPreferences 初始化失败时，
 *   退回普通 SharedPreferences（仍仅本机），避免闪退；此情况仅影响"静态存储加密"，
 *   数据不落云、不外发的原则不变。
 */
class CookieStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "cookies_encrypted",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        Log.w("CookieStore", "加密存储初始化失败，降级为仅本机普通存储", e)
        context.getSharedPreferences("cookies_local_fallback", Context.MODE_PRIVATE)
    }

    fun get(code: String): String = prefs.getString("cookie_$code", "") ?: ""

    fun save(code: String, cookie: String) {
        prefs.edit().putString("cookie_$code", cookie).apply()
    }

    fun remove(code: String) {
        prefs.edit().remove("cookie_$code").apply()
    }

    fun has(code: String): Boolean = get(code).isNotBlank()

    /** 导出全部（明文 Map，仅内存态；调用方负责加密成备份文件） */
    fun exportAll(codes: List<String>): Map<String, String> =
        codes.associateWith { get(it) }.filterValues { it.isNotBlank() }

    /** 从备份还原 */
    fun importAll(map: Map<String, String>) {
        prefs.edit().apply {
            map.forEach { (code, cookie) -> putString("cookie_$code", cookie) }
        }.apply()
    }
}
