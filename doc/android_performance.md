# Venera 的 Android 性能调查

这次优先处理了启动画面等待、预编译覆盖和页面切换时的重组。已在 Windows 主机上构建并检查 Android release APK，尚未在手机上测量启动时间、掉帧或内存峰值。

## 启动路径

[MainActivity](../androidApp/src/main/kotlin/com/lings/venera/MainActivity.kt) 在首次创建时启动进程级会话。[VeneraApp](../composeApp/src/commonMain/kotlin/com/lings/venera/VeneraApp.kt) 根据核心服务、起始页和漫画源状态判断何时展示界面。

| 场景 | 撤下系统启动画面 | 调用 `reportFullyDrawn()` |
| --- | --- | --- |
| 首页、收藏 | 核心服务就绪后的首帧 | 同一阶段 |
| 发现、分类 | 核心服务就绪后，导航和加载占位已能显示 | 漫画源初始化结束后的帧 |
| 核心初始化失败 | 出现错误和重试入口 | 重试成功并达到相应就绪条件后 |

启动画面撤下不会跳过已有的应用锁。漫画源就绪也不代表所有远端封面都已下载。比较体验时，应分别记录初次显示、应用报告完整显示和首批内容出现时间。[Android 启动指标](https://developer.android.com/topic/performance/vitals/launch-time)

[AppContainer](../composeApp/src/commonMain/kotlin/com/lings/venera/AppContainer.kt) 将每日仓库和应用更新检查推迟到漫画源初始化结束一秒后，减轻网络客户端和 TLS 初始化对启动的竞争。用户主动发起的加载、同步和追更继续沿用各自的流程。

## 当前发行包核对

- [Startup Profile](../androidApp/src/main/baselineProfiles/startup-prof.txt) 补充了会话、数据库、追更统计和首屏组件。对照 R8 映射和 APK 中的 DEX 类定义，已确认 `MainActivity`、`AndroidAppSession`、`AppContainer`、`StartupUiStage`、`VeneraAppKt` 和 `CommonComponentsKt` 均在 `classes.dex`。启动配置影响 DEX 布局。[Android Startup Profiles](https://developer.android.com/topic/performance/startupprofiles/dex-layout-optimizations)
- [Baseline Profile](../androidApp/src/main/baseline-prof.txt) 更新了首页追更计数路径，并覆盖搜索、列表、漫画详情、图片和阅读。R8 展开结果包含 `startupUiStage`、`followedUpdateCountQuery`、`AppImage`、`ReaderScaffold` 和 `PagedReader`。发行包包含 `assets/dexopt/baseline.prof` 和 `baseline.profm`。这些规则按当前代码手工维护，仍需真机验证 ART 是否应用了配置。[Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) · [检查配置生效情况](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles)
- `StartupUiStageTest` 检查了初始页差异、等待、失败和恢复就绪的状态判断。主机测试不提供真实 GPU 或设备调度数据。

## 真机验证顺序

先用目前支持的 arm64-v8a 真机。固定系统版本、刷新率、温度和测试书库。分别对比上次与本次 release，保持相同的安装方式和编译状态。冷启动测试保留书库，单独记录初装首启。远端内容使用同一组可控响应。

| 优先级 | 复现场景 | 指标与决策 |
| --- | --- | --- |
| 1 | 首页启动，分别使用空书库与 5,000 本收藏。发现页启动时加入慢漫画源 | 对比初次显示时间、完整显示时间和可切换导航的时间。若完整显示仍慢，分开追踪 QuickJS 初始化与首批远端内容请求。 |
| 2 | 搜索后快速滚动封面列表，返回收藏、切换根页面，再滚回已浏览位置 | 记录帧耗时 P50、P95、P99 和超时帧。用 Perfetto 检查主线程文件查询、重组和 GPU。对照开启及关闭模糊效果的结果，避免将网络延迟归因于渲染。 |
| 3 | 同一本本地漫画和远端漫画连续翻页，再测高分辨率长图及脚本处理图片 | 记录翻页到可见的延迟、Java 堆、原生内存、GC 暂停。切章和退出后重开，确认最后阅读位置与收藏状态。 |

建议用 Macrobenchmark 的 `StartupTimingMetric`、`FrameTimingMetric`。在同一 APK 比较 `CompilationMode.None()` 和 `CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require)`，检查预编译本身的贡献。再用实测轨迹收敛手写规则。仓库目前没有独立的 Macrobenchmark 模块。[官方测量方法](https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile) · [指标定义](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)

## 下一轮值得验证的代码

1. [AppImage](../composeApp/src/commonMain/kotlin/com/lings/venera/ui/components/CommonComponents.kt) 在组合时检查已缓存文件是否存在。若主线程轨迹显示文件查询引起长帧，可把校验移出缓存锁，并验证文件删除、并发替换和合集授权失效。
2. [阅读进度写入](../composeApp/src/commonMain/kotlin/com/lings/venera/ui/pages/ComicPages.kt) 有一秒防抖，停留和退出时仍有同步 SQLite 操作。若跟踪到卡顿，可改用串行后台写入，并保证切章、退出时最后一页不会丢失或覆盖新进度。
3. [Android 自定义图片处理](../composeApp/src/androidMain/kotlin/com/lings/venera/data/PixelImage.android.kt) 解码时会同时持有 ARGB 位图和像素数组。以 2,000 × 6,000 像素为例，仅这两份像素约占 92 MiB。优先测量执行自定义脚本时的峰值，再决定是否按像素预算约束并发。普通封面和脚本处理图片要分开测量。
