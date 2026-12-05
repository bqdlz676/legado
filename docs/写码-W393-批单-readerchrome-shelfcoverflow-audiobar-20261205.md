# 写码报告 W-393 · 批单一单三包（阅读器 chrome / 封面流 / 音频条状态机）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{readerchrome,shelfcoverflow,audiobar}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1531：
  - 包 A `core/src/main/java/io/legado/app/core/host/readerchrome/`：`ReaderChromeModel.kt`、`ReaderChromeHost.kt`、`ReaderChromeStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readerchrome/ReaderChromeHostTest.kt`（14 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/shelfcoverflow/`：`ShelfCoverFlowModel.kt`、`ShelfCoverFlowHost.kt`、`ShelfCoverFlowStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfcoverflow/ShelfCoverFlowHostTest.kt`（15 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/audiobar/`：`AudioBarModel.kt`、`AudioBarHost.kt`、`AudioBarStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/audiobar/AudioBarHostTest.kt`（17 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（时间量全部由事件入参携带，Host 不取系统时钟）。
- 单文件物理行 ≤219（硬顶 600）；每包 `@Test` ≥11，合计 46 条；无 `@Ignore`、无占位断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（layertoggle、dynastyslider、volumetristate 等 33 个）与 `core/a2/expr2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 阅读页顶底栏（Chrome）显隐状态机

公开签名：
- `data class ChromeState(topVisible, bottomVisible, autoHideAtMs: Long?, suppressed)`（Model.kt:19）
- `sealed interface ChromeEvent`：`Toggle` / `Show` / `Hide` / `ScheduleHide(atMs, delayMs)` / `Tick(nowMs)` / `Suppress(on)` / `Reset`（Model.kt:27-49）
- `enum class ChromeMark { PLAIN, SUPPRESSED, DEFERRED, AUTO_HIDDEN, IDEMPOTENT, INVALID }`（Model.kt:54）
- `enum class ChromeStage { Ready, Degraded, Empty, Failed }`（Model.kt:82）
- `class ReaderChromeHost`：`dispatch(event): ChromeState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:21）
- `data class ReaderChromeStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、23、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（顶底栏可独立显隐，Toggle 同时切两者）：Host.kt:72 `onToggle`（两栏各自取反）；Host.kt:82 `onShow`、Host.kt:89 `onHide`（一并置位）；Model.kt:19 两个布尔字段各自独立记录。
- 判据②（ScheduleHide 记录到期时刻，Tick 到点自动隐并计 autoHidden）：Host.kt:102 `onScheduleHide`（到期 = atMs + delayMs）；Host.kt:127 `onTick`（`nowMs >= due` 落隐藏、`autoHiddenCount+1`、清到期时刻）。
- 判据③（Suppress(true) 期间 Show/Hide/Toggle 不改状态，计 suppressed）：Host.kt:73 / 83 / 90 入口压制分支；Host.kt:172 `rejectSuppressed`（`rejectedCount+1`、`suppressedCount+1`）；Host.kt:151 `onSuppress`。
- 判据④（距上次交互不足 800ms 的 ScheduleHide 不重复计时、顺延，计 deferred）：Host.kt:112 窗口判定；Host.kt:114 `deferredCount+1`，保留既有 `autoHideAtMs`；Host.kt:204 `DEFER_WINDOW_MS = 800L`。
- 判据⑤（已隐状态 Hide 幂等，不重复计 autoHidden）：Host.kt:91-96 双隐分支落 `IDEMPOTENT`，状态不变、不触 autoHidden 计数。
- 判据⑥（Ready / Degraded(有顺延) / Empty(未初始化) / Failed）：Host.kt:191 `refreshStage`；Model.kt:82 `ChromeStage`。

### 2.2 包 B · 书架封面流布局状态机

公开签名：
- `enum class ColumnCount { TWO, THREE }`（Model.kt:9）
- `data class CoverItem(id, title, coverPath: String?)`（Model.kt:21）
- `data class CoverState(items, columns, visibleRange: IntRange)`（Model.kt:34）
- `sealed interface CoverFlowEvent`：`DataReady(items)` / `DataMissing(reason)` / `SetColumns(n)` / `ScrollTo(firstVisible)`（Model.kt:41-52）
- `enum class CoverMark { PLAIN, PLACEHOLDER, CLAMPED, INVALID, EMPTY, FAILED }`（Model.kt:56）
- `enum class CoverStage { Ready, Degraded, Empty, Failed }`（Model.kt:84）
- `class ShelfCoverFlowHost`：`dispatch(event): CoverState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:21）
- `data class ShelfCoverFlowStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、21、32）

判据编号 ↔ 落点 `文件:行`：
- 判据①（列数只允许 2 / 3，其它值回落 3 并计 invalid）：Host.kt:116 `onSetColumns`；Host.kt:121-127 非法分支 `invalidCount+1`、回落 `THREE`。
- 判据②（封面缺失用占位项但仍占格位，计 placeholder）：Host.kt:89 `placeholderCount = items.count { it.coverPath == null }`；条目原样保留在 `items` 列表中占格位。
- 判据③（visibleRange 按可见行数默认 6 行计算，越界钳制计 clamped）：Host.kt:166-173 `recomputeRange`（`ROWS_PER_SCREEN × 列数`）；Host.kt:139 `onScrollTo`，Host.kt:151-156 越界 `clampedCount+1`；Host.kt:200 `ROWS_PER_SCREEN = 6`。
- 判据④（切列数保留首个可见项 id，找不到回到 0）：Host.kt:118 锚定 `anchorId`；Host.kt:128-130 `indexOfFirst` 命中则定位、否则回 0。
- 判据⑤（空表进 Empty；DataMissing 保留已有项进 Failed，不清空）：Host.kt:82-88 空表分支；Host.kt:104-113 `onDataMissing`（`rejectedCount+1`、保留 `items`、落 Failed）。
- 判据⑥（Ready / Degraded(有占位) / Empty / Failed）：Host.kt:182 `refreshStage`；Model.kt:84 `CoverStage`。

### 2.3 包 C · 配乐五段切换与播放条状态机

公开签名：
- `enum class TrackStage { DEPLOY, MARCH, BATTLE, AFTER, FINALE }`（Model.kt:9）
- `data class AudioState(stage, playing, progressMs, durationMs, ducked)`（Model.kt:26）
- `sealed interface AudioEvent`：`Play` / `Pause` / `Seek(ms)` / `Progress(ms)` / `SetStage(stage)` / `Duck(on)` / `Reset`（Model.kt:35-54）
- `enum class AudioMark { PLAIN, CLAMPED, FINISHED, INVALID, DUCKED, PAUSED }`（Model.kt:59）
- `enum class AudioStage { Ready, Degraded(有钳制), Empty(未选轨), Failed }`（Model.kt:87）
- `class AudioBarHost`：`dispatch(event): AudioState`；公开辅助 `setDuration(ms)`、`setStageName(name)`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:21、70、88）
- `data class AudioBarStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、22、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（五段切轨：SetStage 重置 progressMs 为 0 并保持 playing）：Host.kt:165 `onSetStage`（`progressMs = 0L`，playing 字段不动）。
- 判据②（Seek 钳到 [0, durationMs]，越界计 clamped）：Host.kt:129 `onSeek`；Host.kt:132-140 边界判定与 `clampedCount+1`。
- 判据③（Duck(true) 只置标志，不改播放态）：Host.kt:175 `onDuck`（仅 `ducked` 落位，`playing` 原样保留）。
- 判据④（progress > duration 或 duration=0 时暂停并计 finished，不许负进度）：Host.kt:200 `checkFinished`（超时且在播 → 暂停、`finishedCount+1`）；Host.kt:105 `onPlay`（无时长不起播）；Host.kt:129 / 147 进度双向钳 ≥0。
- 判据⑤（非法 stage 名回落 DEPLOY 并计 invalid）：Host.kt:88 `setStageName`；Host.kt:92-98 解析失败回落 `DEPLOY`、`invalidCount+1`。
- 判据⑥（Ready / Degraded(有钳制) / Empty(未选轨) / Failed）：Host.kt:210 `refreshStage`；Model.kt:87 `AudioStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'readerchrome|shelfcoverflow|audiobar'
```
输出：
```
core/src/main/java/io/legado/app/core/host/audiobar
core/src/main/java/io/legado/app/core/host/readerchrome
core/src/main/java/io/legado/app/core/host/shelfcoverflow
core/src/test/java/io/legado/app/core/host/audiobar
core/src/test/java/io/legado/app/core/host/readerchrome
core/src/test/java/io/legado/app/core/host/shelfcoverflow
```
仅命中本单新建的三个 main 目录 + 三个 test 目录。

### 3.2 类名层

命令：
```
grep -rnE 'class (ReaderChromeHost|ReaderChromeStats|ShelfCoverFlowHost|ShelfCoverFlowStats|AudioBarHost|AudioBarStats)|data class (ChromeState|CoverState|AudioState|CoverItem)|enum class (ColumnCount|TrackStage)' core/src app/src
```
输出：全部 15 条命中均落在本单 12 个文件内（9 个 main 定义 + 3 个 Test 类 + 3 个 Model 枚举/数据类），无既有同名 Host / Stats 类。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包目录）：
```
grep -rnE '\b(ReaderChromeHost|ReaderChromeStats|ChromeState|ChromeEvent|ChromeMark|ChromeStage|ShelfCoverFlowHost|ShelfCoverFlowStats|CoverItem|CoverState|CoverFlowEvent|CoverMark|CoverStage|ColumnCount|AudioBarHost|AudioBarStats|AudioState|AudioEvent|AudioMark|AudioStage|TrackStage)\b' core/src app/src | grep -vE '/(readerchrome|shelfcoverflow|audiobar)/'
```
输出：仅 1 组同名简单类型命中——`core/src/main/java/io/legado/app/core/audio/GainEnvelopePlanner.kt:63` 的嵌套 `data class AudioEvent`（包 `io.legado.app.core.audio`，外层类 `GainEnvelopePlanner` 的嵌套成员）。与本包顶层 `io.legado.app.core.host.audiobar.AudioEvent` 全限定名不同、声明层级不同，本单未 import `core.audio`，无解析冲突；其余符号零外部命中。

### 3.4 已入库层（HEAD）

命令：
```
git ls-tree -r --name-only HEAD | grep -iE 'readerchrome|shelfcoverflow|audiobar'
```
输出：`HEAD: 0 行`，本单三包路径在基线中不存在。

### 3.5 远支层（origin/green）

命令：
```
git ls-tree -r --name-only origin/green | grep -iE 'readerchrome|shelfcoverflow|audiobar'
```
输出：`origin/green: 0 行`，本单三包路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；三个 Stage / Mark 枚举条目各占一行，规避 lint 对行内逗号推进条目的条目捕获漏判。

2. core 纯净度（分包 main + test 各一遍，共 6 次）：
```
python3 data_scripts/check-core-purity.py core/src/main/java/io/legado/app/core/host/<pkg>
python3 data_scripts/check-core-purity.py core/src/test/java/io/legado/app/core/host/<pkg>
```
末行原文（按包顺序）：
```
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖
```

3. 孤儿入口清单（默认根摸底）：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根复扫，扫描声明 18 个、无外部引用 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 25-38、Host 有效行 149-172、Test 有效行 145-160。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ChromeState` / `CoverState` / `AudioState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：阅读页 chrome 显隐接包 A，书架封面流接包 B，书页内配乐播放条接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；命名前缀（Chrome*/Cover*/Audio*）需在接线单里与既有 `core.audio.GainEnvelopePlanner.AudioEvent` 嵌套类型显式区分。

### 5.2 反例与边界（逐条写兜底）

1. 空数据：包 A 初始未初始化落 Empty；包 B `DataReady(emptyList())` 落 Empty 并清占位计数，未加载时 `ScrollTo` 走空表分支；包 C 未选轨落 Empty，`Play` 遇 duration=0 不起播并计 finished。全程不抛异常、不留空白态。
2. 越界与非法输入：包 B 列数 1 / 4 回落三列并计 invalid，滚动下标负值 / 超尾双向钳制；包 C 进度负值钳到 0、超时长钳到 durationMs，非法段落名回落 DEPLOY；包 A 排期时刻 / 延迟为负落 Failed 并计 invalid，不把矛盾状态留给视觉侧。
3. 时序与幂等：包 A 压制期内三类显隐动作整拒收；已隐再 Hide 幂等空转；自动隐藏到期后再次 Tick 不重复计数；顺延窗口内重复排期保留既有到期时刻。包 B 切列数锚定失败回 0，DataMissing 不清空既有条目。包 C 闪避开关不改播放态，超时暂停后不重复计 finished。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免「复位后观测打点丢失」。
5. 时钟边界：所有毫秒值由事件入参携带，Host 内部不读系统时钟；回放测试可构造任意时刻序列，不依赖真实墙钟。

### 5.3 认知成本

- 本单延续既有 HostState/HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分。
- 命名澄清：`Stats` 中各包只取自己的统计子集（包 A 无 placeholder / 顺延之外的占位数，包 B 无 deferred 之外的顺延位恒 0，包 C 无 rejected 之外的拒收位恒 0），缺省键位不是漏实现；接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 C 的 `setDuration` / `setStageName` 是事件封闭集合之外的选轨 / 名解析辅助入口，不属于 `AudioEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：46 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ReaderChromeHost` / `ShelfCoverFlowHost` / `AudioBarHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为阅读页 chrome 域、书架封面流域、书页配乐播放条域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core/audio/GainEnvelopePlanner.kt` 嵌套 `AudioEvent` 与本包顶层 `AudioEvent` 简单名相同，后续若两路口径需要合并，应派给 `core.audio` 域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{readerchrome,shelfcoverflow,audiobar}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W393 | 新建 12 | 测试 46 条 | 判废 0 | 对照组 0
