package com.forumsignin.helper

/**
 * 站点数据仓库——首批 13 站（用户首次提供网址的顺序，代号 S1~S13 固定不变）。
 * 数据来源：论坛签到助手-站点签到实测解析.md / 交接与调度手册.md。
 *
 * 基石：只保存签到所需的技术配置，不含任何账号/密码/Cookie 明文。
 *
 * ⚠️ 实测覆盖：仅 S1/S2/S5 三站有签到规则（dsu_paulsign / lk_sign）。
 * 其余 10 站无签到页实测（超时/反爬/未提供说明），模板标 CUSTOM、默认手动，
 * 支持登录与 Cookie 管理，但签到按钮会提示"待适配"，绝不假装能签。
 */
object SiteRepository {

    val sites = mutableListOf(
        // —— 已实测 3 站 ——
        SiteConfig(
            code = "S1", name = "天使动漫", url = "https://www.tsdm39.com/",
            signinUrl = "https://www.tsdm39.com/plugin.php?id=dsu_paulsign:sign",
            template = SignTemplate.DSU_PAULSIGN, system = "Discuz", colorHex = "#FF8FB1",
            defaultMode = SignMode.AUTO, hasSlider = false,
            successKeywords = listOf("签到成功", "获得随机奖励"),
            alreadyKeywords = listOf("已经签到过", "签到时间还未开始"),
            ruleReady = true,
            defaultTags = listOf("emotion", "text")
        ),
        SiteConfig(
            code = "S2", name = "ZMX 论坛", url = "https://bbs.itzmx.com/",
            signinUrl = "https://bbs.itzmx.com/dsu_paulsign-sign.html",
            template = SignTemplate.DSU_PAULSIGN, system = "Discuz", colorHex = "#6AA6FF",
            defaultMode = SignMode.AUTO, hasSlider = false,
            successKeywords = listOf("签到成功", "获得随机奖励", "签到提示"),
            alreadyKeywords = listOf("已经签到过", "签到时间还未开始"),
            ruleReady = true,
            submitSuffix = "&operation=qiandao&infloat=1&inajax=1",
            defaultTags = listOf("emotion", "text")
        ),
        SiteConfig(
            code = "S5", name = "老王论坛", url = "https://laowang.vip/",
            signinUrl = "https://laowang.vip/plugin.php?id=k_misign:sign&mobile=2",
            template = SignTemplate.LK_SIGN, system = "Discuz", colorHex = "#FFC766",
            defaultMode = SignMode.MANUAL, hasSlider = true,
            successKeywords = listOf("验证成功"),
            alreadyKeywords = listOf("已经签到过", "今日已签到"),
            ruleReady = true,
            defaultTags = listOf("slider")
        ),
        // —— 待适配 10 站：支持登录/Cookie，签到规则未实测 ——
        SiteConfig(
            code = "S3", name = "远景论坛", url = "https://bbs.pcbeta.com/",
            signinUrl = "https://bbs.pcbeta.com/", template = SignTemplate.CUSTOM,
            system = "疑似Discuz", colorHex = "#7EC8E3", defaultMode = SignMode.MANUAL,
            hasSlider = true, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "登录有滑块拦截，签到规则未实测",
            defaultTags = listOf("slider")
        ),
        SiteConfig(
            code = "S4", name = "南+论坛", url = "https://bbs.south-plus.org/",
            signinUrl = "https://bbs.south-plus.org/plugin.php?H_name-tasks.html", template = SignTemplate.CUSTOM,
            system = "Pu!mdHd", colorHex = "#B39DDB", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "任务页 H_name-tasks：领取任务→领取奖励，日常约18h冷却；签到页响应偏慢",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S6", name = "99Gal", url = "https://bbs.99gal.com/",
            signinUrl = "https://bbs.99gal.com/kf_growup.php", template = SignTemplate.CUSTOM,
            system = "绯月自研(非Discuz)", colorHex = "#FFAB91", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "实测纠正：kf_growup.php 就是签到/领奖页，页面有'你可以领取 76KFB + 152经验'一键按钮(href=kf_growup.php?ok=3&safeid=动态token)；旧 login.php 入口错误已改。该按钮为 GET 链接、safeid 动态，维持手动点按钮，不猜规则",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S7", name = "ZodGame", url = "https://zodgame.xyz/",
            signinUrl = "https://zodgame.xyz/plugin.php?id=dsu_paulsign:sign&mobile=yes",
            template = SignTemplate.DSU_PAULSIGN,
            system = "Discuz X3.4", colorHex = "#A5D6A7", defaultMode = SignMode.AUTO,
            hasSlider = false,
            successKeywords = listOf("签到成功", "签到提示", "获得随机奖励", "本次签到"),
            alreadyKeywords = listOf("今天已签到", "您今天已经签到过了", "签到时间还未开始"),
            ruleReady = true,
            note = "已实测未签页：手机触屏版，表单仅 formhash+qdxq（无 todaysay/qdmode），action 带 infloat=0&inajax=0&mobile=yes；心情码 kx/ng/ym/wl/nu/ch/fd/yl/shuai；积分单位'酱油(瓶)'",
            submitFields = listOf("formhash", "qdxq"),
            submitSuffix = "&operation=qiandao&infloat=0&inajax=0&mobile=yes",
            defaultTags = listOf("emotion")
        ),
        SiteConfig(
            code = "S8", name = "72.46.129.154", url = "http://72.46.129.154/",
            signinUrl = "http://72.46.129.154/index.php?skinco=wind", template = SignTemplate.CUSTOM,
            system = "待确认(wind皮肤)", colorHex = "#90A4AE", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "探测时维护中，系统待确认",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S9", name = "星空天空", url = "https://www.skyey2.com/",
            signinUrl = "https://www.skyey2.com/", template = SignTemplate.CUSTOM,
            system = "Discuz定制(PT)", colorHex = "#F48FB1", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "PT站，限5次登录尝试；签到规则未实测",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S10", name = "Seikuu", url = "https://bbs2.seikuu.com/",
            signinUrl = "https://bbs2.seikuu.com/plugin.php?id=dsu_paulsign:sign",
            template = SignTemplate.DSU_PAULSIGN,
            system = "Discuz", colorHex = "#80CBC4", defaultMode = SignMode.AUTO,
            hasSlider = false,
            successKeywords = listOf("签到成功", "签到提示", "获得随机奖励"),
            alreadyKeywords = listOf("今天已签到", "已经签到过"),
            ruleReady = true,
            note = "已实测未签页：星空论坛(SEIKUU)，PC 标准 dsu_paulsign，字段 formhash/qdxq/qdmode/todaysay/fastreply，action 带 infloat=1；心情码 kx/ng/ym/wl/fn/ch/fd/yl/bs；有'今日未签到跳转'提示",
            submitFields = listOf("formhash", "qdxq", "todaysay", "qdmode", "fastreply"),
            submitSuffix = "&operation=qiandao&infloat=1",
            defaultTags = listOf("emotion", "text")
        ),
        SiteConfig(
            code = "S11", name = "真白萌(Masiro)", url = "https://masiro.me/",
            signinUrl = "https://masiro.me/", template = SignTemplate.CUSTOM,
            system = "Laravel-admin 自研", colorHex = "#CE93D8", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "实测：登录后首页有『签到』一键按钮(.daily-signin-button，JS触发)，无表情/滑块/文字；Cloudflare 防护，签到请求在JS内未抓到，暂手动",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S12", name = "终音社(MikuClub)", url = "https://www.mikuclub.win/",
            signinUrl = "https://www.mikuclub.win/char", template = SignTemplate.CUSTOM,
            system = "WordPress 自研", colorHex = "#FFF59D", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "实测：签到入口 /char（旧页 char2），按钮 .qiandao-button 由 frontend.umd.js 触发AJAX；一键签到无表情/滑块/文字，请求未抓到，暂手动",
            defaultTags = listOf("oneclick")
        ),
        SiteConfig(
            code = "S13", name = "维咔(VikaCG)", url = "https://www.vikacg.com/",
            signinUrl = "https://www.vikacg.com/wallet/mission", template = SignTemplate.CUSTOM,
            system = "Vue SPA 自研", colorHex = "#B0BEC5", defaultMode = SignMode.MANUAL,
            hasSlider = false, successKeywords = emptyList(), alreadyKeywords = emptyList(),
            ruleReady = false, note = "实测：签到入口 /wallet/mission，一键签到+云帆防水墙验证(captcha)，必须人工完成；API在JS bundle未抓到，暂手动",
            defaultTags = listOf("oneclick", "verify")
        )
    )

    fun find(code: String): SiteConfig? = sites.find { it.code == code }

    /** 重置为默认模式（用于「恢复默认」） */
    fun resetModes() {
        sites.forEach { it.mode = it.defaultMode }
    }

    /**
     * 需要手动的站点：仅看站点能力（滑块 / 规则未适配）。
     * D1 签到模式开关已按要求移除，不再让用户选模式。
     */
    fun requiresManual(site: SiteConfig): Boolean =
        site.hasSlider || !site.ruleReady
}
