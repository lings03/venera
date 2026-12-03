# 桌面 Native Image 可行性

核对日期：2026-11-01。目标是改善界面、滚动和翻页卡顿。

## 结论

Compose Desktop 有 Native Image 路线，但当前 Venera 还没有经过原生构建和完整功能验证，不能直接替换正式包。
本次保留 JVM 构建。Native Image 值得作为独立迁移评估，不能把它当成已验证的滚动性能修复。

当前 `nativeDistributions` 使用 `jpackage` / `jlink`，产物附带 Java 运行时，并未把应用字节码 AOT 编译成本机代码。
这是 [Compose 官方打包方式](https://kotlinlang.org/docs/multiplatform/compose-native-distribution.html)。

[Nucleus 的 Native Image 支持](https://nucleusframework.dev/en/docs/performance/graalvm/)提供了 Compose 的构建、
资源和 JNI 元数据集成。其 AWT 后端仍要求使用支持 AWT/Swing 的 BellSoft Liberica NIK；新窗口后端则需要迁移窗口入口。
冷启动和内存占用是值得测量的收益，持续运行的帧率必须单独比较，不能由“没有 JVM”推导。

## 当前依赖核对

当前应用使用 JDK 25、Kotlin 2.4.21、Compose 1.12.2、Skiko 0.150.2。

| 部分 | 现状与需要验证的工作 |
| --- | --- |
| 窗口与渲染 | `Main.kt` 使用 `SwingWindow`；窗口边框依赖 `ComposeWindow`、`SkiaLayer` 与 AWT。需要支持这些接口的 Native Image 工具链和启动初始化，或迁移窗口后端。 |
| 系统效果 | `DesktopSystemBackdrop.kt` 通过 JNA 调用 Windows DWM 和 macOS 接口，并包含回调、结构体。需验证反射、代理、JNI 元数据及两平台的模糊、缩放、全屏、窗口关闭。 |
| 漫画源脚本 | 已检查 QuickJS 1.0.9 的实际 JAR：自带 `META-INF/native-image/com.dokar.quickjs/quickjs/reachability-metadata.json`，不能因为使用脚本就判定不能原生化。仍需验证脚本回调、自定义图片处理与 native library 加载。 |
| 内嵌浏览器 | 已检查 KCEF/JCEF 2025.03.23 的实际 JAR，两者未内置 `META-INF/native-image` 元数据。`DesktopPlatformServices.prepareWebViewRuntime()` 还会安装并加载浏览器本地库；需补充或确认外部元数据，并验证登录、验证码、Cookie 和退出。缺少内置元数据本身不等于无法支持。 |
| 数据与网络 | 仍需验证 SQLite JDBC、SQLDelight、Ktor/OkHttp、TLS、代理和 WebDAV，尤其是 ServiceLoader、反射与资源加载。 |

GraalVM 支持 JNI，但 native 代码按名称访问的类、方法和字段需要在构建时登记；
可通过 [官方 tracing agent 流程](https://www.graalvm.org/latest/reference-manual/native-image/dynamic-features/JNI/)
采集，并补足未覆盖的功能路径。

本机当前没有 `native-image` 命令。本次完成的是源码、已解析依赖和文档核对，没有生成 Native Image，
也没有声称完成 JVM / Native Image 性能对比。

## 与滚动卡顿直接相关的排查点

以下是源码确认存在的主线程工作，尚未通过运行时采样确认它们是当前卡顿的主要原因：

- `CommonComponents.kt` 的 `AppImage` 在组合期间对命中的图片缓存调用 `FileSystem.exists`；列表出现新图片时会访问文件系统。
- `ComicPages.kt` 的 `rememberDebouncedPageWriter` 在 UI 协程及退出回调中调用同步 SQLite 历史记录写入。
  移到后台时要保留章节切换和退出时的最后进度，不能直接把写入放到会被取消的协程中。
- 玻璃效果、透明窗口、图片大小和实际启用的 Skiko 渲染后端都需要与长帧关联检查。
  当前 Skiko 源码默认在 Windows 选择 Direct3D，失败后可以降级；代码默认值不代表用户机器实际使用的后端。

应先用当前发布构建、固定本地漫画和相同窗口尺寸采样滚动/翻页，再分别比较冷缓存和热缓存。
可在应用运行后用 JDK 25 的 `jcmd` 记录 60 秒 JFR：

```powershell
jcmd -l
# 用上一条命令中 Venera 的进程号替换 <PID>，记录期间重复滚动和翻页。
jcmd <PID> JFR.start name=VeneraUI settings=profile duration=60s filename=venera-ui.jfr
```

重点检查 AWT 事件线程上的文件访问、SQLite、锁等待、重组，以及 GC 和渲染线程。
JFR 用于定位 CPU、IO 和暂停；判断是否更流畅还需要统计渲染长帧，不能只比较总运行时间。

若后续试验 Native Image，应保留 JVM 包作对照，并在 Windows/macOS 分别完成浏览器登录、脚本源、图片处理、
阅读进度、同步和退出回归，再比较相同内容下的帧时间、启动时间与内存。
