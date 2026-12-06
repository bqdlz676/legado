# 写码报告 W-391 · 批单一单三包（宿主状态机三件）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{sandboxturn,relativitylab,terraincontour}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1475：
  - 包 A `core/src/main/java/io/legado/app/core/host/sandboxturn/`：`SandboxTurnModel.kt`、`SandboxTurnHost.kt`、`SandboxTurnStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/sandboxturn/SandboxTurnHostTest.kt`（16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/relativitylab/`：`RelativityLabModel.kt`、`RelativityLabHost.kt`、`RelativityLabStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/relativitylab/RelativityLabHostTest.kt`（14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/terraincontour/`：`TerrainContourModel.kt`、`TerrainContourHost.kt`、`TerrainContourStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/terraincontour/TerrainContourHostTest.kt`（14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math.abs`、`org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / `System.currentTimeMillis()`（Host 不取系统时钟，时间相关量全部由事件入参携带）。
- 单文件物理行 ≤240（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言。
- 本单未碰工作区其他未提交改动（`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、`docs/*` 既有件等）；未读 `core/sandbox`、`core/relativity`、`core/terrain` 既有件，亦未 import。

## 2. 三包契约

### 2.1 包 A · 沙盘回合阵营对峙状态机

公开签名：
- `data class Faction(id: String, name: String, strength: Int, stance: Int)`（Model.kt:16）
- `data class TurnState(round: Int, factions: List<Faction>, pending: Boolean, log: List<String>)`（Model.kt:31）
- `sealed interface SandboxTurnEvent`：`Setup(factions)` / `Advance` / `Resolve(delta: Map<String,Int>)` / `Rollback` / `Reset`（Model.kt:41-54）
- `enum class TurnMark { PLAIN, REJECTED, CLAMPED, EVICTED, INVALID }`（Model.kt:55）
- `enum class TurnStage { Ready, Degraded, Empty, Failed }`（Model.kt:70）
- `class SandboxTurnHost`：`dispatch(event): TurnState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:23）
- `data class SandboxTurnStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（Advance 只置 pending=true 不改数值；Resolve 应用 delta 后 round+1、pending=false）：Host.kt:101 `onAdvance`（仅 `pending=true`）；Host.kt:115 `onResolve`（落账后 round+1、pending=false，Host.kt:150-156）。
- 判据 ②（强度钳在 [0,100]，越界钳制计 clamped）：Host.kt:212 `clampStrength`；Host.kt:145-149 越界计数；Stats.kt 键 `clampedCount`。
- 判据 ③（敌对 stance ≤ -1 双方增量必须反向同量，违反拒绝整次结算并计 rejected）：Host.kt:117-124 两两对称校验；Host.kt:218 `isOppositeEqual`（异号且绝对值相等）。
- 判据 ④（Rollback 回上一回合快照；栈深上限 3，超限丢最旧计 evicted）：Host.kt:165 `onRollback`；Host.kt:195 `pushHistory`（满 3 逐出队首）；Host.kt:238 `MAX_HISTORY`。
- 判据 ⑤（空势力表 Resolve 拒绝并进 Empty）：Host.kt:117-121 空表分支，`rejectedCount+1`、stage=Empty。
- 判据 ⑥（Ready / Degraded(有钳制) / Empty / Failed 显式落态）：Host.kt:203 `refreshStage`；Model.kt:70 `TurnStage`。

### 2.2 包 B · 实验步骤依赖拓扑状态机

公开签名：
- `data class LabStep(id: String, label: String, requiredPrev: String?)`（Model.kt:16）
- `data class LabState(steps: List<LabStep>, done: Set<String>, current: String?)`（Model.kt:28）
- `sealed interface RelativityLabEvent`：`Load(steps)` / `Run(id)` / `Skip(id)` / `Reset`（Model.kt:38-47）
- `enum class LabMark { PLAIN, BLOCKED, CYCLE, SKIPPED, INVALID }`（Model.kt:50）
- `enum class LabStage { Ready, Degraded, Empty, Failed }`（Model.kt:62）
- `enum class LabTerminal { Done }`（Model.kt:72，单列终态，不占 Stage）
- `class RelativityLabHost`：`dispatch(event): LabState`；可读字段 `state / stage / terminal / reason / lastMark / lastHint / stats`（Host.kt:22）
- `data class RelativityLabStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（前置未完成 Run 拒绝计 blocked，返回缺失前置 id）：Host.kt:113-120，`lastHint = prev`（缺失前置 id）。
- 判据 ②（拓扑序可执行；成环整包 Degraded 计 cycle，DFS 三色标记不死循环）：Host.kt:193 `hasCycle`（WHITE/GRAY/BLACK 三色）；Host.kt:84-90 成环落 Degraded、`cycleCount+1`。
- 判据 ③（Skip 记入 skipped，其后继视为前置未满足不可 Run）：Host.kt:134 `onSkip`；Host.kt:107-112 已跳过步骤再 Run 走 BLOCKED 分支。
- 判据 ④（current = 最近可执行且未完成步骤）：Host.kt:186 `resolveCurrent`；Host.kt:188 `isRunnable`（未 done、未 skipped、前置已 done）。
- 判据 ⑤（全部完成或跳过进 Done，单列终态字段不占三态）：Host.kt:176-179 `terminal`；Model.kt:72 `LabTerminal.Done`。
- 判据 ⑥（Ready / Degraded(有环或阻塞) / Empty(未加载) / Failed）：Host.kt:180-184 `refresh`；Model.kt:62 `LabStage`。

### 2.3 包 C · 地形等高线层级状态机

公开签名：
- `data class ContourLevel(elevation: Float, visible: Boolean, labelEvery: Int)`（Model.kt:16）
- `data class ContourState(levels: List<ContourLevel>, density: Float)`（Model.kt:28）
- `sealed interface ContourEvent`：`SetLevels(levels)` / `SetDensity(d)` / `ToggleLevel(elevation)` / `Reset`（Model.kt:38-47）
- `enum class ContourMark { PLAIN, CLAMPED, DEDUPED, INVALID }`（Model.kt:50）
- `enum class ContourStage { Ready, Degraded, Empty, Failed }`（Model.kt:60）
- `class TerrainContourHost`：`dispatch(event): ContourState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:21）
- `data class TerrainContourStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14）

判据编号 ↔ 落点 `文件:行`：
- 判据 ①（按 elevation 升序重排；重复海拔只留首个计 deduped）：Host.kt:58 `onSetLevels`；Host.kt:66-73 同容差去重；Host.kt:75 `sortedBy`。
- 判据 ②（density 钳在 [0,1]，越界计 clamped）：Host.kt:89 `onSetDensity`；Host.kt:91-95 钳制与计数。
- 判据 ③（密度联动标签频率：高→1，低→5；返回 labelEvery ∈ {1,2,3,5}）：Host.kt:146 `labelEveryFor`（≥0.75→1，≥0.5→2，≥0.25→3，余→5）。
- 判据 ④（Toggle 按海拔精确匹配，浮点 1e-3 容差；无匹配计 invalid）：Host.kt:107 `onToggle`；Host.kt:155 `EPS`。
- 判据 ⑤（零层级进 Empty）：Host.kt:60-65 空表分支。
- 判据 ⑥（Ready / Degraded / Empty / Failed 显式落态）：Host.kt:137 `refresh`；Model.kt:60 `ContourStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'sandboxturn|relativitylab|terraincontour'
```
输出：
```
core/src/main/java/io/legado/app/core/host/relativitylab
core/src/main/java/io/legado/app/core/host/sandboxturn
core/src/main/java/io/legado/app/core/host/terraincontour
core/src/test/java/io/legado/app/core/host/relativitylab
core/src/test/java/io/legado/app/core/host/sandboxturn
core/src/test/java/io/legado/app/core/host/terraincontour
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rn 'class SandboxTurnHost\|class RelativityLabHost\|class TerrainContourHost\|class SandboxTurnStats\|class RelativityLabStats\|class TerrainContourStats' core/src app/src
```
输出：
```
core/src/main/java/io/legado/app/core/host/relativitylab/RelativityLabHost.kt:22:class RelativityLabHost {
core/src/main/java/io/legado/app/core/host/relativitylab/RelativityLabStats.kt:14:data class RelativityLabStats(
core/src/main/java/io/legado/app/core/host/sandboxturn/SandboxTurnHost.kt:23:class SandboxTurnHost {
core/src/main/java/io/legado/app/core/host/sandboxturn/SandboxTurnStats.kt:15:data class SandboxTurnStats(
core/src/main/java/io/legado/app/core/host/terraincontour/TerrainContourHost.kt:21:class TerrainContourHost {
core/src/main/java/io/legado/app/core/host/terraincontour/TerrainContourStats.kt:14:data class TerrainContourStats(
core/src/test/java/io/legado/app/core/host/relativitylab/RelativityLabHostTest.kt:17:class RelativityLabHostTest {
core/src/test/java/io/legado/app/core/host/sandboxturn/SandboxTurnHostTest.kt:18:class SandboxTurnHostTest {
core/src/test/java/io/legado/app/core/host/terraincontour/TerrainContourHostTest.kt:16:class TerrainContourHostTest {
```
全部为本单自定义定义，无既有同名 Host / Stats 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(SandboxTurnHost|SandboxTurnStats|TurnState|SandboxTurnEvent|TurnMark|TurnStage|RelativityLabHost|RelativityLabStats|LabStep|LabState|RelativityLabEvent|LabMark|LabStage|LabTerminal|TerrainContourHost|TerrainContourStats|ContourLevel|ContourState|ContourEvent|ContourMark|ContourStage)\b' core/src app/src | grep -vE '/(sandboxturn|relativitylab|terraincontour)/'
```
输出：无任何命中（`NO EXTERNAL SYMBOL HIT`）；`app/src` 零引用。

同名简单类型备查（FQN 不同，非冲突，本单未触碰）：
- 既有 `core/relativity/RelativityLabCurve.kt`（包 `io.legado.app.core.relativity`，W24 交互内核件），与本包 `io.legado.app.core.host.relativitylab` 路径、包名、FQN 均不同。
- 本包 `Faction` / `LabStep` / `ContourLevel` 等数据类为 host 层私有契约，未与 `core.campaign`、`core.person` 既有类型共用全限定名。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'sandboxturn|relativitylab|terraincontour'
```
输出：
```
core/src/main/java/io/legado/app/core/relativity/RelativityLabCurve.kt
```
该件为 `core/relativity/` 既有 W24 件，不在本单白名单，未读未改；本单 12 个文件在 HEAD 中 0 行。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'sandboxturn|relativitylab|terraincontour'
```
输出：与 3.4 相同的既有 `core/relativity/RelativityLabCurve.kt`；本单三包路径在远支 0 行。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；三个 Stage 枚举条目各占一行，规避 lint 对行内逗号推进条目的条目捕获漏判。

2. core 纯净度：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/sandboxturn
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/relativitylab
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/terraincontour
```
分包末行原文：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
```
全仓复扫末行原文：
```
✓ core 纯净：3537 个 .kt 无平台/androidx 与 ui 反向依赖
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
12 件全部 IN-BAND：Model 有效行 28-33、Host 有效行 123-186、Test 有效行 124-179。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`TurnState` / `LabState` / `ContourState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：沙盘阵营对峙面板接包 A，实验步骤引导流程接包 B，地形等高线图层接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；状态不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；命名前缀（Sandbox*/Lab*/Contour*）需在接线单里与既有 `core.relativity`、`core.sandbox`、`core.terrain` 同名简单类型显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A `Setup(emptyList())` / 空表 `Resolve` 落 Empty 并拒账；包 B `Load(emptyList())` 落 Empty，未加载时 `Run` / `Skip` 拒绝；包 C `SetLevels(emptyList())` 落 Empty。全程不抛异常、不留空白态。
2. 依赖与成环：包 B 前置缺失走 BLOCKED 并回传缺失前置 id；依赖链成环时三色 DFS 遇 GRAY 回边即判环，不会沿环死循环；自环（prev==自身）同样判环。被跳过步骤的后继视为前置未满足，不可 Run。
3. 越界与浮点：包 A 强度双向钳 [0,100]；包 C 密度双向钳 [0,1]，海拔比较用 1e-3 容差，重复海拔只留首个；密度标签频率四档映射，返回值必 ∈ {1,2,3,5}，不会出现档外整数。
4. 快照回退：包 A 快照栈深 3，第 4 份入账时逐出队首并计 evicted；栈空 `Rollback` 拒绝并计 rejected，不抛 `IndexOutOfBounds`。
5. 未知标识：三包事件携带的未知 id（包 A 未知阵营键、包 B 未知步骤 id、包 C 无匹配海拔）分别走拒绝 / invalid 分支，状态不变，统计累加。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中各包只取自己的统计子集（包 A 无 blockedCount，包 B 无 clamped/evicted，包 C 无 rejected 之外的对峙计数），缺省键位不是漏实现；后续接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 B 的 `LabTerminal.Done` 是与三态并行的单列终态，不属于 `LabStage` 枚举。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`SandboxTurnHost` / `RelativityLabHost` / `TerrainContourHost` 及各自 State/Stats 公开符号暂无外部引用，建议接线单点名为沙盘对峙面板域、实验步骤引导域、地形等高线图层域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core/relativity/RelativityLabCurve.kt`（W24 扫描曲线）与本单 `host/relativitylab` 简单名字相近，后续若两路口径需要合并，应派给 `core/relativity` 域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{sandboxturn,relativitylab,terraincontour}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W391 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
