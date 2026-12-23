# 写码 W-389 · 批单一单三包（时间轴图例 / 地图缩放 / 墨色盘流）

> 派单：W-389。分支 `wip/q549-q553-20261129`。本报告只记录本单交付；排版 / 渲染层既有件一律未碰。

## 1. 范围

白名单 12 文件，三包互不 import（siblingFree），纯 JVM（仅 kotlin 标准库 + `kotlin.math`），无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis`。

包 A `core/src/main/java/io/legado/app/core/host/timelinelegend/`
- `TimelineLegendModel.kt`（`LegendBand` / `LegendState` / `LegendEvent` / `LegendMark` / `LegendStage`）
- `TimelineLegendHost.kt`（归一、排序、可见性、密度档迁移器）
- `TimelineLegendStats.kt`（事件 / 拒 / 非法 / 钳制 / 去重 / 缺年份 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/timelinelegend/TimelineLegendHostTest.kt`（14 条 `@Test`）

包 B `core/src/main/java/io/legado/app/core/host/mapzoom/`
- `MapZoomModel.kt`（`ZoomState` / `ZoomEvent` / `ZoomMark` / `ZoomStage`）
- `MapZoomHost.kt`（捏合 / 拖拽 / 惯性 / 双击 / 直跳迁移器）
- `MapZoomStats.kt`（事件 / 拒 / 非法 / 钳制 / 吸附 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/mapzoom/MapZoomHostTest.kt`（14 条 `@Test`）

包 C `core/src/main/java/io/legado/app/core/host/inkpaletteflow/`
- `InkPaletteFlowModel.kt`（`InkTone` / `PaletteState` / `PaletteEvent` / `PaletteMark` / `PaletteStage`）
- `InkPaletteFlowHost.kt`（选墨 / 底色 / 最近用色迁移器）
- `InkPaletteFlowStats.kt`（事件 / 拒 / 非法 / 钳制 / 逐出 / 低对比 / 成功计数）
- 测试 `core/src/test/java/io/legado/app/core/host/inkpaletteflow/InkPaletteFlowHostTest.kt`（13 条 `@Test`）

测试合计 41 条（每包 ≥11，合计 ≥33）；无 `@Ignore`、无占位断言。避让清单（layertoggle、dynastyslider、volumetristate、shelf*、search*、toc*、bookmark*、read*、sfxqueue、overlaystack、hapticplan、settingsrows、sharecardflow、discoverfeed、quoteshelf、annotlist、personpanel 等）与 `.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 均未读写。

## 2. 契约（判据编号 ↔ 落点）

### 包 A · 时间轴图例

- A1 绘制序 = startYear 升序、null 排末；重叠后者压前者；顺序确定可复现。落点：`TimelineLegendHost.kt:33` `drawOrder` 比较器（null 排末、非空升序）；`:91` `sortedWith(drawOrder)`（稳定排序保留同岁输入原序）；测试 `ready orders bands by start year ascending nulls last`、`equal year keeps input order so later band paints over earlier`。
- A2 `enabled` 空集表示全开。落点：`TimelineLegendHost.kt:176` `deriveEnabled()`（无隐藏返回空集）；测试 `empty enabled set means all bands visible`、`toggle off removes id and toggle back restores all-on`。
- A3 密度档 1..3，越界钳制并计 clamped。落点：`TimelineLegendHost.kt:146` `onSetDensity`（`coerceIn(1,3)`，不等即计 clamped）；测试 `density above three clamps to three and counts clamped`、`density below one clamps to one and counts clamped`。
- A4 缺年份带仍绘制；整包进 Degraded 并计 missingYear。落点：`TimelineLegendHost.kt:79` `onDataReady`（`missingYear` 统计、`stage = Degraded`）；测试 `missing year band still drawn and pack degrades`。
- A5 同 label 只保留首个，计 deduped。落点：`TimelineLegendHost.kt:83-89`（`seenLabels.add` 去重分支）；测试 `duplicate label keeps first and counts deduped`。
- A6 四态 Ready / Degraded / Empty（零带）/ Failed，禁用 null 代替状态。落点：`TimelineLegendModel.kt` `LegendStage`；测试 `four stages ready degraded empty failed`。

### 包 B · 地图缩放

- B1 结束吸附到档位 {1,2,3,5,8,13,20} 最近值；等距取小档（等距专测）。落点：`MapZoomHost.kt:225` `nearestTierIndex`（等距保留先遍历到的小档，EPS 容差防边界抖动）；测试 `end snap tie equidistant picks lower tier`（1.5 → 1）、`end snaps to nearest tier`。
- B2 惯性最多跨 2 档；≤阈值不跨档。落点：`MapZoomHost.kt:138` `onEnd`；`:153` 阈值 `INERTIA_THRESHOLD=0.15f`；`:155` 大步长 `MAX_TIER_STEP=2`；测试 `end under inertia threshold does not cross tier`、`inertia crosses at most two tiers`。
- B3 level 钳到 [1,20] 计 clamped。落点：`MapZoomHost.kt:88` `onPinch`、`:192` `onZoomTo`（`coerceIn(1,20)`）；测试 `pinch clamps above max and counts clamped`、`pinch clamps below min and counts clamped`。
- B4 focal 钳到视口 [0,1]。落点：`MapZoomHost.kt:114` `onDrag`、`:171` `onDoubleTap`（焦点双侧 `coerceIn(0,1)`，越界计 clamped 并置 degraded）；测试 `drag clamps focal into viewport and flags degraded`。
- B5 `labelVisible = level >= 5`。落点：`MapZoomHost.kt:220` `applyLevel`（`LABEL_VISIBLE_AT=5f`）；测试 `label visible only at or above level five`。
- B6 四态 Ready / Degraded / Empty（未初始化）/ Failed。落点：`MapZoomModel.kt` `ZoomStage`；测试 `initial state is empty sentinel`、`non finite zoom to fails with reason`。

### 包 C · 墨色盘流

- C1 recent 上限 4；重复前置去重（留一份、移首位）；超限丢尾计 evicted。落点：`InkPaletteFlowHost.kt:89` `onPick`；`:97-99` 截断与逐出计数；测试 `repeat pick dedupes to single entry moved to front`、`recent capped at four evicts tail and counts evicted`。
- C2 自实现 WCAG 相对亮度对比度；<4.5 标 LowContrast 提示但不阻断选择。落点：`InkPaletteFlowHost.kt:166` `contrastRatio`（(较亮+0.05)/(较暗+0.05)）；`:111-114` 低对比分支；测试 `low contrast flagged degraded but selection not blocked`、`high contrast lands ready`。
- C3 非法 tone 名回落 INK 计 invalid。落点：`InkPaletteFlowHost.kt:172` `resolveTone`；`:90` `fallback` 分支；测试 `invalid tone name falls back to ink and counts invalid`。
- C4 `Pick` 不改 recent 顺序以外的东西。落点：`InkPaletteFlowHost.kt:104` 注释与实现（只写 current/recent，`backgroundLuma` 原样保留）；测试 `pick changes nothing besides recent order`。
- C5 前景亮度表五档自定并写入本报告 §2-C5 表。落点：`InkPaletteFlowHost.kt:40` `FOREGROUND_LUMA`；`:77` `foregroundLuma` 暴露；测试 `foreground luminance table has five documented entries`。

  前景墨色相对亮度表（自定五档）：INK 0.06（近墨黑）／CINNABAR 0.22（朱红）／GOLD 0.62（泥金）／INDIGO 0.18（黛蓝）／SEPIA 0.45（赭石）。

- C6 四态 Ready / Degraded（低对比）/ Empty（未初始化）/ Failed。落点：`InkPaletteFlowModel.kt` `PaletteStage`；测试 `four stages ready degraded empty failed`。

## 3. 查重五层

### L1 目录层

命令：`find core app -type d | grep -iE 'timelinelegend|mapzoom|inkpaletteflow'`

```
core/src/main/java/io/legado/app/core/host/inkpaletteflow
core/src/main/java/io/legado/app/core/host/mapzoom
core/src/main/java/io/legado/app/core/host/timelinelegend
core/src/test/java/io/legado/app/core/host/inkpaletteflow
core/src/test/java/io/legado/app/core/host/mapzoom
core/src/test/java/io/legado/app/core/host/timelinelegend
```

命中全部为本单新建 main/test 目录；仓内既无同名目录（开工前 `ls -d` 实测 0）。

### L2 Host 类名层

命令：`grep -rn 'class TimelineLegendHost\|class MapZoomHost\|class InkPaletteFlowHost\|class TimelineLegendHostTest\|class MapZoomHostTest\|class InkPaletteFlowHostTest' core/src app/src`

```
core/src/main/java/io/legado/app/core/host/inkpaletteflow/InkPaletteFlowHost.kt:26:class InkPaletteFlowHost {
core/src/main/java/io/legado/app/core/host/mapzoom/MapZoomHost.kt:23:class MapZoomHost {
core/src/main/java/io/legado/app/core/host/timelinelegend/TimelineLegendHost.kt:24:class TimelineLegendHost {
core/src/test/java/io/legado/app/core/host/inkpaletteflow/InkPaletteFlowHostTest.kt:16:class InkPaletteFlowHostTest {
core/src/test/java/io/legado/app/core/host/mapzoom/MapZoomHostTest.kt:17:class MapZoomHostTest {
core/src/test/java/io/legado/app/core/host/timelinelegend/TimelineLegendHostTest.kt:17:class TimelineLegendHostTest {
```

命中全部为本单新文件自身定义与测试类；仓内既有代码 0 处同名 Host。

### L3 新符号层

命令：`grep -rn -E '\b(LegendBand|LegendState|LegendEvent|LegendMark|LegendStage|TimelineLegendHost|TimelineLegendStats|ZoomState|ZoomEvent|ZoomMark|ZoomStage|MapZoomHost|MapZoomStats|InkTone|PaletteState|PaletteEvent|PaletteMark|PaletteStage|InkPaletteFlowHost|InkPaletteFlowStats)\b' core/src app/src | grep -vE 'host/(timelinelegend|mapzoom|inkpaletteflow)/'`

```
core/src/main/java/io/legado/app/core/text/layout/waterprint/Ink.kt:4:enum class InkTone {
core/src/main/java/io/legado/app/core/text/layout/waterprint/Ink.kt:22:    val tone: InkTone,
core/src/main/java/io/legado/app/core/text/layout/waterprint/Ink.kt:42:    val tone = if (darkPaper) InkTone.LIGHT_ON_DARK else InkTone.DARK_ON_LIGHT
core/src/test/java/io/legado/app/core/text/layout/waterprint/WaterprintKernelTest.kt:202:  ... InkTone.DARK_ON_LIGHT ...
core/src/test/java/io/legado/app/core/text/layout/waterprint/WaterprintKernelTest.kt:207:  ... InkTone.LIGHT_ON_DARK ...
core/src/test/java/io/legado/app/core/text/layout/waterprint/WaterprintKernelTest.kt:213:  ... InkTone.LIGHT_ON_DARK ...
```

唯一跨包同名符号：`InkTone`。既有件全限定名 `io.legado.app.core.text.layout.waterprint.InkTone`（纹样深浅方向枚举，条目 `DARK_ON_LIGHT/LIGHT_ON_DARK`）；本单件全限定名 `io.legado.app.core.host.inkpaletteflow.InkTone`（五档墨色，条目 `INK/CINNABAR/GOLD/INDIGO/SEPIA`）。二者包名、语义、条目均不同；本单未 import 既有件。仓内跨包同名简单类型有既有先例（如 `Anchor`、`Band` 等），Kotlin 允许不同包同名；后续接线注意 import 全限定名，避免两包同引时歧义。

### L4 HEAD 树

命令：`git ls-tree -r --name-only HEAD | grep -iE 'timelinelegend|mapzoom|inkpaletteflow'`

无命中（rc=1）：HEAD 不含本单三包任何路径。

### L5 origin/green 树

命令：`git ls-tree -r --name-only origin/green | grep -iE 'timelinelegend|mapzoom|inkpaletteflow'`

无命中（rc=1）：绿基线不含本单三包任何路径，0 行新增冲突。

## 4. 四闸末行

闸 1（语法预检）：
命令：`python3 data_scripts/kotlin-syntax-lint.py <12 个文件>`
末行：`KOTLIN-LINT: PASS（12 个文件）`（rc=0）

闸 2（core 纯净度）：
命令：`python3 data_scripts/check-core-purity.py`
末行：`✓ core 纯净：3545 个 .kt 无平台/androidx 与 ui 反向依赖`（rc=0）

闸 3（孤儿入口摸底）：
命令：`python3 data_scripts/check-orphan-entries.py --list`
末行：`扫描声明 19 个；无外部引用 0 个：`（rc=0；默认根为 globe astro/host/render，本单 core/host 件不在其扫描根内）

闸 4（行数预算，只报不拦）：
命令：`python3 data_scripts/check-line-budget.py <12 个文件>`
末行：`LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）`（rc=0）

## 5. 二阶三阶影响 / 反例边界 / 认知成本

### 5.1 二阶三阶影响

- A 包可见性派生自内部 `hidden` 集合：后续上层若直接读 `state.enabled` 判可见，必须沿用「空集=全开」口径；`DataReady` 会清空 `hidden`，换数据源不残留上一份的隐藏选择（二阶：新数据的可见性默认全显，不沿用旧开关）。
- B 包 `degraded` 标志一旦因焦点越界置位，会持续到 `Reset`：Degraded 语义是「本会话曾被视口边界钳回」，不是「当前帧越界」；后续接地图层做降级提示时勿误读为当前焦点非法。惯性在档位边界被挡回也计 clamped，与缩放级钳制同口径累计。
- C 包低对比只提示不阻断：选墨动作一定会落 current/recent；后续若加「低对比禁止落墨」规则，须改 `onPick` 分支而非仅改标记。亮度表为静态五档，后续新增墨色必须同步 `FOREGROUND_LUMA` 表与对账测试，否则对比度按缺省值算。
- 三包 Stats 均为不可变快照 + `companion object { val Empty }`，与 readpos 等既有 host 件同契约；后续观测打点统一读 `snapshot(): Map<String,Int>`。

### 5.2 反例边界（≥3）

- 边界 1：同 label 与缺年份并存。去重先于排序执行：重复 label 的后到带先被丢弃，保留下来的首条若 startYear=null，仍参与排序并排末，整包 Degraded；不会因缺年份跳过去重。
- 边界 2：档位等距与浮点抖动。level=1.5 距 1 与 2 等距，按判据取小档 1；就近比较用 EPS=1e-6f 容差，避免 1.9999999 与 2.0000001 在两档间反复横跳。
- 边界 3：recent 连点同色不逐出。连续点同一墨色只把它前移首位，不产生新条目、不触发逐出；只有五条互异色才把最旧一条挤出尾部。
- 边界 4：非有限浮点。三路 Host 对 NaN / Infinity 输入均进 Failed 并给 reason，不把 NaN 写进 level / luma 状态；空态 / Failed 态下的 Toggle、Drag 直接拒绝，不抛异常。
- 边界 5：空清单装载。`DataReady(emptyList())` 落 Empty 态而非 Ready；`DataMissing` 在无数据时保持 Empty，有数据时才进 Failed。

### 5.3 认知成本

- 每件四件套 Model / Host / Stats / Test，命名沿 readpos 先例；四态枚举（Ready/Degraded/Empty/Failed）与 Stats 计数子集口径全包一致，接手者读一件即可类推另外两件。
- 唯一需要额外留意的跨包同名：`InkTone`（见 §3-L3）；其余新符号在仓内无同名冲突。
- Host 公开面收敛为 `state` / `stage` / `reason` / `lastMark` / `stats` 与 `dispatch(event)`，私有归约函数不外露；后续接线只读快照、不碰内部可变集合。

## 6. 未验证项

- U1 编译与单测未在本地运行（禁本地编译、禁 gradlew/gradle/javac/kotlinc，禁 git add/commit/push）；语法、类型、断言行为以云端 CI 与验收代理复核为准。
- U2 口径拆分（实现取舍，待验收复核）：
  - A 包「缺年份」仅指 `startYear=null`；`endYear=null` 视为收束年未知，不计缺年份。
  - B 包惯性阈值 0.15f、大步长（|velocity|≥1f）跨两档、小步长跨一档为自定口径；Degraded 表示焦点曾被钳回。
  - C 包 `Pick` 传墨色名字符串（判据③要求非法名回落 INK）；前景亮度五档为自定值，见 §2-C5 表。
- U3 上层未接线：三包均为独立纯 JVM 状态机，尚无阅读页 / 地图 / 色盘调用方；孤儿闸默认根不覆盖 core/host 目录，接线覆盖率待后续单验证。
- U4 本单未跑本地单元测试；测试断言是否随实现改坏即变红，待云端 CI 执行 `@Test` 复核。

## 7. 交接

- 既有同名件：`core/text/layout/waterprint/Ink.kt` 的 `InkTone` 与本包 C 同名不同包；本单未复用、未改动排版层。后续两包同引时用全限定名消歧。
- 避让目录（shelf* / search* / toc* / bookmark* / read* / layertoggle / dynastyslider / volumetristate 等）为其他在飞单，本单未读写；工作区既有未提交改动保持原样。
- 跨模块问题记录：未发现阻断性跨模块问题；无顺手优化、无旧格式兼容层遗留。
- 后续接线顺序建议：上层先读 `state.stage` 判四态，再读 `state` 快照取展示数据；统计打点读 `stats.snapshot()`。

## 8. 尾部

域: core/host/{timelinelegend,mapzoom,inkpaletteflow}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W389 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
