# 写码报告 W-419 · 批单一单三包（借书卡片 / 阅读冲刺 / 地图路线）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{bookloancard,readingsprint,maproute}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1661：
  - 包 A `core/src/main/java/io/legado/app/core/host/bookloancard/`：`BookLoanCardModel.kt`（76）、`BookLoanCardHost.kt`（181）、`BookLoanCardStats.kt`（86）；测试 `core/src/test/java/io/legado/app/core/host/bookloancard/BookLoanCardHostTest.kt`（186，13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingsprint/`：`ReadingSprintModel.kt`（76）、`ReadingSprintHost.kt`（233）、`ReadingSprintStats.kt`（76）；测试 `core/src/test/java/io/legado/app/core/host/readingsprint/ReadingSprintHostTest.kt`（207，17 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/maproute/`：`MapRouteModel.kt`（73）、`MapRouteHost.kt`（165）、`MapRouteStats.kt`（95）；测试 `core/src/test/java/io/legado/app/core/host/maproute/MapRouteHostTest.kt`（207，14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；本三包未实际引用 `kotlin.math`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（Host 不读取 `System.currentTimeMillis`，时间量全部由事件入参携带）。
- 单文件物理行 ≤233（硬顶 600）；每包 `@Test` ≥11，合计 44 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（terraincontour / readinggoal / mapzoom 等）与 `core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 借书卡片状态机（bookloancard）

公开签名：
- `data class LoanRecord(bookKey: String, borrower: String, outMs: Long, dueMs: Long, returnedMs: Long?)`（Model.kt:12）
- `data class LoanState(records: List<LoanRecord>, nowMs: Long)`（Model.kt:26）
- `sealed interface BookLoanCardEvent`：`DataReady(list)` / `SetNow(ms)` / `MarkReturned(bookKey, atMs)` / `Reset`（Model.kt:37）
- `enum class BookLoanCardMark { OK, REJECTED, DROPPED, OVERWRITE, FILLED }`（Model.kt:60）
- `enum class BookLoanCardStage { Ready, Degraded, Empty, Failed }`（Model.kt:70）
- `class BookLoanCardHost`：`accept(event): BookLoanCardResult`；可读 `stats() / state() / stage() / overdueSorted()`（Host.kt:59、71、73、75、78）
- `data class BookLoanCardStats(events, rejected, dropped, overwrite, filled, overdue)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:17、31、27）

判据编号 ↔ 落点 `文件:行`：
- 判据①（dueMs < outMs 视为脏数据丢弃，计 dropped）：Host.kt:88-91 检出即 `dropped++` 并 `continue`；Host.kt:99-102 `recorder.addDropped(dropped)`、`hasDropped = true`。
- 判据②（逾期 = returnedMs 为空且 nowMs > dueMs；逾期列表按 nowMs-dueMs 降序，计 overdue）：Host.kt:78-80 `overdueSorted()` 先 `filter` 逾期条件再 `sortedByDescending { nowMs - it.dueMs }`；Host.kt:172 `recorder.setOverdue(overdueSorted().size.toLong())`。
- 判据③（MarkReturned 对不存在或已归还的 bookKey 被拒，计 rejected）：Host.kt:145-148 键不存在回 `REJECTED / book-key-not-found`；Host.kt:151-154 已归还回 `REJECTED / already-returned`；两支均 `recorder.recordRejected()`。
- 判据④（同一 bookKey 多条记录保留借出时间最新者，计 overwrite）：Host.kt:102-110 命中同键 `overwrite++`，`record.outMs >= existing.outMs` 时以新记录替换等位旧记录。
- 判据⑤（borrower 空白兜底「未登记」，计 filled）：Host.kt:93-98 `isBlank()` 成立则 `filled++` 并落 `FALLBACK_BORROWER`；Host.kt:120-123 `recorder.addFilled(filled)`、`hasFilled = true`。
- 判据⑥（四态 Ready / Degraded(有 dropped/overwrite/filled) / Empty(无记录) / Failed）：Host.kt:175-180 `refreshStage`（Empty 优先 → Degraded → Ready）；Model.kt:71 `BookLoanCardStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.2 包 B · 阅读冲刺状态机（readingsprint）

公开签名：
- `data class SprintGoal(rounds: Int, minutesPerRound: Int, breakMinutes: Int)`（Model.kt:10）
- `data class SprintState(goal: SprintGoal?, phase: String, round: Int, elapsedMs: Long)`（Model.kt:24）
- `sealed interface ReadingSprintEvent`：`Start(goal)` / `Tick(deltaMs)` / `SkipBreak` / `Stop` / `Reset`（Model.kt:37）
- `enum class ReadingSprintMark { OK, REJECTED, NOOP, CLAMPED, ADVANCED }`（Model.kt:60）
- `enum class ReadingSprintStage { Ready, Degraded, Empty, Failed }`（Model.kt:70）
- `class ReadingSprintHost`：`accept(event): ReadingSprintResult`；可读 `stats() / state() / stage()`（Host.kt:69、101、103、105）
- `data class ReadingSprintStats(events, rejected, noop, clamped, advanced)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、29、25）

判据编号 ↔ 落点 `文件:行`：
- 判据①（phase 只允许 IDLE / FOCUS / BREAK / DONE）：Host.kt:12-21 四个字面量常量；Host.kt:70 `phase` 初值 `PHASE_IDLE`；状态机内部只在这四个值之间迁移，不开放自由字符串入口。
- 判据②（Tick 只在 FOCUS / BREAK 累加 elapsedMs，其他态 noop，计 noop）：Host.kt:125-128 非 FOCUS/BREAK 直接 `recordNoop()` 回 `NOOP / tick-ignored`，不动计时。
- 判据③（FOCUS 满 minutesPerRound×60_000 转 BREAK；BREAK 满 breakMinutes×60_000 转下一轮 FOCUS；最后一轮结束转 DONE，计 advanced）：Host.kt:180-226 `advance()`，FOCUS 循环 Host.kt:183-194、BREAK 循环 Host.kt:196-221；跨阶段推进均 `advanced += 1L`，Host.kt:222-225 `recorder.addAdvanced(advanced)`。
- 判据④（deltaMs ≤ 0 被拒，计 rejected）：Host.kt:131-133 `deltaMs <= 0L` 回 `REJECTED / non-positive-delta`，计时不变。
- 判据⑤（SkipBreak 只在 BREAK 生效，其他态被拒，计 rejected）：Host.kt:142-145 非 BREAK 回 `REJECTED / skip-break-allowed-in-break`；Host.kt:147-158 BREAK 内跳休进下一轮 FOCUS（末轮进 DONE）并 `recordAdvanced()`。
- 判据⑥（rounds 钳到 [1,12]、minutesPerRound 钳到 [5,90]，越界计 clamped）：Host.kt:110-111 双字段 `coerceIn`；Host.kt:112-115 任一字段被改即 `recordClamped()`、`hasClamped = true`。
- 判据⑦（四态 Ready / Degraded(有 clamped) / Empty(未开始) / Failed）：Host.kt:228-231 `refreshStage`（Empty 优先 → Degraded → Ready）；Model.kt:71 `ReadingSprintStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 地图路线状态机（maproute）

公开签名：
- `data class Waypoint(id: String, x: Float, y: Float)`（Model.kt:10）
- `data class RouteState(points: List<Waypoint>, cursor: Int, zoom: Float)`（Model.kt:23）
- `sealed interface MapRouteEvent`：`DataReady(list)` / `Advance` / `SetZoom(zoom)` / `Reset`（Model.kt:35）
- `enum class MapRouteMark { OK, REJECTED, NOOP, DROPPED, CLAMPED, DEDUPED, TOO_FEW }`（Model.kt:55）
- `enum class MapRouteStage { Ready, Degraded, Empty, Failed }`（Model.kt:67）
- `class MapRouteHost`：`accept(event): MapRouteResult`；可读 `stats() / state() / stage()`（Host.kt:68、82、84、86）
- `data class MapRouteStats(events, rejected, dropped, deduped, clamped, noop, tooFew)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:18、32、28）

判据编号 ↔ 落点 `文件:行`：
- 判据①（坐标非归一化：任一分量 <0 或 >1 的点丢弃，计 dropped）：Host.kt:87-90 边界判定命中即 `dropped++` 并 `continue`；Host.kt:99-102 `recorder.addDropped(dropped)`、`hasDropped = true`。
- 判据②（少于 2 个有效点无法成线，state 为空，计 tooFew）：Host.kt:108-114 `kept.size < 2` 即 `recordTooFew()`、清空游标与航点，回 `TOO_FEW / too-few-waypoints`。
- 判据③（Advance 到末尾不动，计 noop）：Host.kt:126-129 路线不足两点或游标已在末位，`recordNoop()` 回 `NOOP / cursor-at-end`，游标不变。
- 判据④（zoom 钳到 [0.3, 4.0]，计 clamped）：Host.kt:140-143 `coerceIn(ZOOM_MIN, ZOOM_MAX)`；Host.kt:142-146 与原值不等即 `recordClamped()`、`hasClamped = true`。
- 判据⑤（同 id 重复点保留先到者，计 deduped）：Host.kt:92-95 已存在同 id 即 `deduped++` 并跳过；Host.kt:103-106 `recorder.addDeduped(deduped)`、`hasDeduped = true`。
- 判据⑥（四态 Ready / Degraded(有 dropped/clamped/deduped) / Empty(无路线) / Failed）：Host.kt:160-163 `refreshStage`（Empty 优先 → Degraded → Ready）；Model.kt:68 `MapRouteStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'bookloancard|readingsprint|maproute'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/bookloancard
core/src/main/java/io/legado/app/core/host/maproute
core/src/main/java/io/legado/app/core/host/readingsprint
core/src/test/java/io/legado/app/core/host/bookloancard
core/src/test/java/io/legado/app/core/host/maproute
core/src/test/java/io/legado/app/core/host/readingsprint
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(LoanRecord|LoanState|BookLoanCardEvent|BookLoanCardMark|BookLoanCardStage|BookLoanCardHost|BookLoanCardResult|BookLoanCardStats|BookLoanCardStatsRecorder|SprintGoal|SprintState|ReadingSprintEvent|ReadingSprintMark|ReadingSprintStage|ReadingSprintHost|ReadingSprintResult|ReadingSprintStats|ReadingSprintStatsRecorder|Waypoint|RouteState|MapRouteEvent|MapRouteMark|MapRouteStage|MapRouteHost|MapRouteResult|MapRouteStats|MapRouteStatsRecorder)\b' core/src app/src | grep -vE '/host/(bookloancard|readingsprint|maproute)/'
```
输出一处简单名撞车：
- `core/src/main/java/io/legado/app/core/campaign/CampaignModeArbiter.kt:55`：嵌套 `data class Waypoint(...)`（字段 sequence / coord / terrain / inSandboxHighZone / elevationMeters / realmFactionId），归属 `core.campaign`；与本包 `core.host.maproute.Waypoint(id: String, x: Float, y: Float)` 字段集合完全不同。两包互不 import，接线侧须按全限定名区分。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(LoanRecord|LoanState|BookLoanCardEvent|BookLoanCardMark|BookLoanCardStage|BookLoanCardHost|BookLoanCardResult|BookLoanCardStats|BookLoanCardStatsRecorder|SprintGoal|SprintState|ReadingSprintEvent|ReadingSprintMark|ReadingSprintStage|ReadingSprintHost|ReadingSprintResult|ReadingSprintStats|ReadingSprintStatsRecorder|Waypoint|RouteState|MapRouteEvent|MapRouteMark|MapRouteStage|MapRouteHost|MapRouteResult|MapRouteStats|MapRouteStatsRecorder)\b' core/src app/src | grep -vE '/host/(bookloancard|readingsprint|maproute)/'
```
输出结论：
- `Waypoint` 外部命中全部归既有 `core.campaign.CampaignModeArbiter` 嵌套类（`CampaignModeArbiter.kt:12/55/161/266/307/309/327/445`、`CampaignModeArbiterTest.kt:26/47`），与本包坐标航点语义无交集。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State / 数据类等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(bookloancard|readingsprint|maproute)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green 与 origin/green-next，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(bookloancard|readingsprint|maproute)'
git ls-tree -r --name-only origin/green-next | grep -E 'core/host/(bookloancard|readingsprint|maproute)'
```
输出：0 行（两支均 exit 1）。本单三包 host 路径在远支中不存在。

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

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文（默认根摸底）：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs Book Reading Map` 复扫，扫描声明 24 个、无外部引用 24 个——24 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 36–38、Host 有效行 110–160、Stats 有效行 43–55、Test 有效行 151–168。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`LoanState` / `SprintState` / `RouteState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架 / 借阅管理页接包 A，阅读计时控件接包 B，地图路线视图接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名 `Waypoint` 与 `core.campaign.CampaignModeArbiter.Waypoint` 重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 无记录落 Empty，MarkReturned 对空表一律驳回；包 B 未开始落 Empty，Tick / SkipBreak 在 IDLE 被忽略或驳回；包 C 无路线落 Empty，Advance 直接 noop。全程不留空白态、不抛异常。
2. 越界与非法输入：包 A 脏数据（dueMs 早于 outMs）入表即过滤；包 B 非正计时驳回、目标双字段钳制；包 C 越界坐标丢弃、NaN / 无穷缩放驳回并保留旧缩放。所有非法支路均有显式计数与回执标记，不静默吞掉。
3. 时序与幂等：包 A 重复归还同一本书第二次起驳回，不改快照；同键重复载入以借出时间最新者覆盖，相等 outMs 取后到者；包 B 运行中重复 Start 驳回，Stop / Reset 后统计累计不清零；包 C 重复 DataReady 重走过滤去重，游标每次归 0。
4. 时钟边界：三包状态迁移不依赖任何墙钟；逾期判定、阶段计时全部由事件携带的毫秒 / 分钟入参推导，回放测试可构造任意事件序列，Host 内部不读取系统时间。
5. 浮点边界：包 C 缩放钳制用 `Float.coerceIn`，归一化坐标判定用 `<0f / >1f` 显式比较；测试浮点断言统一带 1e-4f 容差，不裸 `==` 比 Float。
6. 零休息边界：包 B `breakMinutes` 不作钳制，负值在 `advance()` 内按零休息处理，本拍直接进下一轮 FOCUS / DONE，避免负时长造成除零或死循环；该口径已写入 Model.kt:14 与 Host.kt:199-207 注释。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（BookLoanCard* / ReadingSprint* / MapRoute*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 dropped / overwrite / filled / rejected / overdue，包 B 记 rejected / noop / clamped / advanced，包 C 记 rejected / dropped / deduped / clamped / noop / tooFew；字段不跨包对齐，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；`overdueSorted()` 是包 A 事件封闭集合之外的只读派生入口，不属于 `BookLoanCardEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：44 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：派单事件简写为 `Start`，但冲刺目标（轮数 / 分钟 / 休息）必须经某一事件进入状态机，故落地为 `Start(goal: SprintGoal)` 单参事件；无第二个目标设置入口。若验收口径要求 Start 裸参、另设 SetGoal 事件，需回传调度层裁定。

## 7. 交接

- 待壳层接线：`BookLoanCardHost` / `ReadingSprintHost` / `MapRouteHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为借阅管理域、阅读计时域、地图路线域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.campaign.CampaignModeArbiter.Waypoint`（字段 sequence / coord / terrain / …）与本包 `core.host.maproute.Waypoint(id, x, y)` 重名，后续若两路口径需要合并，应派给对应域核对全限定名与字段语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{bookloancard,readingsprint,maproute}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W419 | 新建 12 | 测试 44 条 | 判废 0 | 对照组 0
