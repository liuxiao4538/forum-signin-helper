# 论坛签到助手 · Flutter 版接手说明

> 新架构分支，聚焦「可视化框选绑定签到」。与 Kotlin/Compose 旧版（v1.0–v2.5）是两条独立线。
> 工程目录：`/workspace/forum-signin-flutter/`

## 一、这是什么

一个多论坛签到工作台。核心交互不是给每个站点硬编码签到规则，而是**让用户在应用内 WebView 打开目标网页，自己框选输入框/按钮，指派动作，生成一份可重放的签到脚本**。

- 站点用 WebView 打开（登录、验证码、滑块都由用户在网页上手动完成）。
- 点「框选录制」进入选择模式：JS 在捕获阶段拦截点击、高亮元素、读出属性与 CSS 定位，回传 Flutter。
- Flutter 面板给这个元素指派角色：**填文本**（附填入值）或 **点击** 或 **忽略**。
- 步骤可排序、改名、删除，存为该站脚本。
- 点「重放签到」：按脚本在 WebView 内定位元素→填值→点击，逐步执行并输出日志。

## 二、合规边界（写进关于页）

- 不绕过验证码/滑块/WAF，不模拟广告观看，不刷分，不采集镜像。
- 只读取/操作用户**显式框选**的元素；脚本不含任何站点专用 DOM 规则。
- 重放不保证签到成功，结果由用户到网页自行确认。

## 三、技术栈与环境

| 项 | 值 |
| --- | --- |
| Flutter | 3.0.0（Dart 2.17.0，沙箱预装 `/opt/flutter`） |
| 关键依赖 | `flutter_inappwebview 5.4.3`、`shared_preferences 2.0.15`、`path_provider 2.0.11` |
| 包名 | `com.forumsignin.forum_signin_flutter` |
| compileSdk / minSdk / targetSdk | 33 / 21 / 35，开启明文流量（兼容 HTTP 站点如 S8） |
| 构建坑 1 | Flutter 3.0 的 Gradle 7.4 不支持 Java 20；需用 Java 17（见下）|
| 构建坑 2 | 沙箱里 `android-35` 的 `android.jar` 损坏（aapt2 加载失败），compileSdk 固定用 33；targetSdk 仍可设 35 |

## 四、构建命令

```bash
cd /workspace/forum-signin-flutter
export ANDROID_HOME=/opt/android-sdk ANDROID_SDK_ROOT=/opt/android-sdk
export JAVA_HOME=/root/.sdkman/candidates/java/17.0.9-tem   # Gradle 7.4 需要 Java 17
export PATH=$JAVA_HOME/bin:$PATH
export GRADLE_USER_HOME=/root/.gradle-clean
/opt/flutter/bin/flutter build apk --debug
# 产物：build/app/outputs/flutter-apk/app-debug.apk
```

> `/root/.gradle-clean/init.d/mirrors.gradle` 是腾讯镜像加速脚本，保留。
> 系统默认 Java 20 会让 Gradle 7.4 报 `Unsupported class file major version 64`，务必切 Java 17。

## 五、代码结构

| 文件 | 职责 |
| --- | --- |
| `lib/main.dart` | App 入口、Material3 主题（亮/暗）、首页站点列表（增删改/搜索/启停/恢复样例）、关于弹窗 |
| `lib/models.dart` | `Site` / `SignScript` / `ScriptStep` 模型与 JSON 序列化 |
| `lib/storage.dart` | SharedPreferences 持久化；13 站样例预置（`presetSites()`） |
| `lib/webview_page.dart` | **核心**：WebView、JS 框选录制器、脚本重放、Cookie 导出、脚本编排 UI |

### 关键实现点

- **框选选择器**：`webview_page.dart` 的 `_jsHelpers` 里 `__fsPath(el)` 优先用 `#id`，否则拼 `tag:nth-of-type` 路径；`__fsCssEsc` 做 CSS 转义。
- **拦截点击**：`_jsStartPicker` 用 `document.addEventListener('click', handler, true)` 捕获阶段 `preventDefault + stopPropagation`，避免点元素时误触跳转/提交。
- **JS 桥**：`InAppWebViewController.addJavaScriptHandler('fsPicked')`，JS 侧 `window.flutter_inappwebview.callHandler('fsPicked', info)`。
- **填值**：`_jsApply` 里设 `value` 并派发 `input`/`change` 事件（兼顾常见框架）。
- **Cookie**：`CookieManager.instance().getCookies(url: _initialUrl)` 读取并展示，可长按复制。

## 六、预置 13 站（可编辑样例，非签到规则）

S1 天使动漫、S2 ZMX、S3 远景、S4 南+、S5 老王、S6 99Gal、S7 ZodGame、S8 72 仓库、S9 星空天空、S10 Seikuu、S11 真白萌、S12 终音社、S13 维咔。
每站仅存 `url` 与 `signInUrl`，**不含任何自动签到 DOM 规则**；规则由用户框选录制产生。

## 七、待真机验证（编译通过 ≠ 交互可用）

1. 框选命中率：不同站点、iframe 内元素、`closest` 回退是否命中期望元素。
2. CSS 选择器稳定性：动态 id、懒加载元素、重放时页面是否已渲染到位。
3. 重放时序：每步默认延迟 300ms，是否需要按站点调整；填值后 events 是否被框架接收。
4. 验证码/滑块站点的手动衔接流程是否顺畅。
5. Cookie 导出内容是否完整、域名是否匹配。

## 八、旧版资料位置

- Kotlin 源码 + v2.5 APK + 文档 + 离线网页 + Cookie txt + 截图：资产「签到助手」文件夹，以及 `/workspace/_backup/`。
- 旧版逐站解析：`/workspace/论坛签到助手-站点签到实测解析.md`（可作为给新脚本选元素时的参考，但新脚本不依赖它）。
- 版本记录：`/workspace/CHANGELOG.md`（v1.0.0-flutter 章节为本分支起点）。

## 九、下一步建议

按用户确认的方向：**先跑通主线**（框选→指派→重放），真机验证通过后再考虑补：脚本改名管理、多脚本/条件分支、签到结果抓取（积分/今日状态）、备份导出、把旧版 13 站的已知入口沉淀为可选的「引导脚本」。
