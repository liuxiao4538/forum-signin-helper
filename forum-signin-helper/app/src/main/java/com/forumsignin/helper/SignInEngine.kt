package com.forumsignin.helper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 签到规则引擎。
 *
 * 设计原则（引自交接手册）：
 * - 按插件模板分派：dsu_paulsign / lk_sign / custom。
 * - 只解析网页代码判断"成功/已签"，用实测关键字判定。
 * - 滑块/验证码站点不自动绕过，交给 WebView 手动。
 * - 签名档随机数字：只防内容重复，不承诺绕过风控。
 *
 * 登录态：由调用方传入该站在 App 内保存的 Cookie，随请求带上。
 * 无 Cookie 时才返回 NEED_LOGIN，且绝不冒充登录成功。
 *
 * ⚠️ 参数署名与提交 action 依 Discuz dsu_paulsign 通用约定实现，
 * 未经真机抓包核实。不同站点/插件版本字段名可能不同，需按实际抓包校准。
 */
class SignInEngine(
    private val client: OkHttpClient = OkHttpClient()
) {

    data class Result(
        val state: SignState,
        val message: String,
        val points: Int = 0   // 本次领取积分（解析自响应，解析不到为 0）
    )

    /** 只读抓取检测结果：不提交任何签到动作。数值为 null 表示未抓到，UI 显示「—」。 */
    data class CheckResult(
        val signed: Boolean,
        val points: Int? = null,
        val money: Int? = null,
        val detail: String = ""
    )

    /**
     * 对单个站点执行签到。
     * @param cookie 该站已保存的登录态 Cookie（来自 CookieStore），空串表示未登录
     * @param mood 心情选项（dsu_paulsign 的 qdxq 值）
     * @param message 今日想说的话（已含 D2 随机后缀）
     */
    suspend fun signIn(
        site: SiteConfig,
        cookie: String = "",
        mood: String = "kx",
        message: String = ""
    ): Result = withContext(Dispatchers.IO) {
        if (SiteRepository.requiresManual(site)) {
            return@withContext Result(SignState.MANUAL_REQUIRED, "该站点需手动完成（滑块 / 验证码）")
        }

        // 无登录态 Cookie：明确告知，不冒进请求，也不假装成功
        if (cookie.isBlank()) {
            return@withContext Result(SignState.NEED_LOGIN, "尚未登录该站，请先在站点页完成登录")
        }

        try {
            // 1) 带 Cookie 打开签到页，读取表单（formhash）与今日状态
            val pageReq = Request.Builder()
                .url(site.signinUrl)
                .header("User-Agent", UA)
                .header("Cookie", cookie)
                .build()
            val pageBody = client.newCall(pageReq).execute().use { resp ->
                resp.body?.string().orEmpty()
            }

            // 2) 已签判定（优先，避免重复签）
            if (containsAny(pageBody, site.alreadyKeywords)) {
                return@withContext Result(SignState.ALREADY, "今日已签到，跳过")
            }

            // 3) 提取 formhash。取不到说明登录态可能失效或页面结构不同
            val formhash = extractFormhash(pageBody)
            if (formhash.isBlank()) {
                // Discuz 站的登录态核心是 *_auth cookie；缺它常被当游客，页面无 formhash。
                // 给出可操作的诊断，避免用户反复点却不知原因（如 S10 导出 Cookie 缺 auth）。
                val hint = if (site.template == SignTemplate.DSU_PAULSIGN && !hasDiscuzAuth(cookie))
                    "未在 Cookie 中读到 *_auth 登录凭证，可能登录未完成就保存了。请到站点页「重新登录」，完整登录后点「保存 Cookie」再试"
                else
                    "未能从签到页读取登录态（formhash），请在 App 内重新登录该站"
                return@withContext Result(SignState.NEED_LOGIN, hint)
            }

            // 4) 按模板构造提交
            when (site.template) {
                SignTemplate.DSU_PAULSIGN -> dsuPaulSign(site, cookie, formhash, mood, message)
                SignTemplate.LK_SIGN -> Result(SignState.MANUAL_REQUIRED, "该插件含滑块验证，固定手动")
                SignTemplate.CUSTOM -> Result(SignState.MANUAL_REQUIRED, "自定义模板，请手动签到")
            }
        } catch (e: Exception) {
            Result(SignState.FAILED, "请求失败：${e.message ?: "未知错误"}")
        }
    }

    /**
     * 只读抓取检测：带 Cookie GET 签到页，判断是否已签、尽力解析积分/金钱。
     * 绝不提交任何动作、不绕过验证。抓不到返回 null，由 UI 显示「—」。
     */
    suspend fun checkStatus(site: SiteConfig, cookie: String): CheckResult = withContext(Dispatchers.IO) {
        if (cookie.isBlank()) return@withContext CheckResult(false, detail = "未登录（无 Cookie）")
        try {
            val req = Request.Builder()
                .url(site.signinUrl)
                .header("User-Agent", UA)
                .header("Cookie", cookie)
                .build()
            val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
            if (body.isBlank()) return@withContext CheckResult(false, detail = "页面为空或无法访问")

            val signed = containsAny(body, site.alreadyKeywords)
            val points = extractMoneyLike(body, POINT_WORDS)
            val money = extractMoneyLike(body, MONEY_WORDS)
            val detail = when {
                signed -> "今天已签到"
                containsAny(body, listOf("今日未签", "未签到", "请签到")) -> "今日未签到"
                else -> "未能从页面判断签到状态"
            }
            CheckResult(signed, points, money, detail)
        } catch (e: Exception) {
            CheckResult(false, detail = "抓取失败：${e.message ?: "未知错误"}")
        }
    }

    /**
     * 模板 A：dsu_paulsign 签到提交。
     * ⚠️ 表单字段名/action 依通用约定，需真机抓包核实（见类注释）。
     */
    private fun dsuPaulSign(
        site: SiteConfig,
        cookie: String,
        formhash: String,
        mood: String,
        message: String
    ): Result {
        val form = FormBody.Builder()
        for (field in site.submitFields) {
            when (field) {
                "formhash" -> form.add("formhash", formhash)
                "qdxq" -> form.add("qdxq", mood)          // 心情（如 kx 开心）
                "todaysay" -> form.add("todaysay", message) // 今日想说的话
                "qdmode" -> form.add("qdmode", "1")
                "fastreply" -> form.add("fastreply", "1")
            }
        }
        val body = form.build()

        val req = Request.Builder()
            .url(appendQuery(site.signinUrl, site.submitSuffix))
            .header("User-Agent", UA)
            .header("Cookie", cookie)
            .header("Referer", site.signinUrl)
            .post(body)
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when {
                    containsAny(body, site.alreadyKeywords) ->
                        Result(SignState.ALREADY, "今日已签到，跳过")
                    containsAny(body, site.successKeywords) ->
                        Result(SignState.SIGNED, "签到成功", extractPoints(body))
                    else -> Result(
                        SignState.FAILED,
                        "已提交，但未识别到成功提示（需按本站实际返回校准关键字/参数）"
                    )
                }
            }
        } catch (e: Exception) {
            Result(SignState.FAILED, "提交失败：${e.message ?: "未知错误"}")
        }
    }

    /** 从签到页 HTML 提取 formhash（Discuz 通用特征） */
    private fun extractFormhash(body: String): String {
        val patterns = listOf(
            Regex("""name=["']formhash["']\s+value=["']([0-9a-zA-Z]+)["']"""),
            Regex("""value=["']([0-9a-zA-Z]+)["']\s+name=["']formhash["']"""),
            Regex("""formhash[=:]["']?([0-9a-zA-Z]{6,})""")
        )
        for (p in patterns) {
            val m = p.find(body)
            if (m != null && m.groupValues.size > 1) return m.groupValues[1]
        }
        return ""
    }

    private fun containsAny(body: String, keywords: List<String>): Boolean =
        keywords.any { body.contains(it, ignoreCase = true) }

    /**
     * 尽力从页面文本中提取某类数值（积分 / 金钱）。只取紧跟名称的数字，解析不到返回 null。
     * ⚠️ 各站叫法不同、有的不返回数字，这是尽力而为，不承诺准确、不编造。
     */
    private fun extractMoneyLike(body: String, words: List<String>): Int? {
        val text = body.replace(",", "")
        for (w in words) {
            // 名称在前：积分 12 / 金币+34 / 酱油 5 瓶
            Regex("""${Regex.escape(w)}\s*[:：]?\s*\+?\s*(\d+)""").find(text)?.let { m ->
                m.groupValues[1].toIntOrNull()?.let { return it }
            }
            // 数字在前：12 积分 / +34 金币
            Regex("""\+?(\d+)\s*(?:个|点|枚|瓶)?\s*${Regex.escape(w)}""").find(text)?.let { m ->
                m.groupValues[1].toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    /** Discuz 登录态核心 cookie 名形如 {prefix}_auth；缺失则多半被当游客。 */
    private fun hasDiscuzAuth(cookie: String): Boolean =
        cookie.split(";").any { it.trim().let { kv ->
            kv.contains("_auth=") || kv.startsWith("auth=") && kv.length > 6
        } }

    /**
     * 拼接查询参数：自动判断连接符，避免 signinUrl 已带 ? 时重复、或以 .html 结尾时用 & 拼出错误 URL。
     * - suffix 为空 → 原样返回
     * - url 已含 ? → 去掉 suffix 开头的 ?/& 后以 & 连接
     * - url 未含 ? → 去掉 suffix 开头的 ?/& 后以 ? 连接
     */
    private fun appendQuery(url: String, suffix: String): String {
        if (suffix.isBlank()) return url
        val clean = suffix.trimStart('?', '&')
        if (clean.isBlank()) return url
        return if (url.contains('?')) "$url&$clean" else "$url?$clean"
    }

    /**
     * 从签到响应提取本次获得积分。仅取紧跟在积分类字样后的数字，解析不到返回 0。
     * ⚠️ 各站文案不同（"积分 4 点"/"天使币 9"/"奖励 +6"），这是尽力解析，不是承诺准确。
     */
    private fun extractPoints(body: String): Int {
        val patterns = listOf(
            Regex("""(?:积分|天使币|金币|点数|奖励|酱油|KFB)\s*\+?\s*(\d+)"""),
            Regex("""\+(\d+)\s*(?:积分|币|点|瓶)"""),
            Regex("""(?:酱油|KFB)\s*(\d+)\s*(?:瓶|点)?""")
        )
        for (p in patterns) {
            val m = p.find(body)
            if (m != null && m.groupValues.size > 1) {
                return m.groupValues[1].toIntOrNull() ?: 0
            }
        }
        return 0
    }

    companion object {
        // 积分类名称（尽力解析，各站不同）
        val POINT_WORDS = listOf("积分", "点数", "经验", "贡献", "威望", "活跃度")
        // 金钱/金币类名称（尽力解析，各站不同）
        val MONEY_WORDS = listOf("金币", "金钱", "KFB", "SP币", "天使币", "酱油", "论坛币", "铜币", "元宝", "E币")
        const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 ForumSignIn/1.0"
    }
}

/** dsu_paulsign 心情选项（value 依插件通用约定，需按本站核实） */
val MOOD_OPTIONS = listOf(
    "kx" to "开心", "nm" to "难过", "gg" to "搞怪", "ym" to "郁闷",
    "hx" to "坏笑", "lq" to "流汗", "sk" to "思考", "xj" to "惊喜"
)

/** D2：生成带随机后缀的签名文本（只防重复内容，不承诺绕过风控） */
fun buildSignText(template: String = "每日签到", digits: Int = 3): String {
    if (digits <= 0) return template
    val random = (100..999).random().toString().take(digits)
    return "$template $random"
}
