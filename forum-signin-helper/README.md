# 论坛签到助手（ForumSignIn）

一个 Android App，用一台设备集中管理多个论坛的**积分签到**。首批内置已实测的 3 个站点。

> 独立第三方技术角色产出。只做积分/点数签到；只解析网站代码；成人广告一律无视、交给广告屏蔽插件；功能克制。

## 当前进度（M1 骨架版）

- ✅ Kotlin + Compose + Material 3 工程（云析深蓝风格）
- ✅ 站点管理 / 能力标签 / 排序数据结构，内置 S1 天使动漫、S2 ZMX、S5 老王
- ✅ D1 心情开关（一键签 / 自己选，逐站可配 + 全局默认）
- ✅ D2 签名文本模板「每日签到」+ N 位随机数字（可配、可关）
- ✅ D3 Cookie 加密落库（EncryptedSharedPreferences，带降级保护）、仅存本机
- ✅ **应用内 WebView 登录页**：账密/验证码/滑块的手动完成，页面加载后自动抓取 Cookie，点「完成并保存登录态」加密落库
- ✅ **每站「登录」入口**（跳转应用内 WebView，非系统浏览器）+ **「使用 Cookie 登录」入口**（粘贴 Cookie 加密保存、可清除、显示登录状态）
- ✅ 签到规则引擎骨架（按 `dsu_paulsign` / `lk_sign` 模板分派 + 成功/已签关键字判定）
- ✅ 应用图标：日历 + 对勾签到主题
- ⬜ 待接：Cookie 撤销注入到签到请求（当前仅抓取保存）、凭据整体备份还原 UI、自动调度后台服务、更多站点规则

## 技术栈

Kotlin · Jetpack Compose · Material 3 · OkHttp · Coil · DataStore · security-crypto · WebView · KSP 预留

- 包名：`com.forumsignin.helper`
- compile/targetSdk 35，minSdk 23
- 调试签名（debug keystore），开箱可装

## 构建

需要 Java 17+ 与 Android SDK（platform 35 / build-tools 35.0.0）。

```bash
# local.properties 指向 SDK
sdk.dir=/path/to/android-sdk

# 构建 debug APK
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

本项目在沙箱内使用 Gradle 8.9 + AGP 8.6.1 构建成功。

## 已实测站点（数据来源：站点签到实测解析 v1.3）

| 代号 | 站点 | 模板 | 验证 | 模式 |
|---|---|---|---|---|
| S1 | 天使动漫 | `dsu_paulsign` | 无 | 开关可控 |
| S2 | ZMX | `dsu_paulsign` | 无（登录页有图片验证码） | 开关可控 |
| S5 | 老王 | `lk_sign` | 滑块 | 固定手动 |

## 设计文档

详见项目 wiki / `docs/`：需求分析报告、站点签到实测解析、信息采集问卷、交接与调度手册、CHANGELOG。

## 说明

- 没有有效登录态（Cookie）时，引擎返回「需登录」，**不代登录、不索要账号密码**。
- 滑块/验证码站点不做自动绕过，一律 WebView 手动。
- 随机数只防内容重复，不承诺绕过站点风控；自动签到频率与风险由使用者自担。
