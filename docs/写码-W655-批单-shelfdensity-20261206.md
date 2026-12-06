# 写码批单 W655 · 书架密度（密度分档 / 可见窗口 / 预取抑制纯计算）

## 一、缺口与口径
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 书脊地形面（77/331）、书架整理面（78/3974）。
- 批号 W655：3 子包 × 4 件 main = 12，另 3 件 test，全新建；未改 / 删既有 `shelf/spine`、`shelf/arrange`，未动任何既有源码。
- 口径：density 每单位宽度书脊数，过密降级色带、稀疏补留白；viewport 可见窗口计算、半露书脊吸附、越界钳制；prefetch 预取半径、命中复用、窗口抖动抑制。全部纯 JVM 纯函数 / 有状态门面，不绘图、不接线。

## 二、落盘清单（15 件）
- density（4 main）：`core/src/main/java/io/legado/app/core/shelfdensity/density/` — `DensityConstants.kt`、`DensitySpine.kt`、`DensityModels.kt`（Tier/Band/Row/Result/Strip/Report）、`DensityAnalyzer.kt`（密度门面）。
- viewport（4 main）：`core/src/main/java/io/legado/app/core/shelfdensity/viewport/` — `ViewportConstants.kt`、`ViewportSpine.kt`、`ViewportModels.kt`（Snap/Window/Slice/Result/Request）、`ViewportPlanner.kt`（窗口门面）。
- prefetch（4 main）：`core/src/main/java/io/legado/app/core/shelfdensity/prefetch/` — `PrefetchConstants.kt`、`PrefetchSlot.kt`、`PrefetchModels.kt`（Outcome/Plan/Result）、`PrefetchPlanner.kt`（预取门面）。
- test（3 件）：`core/src/test/java/io/legado/app/core/shelfdensity/` — `density/DensityTest.kt`（21 断言）、`viewport/ViewportTest.kt`（26 断言）、`prefetch/PrefetchTest.kt`（21 断言）。

## 三、规则自检
- 纯度：main 件无 android / androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟；时间戳由 `nowMs: Long` 入参注入。
- 测试：只用 `org.junit.Test` + `Assert.*`；每包断言 ≥11（实计 21 / 26 / 21），按调用点计数，不算 import 行。
- 确定性：同输入两次推演逐位一致（三包各有对应用例）；无随机源、无时间漂移、无 Locale 依赖。
- 注释：每条规则附简短「为什么 / 适用条件」注释；模型与分支分件，便于单测反例回源。
- 浮点：密度 / 露出比例阈值判定带容差（`DENSITY_EPS` / `VIEW_EPS`），容差口径在常量件注释说明。

## 四、边界兜底
- density：条宽低于下限 / 为负落数据不足，不做除法兜底；宽度 ≤0 窄脊剔除留痕；占宽溢出留白钳 0；空条落稀疏档补全条留白；非法条整条不进批量报告。
- viewport：内容宽为负落数据不足；端点倒挂先交换再钳制；窗口双向钳到 [0, 内容宽]；过半半露脊外扩纳入、不足半幅吸出；吸附外扩后再钳制一道；非法宽脊不参与重叠。
- prefetch：总数未就绪 / nowMs 为负落数据不足；中心序号越界钳到端点；抖动窗内小漂移沿用旧计划；TTL 内同中心复用旧计划；超 TTL 重算；槽位回查漏序号不造空壳。

## DUP（同名 / 近名 FQN 隔离）
- `shelfdensity.density.DensityAnalyzer` ≠ `shelf.spine.grain.SpineGrainCalculator`（纹理强度 ≠ 单位宽度书脊密度）≠ `shelf.arrange.group.ArrangeGroupMerger`（分组归并 ≠ 密度分档）。
- `shelfdensity.density.DensityTier` ≠ `text.layout.breath.DensityTier`（排版行距档 ≠ 书架密度档）≠ `sky.StarFieldLodPlanner.DensityTier` / `thumb.CoverThumbPlanner.DensityTier`；包路径隔离，未 import。
- `shelfdensity.density.DensityBand` / `DensityReport` ≠ `timelinedeepen.density.DensityBand` / `DensityReport`（时间桶归集 ≠ 过密色带 / 密度报告）。
- `shelfdensity.viewport.ViewportPlanner` ≠ `compute.ViewportTurnArbiter`（翻页转向仲裁 ≠ 可见窗口切片）≠ `compute.VisibleWindowMount` / `WindowMount`（排布挂载 ≠ 窗口门面）。
- `shelfdensity.prefetch.PrefetchPlanner` ≠ `cache.PrefetchWindowPlanner`（缓存窗口规划 ≠ 书架预取门面）≠ `compute.ChapterPrefetchPolicy`（章节预取策略）≠ `host.chapterprefetch.ChapterPrefetchHost`（宿主状态机）。
- `shelfdensity.prefetch.PrefetchPlan` ≠ `reading.pagecache.prefetch.PrefetchPlan`（分页预取计划对象 ≠ 本包不可变计划数据类）；`PrefetchSlot` ≠ `pagecache.prefetch.PrefetchRequest`。

## RECEIPT / CI / OUT
- RECEIPT：W655 | 新建 15 | 测试 68 断言 | 判废 0 | 对照组 0
- CI：禁本地编译（未跑 gradlew / gradle / javac / kotlinc）；待云端 CI 回绿，单测随 CI 跑。
- OUT：15 个源码件 + 本批单；无 APK、无本地构建产物；未执行任何 git 写操作。
