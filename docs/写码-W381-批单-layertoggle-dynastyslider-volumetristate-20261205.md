# 写码报告 W-381 · 批单一单三包（宿主状态机三件）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{layertoggle,dynastyslider,volumetristate}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3）：
  - 包 A `core/src/main/java/io/legado/app/core/host/layertoggle/`：`LayerToggleModel.kt`、`LayerToggleHost.kt`、`LayerToggleStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt`。
  - 包 B `core/src/main/java/io/legado/app/core/host/dynastyslider/`：`DynastySliderModel.kt`、`DynastySliderHost.kt`、`DynastySliderStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt`。
  - 包 C `core/src/main/java/io/legado/app/core/host/volumetristate/`：`VolumeTriStateModel.kt`、`VolumeTriStateHost.kt`、`VolumeTriStateStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt`。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.abs`、`org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`（时间戳由调用方经 `SuppressBgm(untilMs)` 传参）。
- 本单未读 `docs/机制-*.md`、`docs/落文-规矩总纲.md`、`docs/派单队列.md`、任何 `验收-*.md`；未碰工作区其他未提交改动（`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、`docs/*` 等）。

## 2. 三包契约

### 2.1 包 A · 图层开关状态机（地图页图层栏）

公开签名：
- `enum class LayerKind { TERRAIN, RIVER, ROUTE, STAR, PHENOLOGY, TERRITORY, TAG, LABEL }`（Model.kt:12）
- `data class LayerState(id: LayerKind, visible: Boolean, opacityTier: Int, zIndex: Int)`（Model.kt:22）
- `data class LayerSnapshot(layers: List<LayerState>, focus: LayerKind?)`（Model.kt:30）
- `sealed interface LayerEvent`：`Toggle(id)` / `SetOpacity(id, tier)` / `Focus(id)` / `Reset` / `DataReady(layers)` / `DataMissing(reason)`（Model.kt:38-55）
- `enum class Mark { PLAIN, REJECTED, IMPLICIT_OFF, CLAMPED, INVALID }`（Model.kt:63）
- `enum class LayerStage { Ready, Degraded, Empty, Failed }`（Model.kt:70）
- `class LayerToggleHost(maxVisible: Int = MAX_VISIBLE)`：`dispatch(event): LayerSnapshot`；可读字段 `snapshot / stage / reason / lastMark / lastHint / stats`（Host.kt:27、59）
- `data class LayerToggleStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（默认可见集 `{TERRAIN, ROUTE, LABEL}`，Reset 回到该集）：Host.kt:223 `DEFAULT_VISIBLE`；Host.kt:162 `onReset`；Host.kt:199 `defaultSnapshot`。
- 判据 2（上限 8，超限拒开、可见性不变、mark=REJECTED）：Host.kt:213 `MAX_VISIBLE`；Host.kt:88-97 拒开分支。
- 判据 3（互斥对 TERRAIN×STAR、RIVER×PHENOLOGY；后开者胜，先开者隐式关闭，IMPLICIT_OFF，提示码如 `STAR_HIDES_TERRAIN`）：Host.kt:228 `MUTEX`；Host.kt:105-117。
- 判据 4（档位 0..3，越界钳制 CLAMPED；tier=0 不可见，≥1 恢复可见）：Host.kt:125-145 `onSetOpacity`。
- 判据 5（focus=最近操作图层；隐式关闭者不成 focus；全不可见 focus=null）：Host.kt:71-123 `onToggle`；Host.kt:148 `onFocus`。
- 判据 6（Ready / Degraded / Empty / Failed 显式落态，不用 null 或空列表代替）：Host.kt:172 `onDataReady`；Host.kt:191 `onDataMissing`；空态判据由 `hasLayers` 标志承担（Host.kt:51）。
- 判据 7（事件流幂等，连发两次 Toggle 回原状）：Test.kt `toggle twice returns to original visibility`。

### 2.2 包 B · 朝代滑条联动状态机

公开签名：
- `data class DynastyBand(id: String, name: String, startYear: Int?, endYear: Int?)`（Model.kt:16）
- `data class SliderState(offset: Float, snappedIndex: Int, dragging: Boolean, velocity: Float)`（Model.kt:31）
- `sealed interface SliderEvent`：`DragStart` / `Drag(delta)` / `DragEnd(velocity)` / `SnapTo(index)` / `DataReady(bands)` / `DataMissing(reason)`（Model.kt:39-55）
- `enum class SliderMark { PLAIN, CLAMPED, INVALID, SKIPPED, DRAGGED }`（Model.kt:63）
- `enum class SliderStage { Ready, Degraded, Empty, Failed }`（Model.kt:66）
- `class DynastySliderHost`：`dispatch(event): SliderState`；可读字段 `bands / eligibleBands / slider / stage / reason / lastMark / lastHint / stats`（Host.kt:31、61）
- `data class DynastySliderStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（offset ∈ [0,1] 钳制，越界 CLAMPED）：Host.kt:80-92 `onDrag`。
- 判据 2（吸附最近带中心；等距取靠前者/更早朝代，专测）：Host.kt:198-209 `nearestCenter`（严格小于才替换，等距保留先遍历到的升序条目）。
- 判据 3（惯性：|velocity|>0.35 按方向跨档，最多 3 档，逐档衰减；阈值内不跨）：Host.kt:109-118；Host.kt:223 `INERTIA_THRESHOLD`、Host.kt:226 `MAX_INERTIA_STEPS`、Host.kt:229 衰减系数 0.6。
- 判据 4（缺年份带不参与吸附，保留列表并计 SKIPPED；不崩溃、不拖垮整表）：Host.kt:163-167 `onDataReady` 剔除逻辑；Host.kt:137-148 `onSnapTo` 跳过分支。
- 判据 5（重叠带按 startYear 升序稳定排序，等 startYear 保输入序；先取第一个包含当前年份的带）：Host.kt:167 `sortedBy`（Kotlin 有序排序稳定）；Host.kt:103-106 包含优先、最近兜底。
- 判据 6（Ready / Degraded（存在缺年份带）/ Empty（零带）/ Failed（携带 reason））：Host.kt:170-175；Host.kt:180-184。
- 判据 7（SnapTo 越界不动作，mark=INVALID，state 不变）：Host.kt:137-143。

### 2.3 包 C · 喇叭三态开关状态机（沙盘页 / 阅读页共用）

公开签名：
- `enum class VolumeMode { FULL, SFX_ONLY, MUTED }`（Model.kt:9）
- `data class VolumeState(mode: VolumeMode, bgmGain: Float, sfxGain: Float, userMusicActive: Boolean)`（Model.kt:19）
- `sealed interface VolumeEvent`：`Toggle` / `SetMode(mode)` / `UserMusic(active)` / `SuppressBgm(untilMs)` / `Restore`（Model.kt:27-43）
- `enum class VolumeMark { PLAIN, INVALID, SUPPRESSED, RESTORED, FALLBACK }`（Model.kt:48）
- `enum class VolumeStage { Ready, Degraded, Failed }`（Model.kt:54）
- `class VolumeTriStateHost`：`dispatch(event): VolumeState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`；`toPersist(): Map<String,String>`；`fromPersist(map, fallback = FULL): VolumeState`（Host.kt:21、67、134、145）
- `data class VolumeTriStateStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt）

判据编号 ↔ 落点 `文件:行`：
- 判据 1（默认 FULL；Toggle 顺时针 FULL→SFX_ONLY→MUTED→FULL，不可逆序跳）：Host.kt:67-71 `onToggle`；Host.kt:213 `ORDER`。
- 判据 2（bgmGain ≤ sfxGain 恒成立；MUTED 两者皆 0；SFX_ONLY 时 bgmGain=0）：Host.kt:189-198 `resolveGains`；Host.kt:121-131 `guardInvariant`。
- 判据 3（用户音乐优先：userMusicActive=true 时 bgmGain=0；切模式不改写「用户音乐在响」事实；切回 FULL 不得抬回 bgmGain，专测）：Host.kt:78-88 `onUserMusic`；Host.kt:194 压制/用户音乐时 bgm=0。
- 判据 4（SuppressBgm 期间 bgmGain=0；Restore 仅在非 MUTED 且无用户音乐时恢复）：Host.kt:90-96 `onSuppressBgm`；Host.kt:99-109 `onRestore`。
- 判据 5（持久化纯数据 toPersist / fromPersist；非法或缺失回落 fallback，mark=INVALID，不抛异常）：Host.kt:134-139；Host.kt:145-186。
- 判据 6（Ready / Degraded（记录缺失或非法已回落）/ Failed（无法解释的坏状态）；无 Empty）：Model.kt:60 枚举注释；Host.kt:33 `stage`。**无 Empty 的理由**：音量恒有默认值（FULL + 满音效），不存在「零音量数据」的空态场景；空态只在持久化记录坏时以 Degraded/Failed 表达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'layertoggle|dynastyslider|volumetristate'
```
输出：
```
core/src/main/java/io/legado/app/core/host/dynastyslider
core/src/main/java/io/legado/app/core/host/layertoggle
core/src/main/java/io/legado/app/core/host/volumetristate
core/src/test/java/io/legado/app/core/host/dynastyslider
core/src/test/java/io/legado/app/core/host/layertoggle
core/src/test/java/io/legado/app/core/host/volumetristate
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class LayerToggleHost\|class DynastySliderHost\|class VolumeTriStateHost' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/dynastyslider/DynastySliderHost.kt:23:class DynastySliderHost {
core/src/main/java/io/legado/app/core/host/layertoggle/LayerToggleHost.kt:27:class LayerToggleHost(
core/src/main/java/io/legado/app/core/host/volumetristate/VolumeTriStateHost.kt:21:class VolumeTriStateHost {
core/src/test/java/io/legado/app/core/host/dynastyslider/DynastySliderHostTest.kt:15:class DynastySliderHostTest {
core/src/test/java/io/legado/app/core/host/layertoggle/LayerToggleHostTest.kt:17:class LayerToggleHostTest {
core/src/test/java/io/legado/app/core/host/volumetristate/VolumeTriStateHostTest.kt:15:class VolumeTriStateHostTest {
```
全部为本单自定义定义，无既有同名类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rn '\bLayerToggleHost\b\|\bLayerToggleStats\b\|\bDynastyBand\b\|\bSliderState\b\|\bSliderEvent\b\|\bDynastySliderHost\b\|\bDynastySliderStats\b\|\bVolumeMode\b\|\bVolumeState\b\|\bVolumeEvent\b\|\bVolumeTriStateHost\b\|\bVolumeTriStateStats\b\|\bLayerSnapshot\b\|\bLayerEvent\b' core/src app/src
```
输出：core/src 仅命中本单 12 个文件；`app/src` 无任何命中。

同名简单类型备查（全限定名不同，非冲突，本单未触碰）：
- `core.text.layout.layer.OverlayLayer.LayerKind`（排版层注释/标点种类枚举），与本包 `io.legado.app.core.host.layertoggle.LayerKind` FQN 不同。
- `core.campaign.MapLayerContract.LayerState`、`core.layers.LayerTogglePolicy.LayerState`（嵌套 data class），与本包 `LayerToggleModel.LayerState` FQN 不同。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'layertoggle|dynastyslider|volumetristate'
```
输出：
```
core/src/main/java/io/legado/app/core/layers/LayerTogglePolicy.kt
core/src/test/java/io/legado/app/core/layers/LayerTogglePolicyTest.kt
```
两件均为 `core/layers/` 既有件，不在本单白名单，未读未改；与本单 `host/layertoggle/` 路径、包名、FQN 均不同。本单 12 个文件 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'layertoggle|dynastyslider|volumetristate'
```
输出：与 3.4 相同的两件既有 `core/layers/` 文件；本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：首轮 lint 对枚举内 CamelCase 条目（`Degraded`/`Failed`）报「无 import / 同文件声明 / 同包声明出处」，系脚本按行内逗号推进的条目捕获正则漏判每行第二个及之后条目；处置方式为把三个 Stage 枚举条目各占一行（不改架构、不拆分类、不复制类型），复跑 PASS。同包显式 import 已加在 Host/Test 文件头（kotlin 允许同包显式 import，编译面无风险）。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py
```
末行原文：
```
✓ core 纯净：3425 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
备注：孤儿闸默认扫描根为 astro/ 与 host/Sky*，不含本单三个新子目录；本单公开符号暂无生产调用方，待壳层接线（见 §7 交接）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`LayerSnapshot` / `SliderState` / `VolumeState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：地图页图层栏接包 A，朝代时间轴接包 B，沙盘页/阅读页喇叭按钮接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。三阶后果：新增的 `Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不得预先抽公共基类；命名前缀（Layer*/Slider*/Volume*）需在接线单里与既有 `core.campaign`、`core.layers` 的同名简单类型显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：`DataReady(emptyList())` / 零带 → 落 `Empty` 态，不抛异常；滑条无可吸附带时 `DragEnd` 落 PLAIN/SKIPPED，snappedIndex=-1，不崩；图层空清单下 focus 置 null。
2. 缺年份带：不进 eligible 吸附列表，但仍保留在原 `bands` 列表，`skippedCount` 计 1，整体落 `Degraded`；`SnapTo` 命中缺年份带走 SKIPPED 分支，状态不变。
3. 非法持久化值：`fromPersist` 缺键、坏模式串、坏增益数值一律回落 fallback，记 INVALID 与 Degraded，全程 `runCatching` / `toFloatOrNull` / `toBooleanStrictOrNull` 不抛异常；解析出的增益自相矛盾（bgm>sfx 或越界）落 Failed。
4. 互斥同时开：后开者生效，先开者隐式关闭并归 0 档位；两条可见性都被正确改写，提示码标明谁压谁；被隐式关闭者不得成为 focus。
5. 极端 velocity：惯性最多跨 3 档，每档速度乘 0.6 衰减，衰减到阈值内即停住，不会甩到列表外；offset 双向钳在 [0,1]，越界记 CLAMPED。
6. 全关图层：关掉最后一个可见图层时 focus 一并清空，避免 focus 指向不可见图层。

### 5.3 认知成本

- 本单新增概念：延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中 `rejectedCount / implicitOffCount / clampedCount` 在包 B、包 C 语义下恒为 0，是对齐三包统计契约的保留字段位，不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：45 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，地图栏 / 时间轴 / 喇叭按钮尚未接线，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`LayerToggleHost` / `DynastySliderHost` / `VolumeTriStateHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为地图页图层栏域、朝代时间轴域、音量设置/底栏域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core/layers/LayerTogglePolicy.kt`（含嵌套 `LayerState`）与本单包 A 简单类型同名，后续若两路口径需要合并，应派给 `core/layers` 域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{layertoggle,dynastyslider,volumetristate}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W381 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 0
