# 写码报告 W-418 · 批单一单三包（书籍摘要 / 阅读速度 / 章节预览）

## 1. 任务与范围

- 分支 `wip/q549-q553-20261129`，仓根 `legado/`。
- 域：`core/host/{booksummary,readingspeed,chapterpreview}`，三包互不 import，各自声明 Model / Host / Stats / Test，不抽公共基类、不建 `host/common`。
- 交付白名单 12 个文件（main 9 + test 3），物理行合计 1509：
  - 包 A `core/src/main/java/io/legado/app/core/host/booksummary/`：`BookSummaryModel.kt`（99）、`BookSummaryHost.kt`（178）、`BookSummaryStats.kt`（38）；测试 `core/src/test/java/io/legado/app/core/host/booksummary/BookSummaryHostTest.kt`（190，16 条 `@Test`）。
  - 包 B `core/src/main/java/io/legado/app/core/host/readingspeed/`：`ReadingSpeedModel.kt`（93）、`ReadingSpeedHost.kt`（194）、`ReadingSpeedStats.kt`（40）；测试 `core/src/test/java/io/legado/app/core/host/readingspeed/ReadingSpeedHostTest.kt`（168，16 条 `@Test`）。
  - 包 C `core/src/main/java/io/legado/app/core/host/chapterpreview/`：`ChapterPreviewModel.kt`（89）、`ChapterPreviewHost.kt`（196）、`ChapterPreviewStats.kt`（37）；测试 `core/src/test/java/io/legado/app/core/host/chapterpreview/ChapterPreviewHostTest.kt`（187，18 条 `@Test`）。
- 纯 JVM：仅用 kotlin 标准库与 `org.junit`；未引用 `kotlin.math`；无 `android.*` / `androidx.*` / `java.io` / `java.nio` / 系统时钟调用（三包时间量均由事件携带，Host 内部不读取系统时间）。
- 单文件物理行 ≤196（硬顶 600）；每包 `@Test` ≥11，合计 50 条；无 `@Ignore`、无占位断言、无反射 / 读源码断言。
- 本单未碰工作区其他未提交改动；避让清单内既有子目录（chapterlistpane / readingtimer 等）与 `core/text/layout`、`core/bubble`、`core/chronicle`、`.gitignore`、`app/src/main/assets/*`、`core/render/ForceLayout.kt`、既有 `docs/*` 一律未读未改。

## 2. 三包契约

### 2.1 包 A · 书籍摘要状态机（booksummary）

公开签名：
- `data class SummaryMeta(title: String, author: String, wordCount: Long, status: String)`（Model.kt:27）
- `data class SummaryState(meta: SummaryMeta?, abstractText: String, hasCover: Boolean)`（Model.kt:41）；`companion object { val Empty }`（Model.kt:47）
- `sealed interface BookSummaryEvent`：`Load(meta)` / `SetAbstract(text)` / `SetCover(bool)` / `Clear` / `Reset`（Model.kt:54、57、60、63）
- `enum class BookSummaryMark { PLAIN, REJECTED, TRUNCATED, BLANK, INVALID }`（Model.kt:73）
- `enum class BookSummaryStage { Ready, Degraded, Empty, Failed }`（Model.kt:82）
- `class BookSummaryHost`：`dispatch(event): SummaryState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:31、35、39、43、47）
- `data class BookSummaryStats(eventTotal, rejectedCount, truncatedCount, blankCount, invalidCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、25、34）

判据编号 ↔ 落点 `文件:行`：
- 判据①（简介超 600 字截断并补「…」计 truncated）：Host.kt:113 `text.length > ABSTRACT_MAX_LEN`；Host.kt:114 `take(ABSTRACT_MAX_LEN) + ABSTRACT_ELLIPSIS`；Host.kt:115-116 `truncatedCount+1`、`TRUNCATED`。
- 判据②（简介空白显示空串、不渲染占位符计 blank）：Host.kt:106 `text.isBlank()`；Host.kt:107 `abstractText = ""`；Host.kt:108-109 `blankCount+1`、`BLANK`。
- 判据③（wordCount < 0 回落 0 计 invalid）：Host.kt:71 `raw.wordCount < 0L`；Host.kt:72-74 回落 `0L` 并 `invalidCount+1`。
- 判据④（status 仅允许 连载/完结/未知，其他回落 未知 计 invalid）：Host.kt:77 `raw.status !in VALID_STATUS`；Host.kt:78-81 回落 `DEFAULT_STATUS` 并 `invalidCount+1`。
- 判据⑤（`SetAbstract` / `SetCover` 在 meta 为 null 时被拒计 rejected）：Host.kt:101 `meta == null`（SetAbstract 支路）；Host.kt:127 `meta == null`（SetCover 支路）；两支均 `rejectedCount+1`、`REJECTED`。
- 判据⑥（三态 Ready / Degraded(有 truncated/blank/invalid) / Empty(无 meta) / Failed）：Host.kt:160 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:82 `BookSummaryStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

### 2.2 包 B · 阅读速度状态机（readingspeed）

公开签名：
- `data class SpeedSample(atMs: Long, chars: Int)`（Model.kt:24）
- `data class SpeedState(samples: List<SpeedSample>, windowMs: Long, lastCpm: Int)`（Model.kt:36）；`companion object { val Empty }`（Model.kt:42）
- `sealed interface ReadingSpeedEvent`：`Sample(atMs, chars)` / `SetWindow(ms)` / `Reset` / `ComputeNow(atMs)`（Model.kt:56、59、62、65）
- `enum class ReadingSpeedMark { PLAIN, REJECTED, PRUNED, DROPPED, ZERO_SPAN, TRIMMED }`（Model.kt:69）
- `enum class ReadingSpeedStage { Ready, Degraded, Empty, Failed }`（Model.kt:79）
- `class ReadingSpeedHost`：`dispatch(event): SpeedState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:30、34、38、42、46）
- `data class ReadingSpeedStats(eventTotal, rejectedCount, prunedCount, droppedCount, zeroSpanCount, trimmedCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:15、26、36）

判据编号 ↔ 落点 `文件:行`：
- 判据①（只统计窗口内 nowMs - atMs ≤ windowMs，窗口外剔除计 pruned；默认 60_000）：Host.kt:135 `nowMs - sample.atMs <= windowMs`；Host.kt:131-142 `prune` 累计剔除条数；Model.kt:88 `DEFAULT_WINDOW_MS`。
- 判据②（chars ≤ 0 样本丢弃计 dropped）：Host.kt:80 `chars <= 0`；Host.kt:81-83 `droppedCount+1`、`DROPPED`，不入样本表。
- 判据③（lastCpm = 窗口内总字数 × 60_000 / 实际跨度 ms，跨度 0 取 0 计 zeroSpan）：Host.kt:162 `totalChars`；Host.kt:166 `span <= 0L`；Host.kt:167-169 `lastCpm = 0`、`zeroSpanCount+1`；Host.kt:171 `(totalChars * CPM_FACTOR / span).toInt()`。
- 判据④（时间回退样本被拒计 rejected）：Host.kt:75 `prev != null && atMs < prev`；Host.kt:76-78 `rejectedCount+1`、`REJECTED`。
- 判据⑤（样本超上限 240 条丢最旧计 trimmed）：Host.kt:150 `samples.size > MAX_SAMPLES`；Host.kt:151-153 `removeAt(0)` 并 `trimmedCount+1`；Model.kt:91 `MAX_SAMPLES`。
- 判据⑥（三态 Ready / Degraded(有 pruned/dropped/zeroSpan/trimmed) / Empty(无样本) / Failed）：Host.kt:174 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:79 `ReadingSpeedStage`。负时间戳进 Failed（Host.kt:67-72）；其余失败支路为契约对称预留。

### 2.3 包 C · 章节预览状态机（chapterpreview）

公开签名：
- `data class PreviewEntry(index: Int, title: String, snippet: String)`（Model.kt:26）
- `data class PreviewState(entries: List<PreviewEntry>, currentIndex: Int)`（Model.kt:38）；`companion object { val Empty }`（Model.kt:43）
- `sealed interface ChapterPreviewEvent`：`DataReady(list)` / `Select(index)` / `Next` / `Prev` / `Reset`（Model.kt:53、56、59、61、63）
- `enum class ChapterPreviewMark { PLAIN, REJECTED, NOOP, DEDUPED, FILLED }`（Model.kt:69）
- `enum class ChapterPreviewStage { Ready, Degraded, Empty, Failed }`（Model.kt:78）
- `class ChapterPreviewHost`：`dispatch(event): PreviewState`；可读 `state / stage / reason / lastMark / stats`（Host.kt:29、33、37、41、45）
- `data class ChapterPreviewStats(eventTotal, rejectedCount, dedupedCount, filledCount, noopCount, successCount)`：`snapshot(): Map<String, Int>`；`companion object { val Empty }`（Stats.kt:14、24、33）

判据编号 ↔ 落点 `文件:行`：
- 判据①（entries 按 index 升序稳定排序，重复 index 保留先到者计 deduped）：Host.kt:85 `raw.index in seen`；Host.kt:86-88 重复条目跳过并 `deduped += 1`；Host.kt:92 `kept.sortBy { it.index }`（stdlib 稳定排序）。
- 判据②（`Select` 越界被拒计 rejected）：Host.kt:113 空表驳回；Host.kt:117 `hit == null` 未知序号驳回；Host.kt:114-115 / 118-120 `rejectedCount+1`、`REJECTED`。
- 判据③（`Next` 在末尾不动计 noop，`Prev` 在头部不动计 noop）：Host.kt:134 `pos < 0 || pos == entries.size - 1`；Host.kt:150 `pos <= 0`；两支均 `noopCount+1`、`NOOP`，选中项不变。
- 判据④（title / snippet 空白用「（无标题）」「（无摘要）」兜底填充且不丢条计 filled）：Host.kt:74 `title.isBlank()` → `FALLBACK_TITLE`；Host.kt:78 `snippet.isBlank()` → `FALLBACK_SNIPPET`；Host.kt:81-83 每条至多计一次 `filled += 1`。
- 判据⑤（currentIndex 初始为 `firstOrNull()?.index ?: -1`）：Host.kt:95 `currentIndex = entries.firstOrNull()?.index ?: -1`。
- 判据⑥（三态 Ready / Degraded(有 deduped/filled) / Empty(无 entries) / Failed）：Host.kt:179 `deriveStage`（Failed 优先 → Empty → Degraded → Ready）；Model.kt:78 `ChapterPreviewStage`。本包事件集合内无独立失败入口，Failed 分支为契约对称预留，当前不可达。

## 3. 查重记录（五层）

### 3.1 目录层

命令：
```
find core app -type d | grep -iE 'booksummary|readingspeed|chapterpreview'
```
输出（本单新建 6 个目录）：
```
core/src/main/java/io/legado/app/core/host/booksummary
core/src/main/java/io/legado/app/core/host/chapterpreview
core/src/main/java/io/legado/app/core/host/readingspeed
core/src/test/java/io/legado/app/core/host/booksummary
core/src/test/java/io/legado/app/core/host/chapterpreview
core/src/test/java/io/legado/app/core/host/readingspeed
```
仓内无其他同名目录；`core/host/` 下既有子目录未触碰。

### 3.2 类名层

命令：
```
grep -rnE "(class|data class|enum class|sealed interface|object)\s+(SummaryMeta|SummaryState|BookSummaryEvent|BookSummaryMark|BookSummaryStage|BookSummaryHost|BookSummaryStats|SpeedSample|SpeedState|ReadingSpeedEvent|ReadingSpeedMark|ReadingSpeedStage|ReadingSpeedHost|ReadingSpeedStats|PreviewEntry|PreviewState|ChapterPreviewEvent|ChapterPreviewMark|ChapterPreviewStage|ChapterPreviewHost|ChapterPreviewStats)\b" core/src app/src | grep -vE '/host/(booksummary|readingspeed|chapterpreview)/'
```
输出两处简单名撞车（均为既有 `SpeedSample`，与本包字段集合不同）：
- `core/src/main/java/io/legado/app/core/stats/ReadingEtaEstimator.kt:14`：`data class SpeedSample(speed: Double, dayMs: Long)`（包 `core.stats`）。
- `core/src/main/java/io/legado/app/core/text/layout/readtime/Speed.kt:9`：`data class SpeedSample(charPerMinute: Double, sampledAtSeq: Long)`（包 `core.text.layout.readtime`）。
本包 `host.readingspeed.SpeedSample(atMs: Long, chars: Int)` 字段集合与两者均不同；三包互不 import，接线侧须按全限定名区分。

### 3.3 符号层

命令（逐个新公开符号，core/src + app/src，排除本单三包 host 目录）：
```
grep -rnE "\b(SummaryMeta|SummaryState|BookSummaryEvent|BookSummaryMark|BookSummaryStage|BookSummaryHost|BookSummaryStats|SpeedSample|SpeedState|ReadingSpeedEvent|ReadingSpeedMark|ReadingSpeedStage|ReadingSpeedHost|ReadingSpeedStats|PreviewEntry|PreviewState|ChapterPreviewEvent|ChapterPreviewMark|ChapterPreviewStage|ChapterPreviewHost|ChapterPreviewStats)\b" core/src app/src | grep -vE '/host/(booksummary|readingspeed|chapterpreview)/'
```
输出结论：
- `SpeedSample` 外部命中全部归 `core.stats.ReadingEtaEstimator` 与 `core.text.layout.readtime.Speed` 既有状态机（见 §3.2 行号），与本包字段语义无交集。
- 本包其余新符号（Host / Stats / Event / Mark / Stage / State / 数据类等）在三包目录之外零引用，属新层未接线预期（见 §7）。

### 3.4 已入库层（HEAD，host 路径限定）

命令：
```
git ls-tree -r --name-only HEAD | grep -E 'core/host/(booksummary|readingspeed|chapterpreview)'
```
输出：0 行（exit 1）。本单三包 host 路径在 HEAD 基线中不存在。

### 3.5 远支层（origin/green，host 路径限定）

命令：
```
git ls-tree -r --name-only origin/green | grep -E 'core/host/(booksummary|readingspeed|chapterpreview)'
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

3. 孤儿入口清单：
```
python3 data_scripts/check-orphan-entries.py --list
```
末行原文（默认根摸底）：
```
扫描声明 19 个；无外部引用 0 个：
```
补充：以本单三包 main 目录为根、`--globs Book Reading Chapter` 复扫，扫描声明 18 个、无外部引用 18 个——18 个新公开符号暂无生产调用方，属新层未接线预期，待壳层接线单收口（见 §7）。

4. 行数预算：
```
python3 data_scripts/check-line-budget.py <12 个文件>
```
末行原文：
```
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```
12 件全部 IN-BAND：Model 有效行 36–41、Host 有效行 137–157、Stats 有效行 21–23、Test 有效行 146–167。

## 5. 三节自检

### 5.1 二阶三阶影响

- 直接效果：三包各自产出不可变状态快照（`SummaryState` / `SpeedState` / `PreviewState`）与事件封闭集合，Host 是纯函数迁移器；视觉侧只消费快照、把操作翻译成事件，不能就地改状态。
- 谁将来消费：书籍详情 / 摘要页接包 A，阅读页速率指示接包 B，章节预览条接包 C；`Stats.snapshot(): Map<String, Int>` 供后续接线观测打点。
- 二阶后果：三包物理隔离、互不 import，单包改坏不会经引用链把另外两包带红；不可变快照让接线侧无需担心并发改状态。三阶后果：`Mark / Stage / Stats` 三件套在三包同构，后续若出现第四个宿主状态机可照此模板，但按 siblingFree 口径不预先抽公共基类；简单名 `SpeedSample` 与 `core.stats`、`core.text.layout.readtime` 两处既有同名数据类重名，接线单须按全限定名区分，避免裸 import 串包。

### 5.2 反例与边界（逐条写兜底）

1. 空数据 / 无源：包 A 未载入书籍时落 Empty，`SetAbstract` / `SetCover` 一律驳回；包 B 无样本时落 Empty，速率取 0；包 C 空表落 Empty，`Select` / `Next` / `Prev` 全部驳回。全程不留空白态、不抛异常。
2. 越界与非法输入：包 A 负字数回落 0、非法状态回落「未知」；包 B 非正窗口长度被拒，负时间戳进 Failed；包 C 未知序号被拒，重复序号保留先到者。所有非法支路都有明确回落值或驳回计数，不把脏数据带进快照。
3. 时序与幂等：包 B 时间回退样本驳回且不更新基准时间；窗口边界 inclusive（`nowMs - atMs == windowMs` 仍保留）；单样本跨度为 0 时速率取 0 并计 zeroSpan。包 C 同一批 `DataReady` 重复入账会整体替换旧表，选中项回到首条；空转的 `Next` / `Prev` 只累计 noop、不改选中项。
4. 快照回退：三包 `Reset`（包 A 另有 `Clear`）均回到初始快照；累计统计不清零，避免复位后观测打点丢失。包 A `Clear` 与 `Reset` 语义一致（清 meta / 简介 / 封面，留统计），区别仅在 Reset 额外清 reason 标记位，为后续失败支路预留。
5. 时钟边界：本单三包状态迁移不依赖任何墙钟；包 B 的窗口基准取自事件携带的 `atMs` / `ComputeNow(atMs)`，回放测试可构造任意事件序列，Host 内部不读取系统时间。
6. 填充与排序稳定边界：包 C 标题 / 摘要任一空白即兜底，一条记录只计一次 filled；同序号保留先到者，不同序号按 index 升序稳定重排，同 index 内部顺序不参与二次排序。包 A 简介恰好 600 字不截断，601 字才截断并补省略号。

### 5.3 认知成本

- 本单延续既有 HostState / HostAction 口径，每包再加 `Mark`（事件处置标记）、`Stage`（宿主显式状态）、`Stats`（只读累计）三件套；三包枚举各自独立声明，前缀区分（BookSummary* / ReadingSpeed* / ChapterPreview*）。
- 命名澄清：`Stats` 中各包只取自己的统计子集——包 A 记 truncated / blank / invalid / rejected，包 B 记 pruned / dropped / zeroSpan / trimmed / rejected，包 C 记 deduped / filled / noop / rejected；包 A 无裁剪支路、包 B 无去重支路、包 C 无丢弃支路，对应字段不设，不是漏实现。接线读 Stats 时勿误读为「应有非零值」。
- 概念数量可控：每包一个 Host 迁移器、一份 Model 数据契约、一份 Stats，上手只需理解「事件进、快照出」这一条主线；三包均无事件封闭集合之外的只读辅助入口。

## 6. 未验证项

- 编译：未验证，待云端 CI（green-next）。本地未跑 `gradlew` / `gradle` / `javac` / `kotlinc`，未污染工作区与缓存。
- 单测运行：50 条 `@Test` 未在本地执行通过，待云端 CI 跑全量单测后确认；本报告不采信自评，验收代理将独立重算每条判据。
- 壳层接线：三包公开状态机暂无生产调用方，待后续接线单。
- 未执行任何 git 写操作：未 add / commit / push / restore。
- 契约偏差记录：无；派单 Model 字段名、事件名、判据编号均按原文落地。包 B `ComputeNow(atMs)` 为查询事件，不新增样本；包 C `DataReady` 整体替换旧表，与「批量入账」口径一致。

## 7. 交接

- 待壳层接线：`BookSummaryHost` / `ReadingSpeedHost` / `ChapterPreviewHost` 及各自 State / Stats 公开符号暂无外部引用，建议接线单点名为书籍摘要域、阅读速率指示域、章节预览条域；接线单应给 `check-orphan-entries.py` 补 `--roots core/src/main/java/io/legado/app/core/host` 复扫，避免重蹈 `enterSky` 零调用三绿事故。
- 同名类型口径：既有 `core.stats.SpeedSample(speed, dayMs)` 与 `core.text.layout.readtime.SpeedSample(charPerMinute, sampledAtSeq)` 和本包 `host.readingspeed.SpeedSample(atMs, chars)` 重名，后续若两路口径需要合并，应派给对应域核对全限定名与字段语义；本单未改既有件。
- 观察项（非本单缺陷）：`check-orphan-entries.py` 默认根不含 `core/host` 新子目录，新层写码期间孤儿闸对本层天然失明，建议主控在闸配置里补 host 根目录。

## 8. 回执

域: core/host/{booksummary,readingspeed,chapterpreview}
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W418 | 新建 12 | 测试 50 条 | 判废 0 | 对照组 0
