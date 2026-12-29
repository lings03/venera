# macOS 发版

支持 **Apple Silicon（arm64）**。推送 `release` 时，[现有发布工作流](../.github/workflows/release.yml)在 `macos-15` 上用 AArch64 Microsoft OpenJDK 25 构建 `Venera-<版本>-macos-arm64.dmg`。最终发布任务等待 Android、Windows 和 macOS 三个任务成功，再把安装包一起附到 GitHub Release。[GitHub 托管运行器规格](https://docs.github.com/en/actions/reference/runners/github-hosted-runners) · [Microsoft OpenJDK 下载清单](https://learn.microsoft.com/en-us/java/openjdk/download)

## 构建与打包

1. Gradle 的 `:desktopApp:createReleaseDistributable` 使用 ProGuard 构建 `Venera.app`，再用临时书库启动一次应用，生成随包提供的 JDK AOT 缓存。[Compose 原生分发说明](https://kotlinlang.org/docs/multiplatform/compose-native-distribution.html)
2. [打包脚本](../desktopApp/packaging/macos/build-dmg.sh)复制训练完成的应用，核对版本号和缓存，重新对最外层应用做 ad hoc 签名，保留 Compose 的 JVM 权限。这样 AOT 训练新增的文件也进入签名覆盖范围。
3. 打包脚本用 `codesign --verify --strict` 检查最终签名，在 `dist/` 生成带 Applications 快捷方式的压缩 DMG。发布流程不挂载 DMG，也不再启动应用。

**分发限制**　当前使用 ad hoc 签名，未配置 Developer ID 或 Apple 公证。GitHub 下载的应用可能被 Gatekeeper 拦截。将来配置 Developer ID 时，应同时更新 Gradle 和脚本的签名步骤，保留嵌套代码签名，再对最终 DMG 做公证和装订。[Apple 公证说明](https://developer.apple.com/documentation/security/notarizing-macos-software-before-distribution)

## 排查窗口白屏

先退出 Venera，再从终端启动一次，临时关闭原生窗口背景。下次从 Finder 打开时会恢复默认效果。

```sh
JAVA_TOOL_OPTIONS=-Dvenera.disableSystemBackdrop=true /Applications/Venera.app/Contents/MacOS/Venera
```

若关闭背景后内容恢复，请记录 macOS 版本，并对比两次启动输出中的 `macOS backdrop` 和 `macOS startup frame`。前者表示安装的原生材质，后者表示 Compose 启动回调及所用渲染器。回调完成不能单独证明屏幕上没有遮挡。

## 侧栏与窗口外观

Sequoia 15.7.3 曾出现浅色正文配深色侧栏、黑色导航文字难以辨认的问题。窗口现在用实际应用主题设置 [NSWindow 的外观](https://developer.apple.com/documentation/appkit/nsappearance/name-swift.struct/darkaqua)，使系统材质与导航文字一起切换。Compose 在标题栏和侧栏下共用一层底色，按导航文字实际透明度和最不利的桌面背景检查对比度。即使原生材质延迟更新，正文仍保持不透明。

关闭应用的模糊效果，或在系统辅助功能中打开[减少透明度](https://developer.apple.com/documentation/appkit/nsworkspace/accessibilitydisplayshouldreducetransparency)，窗口会使用不透明底色。系统偏好在首次显示和重新取得焦点时读取。更改系统设置后切回 Venera 即可。窗口恢复时会扣除状态栏和程序坞占用的空间，断开显示器后会将窗口移回可用工作区。

macOS 启动器通过 [OpenJDK 25 的退出策略](https://github.com/openjdk/jdk25u/blob/master/src/java.desktop/macosx/classes/com/apple/eawt/_AppEventHandler.java#L108-L179) 将 ⌘Q 和程序坞的「退出」转成窗口关闭请求。测试时可在 WebDAV 上传中分别尝试这两种退出方式，检查是否出现与点击红色关闭按钮相同的等待提示。

在 macOS 上验收时，分别设置系统深色搭配应用浅色、系统浅色搭配应用深色，再切换回跟随系统。确认折叠和展开的侧栏都清晰，切换全屏、缩放窗口和关闭程序后再启动也不丢失窗口位置。离屏测试 `DesktopInteractionRegressionTest` 覆盖极端背景下的对比度，`UiGalleryTest` 的 `desktop-frame` 输出可以检查完整页面，原生材质和窗口控制按钮仍需在 Mac 上核对。

## 平台实现及仍需实机验证的部分

| 范围 | 已有实现 | 首次实机验证 |
| --- | --- | --- |
| 窗口 | [原生背景控制器](../desktopApp/src/desktopMain/kotlin/com/lings/venera/desktop/DesktopSystemBackdrop.kt)在 AWT 内容视图后方放置一张系统毛玻璃，供标题栏和侧栏共用。macOS 26 及以上在系统提供 `NSGlassEffectView` 时叠加 Liquid Glass。保留原生窗口按钮，正文单独裁圆角。 | 冷启动时确认内容未被遮住，在明暗背景之间拖动窗口，检查标题栏和侧栏连续性、正文圆角、全屏切换及 Retina 缩放。 |
| 数据和认证 | [平台服务](../composeApp/src/desktopMain/kotlin/com/lings/venera/platform/DesktopPlatformServices.kt)使用 `~/Library/Application Support/com.lings.venera` 和 `~/Library/Caches/com.lings.venera`，通过 `osascript` 调用 LocalAuthentication。 | 导入本地漫画，重启后读取进度。检查剪贴板、文件选择、应用锁认证成功和取消。 |
| 原生库 | Skiko 0.156.1、QuickJS 1.1.5、sqlite-jdbc 3.53.4.0 和 JNA JPMS 5.19.1 均提供 arm64 资源。发布构建会在训练前核对合并 JAR 里的 QuickJS、SQLite 和 JNA，移除其他平台的原生库。 | 从实际下载并安装的应用加载漫画源，检查数据库读写和窗口背景效果。 |
| 内嵌浏览器 | KCEF 首次启用时在应用数据目录安装 `kcef-bundle`，该过程独立于应用打包。 | 使用新账户测试 JCEF Helper、登录、Cookie 保存及退出。断网时验证本地阅读仍可使用。 |
