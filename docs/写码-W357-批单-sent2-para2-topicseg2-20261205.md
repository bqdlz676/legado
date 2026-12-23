# 写码 W357 · 批单三包：sent2 / para2 / topicseg2

- 单号：W357（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 `text/sentence`、`text/layout/sentbreak`、`text/layout/paraspacing`、`a2/split2`、`a2/indent2`、`a2/ngram2`、`a2/sim2`、`a2/dedupe2`、`a2/normalize2`、`a2/punct2` 邻近实现不同目录、不重叠符号

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体固定值、具体下标或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；main 对既有 a2 包 import 命中为 0。
- main 依赖面：仅 Kotlin 标准库（无任何第三方库导入）；无 IO、无线程、无可变全局；可变状态全部封装在实例 / 累加器内，同序列输入可复现；三态用包内自声明枚举表达，不散字符串。
- 判废 0；与既有同域邻近实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'sent|sentence|para|paragraph|topicseg|segment'
```

开写前原文命中（同域邻近目录；本单新建目录为写后复扫命中，不计对照）：

```
core/src/main/java/io/legado/app/core/text/layout/paraspacing
core/src/main/java/io/legado/app/core/text/layout/sentbreak
core/src/main/java/io/legado/app/core/text/sentence
core/src/test/java/io/legado/app/core/text/layout/paraspacing
core/src/test/java/io/legado/app/core/text/layout/sentbreak
core/src/test/java/io/legado/app/core/text/sentence
app/src/main/java/io/legado/app/ui/book/read/paragraph
app/src/test/java/io/legado/app/ui/book/read/paragraph
app/src/main/assets/reading/parallel
```

开写前不存在 `sent2` / `para2` / `topicseg2` 及任何同域 a2 代码目录；`app/ui/.../paragraph` 属禁令范围，本单未读未碰。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Sentence|Splitter|Paragraph|TopicSeg|Segmenter)' core app
```

开写前邻近命中摘记（无 TopicSeg / Segmenter 命名新类；既有句读 / 段落类均在 `core/text`、`core/compute`、`core/a2` 邻近包内）：

```
core/src/main/java/io/legado/app/core/text/sentence/Sentence.kt:18:data class Sentence(
core/src/main/java/io/legado/app/core/text/layout/sentbreak/Split.kt:23:data class Sentence(
core/src/main/java/io/legado/app/core/a2/ZhSegmenter.kt:63:class ZhSegmenter(
core/src/main/java/io/legado/app/core/a2/dedupe2/Dedupe2Ngram.kt:21:data class D2Paragraph(
core/src/main/java/io/legado/app/core/compute/ParagraphSegmenter.kt:148:data class ParagraphSegment(
core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt:412:enum class ProsoLevel { SENTENCE, READ, PAUSE }
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text)/'
```

原文输出：HEAD 内 `core/a2/` 共 865 个文件路径，按 `a2/(sent|para|topicseg)` 二次过滤无命中（exit=1）；HEAD 内无 `a2/sent2`、`a2/para2`、`a2/topicseg2` 路径。邻近为 `core/text/sentence/`、`core/text/layout/sentbreak/`、`core/text/layout/paraspacing/` 三组既有排版层对照件。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(sent|para|topicseg)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 无新包目录命中（仅既有 text / ui 目录与一条资源目录）；②③ 命中邻近语义（句读切分、句界合并、段落间距缩进、通用切分、缩进判定、n 元 / 相似度 / 去重 / 归一 / 标点归一）；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/text/sentence/SentenceSplitter.kt`（古汉语句读切分、短句合并对照，非句末标点 / 引号收口内核）
  2. `core/src/main/java/io/legado/app/core/text/layout/sentbreak/Split.kt`（句界切分与合并标记对照，非缩写点 / 省略号口径）
  3. `core/src/main/java/io/legado/app/core/text/layout/paraspacing/`（段落间距与缩进布局对照，非段落归一纯算）
  4. `core/src/main/java/io/legado/app/core/a2/split2/Split2Kernel.kt`（通用分片切分对照，非句子边界规划）
  5. `core/src/main/java/io/legado/app/core/a2/indent2/IndentKernel2.kt`（缩进判定对照，非首行 / 悬挂归一口径）
  6. `core/src/main/java/io/legado/app/core/a2/ngram2/NgramModel2.kt`（n 元模型对照，非滑窗主题分段）
  7. `core/src/main/java/io/legado/app/core/a2/sim2/Similarity2.kt`（多算法相似度对照，非段界显著度打分）
  8. `core/src/main/java/io/legado/app/core/a2/dedupe2/Dedupe2Ngram.kt`（去重 ngram 对照，非主题边界识别）
  9. `core/src/main/java/io/legado/app/core/a2/normalize2/Width.kt`（全半角归一对照，非段落结构归一）
  10. `core/src/main/java/io/legado/app/core/a2/punct2/PunctNormalizer.kt`（标点归一对照，非句末标点收口）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/sent2/`

辅助件 `Model.kt`：

- `enum class SentMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Sentence2(val ordinal: Int, val text: String, val start: Int, val endExclusive: Int, val closedByTerminal: Boolean, val absorbedClosingQuote: Boolean)`；`val length: Int`
- `data class SentReport2(val sentences: List<Sentence2>, val mark: SentMark2, val paragraphBreaks: Int, val closingQuoteCount: Int, val ellipsisCount: Int, val abbrevDotCount: Int)`

核心件 `SentenceKernel2.kt`：

- `object SentenceKernel2`
  - `fun split(source: String, maxSentences: Int = Int.MAX_VALUE): SentReport2` —— 句末标点 `。！？!?；;` 收口；收尾引号 / 括号并入本句；`……` / `…` / 连续三点以上整体识别为省略号；两侧邻数字（3.14）或邻字母（Mr.Smith）的缩写点 / 小数点不切；`.` 后随空白 / 文末才按句末点号断；`\n` 强制句界；连续标点成簇吸收不产空句；超 maxSentences 钳制 CLAMPED；源串纯空白 INVALID。

统计画像件 `SentStats2.kt`：

- `data class SentStats2(rounds, sentenceCount, paraBreakCount, closingQuoteCount, ellipsisCount, abbrevDotCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: SentStats2 }`
- `class SentStats2Recorder { fun recordSplit(report: SentReport2); fun snapshot(): SentStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/para2/`

辅助件 `Model.kt`：

- `enum class ParaMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class IndentKind2 { NONE, FIRST_LINE, HANGING, MIXED }`
- `data class ParaLine2(val text: String, val rawStart: Int, val rawEnd: Int, val leadingWhitespace: Int, val softBreak: Boolean)`
- `data class ParaBlock2(val ordinal: Int, val text: String, val lines: List<ParaLine2>, val indent: IndentKind2)`
- `data class ParaReport2(val blocks: List<ParaBlock2>, val mark: ParaMark2, val blankMerged: Int, val softWrapCount: Int)`

核心件 `ParagraphKernel2.kt`：

- `object ParagraphKernel2`
  - `fun normalize(source: String, maxBlocks: Int = Int.MAX_VALUE): ParaReport2` —— 空行切块、连续空行合并为一个分隔（多余空行计入 blankMerged，含段尾收拢空行）；首行缩进 / 悬挂 / 顶格 / 混合缩进判定；同块相邻非空行接续记软换行；CRLF / 孤立 CR 收拢为 LF 口径；混合形态 ASSUMED；超 maxBlocks 钳制 CLAMPED；源串纯空白 INVALID。

统计画像件 `ParaStats2.kt`：

- `data class ParaStats2(rounds, blockCount, lineCount, blankMergedCount, softWrapCount, firstLineCount, hangingCount, mixedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: ParaStats2 }`
- `class ParaStats2Recorder { fun recordNormalize(report: ParaReport2); fun snapshot(): ParaStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/topicseg2/`

辅助件 `Model.kt`：

- `enum class TopicMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class TopicBound2(val afterPara: Int, val score: Double, val accepted: Boolean)`
- `data class TopicSegment2(val ordinal: Int, val startPara: Int, val endPara: Int, val score: Double, val text: String)`
- `data class TopicReport2(val segments: List<TopicSegment2>, val bounds: List<TopicBound2>, val wholeReturned: Boolean, val mark: TopicMark2)`

核心件 `TopicSegmentKernel2.kt`：

- `object TopicSegmentKernel2`
  - `fun segment(paragraphs: List<String>, window: Int = 1, threshold: Double = 0.6, minLen: Int = 1, maxSegments: Int = Int.MAX_VALUE): TopicReport2` —— 字符 bigram 集合 Jaccard 相似度（包内自算）；候选间隙取左右滑窗并集集合，显著度 `score = 1 - sim`；过阈值且左侧段长 ≥ minLen 才接受；末段短于 minLen 并入前段；无显著段界整段返回（n>1 标 ASSUMED，单段平凡返回 PLAIN）；超 maxSegments 钳制 CLAMPED；段落表为空 INVALID。
  - 私有 `bigrams(text: String): Set<String>`、`jaccard(a, b): Double`、`gapScore(paragraphs, i, w): Double`。

统计画像件 `TopicStats2.kt`：

- `data class TopicStats2(rounds, segmentCount, boundCount, acceptedBoundCount, wholeReturnedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: TopicStats2 }`
- `class TopicStats2Recorder { fun recordSegment(report: TopicReport2); fun snapshot(): TopicStats2 }`

## §45 条测试清单

### sent2 · `Sent2Test.kt`（15）

1. `plainTwoChineseSentences` —— 两句中文按 。 切分，偏移 [0,3)、[3,6)，PLAIN。
2. `quoteClosingAbsorbed` —— 句末标点后的收尾引号并入本句，首句 [0,8)，closingQuoteCount 1。
3. `ellipsisTokenNoSplit` —— …… 整体识别为 1 个省略号，串内点号不产断点，PLAIN。
4. `decimalDotNoFalseBreak` —— 3.14 两侧邻数字，点号不切，abbrevDotCount 1。
5. `paragraphBoundaryAssumed` —— 无句号行遇 \n 强制句界，两句均推定收口，ASSUMED，paraBreaks 1。
6. `consecutiveTerminalCluster` —— 连续 ！！！ 成簇吸收同一句，不产空句。
7. `questionExclamationSplit` —— 问号、叹号各自断句，两句 PLAIN。
8. `asciiDotSpaceBreak` —— `.` 后随空白才按句末点号断句，两句偏移具体。
9. `emptySourceInvalid` —— 空串空表 INVALID，段落换行计数 0。
10. `blankSourceInvalid` —— 纯空白串空表 INVALID。
11. `eofNoTerminalAssumed` —— 文末无标点，整句靠 EOF 推定收口，长度 10，ASSUMED。
12. `semicolonSplit` —— 分号 ； 断句，两句偏移 [0,3)、[3,6)。
13. `clampedMaxSentences` —— 四句超 maxSentences=2，保留前两句，CLAMPED。
14. `abbreviationLetterJoinNoBreak` —— Mr.Smith 两侧邻字母，点号不切，abbrevDotCount 1。
15. `snapshotBuckets` —— 快照 4 轮，句数 6、段界 1，assumed 1、clamped 1、invalid 1。

### para2 · `Para2Test.kt`（15）

1. `twoBlocksSeparatedByBlank` —— 两段一空行分隔，两块、blankMerged 0、softWrap 0，PLAIN。
2. `multipleBlankLinesMerged` —— 三个连续空行合并为一个分隔，blankMerged 2。
3. `firstLineIndent` —— 首行 2 空格、次行顶格，FIRST_LINE，软换行 1。
4. `hangingIndent` —— 首行顶格、次行 2 空格，HANGING。
5. `noneIndent` —— 各行顶格 NONE，首行 softBreak false、次行 true。
6. `softWrapCount` —— 一块三行，段内软换行 2，块文本三行连接。
7. `leadingWhitespaceConcrete` —— 行首空白 2 / 1 不一致，MIXED，ASSUMED。
8. `emptySourceInvalid` —— 空串空块 INVALID。
9. `blankSourceInvalid` —— 纯空白串空块 INVALID。
10. `singleBlockNoSeparator` —— 无空行独一段，一块、blankMerged 0、softWrap 0。
11. `mixedIndentAssumed` —— 三行缩进 2 / 0 / 3 不一致，MIXED，ASSUMED。
12. `trailingBlanksMerged` —— 段尾两个空行计入 blankMerged 2，不产空块。
13. `crlfNormalized` —— CRLF 收拢为 LF 口径，两段正常切块。
14. `clampedMaxBlocks` —— 三块超 maxBlocks=2，保留前两块，CLAMPED。
15. `snapshotBuckets` —— 快照 4 轮，块数 5、行数 7，assumed 1、clamped 1、invalid 1。

### topicseg2 · `Topicseg2Test.kt`（15）

1. `twoDisjointTopicsOneBound` —— 无重合主题，段界显著度 1.0 接受，切两段，PLAIN。
2. `identicalParagraphsWholeReturned` —— 两段完全相同，显著度 0.0 无段界，整段返回，ASSUMED。
3. `emptyInputInvalid` —— 空段落表空分段 INVALID。
4. `singleParagraphTrivialPlain` —— 仅一段，整段返回属平凡情形，PLAIN。
5. `belowThresholdWholeReturned` —— 部分重合显著度低于 0.6，不接受段界，整段返回。
6. `minLenRejectsShortBoundary` —— 首段仅 1 段不达 minLen=2 首界被拒；末段短于 minLen 并入前段。
7. `boundsCountAndScoreRange` —— 4 段产出 3 条候选界，打分全部落 [0,1]，afterPara 0..2。
8. `threeParagraphsTwoTopics` —— 前三段同主题、末段异主题，仅末界接受，切两段。
9. `identicalScoreZero` —— 完全相同两段，段界显著度 0.0。
10. `disjointScoreOne` —— 无字符重合两段，段界显著度 1.0。
11. `clampedMaxSegments` —— 五段切五段超 maxSegments=2，保留前两段，CLAMPED。
12. `trailingShortSegmentMerged` —— 末段短于 minLen 并入前段，不留孤立短段。
13. `boundAcceptedFlagsConcrete` —— 同质界 accepted false、无重合界 accepted true，标志具体值。
14. `wholeReturnedTextEqualsJoin` —— 单段文本等于原段落以 \n 连接。
15. `snapshotBuckets` —— 快照 4 轮，段数 5、界数 6、接受界 5、整段返回 1，assumed 1、clamped 1、invalid 1。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（main/test 符号互引闭合，三包互相 import 命中 0，孤儿 0）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各声明一套四值枚举（`SentMark2` / `ParaMark2` / `TopicMark2`，包内自声明，不跨包引用）：

- `PLAIN`：切分 / 归一 / 分段合法，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。sent2 句子在段落边界 / 文末收口但句内无句末标点，按边界推定收口；para2 各行缩进规则不一致只能按混合形态推定留痕；topicseg2 无显著段界整段作为单主题段返回（单段平凡返回除外）。推定口径必须由状态位显式给出，不能拿运算结果反推。
- `CLAMPED`：越界钳制态。sent2 产出句数超安全上限，尾部句子被钳制丢弃；para2 归一块数超上限，尾部块被钳制丢弃；topicseg2 分段数超上限，尾部段被钳制丢弃。
- `INVALID`：非法输入态。sent2 源串为空 / 纯空白；para2 源串为空 / 纯空白；topicseg2 段落表为空。非法回执留痕但不入正式句列、块表与段表统计。

另：sent2 的引号配对深度、para2 的行首空白计数、topicseg2 的滑窗半径与阈值是正交口径，不与三态标记混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯入口，入参不可变、出参只读回执；上层后续接句子预览、段落结构归一、主题章节识别时，只调 `SentenceKernel2.split` / `ParagraphKernel2.normalize` / `TopicSegmentKernel2.segment`，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `text/sentence/SentenceSplitter`、`text/layout/sentbreak/Split`、`text/layout/paraspacing`、`a2/split2`、`a2/indent2`、`a2/ngram2`、`a2/sim2`、`a2/dedupe2`、`a2/normalize2`、`a2/punct2` 无符号重叠；上层可逐包灰度对照句界口径、缩进归一口径、主题边界行为，旧包不删不判废。职责边界：古汉语句读 / 韵律归 `core/compute` 与 `core/text` 既有件，通用分片归 `split2`，相似度多算法对照归 `sim2`，本三包只做纯算句子边界 / 段落结构归一 / 主题分段；正文排版与渲染归上层引擎。
- 三阶（长期维护）：句末标点表、省略号形态、缩写点规则、缩进归类规则、bigram 口径、段界阈值与最短段长均为显式函数 / 常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。后续若引入西文缩写表、悬挂缩进层级、滑窗余弦 / 互信息等新口径，只扩本包私有件，不外溢接口面。
- 三阶（边界兜底完备性）：空串 / 纯空白、单字符段落、连续空行、段尾空行、CRLF / 孤立 CR、连续标点成簇、同质段、无重合段、末段过短、段数 / 句数 / 块数超限均有显式口径，不留空白态与崩溃路径；除零、空集访问在运算前先做合法性收口；未知分支统一收口为 INVALID 回执。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 句列偏移、切块偏移、段界下标由静态推演对照（如 `你好。世界。`→[0,3)、[3,6)；`甲。\n\n乙。`→块 [0,2)、[4,6)；无重合两段→score 1.0），Kotlin 字符串下标、`subList` 区间与 bigram 交并集的逐位一致性未经实跑对照。
- 缩写点判定仅覆盖两侧邻数字 / 邻字母两种形态；西文常见缩写（`e.g.`、`Mr.` 后接空格）按句末点号口径处理，未接真实英文语料校验。
- 主题分段相似度仅用字符 bigram Jaccard；未压测长段落、大段落表下滑窗并集集合的常数与内存；阈值 0.6、最短段长 1 为默认值，未接真实上层流量校验三态分布。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖；缩进判定未接本地化全角空格 / 全角制表符规则校验。

---

域: core/a2/sent2,core/a2/para2,core/a2/topicseg2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W357 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
