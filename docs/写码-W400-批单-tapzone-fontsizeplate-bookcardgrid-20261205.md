# 写码报告 W-400 · 批单一单三包（触控分区 / 字号面板 / 书架卡片网格）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{tapzone,fontsizeplate,bookcardgrid}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1655：
  - 包 A `core/src/main/java/io/legado/app/core/host/tapzone/`：`TapZoneModel.kt`、`TapZoneHost.kt`、`TapZoneStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/tapzone/TapZoneHostTest.kt`（18 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/fontsizeplate/`：`FontSizePlateModel.kt`、`FontSizePlateHost.kt`、`FontSizePlateStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/fontsizeplate/FontSizePlateHostTest.kt`（18 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/bookcardgrid/`：`BookCardGridModel.kt`、`BookCardGridHost.kt`、`BookCardGridStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/bookcardgrid/BookCardGridHostTest.kt`（16 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（时间量全部由事件入参携带，Host 不取系统时钟）。
- 单文件物理行 ≤277（硬顶 600）；每包 `@Test` ≥11，合计 52 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（audiobar、readerchrome、selectionmenu 等）与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 触控分区状态机（tapzone）

公开签名：
- `enum class Zone { LEFT_TOP, LEFT_MID, LEFT_BOTTOM, CENTER, RIGHT_TOP, RIGHT_MID, RIGHT_BOTTOM }`（Model.kt:7）
- `data class TapConfig(leftRatio, rightRatio, topRatio, bottomRatio)`；`isValid()`（Model.kt:25、35）；`companion object { val Default }`（Model.kt:46）
- `data class ZoneState(config, lastZone: Zone?, pendingMs: Long?)`（Model.kt:57）
- `sealed interface TapZoneEvent`：`SetConfig(cfg)` / `Tap(x, y, w, h, atMs)` / `DoubleTap` / `Reset`（Model.kt:64）
- `enum class TapMark { PLAIN, BORDER, DOUBLED, CENTER_TAP, PENDING, INVALID, REJECTED }`（Model.kt:85）
- `enum class TapStage { Ready, Degraded, Empty, Failed }`（Model.kt:115）
- `class TapZoneHost`：`dispatch(event): ZoneState`；辅助 `expirePending(atMs)`、只读 `pending`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:24、70、74、189）
- `data class TapZoneStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:12、24、37）

判据编号 ↔ 落点 `文件:行`：
- 判据①（配置非法回落默认计 invalid）：Host.kt:85 `onSetConfig`（`isValid()` 否 → `invalidCount+1`、回落 `TapConfig.Default`、`hasInvalid=true`）；Model.kt:35 `isValid`（四比例开区间 + 左右和 <1 + 上下和 <1）。
- 判据②（按比例分区，压线归 CENTER 计 border）：Host.kt:218 `resolveZone`（边界线判定）；Host.kt:103 `onTap` 内 `borderCount+1`（侧栏与中栏压线均计数）。
- 判据③（同 Zone 300ms 内二次点击判 DoubleTap 并消费挂起计 doubled）：Host.kt:103 `onTap` 双击分支（`atMs - pendingAt in 0..300` → `doubledCount+1`、清挂起）；Host.kt:170 `onDoubleTap`（外部显式双击消费挂起）；Host.kt:24 窗口常量 `doubleWindowMs = 300L`。
- 判据④（单次点击挂 pending，超时标记等待）：Host.kt:103 `onTap` 挂起分支（记 `pendingZone / pendingAtMs`、`pendingMs=atMs`）；Host.kt:189 `expirePending`（超窗清挂起、hint `pending-expired`）。
- 判据⑤（CENTER 不参与双击，只作菜单呼出计 centerTap）：Host.kt:103 `onTap` 中栏分支（`centerTapCount+1`、清挂起、不进双击链）。
- 判据⑥（Ready / Degraded(有 invalid) / Empty(未设尺寸) / Failed）：Host.kt:268 `refreshStage`（Degraded 优先于 Empty；Failed 落定不被覆盖）；Model.kt:115 `TapStage`。

### 2.2 包 B · 字号面板状态机（fontsizeplate）

公开签名：
- `data class FontPlate(sizeSp, lineSpacing, minSize, maxSize)`（Model.kt:11）
- `data class PlateState(plate, presetIndex: Int, dirty: Boolean)`（Model.kt:25）
- `sealed interface PlateEvent`：`SetPreset(i)` / `Nudge(delta)` / `SetSize(v)` / `SetLineSpacing(v)` / `Commit` / `Reset`（Model.kt:32）
- `enum class PlateMark { PLAIN, CLAMPED, INVALID, DIRTY, COMMITTED, REJECTED }`（Model.kt:53）
- `enum class PlateStage { Ready, Degraded, Empty, Failed }`（Model.kt:80）
- `class FontSizePlateHost`：`dispatch(event): PlateState`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:21、63）
- `data class FontSizePlateStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、23、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（字号恒钳 [minSize, maxSize]，越界计 clamped）：Host.kt:127 `onSetSize`（`coerceIn` + `clampedCount+1`）；Host.kt:98 `onNudge`（钳后比对）。
- 判据②（五档预设 12/14/16/18/20sp 按 min/max 缩放；SetPreset 越界计 invalid 不改）：Host.kt:76 `onSetPreset`（下标 ∉0..4 → `invalidCount+1`、状态不变）；Host.kt:201 `presetValue`（线性缩放到 [min,max] 再钳兜底）。
- 判据③（Nudge 步长 0.5sp，钳后无变化不计接受事件）：Host.kt:98 `onNudge`（`delta * 0.5f`；结果等于现值 → `rejectedCount+1`、不落 dirty）。
- 判据④（SetSize 后 dirty=true，Commit 清 dirty）：Host.kt:127 `onSetSize`（`dirty=true`、`presetIndex=-1`）；Host.kt:181 `onCommit`（`dirty=false`、`commitCount+1`）。
- 判据⑤（行距钳 [1.0, 2.5]，越界同样计 clamped）：Host.kt:156 `onSetLineSpacing`（`coerceIn(1.0f, 2.5f)` + `clampedCount+1`）。
- 判据⑥（Ready / Degraded(有钳制) / Empty(未提交且非预设) / Failed）：Host.kt:209 `refreshStage`；Model.kt:80 `PlateStage`。

### 2.3 包 C · 书架卡片网格状态机（bookcardgrid）

公开签名：
- `enum class CardSize { COMPACT, NORMAL, LARGE }`（Model.kt:4）
- `data class CardItem(id: Long, title: String?, author: String?, readPercent: Int)`（Model.kt:18）
- `data class GridState(items, size, spanCount, layoutRows: Int)`（Model.kt:33）
- `sealed interface GridEvent`：`DataReady(items)` / `DataMissing(reason)` / `SetSize(s)` / `Resize(widthDp)` / `Reset`（Model.kt:41）
- `enum class GridMark { PLAIN, DERIVED, CLAMPED, FALLBACK, INVALID, REJECTED, FAILED }`（Model.kt:59）
- `enum class GridStage { Ready, Degraded, Empty, Failed }`（Model.kt:89）
- `class BookCardGridHost`：`dispatch(event): GridState`；展示侧解析 `displayTitle(item)` / `displayAuthor(item)`；可读字段 `state / stage / reason / lastMark / lastHint / stats`（Host.kt:25、69、168、172）
- `data class BookCardGridStats(...)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:11、22、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（spanCount 按宽度与档位推导：COMPACT 4 / NORMAL 3 / LARGE 2 列 @360dp，等比缩放取整，最少 2 列，计 derived）：Host.kt:176 `deriveSpan`（基准列数 + `roundToInt` + `coerceAtLeast(2)`）；Host.kt:125 `onSetSize`、Host.kt:137 `onResize`（重算并 `derivedCount+1`）。
- 判据②（readPercent 钳 [0,100]，越界计 clamped）：Host.kt:81 `onDataReady`（`coerceIn(0,100)` + `clampedCount+1`）。
- 判据③（title 空 / author 空走兜底「未知书名」/「佚名」，计 fallback）：Host.kt:81 `onDataReady`（`isNullOrBlank()` 计数）；Host.kt:168 `displayTitle`、Host.kt:172 `displayAuthor`。
- 判据④（layoutRows = ceil(items / spanCount)）：Host.kt:187 `rowsOf`（`ceil(count / span).toInt()`）。
- 判据⑤（空表进 Empty；DataMissing 保留已有项进 Failed）：Host.kt:81 `onDataReady` 空表分支；Host.kt:115 `onDataMissing`（`rejectedCount+1`、保留 `items`、落 Failed）。
- 判据⑥（Ready / Degraded(有兜底或钳制) / Empty / Failed）：Host.kt:191 `refreshStage`；Model.kt:89 `GridStage`。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'tapzone|fontsizeplate|bookcardgrid'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookcardgrid
core/src/main/java/io/legado/app/core/host/fontsizeplate
core/src/main/java/io/legado/app/core/host/tapzone
core/src/test/java/io/legado/app/core/host/bookcardgrid
core/src/test/java/io/legado/app/core/host/fontsizeplate
core/src/test/java/io/legado/app/core/host/tapzone
```
同名词命中均为既有无关目录：`core/a2/tapzone2/`（修红单避让区）、`core/text/layout/tapzone/`（排版层手势，包名不同）；本单三包路径在 `core/host/` 下此前不存在。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface)\s+(TapZoneHost|TapZoneStats|FontSizePlateHost|FontSizePlateStats|BookCardGridHost|BookCardGridStats|TapConfig|ZoneState|FontPlate|PlateState|CardItem|GridState|CardSize)\b' core/src app/src | grep -vE '/host/(tapzone|fontsizeplate|bookcardgrid)/'
```
输出：无命中（exit 1）。本单 Host / Stats / 主 Model 类型名在三包目录之外无同名声明。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(TapZoneHost|TapZoneStats|TapConfig|ZoneState|TapZoneEvent|TapMark|TapStage|FontSizePlateHost|FontSizePlateStats|FontPlate|PlateState|PlateEvent|PlateMark|PlateStage|BookCardGridHost|BookCardGridStats|CardSize|CardItem|GridState|GridEvent|GridMark|GridStage)\b' core/src app/src | grep -vE '/host/(tapzone|fontsizeplate|bookcardgrid)/'
```
输出两组同名简单类型，全限定名与声明层级均不同，本单未 import 对方包，无解析冲突：
- `core/src/main/java/io/legado/app/core/text/layout/register/PlateMark.kt:44`：既有 `data class PlateMark`（套印色标，包 `core.text.layout.register`）；本包为 `enum class PlateMark`（包 `core.host.fontsizeplate`）。
- `core/src/main/java/io/legado/app/core/text/layout/tapzone/TapZoneStats.kt:9`：既有 `class TapZoneStats`（排版层手势统计，包 `core.text.layout.tapzone`）；本包为 `data class TapZoneStats`（包 `core.host.tapzone`）。
- 另：`core/a2/zone2/Region.kt:9` `enum class Zone`、`core/a2/mansion2/Zone.kt:11` `object Zone` 属 `core/a2/` 避让区，与本包 `enum class Zone`（`core.host.tapzone`）无关，未读取未改动。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(tapzone|fontsizeplate|bookcardgrid)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(tapzone|fontsizeplate|bookcardgrid)'
```
输出：0 行（exit 1）。本单三包 host 路径在远支中不存在。

## 4. 四闸末行原文

1. 语法级预检：
```
python3 data_scripts/kotlin-syntax-lint.py <12 个文件>
```
末行原文：
```
KOTLIN-LINT: PASS（12 个文件）
```
过程备注：Host / Test 文件头已加显式同包 import（kotlin 允许同包显式 import，编译面无风险）；枚举条目各占一行，规避 lint 对行内逗号条目捕获漏判。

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
补充：以本单三包 main 目录为根、`--globs Tap Font Book` 复扫，扫描声明 20 个、无外部引用 20 个——20 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 23–60、Host 有效行 142–206、Test 有效行 152–174。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`ZoneState` / `PlateState` / `GridState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把手势翻译成事件，不能就地改状态。
- 谁将来消费：阅读页触控热区接包 A，字号 / 行距调节面板接包 B，书架卡片网格接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名（`Zone` / `PlateMark` / `TapZoneStats`）与排版层、a2 层既有类型重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无尺寸：包 A 首次拿到 `w/h ≤ 0` 落 Empty 并拒收，不抛异常；包 B 初始即合法预设态，微调未提交落 Empty；包 C `DataReady(emptyList())` 落 Empty、行数 0。全程不留空白态。
2. 越界与非法输入：包 A 比例 ≤0 / ≥1、左右和 ≥1、上下和 ≥1 均回落默认；坐标 NaN 落 Failed；包 B 预设下标越界不改态，字号 / 行距双向钳制，NaN 落 Failed；包 C 进度双向钳到 [0,100]，宽度 ≤0 拒收并保留旧列数。
3. 时序与幂等：包 A 双击只认同区且 300ms 窗口内，跨区 / 超窗不判双击；中栏点击清挂起且不进双击链；挂起超窗由 `expirePending` 收口；包 B 钳后无变化的 Nudge 不落 dirty、不计接受事件；包 C DataMissing 不清空既有条目，Failed 落定后常规事件不覆盖。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。
5. 时钟边界：所有毫秒值由事件入参携带（包 A `Tap.atMs` / `expirePending(atMs)`），Host 内部不读系统时钟；回放测试可构造任意时刻序列，不依赖真实墙钟。
6. 等分边界：包 A 点击压在比例分界线上一律归 CENTER，不偏向左右任一侧，避免浮点比较导致同一点两次落区不同。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（Tap* / Plate* / Grid*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 border / centerTap / doubled，包 B 记 preset / commit，包 C 记 derived / fallback；其余字段位恒 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 A 的 `expirePending` 是事件封闭集合之外的超时收口辅助入口，不属于 `TapZoneEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：52 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`TapZoneHost` / `FontSizePlateHost` / `BookCardGridHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为阅读页触控热区域、字号行距调节面板域、书架卡片网格域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.text.layout.register.PlateMark`（data class）、`core.text.layout.tapzone.TapZoneStats`（class）与本包同名简单类型，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{tapzone,fontsizeplate,bookcardgrid}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W400 | 新建 12 | 测试 52 条 | 判废 0 | 对照组 0
