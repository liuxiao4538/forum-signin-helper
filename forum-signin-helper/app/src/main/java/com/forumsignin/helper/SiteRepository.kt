package com.forumsignin.helper

/**
 * 站点数据仓库——首批内置已实测的 S1/S2/S5 三站。
 * 数据来源：论坛签到助手-站点签到实测解析.md（v1.3）。
 * 基石：只保存签到所需的技术配置，不含任何账号/密码/Cookie 明文。
 */
object SiteRepository {

    /** 首批三站（已实测） */
    val sites = mutableListOf(
        SiteConfig(
            code = "S1",
            name = "天使动漫",
            url = "https://www.tsdm39.com/",
            signinUrl = "https://www.tsdm39.com/plugin.php?id=dsu_paulsign:sign",
            template = SignTemplate.DSU_PAULSIGN,
            system = "Discuz",
            colorHex = "#FF8FB1",
            defaultMode = SignMode.AUTO,
            hasSlider = false,
            successKeywords = listOf("签到成功", "获得随机奖励"),
            alreadyKeywords = listOf("已经签到过", "签到时间还未开始")
        ),
        SiteConfig(
            code = "S2",
            name = "ZMX 论坛",
            url = "https://bbs.itzmx.com/",
            // 伪静态写法，等价 plugin.php?id=dsu_paulsign:sign
            signinUrl = "https://bbs.itzmx.com/dsu_paulsign-sign.html",
            template = SignTemplate.DSU_PAULSIGN,
            system = "Discuz",
            colorHex = "#6AA6FF",
            defaultMode = SignMode.AUTO,
            hasSlider = false,
            // 与 S1 同插件，成功关键字通用
            successKeywords = listOf("签到成功", "获得随机奖励", "签到提示"),
            alreadyKeywords = listOf("已经签到过", "签到时间还未开始")
        ),
        SiteConfig(
            code = "S5",
            name = "老王论坛",
            url = "https://laowang.vip/",
            signinUrl = "https://laowang.vip/plugin.php?id=lk_sign&ds=1",
            template = SignTemplate.LK_SIGN,
            system = "Discuz",
            colorHex = "#FFC766",
            defaultMode = SignMode.MANUAL,   // 滑块固定手动
            hasSlider = true,
            successKeywords = listOf("验证成功"),
            alreadyKeywords = listOf("已经签到过", "今日已签到")
        )
    )

    fun find(code: String): SiteConfig? = sites.find { it.code == code }

    /** 重置为默认模式（用于「恢复默认」） */
    fun resetModes() {
        sites.forEach { it.mode = it.defaultMode }
    }

    /** 需要手动的站点：滑块站点 或 用户选择「自己选」 */
    fun requiresManual(site: SiteConfig): Boolean =
        site.hasSlider || site.mode == SignMode.MANUAL
}
