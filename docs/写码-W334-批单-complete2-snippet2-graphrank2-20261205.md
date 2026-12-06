# 写码 W334 · 批单三包：complete2 / snippet2 / graphrank2

- 单号：W334（A 线写码代理）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包之间互相 import 命中为 0。
- 纯函数 + 不可变 data class；不持线程、不做 IO、不读文件；三态用枚举表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组。

## §查重记录

### 1) 目录名层

命令：

```
find core app -type d | grep -iE 'complete|snippet|graphrank|suggest|candidate|pinyin|highlight|rank|graph'
```

原文输出：

```
core/src/main/java/io/legado/app/core/a2/complete2        ← 本单新建
core/src/main/java/io/legado/app/core/a2/graphrank2       ← 本单新建
core/src/main/java/io/legado/app/core/a2/highlight2
core/src/main/java/io/legado/app/core/a2/pinyin2
core/src/main/java/io/legado/app/core/a2/rank2
core/src/main/java/io/legado/app/core/a2/snippet2         ← 本单新建
core/src/main/java/io/legado/app/core/search/suggest
core/src/main/java/io/legado/app/core/text/layout/graph
core/src/test/java/io/legado/app/core/a2/complete2
core/src/test/java/io/legado/app/core/a2/graphrank2
core/src/test/java/io/legado/app/core/a2/highlight2
core/src/test/java/io/legado/app/core/a2/pinyin2
core/src/test/java/io/legado/app/core/a2/rank2
core/src/test/java/io/legado/app/core/a2/snippet2
core/src/test/java/io/legado/app/core/search/suggest
core/src/test/java/io/legado/app/core/text/layout/graph
app/src/androidTest/java/io/legado/app/ui/highlight
app/src/main/java/io/legado/app/help/person/graph
app/src/main/java/io/legado/app/ui/book/read/paragraph
app/src/main/java/io/legado/app/ui/highlight
app/src/main/java/io/legado/app/ui/highlight/edit
app/src/test/java/io/legado/app/ui/book/read/paragraph
app/src/test/java/io/legado/app/ui/highlight
app/src/test/java/io/legado/app/ui/highlight/edit
[exit=0]
```

### 2) 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Complete|Snippet|Highlight|GraphRank|PageRank|Candidate|Pinyin)' core app
```

原文输出（同域语义命中摘记，完整输出留档于本单工作轨迹）：

```
core/src/main/java/io/legado/app/core/a2/highlight2/HighlightStats.kt:15:data class HighlightStats(
core/src/main/java/io/legado/app/core/a2/highlight2/Scan.kt:34:    private data class Candidate(
core/src/main/java/io/legado/app/core/a2/highlight2/Term.kt:10:data class HighlightTerm(
core/src/main/java/io/legado/app/core/a2/pinyin2/Convert.kt:20:data class CharPinyin(
core/src/main/java/io/legado/app/core/a2/pinyin2/PinyinStats.kt:18:data class PinyinStats(
core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt:361:data class HighlightSegment(
core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:367:data class SnippetHitRange(
core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:393:data class SnippetHighlight(
core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:410:data class Snippet(
core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt:373:data class CutSnippet(
core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt:393:data class CutHighlight(
core/src/main/java/io/legado/app/core/search/SearchRecallRanker.kt:387:data class DroppedCandidate(
core/src/main/java/io/legado/app/core/lexicon/allusion/AllusionRank.kt:17:    data class Candidate(
core/src/main/java/io/legado/app/core/text/layout/search/Snippet.kt:7:data class SnippetResult(
```

### 3) 符号层（同域近义逐个词搜）

命令：

```
grep -rn --include=*.kt -iE 'fun (score|rank|merge|clip|window|converge)' core/src/main/java/io/legado/app/core | head -40
```

原文输出（摘记）：

```
core/src/main/java/io/legado/app/core/a2/anomaly2/ZScore.kt:39:    fun score(samples: List<Double>, value: Double, threshold: Double): ZScoreResult
core/src/main/java/io/legado/app/core/a2/charset/Score.kt:48:    fun score(bytes: ByteArray): Outcome
core/src/main/java/io/legado/app/core/a2/gesture2/Veto.kt:30:    fun rank(type: GestureType): Int
core/src/main/java/io/legado/app/core/a2/highlight2/Term.kt:84:    fun merge(terms: List<HighlightTerm>): TermMergeReport
core/src/main/java/io/legado/app/core/a2/rank2/Score.kt:46:    fun score(...)
core/src/main/java/io/legado/app/core/a2/recall2/Score.kt:50:    fun score(factors: ScoreFactors): ScoreResult
core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt:87:    fun rank(...)
core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt:253:    private fun mergeRanges(ranges: List<Pair<Int, Int>>)
core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt:283:    private fun mergeIntervals(cluster: List<SnippetHitRange>)
```

### 4) 已入库层 HEAD（不受工作区污染影响）

命令：

```
git ls-tree -r --name-only HEAD | grep -iE 'a2/(complete|snippet|graphrank)'
```

原文输出：

```
[exit=1]
```

HEAD 中无 `a2/complete`、`a2/snippet`、`a2/graphrank` 路径。

### 5) 远支层 origin/green

命令：

```
git ls-tree -r --name-only origin/green | grep -iE 'a2/(complete|snippet|graphrank|suggest|candidate)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- L1 / L2 / L3 均命中同域语义符号（既有 suggest 候选、Snippet 片段、Rank 排行、Highlight 高亮、Pinyin 拼音实现）。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**；包名未使用禁域名名单（card/note/book/search/index/rule/stat/lex/lang/font/zip/sync/terrain/gesture/dict）中的词。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/search/suggest/`（补全候选既有实现）
  2. `core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt`（片段既有实现）
  3. `core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt`（片段裁剪既有实现）
  4. `core/src/main/java/io/legado/app/core/text/layout/search/Snippet.kt`（片段既有实现）
  5. `core/src/main/java/io/legado/app/core/compute/SearchHitRanker.kt`（打分排序既有实现）
  6. `core/src/main/java/io/legado/app/core/search/SearchRecallRanker.kt`（召回排序既有实现）
  7. `core/src/main/java/io/legado/app/core/lexicon/allusion/AllusionRank.kt`（排行既有实现）
  8. `core/src/main/java/io/legado/app/core/a2/highlight2/`（高亮对照包）
  9. `core/src/main/java/io/legado/app/core/a2/pinyin2/`（拼音对照包）
  10. `core/src/main/java/io/legado/app/core/a2/rank2/`（排行对照包）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/complete2/`

辅助件 `Model.kt`：

- `enum class MatchKind2 { FULL_PINYIN, INITIALS, SUBSTRING, SUBSEQUENCE, NONE }`
- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class CompleteEntry(val id: String, val title: String, val pinyin: String, val initials: String)`
- `data class ScoreWeights(val fullPinyin: Double, val initials: Double, val substring: Double, val subsequence: Double)`，`companion object { val DEFAULT: ScoreWeights }`
- `data class CompleteHit(val id: String, val title: String, val score: Double, val lane: MatchKind2, val mark: Mark2)`
- `data class CompleteResult(val hits: List<CompleteHit>, val totalCandidates: Int, val dropped: Int, val invalid: Boolean)`

核心件 `CompleteScorer.kt`：

- `object CompleteScorer { fun rank(query: String, entries: List<CompleteEntry>, limit: Int = 10, weights: ScoreWeights = ScoreWeights.DEFAULT): CompleteResult }`
  - 三路打分：全拼前缀 → 首字母前缀 → 标题 / 全拼子串；子序列兜底车道。
  - 归一标题去重（同分保留先出现者）；分数降序、原始次序稳定并列；按上限截断并计 `dropped`。

统计画像件 `CompleteStats2.kt`：

- `data class CompleteStats2(val rounds: Int, val candidateCount: Int, val matchedCount: Int, val droppedCount: Int, val assumedCount: Int, val clampedCount: Int, val invalidCount: Int, val avgScore: Double)`
  - `companion object { val Empty: CompleteStats2; fun snapshot(rounds, candidateCount, matchedCount, droppedCount, assumedCount, clampedCount, invalidCount, scoreSum: Double): CompleteStats2 }`
- `class CompleteStats2Recorder { fun record(result: CompleteResult); fun snapshot(): CompleteStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/snippet2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class HitRange(val start: Int, val end: Int, val mark: Mark2)`（半开半闭 `[start, end)`）
- `data class SnippetWindow(val origin: Int, val start: Int, val end: Int, val ranges: List<HitRange>)`
- `data class SnippetResult(val windows: List<SnippetWindow>, val dropped: Int, val invalid: Boolean)`

核心件 `SnippetCutter.kt`：

- `object SnippetCutter`
  - `fun windowAround(origin: Int, textLen: Int, radius: Int): IntRange`
  - `fun mergeOverlapping(ranges: List<HitRange>): List<HitRange>`
  - `fun clipToWindow(ranges: List<HitRange>, window: IntRange): List<HitRange>`
  - `fun buildWindows(textLen: Int, hits: List<HitRange>, radius: Int, maxWindows: Int): SnippetResult`
  - `fun windowClamped(origin: Int, textLen: Int, radius: Int): Boolean`

统计画像件 `SnippetStats2.kt`：

- `data class SnippetStats2(val rounds: Int, val hitCount: Int, val windowCount: Int, val clippedCount: Int, val assumedCount: Int, val clampedCount: Int, val invalidCount: Int, val avgWindowLen: Double)`
  - `companion object { val Empty: SnippetStats2; fun snapshot(rounds, hitCount, windowCount, clippedCount, assumedCount, clampedCount, invalidCount, windowLenSum: Int): SnippetStats2 }`
- `class SnippetStats2Recorder { fun record(result: SnippetResult); fun snapshot(): SnippetStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/graphrank2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class GraphNode(val id: String, val weight: Double = 1.0)`
- `data class GraphEdge(val from: String, val to: String, val weight: Double = 1.0)`
- `data class NodeRank(val id: String, val score: Double, val mark: Mark2)`
- `data class RankResult(val ranks: List<NodeRank>, val iterations: Int, val converged: Boolean, val danglingCount: Int, val invalid: Boolean)`

核心件 `GraphRanker.kt`：

- `object GraphRanker { fun rank(nodes: List<GraphNode>, edges: List<GraphEdge>, damping: Double = 0.85, maxIter: Int = 50, tolerance: Double = 1e-6): RankResult }`
  - 加权 PageRank 迭代；入边按出度权重比例传递；悬空节点得分全图均分回补；相邻两轮最大得分差小于容差判收敛。

统计画像件 `GraphRankStats2.kt`：

- `data class GraphRankStats2(val rounds: Int, val nodeCount: Int, val edgeCount: Int, val danglingCount: Int, val convergedCount: Int, val invalidCount: Int, val avgScore: Double, val totalRank: Double)`
  - `companion object { val Empty: GraphRankStats2; fun snapshot(rounds, nodeCount, edgeCount, danglingCount, convergedCount, invalidCount, scoreSum: Double): GraphRankStats2 }`
- `class GraphRankStats2Recorder { fun record(result: RankResult, edgeCount: Int); fun snapshot(): GraphRankStats2 }`

## §11–15 条测试清单（边界 / 非法兜底）

### complete2 · `Complete2Test.kt`（1–10 为正例与常规边界：全拼 / 首字母 / 子串车道、降序、去重、截断留标、子序列推定、空查询、空候选、负上限、大小写、稳定并列、未命中空而合法）

11. `matching is case insensitive` —— 查询 `SAN` 与小写全拼 `sanmao` 统一转小写比较，命中非空，车道 FULL_PINYIN。
12. `equal scores keep original order` —— 同分两条候选按原始次序稳定并列，先出现者居首，分数差为 0。
13. `no match yields empty but valid result` —— 全部未命中时回执为空，`invalid` 为 false。
14. `negative weights clamp to zero` —— 四路负权重钳为 0，命中条目得分 0.0，不抛异常。
15. `blank id entry marked invalid` —— 命中条目 id 为空白时标记 INVALID，不混入正常命中展示。

### snippet2 · `Snippet2Test.kt`（1–10 为正例与常规边界：对称开窗、重叠合并、相邻合并、窗口裁剪、远距分组、有序合并、窗外剔除、头尾钳制、空命中、零半径）

11. `zero radius window holds origin only` —— 半径 0 时窗口只覆盖命中本身 `[10,11)`。
12. `max windows truncation counts dropped groups` —— 三个远距离分组上限 1，保留 1、丢弃 2。
13. `reversed range is discarded` —— 起点大于终点的反转区间不进入任何窗口。
14. `non positive text length is invalid` —— 文本长度非正判非法，窗口为空。
15. `negative start clipped to zero and marked clamped` —— 起点越界为负的区间裁到窗口起点 0，标记 CLAMPED。

### graphrank2 · `GraphRank2Test.kt`（1–10 为正例与常规边界：空图、单节点、互链均分、高入度居首、提前收敛、带权边、悬空留分、全悬空均分、平行边累加、自环计出度）

11. `isolated nodes receive base teleport score` —— 无边两节点各得基础传送分 0.5。
12. `damping out of range clamps and marks clamped` —— 阻尼 1.5 与 -0.2 均钳回合法区间，节点标记 CLAMPED。
13. `iteration cap stops before convergence` —— 链式传递首轮得分差仍大于容差，上限 1 时只跑一轮，`converged` 为 false。
14. `scores sum to about one` —— 归一化口径下全图得分和约等于 1.0（误差 1e-9）。
15. `blank ids dropped and duplicate id kept once` —— 空白标识丢弃，重复标识只保留首次出现，分行数为 1。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明 24 个，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦）
```

## §三态标记说明

三包共用同一套四值枚举 `Mark2`（包内各自声明，不跨包引用）：

- `PLAIN`：正常强匹配 / 正常区间 / 正常打分节点，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。complete2 中子序列按序散落命中；snippet2 中由相邻命中兜底推定的窗口边界；graphrank2 中由悬空均分回补得到的参考分。上层可据此降权展示，不当强结论。
- `CLAMPED`：越界钳制态。complete2 中候选被上限截断或权重 / 限额越界；snippet2 中区间贴文本边界被裁、窗口数超上限；graphrank2 中阻尼系数越界被钳回 `[0,1]`。
- `INVALID`：非法输入态。complete2 中空查询 / 空候选集 / 空 id；snippet2 中文本长度非正 / 区间反转；graphrank2 中空图 / 空节点标识。非法结果不进入正式排序与高亮。

另：complete2 车道枚举 `MatchKind2` 表达命中强度层级（全拼 > 首字母 > 子串 > 子序列 > 未命中），与三态标记正交，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class、出参只读回执；上层（后续补全面板、片段高亮、人物图谱页）只需调用 `rank` / `buildWindows` / `rank` 三个对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `core/search/suggest`、`SearchSnippetBuilder`、`SearchHitRanker` 等既有实现无符号重叠；后续若上层切换到新包，可逐包灰度对照分数与片段口径，旧包不删不判废。
- 三阶（长期维护）：打分权重、窗口半径、阻尼 / 容差 / 迭代上限均为入参，策略调参不改内核；三态枚举把“推定 / 钳制 / 非法”从字符串散点收敛为类型约束，新增车道或边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空查询、空候选、空命中、空图、负权重、负上限、反转区间、越界下标、自环、平行边、重复 id、空白 id 均有显式口径，不留空白态与崩溃路径；除零在快照均分与 PageRank 初值两处均做了归零保护。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- 拼音 / 首字母预算由上层带入 `CompleteEntry`，本包未做汉字转写，转写准确率不在本单范围。

---

域: core/a2/complete2,core/a2/snippet2,core/a2/graphrank2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W334 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
