# 锚点卡 · D13 DEM 单例缓存与解码下沉

> 配套写码报告 `docs/修复-D13-DEM单例缓存.md`；卡内引文逐字取自实现，行号可回源。路线总控附件：`docs/路线-D13-DEM单例缓存.md`。

## 一、事实锚点

- 缺陷原貌（改前，HEAD `4493d43`）：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt` 为 `object` 但 `load()` 不缓存，每次调用 `context.assets.open(ASSET_PATH)` + `BitmapFactory.decodeStream` + `bitmap.getPixels` + 逐像素 `(pixels[i] ushr 16) and 0xFF` 转灰度；两处调用点各自解码一次且在组合期主线程：`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:201`（改前 `elevation = DemTerrainLoader.load(context)`）、`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:56`（改前 `?: remember(context) { DemTerrainLoader.load(context) }`）。
- 缓存层新增：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainCache.kt:23` `object DemTerrainCache`；`:35` `peek(key)` 读当前值（null = 未解码）；`:44` `decodeOnce(key, decode)` 单飞解码，锁内二次检查，异常回落 Flat 一并缓存；`:66` `observe(key, onChange)` 订阅，注册即回推当前值，清理时回推 null，返回退订函数；`:77` `clear()` 清空全部栅格并向存活订阅者回推 null。
- 装载适配：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:35` `const val ASSET_PATH = "map/china_height.png"`（路径单源）；`:39` `decodeOverride` 测试注入桩；`:58` `cancelPendingDecodes()` 取消在飞解码并重建作用域（生命周期 seam）；`:72` `load(context)` 命中直返、未命中返 Flat 并后台解码；`:84` `decodeBlocking(context)` 原解码块下沉；`:108` `fallback(reason)` 一次性降级日志；`:117` `ensureMemoryCallbacks()` 挂 `ComponentCallbacks2`。
- 沙盘接线：`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:189` `rememberSandboxScene()`；`:199` `rememberDemElevation()`；`:204` `DisposableEffect(context)` 内触发 `load` 并 `observe`；`:212` `defaultScene(elevation)` 参数注入高程。
- 回放接线：`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:56` `injectedElevation` 优先级保留；`:57` `cachedElevation` 订阅态；`:60` `DisposableEffect`；`:61` 仅注入为空才触发解码；`:65-66` `resolvedElevation = injectedElevation ?: cachedElevation ?: Flat`。
- 降级判定口径（未改）：`app/src/main/java/io/legado/app/ui/map/replay/ReplayGround.kt:50-54` `isDegraded`：`Flat -> true`；`is DemTerrainElevation -> elevation.degraded`；其余 false。

## 二、可测判据

1. 单飞计数：同键连续两次 `decodeOnce`，解码块计数 = 1，两次返回同一实例。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:31`。
2. 并发单飞：8 线程 `CountDownLatch` 齐发首调同一键，解码计数 = 1。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:47`。
3. 失败不重试：解码抛 `IllegalStateException`，首次回落 `Flat`，第二次调用计数仍为 1、返回 `Flat`。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:66`。
4. 状态推进：未命中 `peek` 为 null；解码完成后同键 `peek` 与解码结果 `assertSame`，不新增第二个实例。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:83`。
5. 订阅回推：注册时无值不回推；`decodeOnce` 写回后订阅者收到同一实例。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:97`。
6. 内存清理：`clear()` 后订阅者收到 null、`peek` 为 null；再次解码计数 +1 且返回新实例（`assertNotSame`）。用例 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:110`。
7. 静态回证：两处壳层 `DemTerrainLoader.load` 均位于 `DisposableEffect` 块内，组合路径只读 `DemTerrainCache.peek`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:202-206`、`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:58-62`）。

## 三、边界 / 不覆盖什么

- 不碰三个已验收核心类：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainElevation.kt`、`app/src/main/java/io/legado/app/ui/map/crossing/terrain/RasterDecoder.kt`、`app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingRasterBridge.kt` 零改动，采样口径 / 灰度换算 / 桥接逻辑不本单复核。
- 不覆盖编译咬合、JVM 单测实跑与真机首帧耗时：沙箱禁本地编译，待云端 CI `testAppDebugUnitTest` 与出包后复验。
- 不覆盖回放导演跨真值切换的状态保留：Flat→真值重建 `ReplayDirector` 会清空告警台账等帧状态，列入报告 §6 待裁，另派单评估。
- 不覆盖域外 `crossing` / `globe` 栅格链路是否有同类重复解码，归地图域巡检单。
- 不碰工作区 B30 / B29 / D14 在飞改动文件；本单未做 git commit / push，未跑编译。

## 四、豁免排除记录

- `decodeOverride`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:39`）为测试注入计数桩 seam，生产链路不调用，静态扫描不可达属预期，不计孤儿入口。
- `cancelPendingDecodes()`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:58`）为进程退出 / 地图域销毁的生命周期收口 seam，当前无生产调用点，静态扫描不可达属预期，不计孤儿入口。
- 缓存失败只写 `TerrainElevation.Flat` 单例，不构造 `degraded=true` 的 `DemTerrainElevation`；`degraded` 仍按实例表达「本次资产是否退化」，不变成「全局曾失败」标志。
- 协程取消（`CancellationException`）在缓存层与解码块均原样上抛，不被记成失败 Flat；`SupervisorJob` 作用域子任务取消不连坐。
