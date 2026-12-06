# 写码 W338 · 批单三包：split2 / dedupe2 / encoding2

- 单号：W338（A 线写码代理，甲组纯计算）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（枚举 / 数据模型 / 规则辅助）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 13 个 `.kt`：main 10、test 3。
  - `split2/`：`Model2.kt`、`Cut2.kt`、`Split2Kernel.kt`、`Split2Stats2.kt` + `Split2Test.kt`
  - `dedupe2/`（与同包既有 Group / Pick / DedupeStats 并存，新增件互不引用旧件）：`Dedupe2Ngram.kt`、`Dedupe2Detector.kt`、`Dedupe2Stats2.kt` + `Dedupe2KernelTest.kt`
  - `encoding2/`：`Encoding2ByteGram.kt`、`Encoding2Probe.kt`、`Encoding2Stats2.kt` + `Encoding2ProbeTest.kt`
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包之间互相 import 命中为 0。
- 纯函数 + 不可变 data class；不持线程、不做 IO（编码件只吃 `ByteArray`，不碰流）、不读文件、无可变全局；三态用枚举表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（原文）：

```
find core app -type d | grep -iE 'split|dedupe|simhash|encoding|bom|charset'
```

原文输出（写码前快照；本单新建的 split2 / encoding2 目录在写码后才出现，不属对照组）：

```
core/src/main/java/io/legado/app/core/a2/charset
core/src/main/java/io/legado/app/core/a2/dedupe2
core/src/main/java/io/legado/app/core/a2/simhash2
core/src/main/java/io/legado/app/core/charset
core/src/main/java/io/legado/app/core/dedupe
core/src/main/java/io/legado/app/core/text/layout/splitpoint
core/src/test/java/io/legado/app/core/a2/charset
core/src/test/java/io/legado/app/core/a2/dedupe2
core/src/test/java/io/legado/app/core/a2/simhash2
core/src/test/java/io/legado/app/core/charset
core/src/test/java/io/legado/app/core/dedupe
core/src/test/java/io/legado/app/core/text/layout/splitpoint
```

### ② 类名层（全仓、含测试）

命令（原文）：

```
grep -rn --include=*.kt -iE 'class .*(Split|Dedupe|SimHash|Encoding|Bom|Charset)' core app
```

同域语义命中摘记（既有实现；本单新增类名见 §三包契约，均带 `2` / `D2` 前缀不撞名）：

```
core/src/main/java/io/legado/app/core/a2/chapter2/SplitContract.kt:69:data class SplitOutcome(
core/src/main/java/io/legado/app/core/a2/charset/Bom.kt:81:    private data class Mark(val encoding: String, val length: Int)
core/src/main/java/io/legado/app/core/a2/dedupe2/DedupeStats.kt:15:data class DedupeStats(
core/src/main/java/io/legado/app/core/a2/dedupe2/Group.kt:12:data class CandidateBook(
core/src/main/java/io/legado/app/core/a2/dedupe2/Pick.kt:16:data class PickedBook(
core/src/main/java/io/legado/app/core/a2/mesh2/Adj.kt:32:data class DedupedEdges(
core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt:186:    private data class BomHit(
core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt:363:data class CharsetCandidate(
core/src/main/java/io/legado/app/core/dedupe/ContentFingerprint.kt:124:    sealed class DedupeDecision {
core/src/main/java/io/legado/app/core/compute/ChapterSplitContract.kt:99:    data class SplitProbe(
core/src/main/java/io/legado/app/core/importer/ChapterSplitRules.kt:163:        data class Split(
core/src/main/java/io/legado/app/core/text/layout/importer/Charset.kt:9:data class CharsetProbe(
core/src/main/java/io/legado/app/core/text/layout/splitpoint/Split.kt:21:    data class SplitPiece(
core/src/main/java/io/legado/app/core/text/layout/splitpoint/SplitStats.kt:9:class SplitStats {
core/src/main/java/io/legado/app/core/text/sentence/SentenceSplitter.kt:18:class SentenceSplitter(
```

### ③ HEAD 符号层

命令（原文）：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|charset|text)/'
```

原文输出（同域邻近摘记；HEAD 内无 `a2/split2`、`a2/encoding2` 路径，`a2/dedupe2` 既有三件为本单并存对照）：

```
core/src/main/java/io/legado/app/core/a2/chapter2/SplitContract.kt
core/src/main/java/io/legado/app/core/a2/charset/Bom.kt
core/src/main/java/io/legado/app/core/a2/charset/CharsetStats.kt
core/src/main/java/io/legado/app/core/a2/charset/Decide.kt
core/src/main/java/io/legado/app/core/a2/charset/Score.kt
core/src/main/java/io/legado/app/core/a2/dedupe2/DedupeStats.kt
core/src/main/java/io/legado/app/core/a2/dedupe2/Group.kt
core/src/main/java/io/legado/app/core/a2/dedupe2/Pick.kt
core/src/main/java/io/legado/app/core/a2/simhash2/Fingerprint.kt
core/src/main/java/io/legado/app/core/a2/simhash2/SimStats.kt
core/src/main/java/io/legado/app/core/a2/simhash2/Similar.kt
core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt
core/src/main/java/io/legado/app/core/text/layout/importer/Charset.kt
core/src/main/java/io/legado/app/core/text/layout/splitpoint/Split.kt
core/src/main/java/io/legado/app/core/text/layout/splitpoint/SplitStats.kt
core/src/main/java/io/legado/app/core/text/sentence/SentenceSplitter.kt
```

### ④ 远支 origin/green

命令（原文）：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(split|dedupe|encoding)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- ①②③ 均命中邻近语义（既有分章切点、书目去重、simhash 指纹、BOM / 字符集探测实现）。
- 处置：本单三包一律以 `2` 后缀新包 / 新类与既有实现并存，**不删、不改、不判废**。
- 对照组 11 项：
  1. `core/src/main/java/io/legado/app/core/a2/chapter2/SplitContract.kt`（章回切分契约对照）
  2. `core/src/main/java/io/legado/app/core/text/layout/splitpoint/Split.kt`（等分切点 / 章区间对照）
  3. `core/src/main/java/io/legado/app/core/text/layout/splitpoint/SplitStats.kt`（切分统计对照）
  4. `core/src/main/java/io/legado/app/core/compute/ChapterSplitContract.kt`（章切探针对照）
  5. `core/src/main/java/io/legado/app/core/importer/ChapterSplitRules.kt`（导入章切规则对照）
  6. `core/src/main/java/io/legado/app/core/text/sentence/SentenceSplitter.kt`（句子切分对照）
  7. `core/src/main/java/io/legado/app/core/a2/dedupe2/Group.kt`（书目录入分组对照，同包并存）
  8. `core/src/main/java/io/legado/app/core/a2/dedupe2/Pick.kt`（组内择优对照，同包并存）
  9. `core/src/main/java/io/legado/app/core/a2/simhash2/Fingerprint.kt`（64 位指纹对照包）
  10. `core/src/main/java/io/legado/app/core/dedupe/ContentFingerprint.kt`（旧指纹决策对照）
  11. `core/src/main/java/io/legado/app/core/a2/charset/Bom.kt` + `Decide.kt` + `Score.kt`（BOM / 打分决策对照包）；旁证 `core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt`、`core/src/main/java/io/legado/app/core/text/layout/importer/Charset.kt`

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/split2/`

辅助件 `Model2.kt`：

- `enum class CutBasis2 { ASSUMED, CLAMPED, INVALID }`
- `data class Volume2(val index: Int, val title: String, val paragraphs: List<String>, val charCount: Int, val basis: CutBasis2)`
- `data class Split2Outcome(val volumes: List<Volume2>, val rejected: List<String>, val overlapTrimmed: Int, val basis: CutBasis2)`

辅助件 `Cut2.kt`：

- `object Cut2`
  - `fun charCount(paragraph: String): Int` —— trim 后字数，空白段 0 权重
  - `fun lastBoundaryUnder(paragraphs: List<String>, maxChars: Int): Int` —— 最后达标段下标，首段超长返 -1
  - `fun resolveOverlap(prev: List<String>, next: List<String>): Triple<List<String>, List<String>, Int>` —— 相邻卷保首去重叠

核心件 `Split2Kernel.kt`：

- `object Split2Kernel`
  - `const val DEFAULT_MAX_CHARS: Int = 4000`
  - `fun split(paragraphs: List<String>, titleRegex: Regex?, maxChars: Int = DEFAULT_MAX_CHARS): Split2Outcome` —— 标题正则开卷、阈值回退、叠词消解；空输入 / 空正则 / 非正阈值判 INVALID

统计画像件 `Split2Stats2.kt`：

- `data class Split2Stats2(volumeCount, assumedCuts, clampedCuts, invalidSegments, overlapTrimmed, totalChars)`；`companion object { val Empty: Split2Stats2 }`
- `class Split2Stats2Recorder { fun record(outcome: Split2Outcome); fun snapshot(): Split2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/dedupe2/`（新增件，同包旧件 Group / Pick / DedupeStats 不动）

辅助件 `Dedupe2Ngram.kt`：

- `enum class Dedupe2Verdict { ASSUMED, CLAMPED, INVALID }`
- `data class D2Paragraph(val index: Int, val text: String, val verdict: Dedupe2Verdict, val kept: Boolean, val clusterId: Int)`
- `data class D2Cluster(val clusterId: Int, val members: List<Int>, val keptIndex: Int)`
- `object Dedupe2Ngram`
  - `fun normalize(text: String): String` —— trim + 小写 + 滤非字母数字（汉字保留）
  - `fun ngrams(text: String, n: Int): Set<String>` —— 字符 n-gram；短于 n 退整串，空串返空集
  - `fun jaccard(a: Set<String>, b: Set<String>): Double` —— 交集 / 并集，两空集约定 0.0

核心件 `Dedupe2Detector.kt`：

- `data class Dedupe2Outcome(val kept: List<D2Paragraph>, val dropped: List<D2Paragraph>, val clusters: List<D2Cluster>, val threshold: Double, val verdict: Dedupe2Verdict)`
- `object Dedupe2Detector`
  - `const val DEFAULT_THRESHOLD: Double = 0.6`
  - `fun detect(paragraphs: List<String>, threshold: Double = DEFAULT_THRESHOLD, n: Int = 2): Dedupe2Outcome` —— 贪心入簇、阈值越界钳制、簇内保长并列保首；归一后空段判 INVALID

统计画像件 `Dedupe2Stats2.kt`：

- `data class Dedupe2Stats2(paragraphCount, clusterCount, keptCount, droppedCount, invalidCount, assumedCount, clampedCount)`；`companion object { val Empty: Dedupe2Stats2 }`
- `class Dedupe2Stats2Recorder { fun record(outcome: Dedupe2Outcome); fun snapshot(): Dedupe2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/encoding2/`

辅助件 `Encoding2ByteGram.kt`：

- `enum class Encoding2State { ASSUMED, CLAMPED, INVALID }`
- `data class ByteScan(val valid: Boolean, val halfCharCount: Int, val invalidByteCount: Int)`
- `object Encoding2ByteGram`
  - `fun isAscii(b: Byte): Boolean`
  - `fun isTrail(b: Byte): Boolean`
  - `fun scanUtf8(bytes: ByteArray): ByteScan` —— 1/2/3/4 字节严格校验，拒 overlong 与孤立后续字节
  - `fun scanGbk(bytes: ByteArray): ByteScan` —— ASCII 单字节 + lead 0x81..0xFE / trail 0x40..0x7E|0x80..0xFE 双字节

核心件 `Encoding2Probe.kt`：

- `data class Encoding2Result(val encoding: String, val bomLength: Int, val state: Encoding2State, val halfCharCount: Int, val invalidByteCount: Int, val noSample: Boolean)`
- `object Encoding2Probe`
  - `const val UNKNOWN: String = "UNKNOWN"`
  - `fun probe(bytes: ByteArray): Encoding2Result` —— BOM 长前缀优先 → UTF-8 严格校验 → GBK 双字节校验 → 半截字符标 CLAMPED → 两头不成立 INVALID

统计画像件 `Encoding2Stats2.kt`：

- `data class Encoding2Stats2(probeCount, utf8Count, gbkCount, bomCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Encoding2Stats2 }`
- `class Encoding2Stats2Recorder { fun record(result: Encoding2Result); fun snapshot(): Encoding2Stats2 }`

## §45 条测试清单

### split2 · `Split2Test.kt`（15）

1. `splitByTitlesProducesThreeVolumes` —— 两个标题段切三卷，卷标题对齐，整趟 ASSUMED。
2. `orderPreservedAcrossVolumes` —— 跨卷拼接顺序与原文一致，不重排不丢段。
3. `longBodyClampedByLengthThreshold` —— 单卷超限回退段落边界另起，新卷 CLAMPED，字数对账。
4. `resolveOverlapDropsRepeatedHead` —— 辅助件：前卷尾 / 后卷头重复段后卷裁掉，保首。
5. `blankParagraphsGoToRejected` —— 空白段剔进 rejected，不进卷。
6. `statsRecorderCountsAssumedVolumes` —— 两卷推定，快照卷数 / 推定卷数 / 字数 18 对账。
7. `singleParagraphUnderThresholdOneVolume` —— 单段未触阈值独立成卷，ASSUMED。
8. `emptyInputIsInvalid` —— 空输入判 INVALID，各表为空不越界。
9. `maxCharsEqualToLengthNoClamp` —— 累计恰等于阈值不触发钳制，字数 10 对账。
10. `oversizedSingleParagraphKeptWholeClamped` —— 首段超长整段保留不腰斩，CLAMPED，字数 10003。
11. `consecutiveTitlesDoNotCreateEmptyVolume` —— 连续标题各自成卷，不产生空卷。
12. `leadingNonTitleKeepsEmptyTitle` —— 卷首未命中标题留空，首个标题段开后续卷。
13. `nullRegexIsInvalid` —— 正则 null 整趟 INVALID，原文进 rejected。
14. `emptyPatternRegexIsInvalid` —— 空模式正则判 INVALID。
15. `nonPositiveThresholdInvalidAndEmptySnapshot` —— 阈值 <=0 判 INVALID；空记录器快照等于 Empty。

### dedupe2 · `Dedupe2KernelTest.kt`（15）

1. `exactDuplicateSecondDropped` —— 整串相同两段，首段保留次段淘汰，成一簇。
2. `nearDuplicateAboveThresholdMarkedDuplicate` —— 二元组重叠超阈值近重复判重复。
3. `distinctTextsBothKept` —— 无关文本不相交，两段各自保留不成簇。
4. `clusterOfThreeKeepsLongest` —— 三入一簇，最长段保留，其余下标 0、2 淘汰。
5. `normalizationNoiseMergesSameKey` —— 空格 / 标点噪声归一后同键仍判重复。
6. `keptListPreservesOriginalOrder` —— 保留表 / 淘汰表按下标升序。
7. `statsRecorderCountsKeptDroppedInvalid` —— 一对重复加一段空白：保留 1、淘汰 2、非法 1、成簇 1。
8. `similarityExactlyThresholdBoundaryDuplicate` —— 相似度恰等于阈值 1.0，按 ≥ 口径判重复。
9. `singleParagraphKeptNoCluster` —— 单段不成簇直接保留。
10. `unigramModeSplitsOverlap` —— 一元组模式两字差一字，重叠 0.5 仍判重复。
11. `blankParagraphIsInvalidExcluded` —— 归一后空段判 INVALID，不入簇不算保留。
12. `clusterMembersSortedInOutcome` —— 簇内成员下标升序，可回源定位原文。
13. `thresholdAboveOneClamped` —— 阈值 >1 钳到 1.0，整趟 CLAMPED，回执带回钳后阈值。
14. `thresholdBelowZeroClamped` —— 阈值 <0 钳到 0.0，整趟 CLAMPED。
15. `emptyInputInvalidAndEmptyBaseline` —— 空输入 INVALID；空记录器快照等于 Empty。

### encoding2 · `Encoding2ProbeTest.kt`（15）

1. `asciiBytesAssumedUtf8` —— 纯 ASCII 判 UTF-8，无半截无非法字节。
2. `utf8ChineseValid` —— UTF-8 三字节中文序列完整合法。
3. `gbkChineseValid` —— GBK“你好”（C4 E3 BA C3）判 GBK。
4. `utf8BomDetected` —— UTF-8 BOM 三字节头命中，bomLength 3。
5. `utf16LeBomDetected` —— UTF-16LE BOM 两字节头命中，编码 / 长度落账。
6. `emptySampleInvalid` —— 空样本 INVALID，noSample 置位，编码 UNKNOWN。
7. `singleAsciiByte` —— 单字节 ASCII 合法。
8. `utf8HalfTrailClamped` —— UTF-8 三字节只到第二字节，半截 1 个，CLAMPED。
9. `gbkHalfLeadClamped` —— GBK 引导字节落尾，UTF-8 不成立后按 GBK 半截 CLAMPED。
10. `asciiPrefersUtf8` —— ASCII 同时满足两套规则时优先 UTF-8。
11. `standaloneTrailIsInvalid` —— 孤立后续字节 0x80 两头不落地，INVALID + UNKNOWN。
12. `binaryGarbageInvalid` —— FF / 80 垃圾字节两头非法，非法字节计数 4。
13. `bomWinsOverBody` —— BOM 证据优先于正文形态，不被正文推翻。
14. `statsRecorderAccumulatesByEncoding` —— UTF-8 / GBK / BOM 三份落账：UTF-8 2、GBK 1、BOM 1、推定 3。
15. `emptySnapshotBaseline` —— 空记录器快照等于 Empty，不除零不猜编码。

## §四闸末行原文

```
KOTLIN-LINT: PASS（13 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：10 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（声明 22 个，孤儿 0）
LINE-BUDGET: DONE（13 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内声明同一套三态枚举（不跨包引用，包名 / 类名各自带 2 后缀）：

- `ASSUMED`：模型 / 规则推定成立。split2 按标题正则自然开卷；dedupe2 由 n-gram Jaccard 推定重复 / 唯一；encoding2 字节序列完整合法、编码判定站得住。
- `CLAMPED`：越界或截断被钳制。split2 超长按段落边界回退、首段超长整段保留；dedupe2 阈值 / 阶数越界钳到合法区间；encoding2 样本尾部残留半截多字节字符，候选编码仍给出但提示截断风险。
- `INVALID`：非法输入态。split2 空输入 / 空正则 / 非正阈值；dedupe2 归一后为空的段落、空输入；encoding2 空样本、字节两头都不成立。非法结果不进正式分卷 / 入簇 / 解码。

另：`Dedupe2Ngram.ngrams` 的 n 元阶数、`Encoding2ByteGram` 的 lead / trail 区间是规则参数，与三态标记正交，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变表 / 字节数组，出参只读回执；后续目录切分、书目录入去重、导入编码探测只需调用 `Split2Kernel` / `Dedupe2Detector` / `Encoding2Probe` 对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 或 `D2` 前缀，与 `a2/chapter2`、`a2/charset`、`a2/dedupe2` 旧三件、`a2/simhash2`、`core/dedupe`、`core/charset`、`text/layout/splitpoint` 既有实现无符号重叠；dedupe2 新件置于同包但不 import 旧件，后续上层可逐包灰度对照口径，旧包不删不判废。职责边界：章回等分切点归 splitpoint 既有包，本包只做标题正则 + 长度阈值的分卷；书目字段归一归旧 Group/Pick，本包只做段落级 n-gram 去重；字符集库解码归上层，本包只给编码判定回执与半截标记。
- 三阶（长期维护）：标题正则、阈值、n 元阶数、lead/trail 区间均为显式口径，策略调参不改内核；三态枚举把“推定 / 钳制 / 非法”从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、空白段、空正则、非正阈值、首段超长、连续标题、卷首无标题、阈值贴边、阈值越界、阶数越界、空归一、空样本、单字节、半截 UTF-8、半截 GBK、孤立后续字节、二进制垃圾、BOM 与正文冲突均有显式口径，不留空白态与崩溃路径；除零在 Jaccard 并集、平均计数两处均做了保护。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- 分卷内核只在段落边界回退，不在段落腰斩；超长单段整段保留标 CLAMPED，未接段落内二次折行策略。
- 去重为贪心入簇（对已保留代表段比对），未做全局最优聚类；阈值 0.6 与二元组口径未在真实书库语料上校准召回 / 误杀。
- 编码件只覆盖 UTF-8 / GBK / 四种 BOM 与 UTF-16/32 BOM 识别，未做大五码（BIG5）、Shift-JIS 等其它字节编码校验；GBK 扫描为双字节 plausible 校验，不保证覆盖全部生僻字区位。

---

域: core/a2/split2,core/a2/dedupe2,core/a2/encoding2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W338 | 新建 13 | 测试 45 条 | 判废 0 | 对照组 11
