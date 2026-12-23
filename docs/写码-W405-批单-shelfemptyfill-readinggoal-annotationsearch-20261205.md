# 写码报告 W-405 · 批单一单三包（书架空态 / 阅读目标 / 批注检索）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{shelfemptyfill,readinggoal,annotationsearch}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1483：
  - 包 A `core/src/main/java/io/legado/app/core/host/shelfemptyfill/`：`ShelfEmptyFillModel.kt`、`ShelfEmptyFillHost.kt`、`ShelfEmptyFillStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/shelfemptyfill/ShelfEmptyFillHostTest.kt`（13 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readinggoal/`：`ReadingGoalModel.kt`、`ReadingGoalHost.kt`、`ReadingGoalStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/readinggoal/ReadingGoalHostTest.kt`（14 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/annotationsearch/`：`AnnotationSearchModel.kt`、`AnnotationSearchHost.kt`、`AnnotationSearchStats.kt`；测试 `core/src/test/java/io/legado/app/core/host/annotationsearch/AnnotationSearchHostTest.kt`（14 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库、`kotlin.math` 与 `org.junit`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（本单三包均不携带时间量，Host 不取系统时钟）。
- 单文件物理行 ≤186（硬顶 600）；每包 `@Test` ≥11，合计 41 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录与 `core/a2/`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书架空态状态机（shelfemptyfill）

公开签名：
- `enum class EmptyReason { NO_BOOKS, LOADING, NETWORK_DOWN, SCAN_FAILED, FILTER_EMPTY }`（Model.kt:9）
- `data class EmptyHint(reason, title, body, actionLabel: String?)`（Model.kt:26）
- `data class EmptyState(reason: EmptyReason?, hint: EmptyHint?, retryCount: Int)`（Model.kt:40）
- `sealed interface ShelfEmptyFillEvent`：`SetReason(reason)` / `Clear` / `Retry` / `Fail(reason)` / `Reset`（Model.kt:52）
- `enum class ShelfEmptyFillMark { OK, INVALID, REJECTED }`（Model.kt:75）
- `enum class ShelfEmptyFillStage { Ready, Degraded, Empty, Failed }`（Model.kt:83）
- `class ShelfEmptyFillHost`：`accept(event): ShelfEmptyFillResult`；可读 `state() / stage() / stats() / actionable()`（Host.kt:45、69、73、75）
- `data class ShelfEmptyFillStats(events, rejected, invalid, clamped, escalated)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、23、30）

判据编号 ↔ 落点 `文件:行`：
- 判据①（五原因内置文案写死；未知原因回落 NO_BOOKS 计 invalid）：Host.kt:154 `builtIn`（五套标题 / 正文 / 标签硬编码）；Host.kt:100 `onFail`（`raw == null` → `recordInvalid()`、`hasInvalid=true`、回落 `NO_BOOKS`）。
- 判据②（仅 NETWORK_DOWN / SCAN_FAILED 给「重试」标签，其余为 null）：Host.kt:154 `builtIn`（两条可操作原因 `actionLabel="重试"`，三条为 null）；Host.kt:75 `actionable()`（标签非空即可操作）。
- 判据③（Retry 只在可操作态有效，否则 rejected）：Host.kt:85 `onRetry`（`hint == null || actionLabel == null` → `recordRejected()`、状态不动）。
- 判据④（retryCount 累加；≥3 正文追加「多次失败，请检查网络」，计 escalated）：Host.kt:93 `retryCount == ESCALATE_AT` → `recordEscalated()`；Host.kt:146 升级文案拼接；Host.kt:33 阈值 `ESCALATE_AT = 3`。
- 判据⑤（Clear 置空原因与文案，保留 retryCount）：Host.kt:114 `onClear`（`reason/hint=null`，未触碰 `retryCount`）。
- 判据⑥（Ready / Degraded(有 invalid) / Empty(未设 reason) / Failed）：Host.kt:137 `refreshStage`（Failed 优先，其次 Empty，再 Degraded，其余 Ready）；Model.kt:83 `ShelfEmptyFillStage`。

### 2.2 包 B · 阅读目标状态机（readinggoal）

公开签名：
- `data class GoalTarget(minutesPerDay: Int, booksPerMonth: Int)`（Model.kt:9）
- `data class GoalState(target, todayMinutes, monthFinished, streakDays, achieved)`（Model.kt:23）
- `sealed interface ReadingGoalEvent`：`SetTarget(t)` / `AddMinutes(m)` / `BookFinished` / `NewDay` / `Reset`（Model.kt:37）
- `enum class ReadingGoalMark { OK, INVALID, REJECTED, CLAMPED }`（Model.kt:60）
- `enum class ReadingGoalStage { Ready, Degraded, Empty, Failed }`（Model.kt:69）
- `class ReadingGoalHost`：`accept(event): ReadingGoalResult`；可读 `state() / stage() / stats()`（Host.kt:46、73、76）
- `data class ReadingGoalStats(events, rejected, invalid, clamped, achieved, monthDone)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:16、24、31）

判据编号 ↔ 落点 `文件:行`：
- 判据①（minutesPerDay 钳 [1,600]、booksPerMonth 钳 [0,100]，越界计 clamped）：Host.kt:79-80 双向 `coerceIn`；Host.kt:82 越界 → `recordClamped()`、`hasClamped=true`；Host.kt:13-20 四个边界常量。
- 判据②（AddMinutes 负数按 0 计 invalid）：Host.kt:96 `minutes < 0` → `recordInvalid()`、`hasInvalid=true`、快照不变。
- 判据③（达日目标置 achieved，同日只计一次 achievedOnce）：Host.kt:100-103 `!achieved && todayMinutes >= target.minutesPerDay` → `achieved=true`、`recordAchieved()`。
- 判据④（NewDay 清零当日进度；昨日达标 streakDays+1，否则归 0）：Host.kt:121 `onNewDay`（`streakDays = if (achieved) streakDays + 1 else 0`，`todayMinutes=0`、`achieved=false`）。
- 判据⑤（BookFinished 累加本月读完；达到 booksPerMonth 计 monthDone）：Host.kt:108 `onBookFinished`；Host.kt:116 跨过月度目标 → `recordMonthDone()`（`booksPerMonth > 0` 且恰好相等才计，超出不重复计）。
- 判据⑥（Ready / Degraded(有 clamped/invalid) / Empty(未设目标) / Failed）：Host.kt:139 `refreshStage`；Model.kt:69 `ReadingGoalStage`。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.3 包 C · 批注检索状态机（annotationsearch）

公开签名：
- `enum class SearchField { TEXT, NOTE, BOOK }`（Model.kt:4）
- `data class AnnoRow(id, bookTitle, text, note)`（Model.kt:19）
- `data class AnnoSearchState(field, keyword: String, rows: List<AnnoRow>, hits: Int)`（Model.kt:34）
- `sealed interface AnnotationSearchEvent`：`DataReady(rows)` / `Search(kw, field)` / `Clear` / `Reset`（Model.kt:47）
- `enum class AnnotationSearchMark { OK, INVALID, REJECTED, NORMALIZED }`（Model.kt:68）
- `enum class AnnotationSearchStage { Ready, Degraded, Empty, Failed }`（Model.kt:77）
- `class AnnotationSearchHost`：`accept(event): AnnotationSearchResult`；可读 `state() / stage() / stats()`（Host.kt:36、60、63）
- `data class AnnotationSearchStats(events, rejected, invalid, clamped, normalized, ordered)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:16、25、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（keyword 首尾 trim、连续空格折叠、大小写不敏感；归一化为空则不过滤、hits=全量，计 normalized）：Host.kt:119 `normalize`（`trim()` + `Regex("\\s+")` 折叠 + `lowercase()`）；Host.kt:81-83 空关键词分支 → `recordNormalized()`、`hasNormalized=true`、全量回显。
- 判据②（TEXT 匹配 text、NOTE 匹配 note、BOOK 匹配 bookTitle）：Host.kt:122 `matches`；Host.kt:125 `fieldText` 分字段取列。
- 判据③（TEXT 命中优先排序，先 TEXT 后 NOTE，计 ordered）：Host.kt:88 `sortedWith(compareBy { rank(...) })`；Host.kt:132 `rank`（正文命中 0、笔记命中 1、其余 2，稳定排序保留同组源序）；Host.kt:89-92 混合分组 → `recordOrdered()`。
- 判据④（hits 恒等于结果条数）：Host.kt:57 `state()` 以 `results.size` 填充 `hits`；Host.kt:87-88 结果集与条数同源。
- 判据⑤（无结果仍是 Ready，hits=0）：Host.kt:87 空匹配得空列表；`refreshStage` 不因零命中落 Failed。
- 判据⑥（Ready / Degraded(有 normalized) / Empty(源数据空) / Failed）：Host.kt:113 `refreshStage`；Model.kt:77 `AnnotationSearchStage`。本包事件集合内无失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'shelfemptyfill|readinggoal|annotationsearch'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/annotationsearch
core/src/main/java/io/legado/app/core/host/readinggoal
core/src/main/java/io/legado/app/core/host/shelfemptyfill
core/src/test/java/io/legado/app/core/host/annotationsearch
core/src/test/java/io/legado/app/core/host/readinggoal
core/src/test/java/io/legado/app/core/host/shelfemptyfill
```
仓内无其他同名目录；`core/host/` 下既有子目录（quoteshelf、annotlist、shelfgroup 等）未触碰。

### 3.2 类名层

命令：
```
grep -rnE '(class|data class|enum class|sealed interface|object)\s+(ShelfEmptyFillHost|ShelfEmptyFillStats|ShelfEmptyFillStatsRecorder|ShelfEmptyFillResult|EmptyReason|EmptyHint|EmptyState|ShelfEmptyFillEvent|ShelfEmptyFillMark|ShelfEmptyFillStage|ReadingGoalHost|ReadingGoalStats|ReadingGoalStatsRecorder|ReadingGoalResult|GoalTarget|GoalState|ReadingGoalEvent|ReadingGoalMark|ReadingGoalStage|AnnotationSearchHost|AnnotationSearchStats|AnnotationSearchStatsRecorder|AnnotationSearchResult|SearchField|AnnoRow|AnnoSearchState|AnnotationSearchEvent|AnnotationSearchMark|AnnotationSearchStage)\b' core/src app/src | grep -vE '/host/(shelfemptyfill|readinggoal|annotationsearch)/'
```
输出两组简单名撞车，全限定名与声明层级均不同，本三包未 import 对方包：
- `core/src/main/java/io/legado/app/core/compute/ViewportTurnArbiter.kt:312`：嵌套 `data class EmptyState(val summary: String)`（包 `core.compute`，局部嵌套类）；本包为顶层 `data class EmptyState`（包 `core.host.shelfemptyfill`）。
- `app/src/main/java/io/legado/app/ui/main/search/SearchModels.kt:13`：`enum class SearchField { BOOK_TITLE, AUTHOR, CONTENT, ... }`（包 `ui.main.search`）；本包为 `enum class SearchField { TEXT, NOTE, BOOK }`（包 `core.host.annotationsearch`），条目集合不同。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE '\b(ShelfEmptyFillHost|ShelfEmptyFillStats|ShelfEmptyFillStatsRecorder|ShelfEmptyFillResult|EmptyReason|EmptyHint|EmptyState|ShelfEmptyFillEvent|ShelfEmptyFillMark|ShelfEmptyFillStage|ReadingGoalHost|ReadingGoalStats|ReadingGoalStatsRecorder|ReadingGoalResult|GoalTarget|GoalState|ReadingGoalEvent|ReadingGoalMark|ReadingGoalStage|AnnotationSearchHost|AnnotationSearchStats|AnnotationSearchStatsRecorder|AnnotationSearchResult|SearchField|AnnoRow|AnnoSearchState|AnnotationSearchEvent|AnnotationSearchMark|AnnotationSearchStage)\b' core/src app/src | grep -vE '/host/(shelfemptyfill|readinggoal|annotationsearch)/'
```
输出结论：
- `EmptyState` 外部命中仅为 `core.compute` 嵌套类与其测试、以及若干 KDoc 散文用词，无跨包引用。
- `SearchField` 外部命中全部归 `ui.main.search` 既有枚举（`BOOK_TITLE/AUTHOR/CONTENT`），与本包条目集合无交集；`SourceManageScreen.kt:180` 另有一个私有同名 UI 函数，与本包枚举无关。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / Result / AnnoRow / GoalTarget 等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(shelfemptyfill|readinggoal|annotationsearch)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(shelfemptyfill|readinggoal|annotationsearch)'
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
补充：以本单三包 main 目录为根、`--globs Shelf Reading Annotation` 复扫，扫描声明 26 个、无外部引用 24 个——24 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）；其余 2 个为包内跨文件互引（State 快照被 Host 构造），不计孤儿。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model / Stats 有效行 35–55、Host 有效行 97–124、Test 有效行 137–148。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`EmptyState` / `GoalState` / `AnnoSearchState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书架空态兜底接包 A，阅读目标面板接包 B，批注 / 笔记检索框接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名（`EmptyState` / `SearchField`）与 `core.compute`、`ui.main.search` 既有类型重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 首次未设原因为 Empty，`Retry` 无提示时驳回；包 B 未设目标时 `AddMinutes` / `BookFinished` 驳回不改快照；包 C `DataReady(emptyList())` 落 Empty，检索在空源上得零命中、不抛异常。全程不留空白态。
2. 越界与非法输入：包 B 分钟数双向钳 [1,600]、本数双向钳 [0,100]，负分钟计非法不进快照；包 A `Fail(null)` 兜底 NO_BOOKS 计非法；包 C 空白关键词退化为全量回显而非报错。
3. 时序与幂等：包 A 第三次重试起追加升级文案且 escalated 只计一次，第四次重试不重复计；包 B 同一天达成只计一次 achieved，跨日 streak 按昨日是否达标分叉；包 C 排序为稳定排序，同组内保持源数据顺序，重复检索结果一致。
4. 快照回退：三包 `Reset` 均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 A `Clear` 与 `Reset` 语义区分：前者保留 retryCount，后者归零。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 B 的「日」推进由外部 `NewDay` 事件显式驱动，Host 内部不读取系统时间，回放测试可构造任意事件序列。
6. 检索大小写与空白：关键词与被匹配文本两侧都做小写归一；连续空白（含制表符、换行）折叠为单空格后再比较，避免「多打了一个空格」导致漏检。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（ShelfEmptyFill* / ReadingGoal* / AnnotationSearch*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 escalated，包 B 记 achieved / monthDone，包 C 记 normalized / ordered；`clamped` 在包 A / C 恒为 0 是契约对齐留位，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；包 A 的 `actionable()` 是事件封闭集合之外的只读辅助入口，不属于 `ShelfEmptyFillEvent`。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：41 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。

## 7. 交接

- 待壳层接线：`ShelfEmptyFillHost` / `ReadingGoalHost` / `AnnotationSearchHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书架空态兜底域、阅读目标面板域、批注检索域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.compute.ViewportTurnArbiter.TurnVerdict.EmptyState`（嵌套类）、`ui.main.search.SearchField`（枚举，条目 BOOK_TITLE/AUTHOR/CONTENT）与本包同名简单类型，后续若两路口径需要合并，应派给对应域核对全限定名与默认集语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{shelfemptyfill,readinggoal,annotationsearch}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W405 | 新建 12 | 测试 41 条 | 判废 0 | 对照组 0
