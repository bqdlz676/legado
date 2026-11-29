# 路线：D13 · DEM 单例缓存与解码下沉（总控出，派单输入附件）

> 为什么这份由总控写：写码代理不能给自己定路线（否则“路线错了没人挡”＝自评代验收的变体）。
> 本页只定**路线与判据**，不定实现细节；实施者按此实现，路线分歧回传总控，不得自行改路线。

## 一、缺陷事实（已核实，勿重复探索）

- `app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:18` 是 `object`，但 `load(context)` **不是缓存**：每次调用都 `assets.open` + `BitmapFactory.decodeStream` + `getPixels` + 逐像素转灰度。
- 调用点两处、各自解码一次：
  - `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:201` `elevation = DemTerrainLoader.load(context)`
  - `app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:56` `?: remember(context) { DemTerrainLoader.load(context) }`
- 后果两层：①同一进程内沙盘与回放各解一次、切换反复解；②解码发生在组合期（主线程），大盘面灰度 PNG 解码会直接进首帧耗时。

## 二、路线（唯一一条，不分叉）

**单一真值 + 解码下沉 + 失败也缓存。**

1. 新增 `DemTerrainCache`（`ui/map/sandbox/` 包内，纯 JVM object）：
   - 键 = 资产路径（`map/china_height.png`，取自 `DemTerrainLoader.ASSET_PATH` 单源）。
   - 值 = `TerrainElevation`，**含降级结果**（`Flat`）一起缓存：失败也缓存，避免每次进页面重试解码刷 logcat。
   - 并发：`@Volatile` 持值 + 单飞（`synchronized` 或 `Mutex` 二选一，不许双重检查漏洞）。
2. `DemTerrainLoader.load(context)` 改为**只读缓存**：命中直接返回；未命中返回 `TerrainElevation.Flat` 并**触发后台解码**（`Dispatchers.Default`，结果写回缓存）。
3. 调用点改订阅式：`SandboxScreen`/`ReplayScreen` 不再在组合期直接 `load`，改为读缓存状态（首次拿到 `Flat`，解码完成后重组拿真值）。**任何时刻都不许出空白地形**——`Flat` 就是兜底，不许改成“加载中什么都不画”。
4. `DemTerrainElevation` / `RasterDecoder` / `CrossingRasterBridge` 三处**一行不改**：本单只动装载层与两处调用点。

## 三、判据（自测必须逐条给证据）

- JVM 单测：同进程连续 `load` 两次 → 解码仅 1 次（计数桩：给 `DemTerrainLoader` 注入可数的 decode 函数，或对 `BitmapFactory` 抽接口；不许在测试里真读 assets）。
- 并发单测：8 线程并发首调 → 解码次数 = 1。
- 失败单测：解码抛异常 → 缓存写入 `Flat`，第二次调用不再尝试解码（计数 = 1）。
- 状态单测：首次返回 `Flat`，解码完成后同一 key 返回真值（不新增第二个实例）。
- 静态：`grep` 证明 `SandboxScreen`/`ReplayScreen` 里不再有组合期直接 `DemTerrainLoader.load` 的同步解码路径。
- 门禁：`kotlin-syntax-lint.py`、`check-frankenstein.py`（⑳，不许留旧解码副本）、`check-test-corpus-honesty.py --changed`、`check-problem-finding.py`、`check-anchor-normalize.py` 全 PASS。

## 四、二阶 / 三阶影响（必须写进报告，不许略）

- 二阶 1：`ReplayGround.kt:52` 用 `is DemTerrainElevation -> elevation.degraded` 判降级；缓存后同一实例被两处共享，`degraded` 语义必须仍按“本次资产是否退化”表达，不许变成“全局曾失败”。
- 二阶 2：内存。实测资产 1024×1024；灰度网格是 `IntArray`（4 字节/像素），常驻数组 1024² × 4B ≈ 4.0 MiB；解码峰值临时三份（ARGB_8888 Bitmap + `pixels` + `gray`）同时在堆约 12.0 MiB，Bitmap `recycle()` 后回落常驻。缓存**只允许一份**；另加 `ComponentCallbacks2.onLowMemory/onTrimMemory` 清理，清后下次进入重解（=可接受的第二次解码）。
- 二阶 3：包体与启动。解码下沉后首帧更快，但后台解码线程会与首帧竞争 CPU；必须在 `Dispatchers.Default` 且不阻塞 UI，必要时给一个低优先级调度。
- 三阶：将来若加第二份 DEM（如省域高精），键必须扩成「路径+包围盒」；本单把键设计成可扩，不写死单例语义为“全局唯一”。

## 五、边界（自拟兜底，不许留空白态）

- 资产缺失 / 解码返回 null / 尺寸退化：缓存 `Flat`，`degraded=true` 一次日志，不反复刷。
- 进程内存紧张被清：下次进入重解，UI 先 `Flat` 后真值，不抖动（切换真值时保持当前相机，不重置）。
- 并发切换沙盘/回放：单飞保证只有一个解码在飞，另一个等同一个结果。

## 六、不许做的事

- 不许引入任何第三方图片/地图库。
- 不许把解码搬到 `GlobalScope` 或裸 `Thread`（要用结构化并发 + 可取消）。
- 不许顺手改 `DemTerrainElevation` 的采样口径（那是已验收的纯 JVM 核心）。
- 不许删 `ReplayScreen` 的 `remember` 兜底而留下编译不过的引用。
