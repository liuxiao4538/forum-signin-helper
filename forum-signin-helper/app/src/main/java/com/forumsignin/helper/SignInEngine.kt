package com.forumsignin.helper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 签到规则引擎（骨架版）。
 *
 * 设计原则（引自交接手册）：
 * - 按插件模板分派：dsu_paulsign / lk_sign / custom。
 * - 只解析网页代码判断"成功/已签"，用实测关键字判定。
 * - 滑块/验证码站点不自动绕过，交给 WebView 手动。
 * - 签名档随机数字：只防内容重复，不承诺绕过风控。
 *
 * 注意：本引擎是"可运行的框架"。真正能否签成功，取决于用户在本 App
 * 内保存的登录态 Cookie；没有有效登录态时返回 NEED_LOGIN，不代登录。
 */
class SignInEngine(
    private val client: OkHttpClient = OkHttpClient()
) {

    data class Result(
        val state: SignState,
        val message: String
    )

    /** 对单个站点执行签到（仅 AUTO 站点调用） */
    suspend fun signIn(site: SiteConfig): Result = withContext(Dispatchers.IO) {
        if (SiteRepository.requiresManual(site)) {
            return@withContext Result(SignState.MANUAL_REQUIRED, "该站点需手动完成（滑块/验证码/自己选心情）")
        }

        try {
            // 1) 打开签到页，读取返回内容判断登录态与今日状态
            val request = Request.Builder()
                .url(site.signinUrl)
                .header("User-Agent", UA)
                .build()
            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()

            // 2) 未登录检测（Discuz 未登录访问签到页会跳转/提示登录）
            if (looksNotLoggedIn(body)) {
                return@withContext Result(SignState.NEED_LOGIN, "登录态失效，请在 App 内重新登录该站")
            }

            // 3) 已签判定（优先级高于成功，避免重复签）
            if (containsAny(body, site.alreadyKeywords)) {
                return@withContext Result(SignState.ALREADY, "今日已签到，跳过")
            }

            // 4) 按模板生成提交动作（骨架：真实 POST 参数需按站点表单补齐）
            when (site.template) {
                SignTemplate.DSU_PAULSIGN -> dsuPaulSign(site)
                SignTemplate.LK_SIGN -> Result(SignState.MANUAL_REQUIRED, "该插件含滑块验证，固定手动")
                SignTemplate.CUSTOM -> Result(SignState.MANUAL_REQUIRED, "自定义模板，请手动签到")
            }
        } catch (e: Exception) {
            Result(SignState.FAILED, "请求失败：${e.message ?: "未知错误"}")
        }
    }

    /** 模板 A：dsu_paulsign（选心情/不填签名 → 提交） */
    private fun dsuPaulSign(site: SiteConfig): Result {
        // 骨架：实际实现需向 plugin.php?id=dsu_paulsign:sign&op=sign 提交
        // 心情参数与签名（D2：每日签到+3位随机数）需按站点表单构造。
        // 这里先返回"需人工/待验证"，避免在无有效登录态时误判成功。
        return Result(
            SignState.MANUAL_REQUIRED,
            "模板 ${site.template.label}：一键签规则待接入提交参数（需在 App 内保存该站登录态）"
        )
    }

    /** 未登录检测：Discuz 常见特征 */
    private fun looksNotLoggedIn(body: String): Boolean {
        val lower = body.lowercase()
        return lower.contains("请先登录") ||
               lower.contains("not login") ||
               lower.contains("member.php?mod=logging") ||
               lower.contains("登录")
    }

    private fun containsAny(body: String, keywords: List<String>): Boolean =
        keywords.any { body.contains(it, ignoreCase = true) }

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 ForumSignIn/1.0"
    }
}

/** D2：生成带随机后缀的签名文本（只防重复内容，不承诺绕过风控） */
fun buildSignText(template: String = "每日签到", digits: Int = 3): String {
    if (digits <= 0) return template
    val random = (100..999).random().toString().take(digits)
    return "$template $random"
}
