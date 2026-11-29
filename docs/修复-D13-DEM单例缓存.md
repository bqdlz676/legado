# 修复报告 D13 · DEM 单例缓存与解码下沉

锚点卡：docs/锚点/D13-DEM单例缓存.md

> 缺陷号：D13 运行时装载层收口。本单只动装载层（新增 1 个 `DemTerrainCache`）+ 两处调用点 + 同包测试；不碰 `DemTerrainElevation` / `RasterDecoder` / `CrossingRasterBridge` 三个已验收核心类。
> 路线附件：`docs/路线-D13-DEM单例缓存.md`（总控派单输入，路线不由本单自定）。
> 锚点卡：`docs/锚点/D13-DEM单例缓存.md`。

## 守则回执

- 指纹：`docs/机制-子代理必读.md=ab354b280391`；`docs/机制-总控必读.md=4321d8bda542`；`docs/落文-规矩总纲.md=6c4eaabada79`。
- 逐字引用 1：「**禁 git 写操作**：不许 add/commit/push/revert/checkout——提交由总控统一做。」（`docs/机制-子代理必读.md:11`）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（`docs/机制-子代理必读.md:12`）
- 逐字引用 3：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（`docs/机制-子代理必读.md:13`）
- 适用条款：R57 一条缺陷一单；§7-1 Kotlin 语法预检必跑；§7-5 新公开入口自证接线；B1 未验证项如实标注；A3 新逻辑接好再清旧口径，不留并行兼容层。

## 0. 总结论

**装载层闭环完成，本单静态自检通过；整闸他单红点归属见 §3.5；编译 / 单测真值以云端 CI 为准（沙箱禁本地编译）。**

三处已核实事实（路线 §一，本单未重复探索）逐条收口：

1. `app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt` 虽是 object 但 `load()` 不缓存，每次调用都 `assets.open` + `BitmapFactory.decodeStream` + `getPixels` + 逐像素转灰度 → 现改为只读单例缓存，解码结果（含失败兜底 Flat）只持一份。
2. 沙盘 / 回放两处调用点各自解码一次，且都在组合期主线程 → 两处改为 DisposableEffect 订阅缓存状态：组合期只读 `peek`，未命中先拿 `Flat` 兜底，后台 `Dispatchers.Default` 解码写回后重组换真值。
3. 失败也缓存：解码异常（协程取消除外）回落 `Flat` 并写回缓存，第二次进入不再重试解码刷 logcat。

## 1. 任务与范围

### 1.1 本单改动文件（白名单内）

- 新增 `app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainCache.kt`（纯 JVM 缓存层）
- 改写 `app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt`（Android 薄适配，解码块原样下沉）
- 改接线 `app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt`（沙盘订阅式取高程）
- 改接线 `app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt`（回放订阅式取高程）
- 新增 `app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt`（同包纯 JVM 单测）

### 1.2 红线核对

- 核心三类一行未改：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainElevation.kt`、`app/src/main/java/io/legado/app/ui/map/crossing/terrain/RasterDecoder.kt`、`app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingRasterBridge.kt` 均不在 `git diff` 清单内（见 §3 grep 证据）。
- 未做任何 git add / commit / push / revert / checkout；未跑 gradle / kotlinc / assemble。
- 工作区 B30 / B29 / D14 未提交改动文件（`HighlightFragment.kt`、`TocActivity.kt`、`HandleFileSheet.kt`、`BackupSection.kt`、`SheetExitController.kt`、`RelationActivity.kt` 等）零触碰。

## 2. 改动清单（文件:行 + before/after）

### 2.1 新增缓存层 `DemTerrainCache.kt`

- 键 = 资产路径字符串（当前取 `DemTerrainLoader.ASSET_PATH` 单源）；值 = `TerrainElevation`，失败兜底 `Flat` 一并缓存。
- 并发：`@Volatile` 持值 + `synchronized(lock)` 单飞，锁内二次检查，同一 key 并发首调只跑一个解码块，其余等同一结果；不使用有漏洞的双重检查锁定。
- 订阅：`observe(key) { onChange }` 注册即回推当前值，写回后通知；清理时回推 `null`；返回退订函数。
- 清理：`clear()` 清空全部栅格并向存活订阅者回推 `null`，供内存回调调用。
- 键扩展位：注释标明将来加省域高精 DEM 时，键扩成「路径 + 包围盒」复合字符串即可，本类不写死「全局唯一栅格」语义（路线 §四 三阶）。

### 2.2 `DemTerrainLoader.kt` 改写

- 改前（HEAD `4493d43`）：`load(context)` 内联完成 `assets.open` → `decodeStream` → `getPixels` → 灰度转换 → `DemTerrainElevation.create`，每次调用同步解码；`ASSET_PATH` 为 private。
- 改后：
  - `load(context)`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:72`）：先 `DemTerrainCache.peek(ASSET_PATH)`，命中直返；未命中挂接内存回调后，在 `SupervisorJob + Dispatchers.Default` 作用域内启动一次后台解码，函数立即返回 `TerrainElevation.Flat`。
  - `decodeBlocking(context)`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:84`）：原解码块原样下沉到此私有函数；`CancellationException` 原样上抛，其余异常走 `fallback`。
  - `ASSET_PATH`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:35`）提升为 `const val` 公开单源，缓存键与两处调用点都取它，不复制字面量。
  - `decodeOverride`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:39`）：测试注入计数桩 seam，生产保持 null；非 null 时后台解码走桩，不读 assets。
  - `ensureMemoryCallbacks()`（`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:117`）：向 `appCtx` 注册 `ComponentCallbacks2`，`onTrimMemory(level >= TRIM_MEMORY_BACKGROUND)` 与 `onLowMemory` 均调 `DemTerrainCache.clear()`。
  - 降级日志 `failureLogged` 一次性口径保留：只打一次 `Log.w`，不反复刷 logcat。

### 2.3 沙盘调用点 `SandboxScreen.kt`

- 改前（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:201`）：`defaultScene(context)` 内 `elevation = DemTerrainLoader.load(context)`，组合期同步解码。
- 改后：
  - `rememberSandboxScene()`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:189`）先取订阅高程 `rememberDemElevation()`，再 `remember(elevation)` 组装场景；真值到达时场景随高程键重组。
  - `rememberDemElevation()`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:199`）：初始值读 `DemTerrainCache.peek(...)`；`DisposableEffect(context)` 内触发 `load(context)` 并 `observe` 写回回调刷新状态；退订在 `onDispose`。
  - `defaultScene(elevation)`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:212`）不再接 `Context`，高程由参数注入；未命中兜底 `TerrainElevation.Flat`，任何时刻不出空白地形。

### 2.4 回放调用点 `ReplayScreen.kt`

- 改前（`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:56`）：`?: remember(context) { DemTerrainLoader.load(context) }`，组合期同步解码。
- 改后（`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:56-68`）：
  - `injectedElevation = elevation ?: director?.elevation` 保持原优先级（外部显式注入 > 导演自带）；仅当两者都为空才触发资产解码。
  - `cachedElevation` 初始读 `peek`；`DisposableEffect` 内按注入是否为空决定是否 `load(context)`，`observe` 写回回调刷新；退订在 `onDispose`。
  - `resolvedElevation = injectedElevation ?: cachedElevation ?: Flat`；`activeDirector` 仍由 `remember(resolvedElevation)` 持有，高程换真值时导演随键重建（与原 remember 键口径一致）。

## 3. grep 证据

### 3.1 组合期已无同步解码路径

```
$ grep -n "DemTerrainLoader.load" app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt
app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:205:        DemTerrainLoader.load(context)
app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:61:        if (injectedElevation == null) DemTerrainLoader.load(context)
```

两处 `load` 均位于 `DisposableEffect` 块内（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:204`、`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:60`），不在组合期直调；组合路径只读 `DemTerrainCache.peek`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:202`、`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:58`）。

### 3.2 核心三类未改

```
$ git diff --name-only HEAD | grep -E "DemTerrainElevation.kt|RasterDecoder.kt|CrossingRasterBridge.kt"
（空输出）
```

### 3.3 新符号接线自证（§7-5）

```
$ grep -rn "DemTerrainCache" app/src/main --include=*.kt
app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:36:import io.legado.app.ui.map.sandbox.DemTerrainCache
app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:58:        mutableStateOf<TerrainElevation?>(DemTerrainCache.peek(DemTerrainLoader.ASSET_PATH))
app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:62:        val unsubscribe = DemTerrainCache.observe(DemTerrainLoader.ASSET_PATH) { cachedElevation = it }
app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainCache.kt:23:object DemTerrainCache {
app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:73:        DemTerrainCache.peek(ASSET_PATH)?.let { return it }
app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:76:            DemTerrainCache.decodeOnce(ASSET_PATH) {
app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:124:                        DemTerrainCache.clear()
app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:129:                    DemTerrainCache.clear()
app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:202:        mutableStateOf<TerrainElevation?>(DemTerrainCache.peek(DemTerrainLoader.ASSET_PATH))
app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:206:        val unsubscribe = DemTerrainCache.observe(DemTerrainLoader.ASSET_PATH) { state = it }
```

`decodeOnce` / `peek` / `observe` / `clear` 调用方：`DemTerrainLoader.kt` 与两处壳层，无孤儿入口。`decodeOverride` 为测试注入 seam，`cancelPendingDecodes()` 为生命周期收口 seam，二者当前均无生产调用点，静态扫描不可达属预期，已在此登记。

### 3.4 路线 §三 五条判据自测证据

1. **同进程连续两次 load → 解码仅 1 次**：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:31` `同键连续两次解码只跑一次且返回同一实例`，计数桩 `AtomicInteger` 两次调用后 `assertEquals(1, count.get())`，`assertSame(first, second)`。
2. **8 线程并发首调 → 解码次数 = 1**：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:47` `8 线程并发首调同一键解码仅一次`，`CountDownLatch` 齐发 8 线程，`assertEquals(1, count.get())`。
3. **解码抛异常 → 缓存 Flat，第二次不再解码**：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:66` `解码抛异常缓存 Flat，第二次不再尝试解码`，首次回落 `Flat`，二次计数仍为 1，返回 `Flat`。
4. **首次 Flat，解码完成后同键返回真值且不新增实例**：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:83` `未命中先兜底 Flat，解码完成后同键返回真值且不新增实例`，首查 `peek` 为 null，解码后 `assertSame(decoded, cached)`。
5. **清理后重解：计数 +1 且返回新实例**：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:110` `内存清理后通知订阅者为空，再次解码计数加一并返回新实例`，`clear()` 后订阅者收到 `null`，再次 `decodeOnce` 计数 2、`assertNotSame(before, after)`，并与 `peek` 同实例。
6. **静态 grep 证明无组合期同步解码路径**：见 §3.1。

### 3.5 门禁结果

- `python3 data_scripts/kotlin-syntax-lint.py`（5 个本单文件）：`KOTLIN-LINT: PASS（5 个文件）`。
- `python3 data_scripts/check-frankenstein.py`：`FRANKENSTEIN: PASS`（在册命中全部豁免，无未在册缝合怪）。
- `python3 data_scripts/check-test-corpus-honesty.py --changed`：整闸 FAIL，9 处命中全部位于他单测试（`help/bubble/*`、`ui/book/read/ink/*`），本单 `DemTerrainCacheTest.kt` 0 命中。
- `python3 data_scripts/check-problem-finding.py`：整闸判红 1 份 `docs/验收-InkReadActivity接线-2026-11-29.md`（他单 Ink 域，缺「新发现问题」节），本单报告不在判红清单；本报告 §6 新发现问题节逐条含处置状态。
- `python3 data_scripts/check-anchor-normalize.py`：整闸 FAIL，红点全部位于他单报告 `docs/修复-Q584-冻结动作契约收束.md`，本单三份文档 0 命中；本报告锚点全路径化，见 §3 各条。
- `python3 data_scripts/check-report-fields.py docs/修复-D13-DEM单例缓存.md`：`PASS`（A/B/C/D 四件套齐，单列复核）。

## 4. 二阶 / 三阶影响（路线 §四，不许略）

### 4.1 二阶 1：`degraded` 降级语义不可变成「全局曾失败」

`app/src/main/java/io/legado/app/ui/map/replay/ReplayGround.kt:50-54` `isDegraded` 按**实例**判：`TerrainElevation.Flat -> true`；`is DemTerrainElevation -> elevation.degraded`；其余 false。缓存后同一实例被沙盘 / 回放两处共享，本单口径：

- 失败只缓存 `TerrainElevation.Flat` 单例，不构造一个 `degraded=true` 的 `DemTerrainElevation` 充当真值，避免「全局曾失败」标志渗进后续采样实例。
- 真值实例的 `degraded` 仍表达「本次资产栅格是否退化」（尺寸 / 内容校验结论，构造时定死），缓存共享不改写该标志；内存清理后重解得到的是新实例，按当次解码结果判降级。
- 退化栅格在 `decodeBlocking` 内即回落 `Flat`，不进缓存为半残真值实例。

### 4.2 二阶 2：内存与常驻份额

- 实测资产 `app/src/main/assets/map/china_height.png`：`file` 取证 1024×1024、8-bit 灰度、文件 128,523 B。灰度网格为 `IntArray`（4 字节 / 像素），常驻数组 1024² × 4B = 4,194,304 B ≈ **4.0 MiB**。
- 解码峰值临时三份同时在堆：ARGB_8888 Bitmap 4.0 MiB + `pixels` IntArray 4.0 MiB + `gray` IntArray 4.0 MiB ≈ **12.0 MiB**；Bitmap 在 `app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:96` `recycle()`，`pixels` 随作用域回收，峰值回落到常驻份额。
- 缓存**只允许一份**：单 key 单值，沙盘 / 回放共享同一实例，不各持一份网格。
- `onTrimMemory` / `onLowMemory` 清理后下次进入重解（路线允许的第二次解码）；清理期间新进入页面先 `Flat` 后真值，不抖动。

### 4.3 二阶 3：包体与启动竞争

- 解码下沉后首帧不再等 PNG 解码，首帧耗时下降；后台解码跑在 `Dispatchers.Default`，不阻塞 UI 线程。
- 后台线程仍会与首帧渲染竞争 CPU；本单未额外压低线程优先级（Default 调度池共享）。若真机实测首帧仍被解码抢占，再评估给解码块单独降优先级或延后到首帧后——列入 §6 待裁项。
- 包体无变化：未引入第三方图片 / 地图库（路线 §六），资产仍是原有 `map/china_height.png`。

### 4.4 三阶：多 DEM 扩展位

将来加第二份 DEM（如省域高精）时，缓存键扩成「路径 + 包围盒」复合字符串即可；`DemTerrainCache` 键类型为 `String`，不把语义写死成「进程内全局唯一栅格」。采样口径仍归 `DemTerrainElevation` 核心，缓存层不感知。

## 5. 自查反例、改坏推演与边界（路线 §五兜底）

### 5.1 自查反例 / 改坏推演

- **改坏推演 1（订阅不回推清理）**：若 `clear()` 只清地图、不通知订阅者，存活组合的 Compose 状态会继续持有旧真值实例，既不回退 `Flat` 也不触发重解，低内存裁剪后画面与缓存口径脱节；本单已改为清理时向订阅者回推 `null`（见 §6A O-1）。
- **改坏推演 2（清理即触发重解风暴）**：若壳层收到 `null` 后立刻主动 `load` 重解，一次内存裁剪会让所有存活订阅者同时抢解码；本单壳层回调只刷新状态、不主动重解，重解留到下次进入 / effect 重跑，单飞再兜底同键只解一份（见 §6A 风暴结论）。
- **改坏推演 3（取消被记成失败 Flat）**：若后台作用域取消时把 `CancellationException` 吞成 `Flat` 写回缓存，后续同键会拿到半残兜底值且不再解码；缓存层与解码块均原样上抛取消，不记失败。

### 5.2 边界清单

- **资产缺失 / 解码返回 null / 尺寸退化**：`decodeBlocking` 回落 `Flat`，一次性降级日志；结果由缓存写回，不反复重试。
- **进程内存紧张被清**：`clear()` 后 `peek` 为 null，下次进入重解；UI 先画 `Flat` 再换真值。沙盘相机 `CameraRig` 与交互 `SandboxInteraction` 由独立 `remember` 持有，场景换真值不重置当前相机（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:49-50`）。
- **并发切换沙盘 / 回放**：单飞保证同一 key 只有一个解码在飞，后到者等同一结果，不并行解两份 PNG。
- **协程取消**：`CancellationException` 不被缓存层吞成失败 Flat，原样上抛；后台作用域为 `SupervisorJob`，子任务取消不连坐。
- **空数据 / 坐标非法**：仍由 `DemTerrainElevation.heightAt` 既有兜底返回 0.0，本单未改采样口径。

## 6. 新发现问题

1. 回放导演随 `resolvedElevation` 键重建：Flat→真值切换时，`ReplayDirector` 内已持有的告警台账等帧状态随重建清空 —— 待裁（是否需要跨真值切换保留导演状态，交地图域另派单评估，本单不动）。
2. 后台解码线程与首帧渲染竞争 CPU，本单未单独压低解码线程优先级 —— 已入队（真机实测首帧耗时后再定是否降优先级或延后解码）。
3. 域外 `crossing` / `globe` 侧栅格（`RasterDecoder` 链路）是否存在同类组合期同步解码 / 重复解码，本单未排查 —— 已入队（交地图域巡检单复核，红线内不碰核心类）。

## 6A. 验收补强项处置（D13 独立验收 2026-11-29 判出，本单收口）

依据 `docs/验收-D13-2026-11-29.md` §三 B-1 / B-2 / O-1 / O-2 与 §6.2 口径纠正，逐项处置如下；未做 git 写、未本地编译，编译与单测真值待云端 CI。

### 6A.1 B-1 · 测试例 6 补「清后重解」断言 —— 已修

- 落点：`app/src/test/java/io/legado/app/ui/map/sandbox/DemTerrainCacheTest.kt:110`。
- 处置：例 6 由「只断言 `clear()` 后 `peek` 为 null」补强为完整链路——先解码持 `before` 实例；`clear()` 后断言订阅者收到 `null`、`peek` 为 null；再次 `decodeOnce` 后断言计数 = 2（清后只再解一次，计数 +1）、`assertNotSame(before, after)`（拿到新实例，不是旧实例）、`after` 与 `peek` 同实例。
- 可证伪性：若清理未真正清空（二次命中旧实例），计数停在 1 且 `after === before`，两条断言同时红；若清理未通知订阅者，`seen.last()` 为旧真值，`assertNull` 红。

### 6A.2 B-2 · 报告格式缺项（锚点卡声明 / 反例关键词）—— 已修

- 落点：本报告首行与 §5。
- 处置：首 3 行内补 `锚点卡：docs/锚点/D13-DEM单例缓存.md` 声明行；§5 标题与正文补入「自查反例 / 改坏推演」关键词（§5.1 三条改坏推演）。`check-report-fields.py` 对本报告单跑 PASS（A/B/C/D 四件套齐）。

### 6A.3 O-1 · `clear()` 不通知订阅者 —— 已修

- 落点：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainCache.kt:77`。
- 处置：`clear()` 清空 `values` 后，经 `notifyCleared()` 向全部存活订阅者回推 `null`；订阅回调签名改为 `(TerrainElevation?) -> Unit`。两处壳层状态本就是 `TerrainElevation?`（`app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScreen.kt:201`、`app/src/main/java/io/legado/app/ui/map/replay/ReplayScreen.kt:57`），收到 `null` 后状态回退，解析侧仍走 `?: Flat` 兜底，不出空白地形。
- 二阶影响 · 重解风暴结论：**不构成重解风暴**。理由四条：
  1. 触发源单一：只有 `onTrimMemory(TRIM_MEMORY_BACKGROUND 以上)` / `onLowMemory` 两条内存回调会调 `clear()`，不是页面切换或滚动的高频路径。
  2. 壳层不主动重解：两处订阅回调只把收到的值写进 Compose 状态，不回调 `load`；收到 `null` 后停在 `Flat` 帧，重解留到下次进入 / `DisposableEffect` 重跑，清理当下不会爆发并发解码。
  3. 单飞兜底：即便后续个别壳层触发重解，`decodeOnce` 单飞锁保证同键在飞只有一个解码块，不会并行解多份 PNG。
  4. 无自激循环：重解写回后缓存重新驻留，下一次系统内存施压才会再清；「清→解→清」之间隔着系统回调档位，不存在回调内递归触发。
- 残余边界：存活组合在清理后到下次 effect 重跑之间显示 `Flat`，不自动拉回真值；这是有意取舍（避免低内存时立刻重新占回 4.0 MiB 常驻），与路线 §五「下次进入重解」口径一致。

### 6A.4 O-2 · 后台作用域无对外取消入口 —— 已修（seam 登记）

- 落点：`app/src/main/java/io/legado/app/ui/map/sandbox/DemTerrainLoader.kt:58`。
- 处置：新增 `cancelPendingDecodes()`：取消当前在飞解码的 `SupervisorJob` 并重建作用域；被取消的协程抛 `CancellationException`，缓存层原样上抛、不记成失败 `Flat`；重建后后续 `load` 仍可正常解码。
- 现状边界：当前单飞 + 一次性解码，屏幕离场不取消属有意预热（解码完成写缓存供下次进入命中），暂无生产调用点；该入口登记为进程退出 / 地图域销毁时的生命周期收口 seam，口径同 `decodeOverride` 测试桩豁免，不构成孤儿生产链路。

### 6A.5 口径纠正 · 常驻 / 峰值份额 —— 已修

- 实测：`file app/src/main/assets/map/china_height.png` → 1024×1024、8-bit 灰度、128,523 B。
- 纠正前（误）：「大盘面约 3.2M 像素 ≈ 12.8MB 常驻」。纠正后（实）：常驻 `IntArray` 1024² × 4B ≈ 4.0 MiB；解码峰值临时三份（ARGB_8888 Bitmap + `pixels` + `gray`）约 12.0 MiB，Bitmap `recycle()` 后回落常驻。
- 对齐面：本报告 §4.2 / §8.2、路线 `docs/路线-D13-DEM单例缓存.md` §四二阶 2、反思 `docs/反思-D13-DEM单例缓存.md` 第 3 条已同步，不留两头不一致。

## 7. 认知成本

- 新增概念一层：`DemTerrainCache`（纯 JVM 缓存 + 单飞 + 订阅）；`DemTerrainLoader` 由「解码者」变薄为「缓存适配 + 后台触发」。
- 接手路径：先看 `DemTerrainCache.kt` 的 `peek / decodeOnce / observe / clear` 四个入口，再看 `DemTerrainLoader.load` 的命中 / 未命中两条路；两处壳层只是订阅接线，不含解码逻辑。
- 未新增第二套缓存或第二套解码实现，无兼容层残留（A3）。

## 8. 未验证项

1. 沙箱禁本地编译，6 条 JVM 单测未在本地实跑；单测真值以云端 CI `testAppDebugUnitTest` 为准。
2. 后台解码与首帧的 CPU 竞争、常驻约 4.0 MiB / 解码峰值约 12.0 MiB 份额未真机实测。
3. `decodeOverride` 桩只接在 Loader 后台路径 seam 上；Loader 级异步链路因 JVM 无 `Context` 未做单测，缓存层单飞 / 失败 / 状态口径已由纯 JVM 用例覆盖。
4. `ComponentCallbacks2` 注册时机为首次 `load` 未命中时；进程启动后从未进过沙盘 / 回放则不挂回调，行为与「无 DEM 需求不占资源」一致，未实测回调在低内存档位下的触发时序。

## 9. 交接（发现但未改的跨模块问题）

- 见 §6 第 1 条：回放导演重建状态丢失风险，归 `ui/map/replay` 域。
- 见 §6 第 3 条：域外栅格解码巡检，归 `ui/map/crossing` / `ui/map/globe` 域。
- 工作区 B30 / B29 / D14 在飞改动文件本单零触碰，未读取其业务语义，不代其收口。
- 门禁备注：本轮整闸红点全部归属他单——`check-problem-finding.py` 判红 `docs/验收-InkReadActivity接线-2026-11-29.md`（Ink 域）；`check-test-corpus-honesty.py --changed` 命中 bubble / ink 测试；`check-anchor-normalize.py` 命中 Q584 报告；逐条归属见 §3.5，本单文件域零红点；本报告单跑 `check-report-fields.py` PASS。
