package com.forumsignin.helper

/**
 * 站点能力/签到模式。
 * D1 决策：AUTO/MANUAL 不再是站点写死标签，而是用户可切换偏好。
 */
enum class SignMode(val label: String) {
    AUTO("自动"),       // 打开 App 自动签（免交互站点）
    MANUAL("手动");     // WebView 打开，用户手动完成

    companion object {
        fun from(value: String): SignMode =
            entries.find { it.name == value } ?: MANUAL
    }
}

/** 签到插件模板类型——按插件分模板，而非按系统分组 */
enum class SignTemplate(val id: String, val label: String) {
    DSU_PAULSIGN("dsu_paulsign", "Discuz 每日签到"),
    LK_SIGN("lk_sign", "老王签到(滑块)"),
    CUSTOM("custom", "自定义/待适配");

    companion object {
        fun from(id: String): SignTemplate =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: CUSTOM
    }
}

/**
 * 签到方式标签——描述某站签到需要的人工动作，纯展示/可自定义，不参与签到判定逻辑。
 * 内置 5 种标准标签；用户也可在设置里给任意站点填自定义文字标签。
 */
object SignTags {
    data class Tag(val code: String, val label: String, val emoji: String)
    val STANDARD = listOf(
        Tag("oneclick", "一键", "⚡"),
        Tag("emotion", "表情", "😊"),
        Tag("text", "文字", "✏️"),
        Tag("slider", "滑块", "🧩"),
        Tag("verify", "验证", "🛡️")
    )
    fun display(codeOrText: String): String =
        STANDARD.find { it.code == codeOrText }?.let { "${it.emoji} ${it.label}" } ?: codeOrText
}

/** 站点签到状态 */
enum class SignState(val label: String) {
    IDLE("未签到"),
    SIGNED("已签到"),
    ALREADY("今日已签"),
    NEED_LOGIN("需登录"),
    MANUAL_REQUIRED("需手动"),
    FAILED("失败");

    companion object {
        fun from(value: String): SignState =
            entries.find { it.name == value } ?: IDLE
    }
}

/**
 * 站点配置。对应交接手册的数据模型 Site + SigninRule。
 * 首批 13 站：S1/S2/S5 已实测规则，其余 10 站待适配（规则未实测）。
 */
data class SiteConfig(
    val code: String,              // 代号 S1~S13
    val name: String,              // 站点名称
    val url: String,               // 论坛首页
    val signinUrl: String,         // 签到页 URL
    val template: SignTemplate,    // 插件模板
    val system: String,            // 论坛系统
    val colorHex: String,          // 卡片图标主色
    val defaultMode: SignMode,     // 默认签到模式
    val hasSlider: Boolean,        // 是否有滑块验证（固定手动）
    val successKeywords: List<String>,  // 成功判定关键字
    val alreadyKeywords: List<String>,  // 已签判定关键字
    val ruleReady: Boolean = false,      // 签到规则是否已实测适配
    val note: String = "",               // 站点备注（待适配原因等）
    // dsu_paulsign 提交形态（实测：PC 版字段全，手机触屏版仅 formhash+qdxq）
    val submitFields: List<String> = listOf("formhash", "qdxq", "todaysay", "qdmode", "fastreply"),
    val submitSuffix: String = "&operation=qiandao&infloat=1&inajax=1",
    val defaultTags: List<String> = emptyList(),  // 按签到方式内置标签（表情/文字/滑块/一键/验证）
    var tags: List<String> = defaultTags,          // 当前生效标签（用户可增删改，存 DataStore）
    var mode: SignMode = defaultMode,    // 用户覆盖后的当前模式
    var state: SignState = SignState.IDLE,
    var lastResult: String = "",
    var continuousDays: Int = 0,
    var points: Int = 0,
    var todayGain: Int = 0,  // 今日领取积分（跨天由存档逻辑清零）
    // 只读抓取结果（记录页/站点抓取键）：null 表示未获取或抓取失败，UI 显示「—」
    var money: Int? = null,          // 金钱/金币数值（各站名称不同，尽力解析）
    var pointsFetched: Boolean = false, // 积分是否来自抓取（用于标注来源）
    var lastCheckAt: String = ""     // 上次抓取检测时间
) {
    /** 用户自定义显示名（原名 name 不变，网址也不变）；未设置时等于 name */
    var displayName: String = name
}
