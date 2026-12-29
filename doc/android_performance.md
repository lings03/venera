# Venera 的 Android 性能调查

已在 Windows 主机上构建并检查 Android release APK，并在 Android 17 真机复测了滚动。启动和内存峰值仍需专门测量。

## Android 17 滚动兼容性

在 Adreno 830 上，使用 MIUIX 0.9.5-rc07 的版本连续三次在滚动时由系统 RenderThread 报出 `VK_ERROR_DEVICE_LOST`，随后进程因 `SIGABRT` 退出。[rc06 的玻璃合成条件](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc06/miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/Glass.kt#L285)与 [rc07 的描边隔离条件](https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc07/miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/Glass.kt#L368-L369)存在差异，日志无法定位到单个着色器。

Android 编译和运行时统一使用 `miuixAndroid` 指定的 rc06，桌面端保留 rc07。原机覆盖安装后，在收藏和首页共执行 14 次不同速度的上下滑动。进程保持不变，渲染管线仍为 Skia Vulkan，未出现新崩溃。升级前可按相同场景复测，重点检查浮动顶栏和底栏出现、消失及快速反向滑动。

## 启动路径

[MainActivity](../androidApp/src/main/kotlin/com/lings/venera/MainActivity.kt) 在首次创建时启动进程级会话。[VeneraApp](../composeApp/src/commonMain/kotlin/com/lings/venera/VeneraApp.kt) 根据核心服务、起始页和漫画源状态判断何时展示界面。

| 场景 | 撤下系统启动画面 | 调用 `reportFullyDrawn()` |
| --- | --- | --- |
| 首页、收藏 | 核心服务就绪后的首帧 | 同一阶段 |
| 发现、分类 | 核心服务就绪后，导航和加载占位已能显示 | 漫画源初始化结束后的帧 |
| 核心初始化失败 | 出现错误和重试入口 | 重试成功并达到相应就绪条件后 |

启动画面撤下不会跳过已有的应用锁。漫画源就绪也不代表所有远端封面都已下载。比较体验时，应分别记录初次显示、应用报告完整显示和首批内容出现时间。[Android 启动指标](https://developer.android.com/topic/performance/vitals/launch-time)

[AppContainer](../composeApp/src/commonMain/kotlin/com/lings/venera/AppContainer.kt) 将每日仓库和应用更新检查推迟到漫画源初始化结束一秒后，减轻网络客户端和 TLS 初始化对启动的竞争。用户主动发起的加载、同步和追更继续沿用各自的流程。

[首页快照](../composeApp/src/commonMain/kotlin/com/lings/venera/data/HomeDashboardSnapshot.kt) 只查询图片收藏和漫画源的数量。图片收藏分布图留到打开图片收藏页时计算。隐藏的书架只保留快捷入口计数，如果仅显示「继续阅读」，只查询最近的一条历史记录。未开启 WebDAV 自动同步时，应用也不再为了判断是否上传而序列化整份设置。

## 当前发行包核对

- [Startup Profile](../androidApp/src/main/baselineProfiles/startup-prof.txt) 补充了会话、数据库、追更统计和首屏组件。对照 R8 映射和 APK 中的 DEX 类定义，已确认 `MainActivity`、`AndroidAppSession`、`AppContainer`、`StartupUiStage`、`VeneraAppKt` 和 `CommonComponentsKt` 均在 `classes.dex`。启动配置影响 DEX 布局。[Android Startup Profiles](https://developer.android.com/topic/performance/startupprofiles/dex-layout-optimizations)
- [Baseline Profile](../androidApp/src/main/baseline-prof.txt) 更新了首页追更计数路径，并覆盖搜索、列表、漫画详情、图片和阅读。R8 展开结果包含 `startupUiStage`、`followedUpdateCountQuery`、`AppImage`、`ReaderScaffold` 和 `PagedReader`。发行包包含 `assets/dexopt/baseline.prof` 和 `baseline.profm`。这些规则按当前代码手工维护，仍需真机验证 ART 是否应用了配置。[Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) · [检查配置生效情况](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles)
- `StartupUiStageTest` 检查了初始页差异、等待、失败和恢复就绪的状态判断。主机测试不提供真实 GPU 或设备调度数据。
- 直接分发的 release APK 使用 [AGP 的 DEX 压缩选项](https://developer.android.com/reference/tools/gradle-api/9.4/com/android/build/api/dsl/DexPackaging)，调试包保持默认设置。安装过程可能增加解压工作，仍需用同一台设备比较首次启动和安装空间。两个 arm64 原生库都保持未压缩，APK 已通过 `zipalign -c -P 16 -v 4` 和签名检查。按 R8 映射核对，本次新增的 `HomeMode` 和 `HomeSection` 也位于首个 DEX 中。

## 真机验证顺序

先用目前支持的 arm64-v8a 真机。固定系统版本、刷新率、温度和测试书库。分别对比上次与本次 release，保持相同的安装方式和编译状态。冷启动测试保留书库，单独记录初装首启。远端内容使用同一组可控响应。

| 优先级 | 复现场景 | 指标与决策 |
| --- | --- | --- |
| 1 | 首页启动，分别使用空书库与 5,000 本收藏。发现页启动时加入慢漫画源 | 对比初次显示时间、完整显示时间和可切换导航的时间。若完整显示仍慢，分开追踪 QuickJS 初始化与首批远端内容请求。 |
| 2 | 搜索后快速滚动封面列表，返回收藏、切换根页面，再滚回已浏览位置 | 记录帧耗时 P50、P95、P99 和超时帧。用 Perfetto 检查主线程文件查询、重组和 GPU。对照开启及关闭模糊效果的结果，避免将网络延迟归因于渲染。 |
| 3 | 同一本本地漫画和远端漫画连续翻页，再测高分辨率长图及脚本处理图片 | 记录翻页到可见的延迟、Java 堆、原生内存、GC 暂停。切章和退出后重开，确认最后阅读位置与收藏状态。 |

建议用 Macrobenchmark 的 `StartupTimingMetric`、`FrameTimingMetric`。在同一 APK 比较 `CompilationMode.None()` 和 `CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require)`，检查预编译本身的贡献。再用实测轨迹收敛手写规则。仓库目前没有独立的 Macrobenchmark 模块。[官方测量方法](https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile) · [指标定义](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)

## 下一轮值得验证的代码

1. [AppImage](../composeApp/src/commonMain/kotlin/com/lings/venera/ui/components/CommonComponents.kt) 的路径缓存命中不再同步查询文件系统。仅当图片加载失败且发现缓存文件已经消失时重新解析一次。真机测试应覆盖滚动中清理缓存、漫画源替换、图片处理脚本变更和合集成员移除。
2. [阅读进度写入](../composeApp/src/commonMain/kotlin/com/lings/venera/ui/pages/ComicPages.kt) 有一秒防抖，停留和退出时仍有同步 SQLite 操作。若跟踪到卡顿，可改用串行后台写入，并保证切章、退出时最后一页不会丢失或覆盖新进度。
3. [Android 自定义图片处理](../composeApp/src/androidMain/kotlin/com/lings/venera/data/PixelImage.android.kt) 解码时会同时持有 ARGB 位图和像素数组。以 2,000 × 6,000 像素为例，仅这两份像素约占 92 MiB。优先测量执行自定义脚本时的峰值，再决定是否按像素预算约束并发。普通封面和脚本处理图片要分开测量。
