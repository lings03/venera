# macOS 发版

支持 **Apple Silicon（arm64）**。推送 `release` 时，[现有发布工作流](../.github/workflows/release.yml)在 `macos-15` 上用 AArch64 Microsoft OpenJDK 25 构建 `Venera-<版本>-macos-arm64.dmg`。最终发布任务等待 Android、Windows 和 macOS 三个任务成功，再把安装包一起附到 GitHub Release。[GitHub 托管运行器规格](https://docs.github.com/en/actions/reference/runners/github-hosted-runners) · [Microsoft OpenJDK 下载清单](https://learn.microsoft.com/en-us/java/openjdk/download)

## 构建与打包

1. Gradle 的 `:desktopApp:createReleaseDistributable` 使用 ProGuard 构建 `Venera.app`，再用临时书库启动一次应用，生成随包提供的 JDK AOT 缓存。[Compose 原生分发说明](https://kotlinlang.org/docs/multiplatform/compose-native-distribution.html)
2. [打包脚本](../desktopApp/packaging/macos/build-dmg.sh)复制训练完成的应用，核对版本号和缓存，重新对最外层应用做 ad hoc 签名，保留 Compose 的 JVM 权限。这样 AOT 训练新增的文件也进入签名覆盖范围。
3. 直接在 `dist/` 生成带 Applications 快捷方式的 DMG 并上传。发布流程不运行测试，不挂载 DMG，也不再启动应用。

**分发限制**　当前使用 ad hoc 签名，未配置 Developer ID 或 Apple 公证。GitHub 下载的应用可能被 Gatekeeper 拦截。将来配置 Developer ID 时，应同时更新 Gradle 和脚本的签名步骤，保留嵌套代码签名，再对最终 DMG 做公证和装订。[Apple 公证说明](https://developer.apple.com/documentation/security/notarizing-macos-software-before-distribution)

## 排查窗口白屏

先退出 Venera，再从终端启动一次，临时关闭原生窗口背景。下次从 Finder 打开时会恢复默认效果。

```sh
JAVA_TOOL_OPTIONS=-Dvenera.disableSystemBackdrop=true /Applications/Venera.app/Contents/MacOS/Venera
```

若关闭背景后内容恢复，请记录 macOS 版本，并对比两次启动输出中的 `macOS backdrop` 和 `macOS startup frame`。前者表示安装的原生材质，后者表示 Compose 启动回调及所用渲染器。回调完成不能单独证明屏幕上没有遮挡。

## 平台实现及仍需实机验证的部分

| 范围 | 已有实现 | 首次实机验证 |
| --- | --- | --- |
| 窗口 | [原生背景控制器](../desktopApp/src/desktopMain/kotlin/com/lings/venera/desktop/DesktopSystemBackdrop.kt)在 AWT 内容视图后方放置一张系统毛玻璃，供标题栏和侧栏共用。macOS 26 及以上在系统提供 `NSGlassEffectView` 时叠加 Liquid Glass。保留原生窗口按钮，正文单独裁圆角。 | 冷启动时确认内容未被遮住，在明暗背景之间拖动窗口，检查标题栏和侧栏连续性、正文圆角、全屏切换及 Retina 缩放。 |
| 数据和认证 | [平台服务](../composeApp/src/desktopMain/kotlin/com/lings/venera/platform/DesktopPlatformServices.kt)使用 `~/Library/Application Support/com.lings.venera` 和 `~/Library/Caches/com.lings.venera`，通过 `osascript` 调用 LocalAuthentication。 | 导入本地漫画，重启后读取进度。检查剪贴板、文件选择、应用锁认证成功和取消。 |
| 原生库 | 已检查依赖内的 Mach-O 头，Skiko 0.156.1、QuickJS 1.1.4、sqlite-jdbc 3.53.4.0 和 JNA JPMS 5.19.1 均提供 arm64 资源。 | 从实际下载并安装的应用加载漫画源，检查数据库读写和窗口背景效果。 |
| 内嵌浏览器 | KCEF 首次启用时在应用数据目录安装 `kcef-bundle`，该过程独立于应用打包。 | 使用新账户测试 JCEF Helper、登录、Cookie 保存及退出。断网时验证本地阅读仍可使用。 |
