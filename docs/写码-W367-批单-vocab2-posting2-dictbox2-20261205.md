# 写码-W367-批单-vocab2-posting2-dictbox2-20261205

## §件头结论

单号 W367，批单制一单三包，在 `core/src/main/java/io/legado/app/core/a2/` 下新建三个互不 import 的纯算内核包：`vocab2/`（词表裁剪）、`posting2/`（倒排列表）、`dictbox2/`（词典装载）。每包结构为核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test，三包合计生产件 12、测试件 3，测试 `@Test` 共 45 条（每包 15，正例 / 边界 / 非法各有）。纯 Kotlin 标准库 + JUnit 4，main 内 `import android.` / `androidx.` / `io.legado.app.ui` 命中 0；无 IO（只吃 List / IntArray，不读文件）、无线程、无可变全局；三态 assumed / clamped / invalid 以枚举承载。本单未改既有 `.kt`，未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`；未跑本地编译，未做 git 写，未联网。

## §查重记录

开写前按派单四条命令原文执行，命中同域语义一律加 `2` 后缀并存，判废恒 0、禁删禁跳过。

### 闸 ① 目录名扫描

命令原文：

```
find core app -type d | grep -iE 'vocab|posting|dictbox|invert|dictionary'
```

开写前原文输出（既有同域邻近目录，对照组，均未改动；本单新建的 vocab2 / posting2 / dictbox2 目录为开写后落地，不计入开写前基线）：

```
core/src/main/java/io/legado/app/core/a2/inverted2
core/src/test/java/io/legado/app/core/a2/inverted2
```

### 闸 ② 类名扫描

命令原文：

```
grep -rn --include=*.kt -iE 'class .*(Vocab|Posting|InvertedIndex|DictBox|Lexicon)' core app
```

开写前命中（对照组，均未改动）：

- `core/src/main/java/io/legado/app/core/a2/inverted2/Posting.kt:7` `data class PostingEntry(docId, freq)` —— 倒排表文档条目，String 标识，不做递增 id 差分编码。
- `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconBuild.kt:30` `data class LexiconEntry(`；`:76` `class LexiconIndex private constructor(` —— 词表构建与索引，不做阈值 / 覆盖率裁剪。
- `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconStats.kt:14` `data class LexiconStatsSnapshot(`；`:35` `class LexiconStatsRecorder {` —— 词表画像，口径不同。
- `core/src/main/java/io/legado/app/core/a2/searchidx2/Invert.kt:10` `data class TermPosting(` —— 检索倒排 postings，不做交集 / 并集双指针归并。
- `core/src/main/java/io/legado/app/core/anomaly/AnomalyLexicon.kt:203` `private data class LexiconEntry(` —— 异常词表内部条目。
- `core/src/main/java/io/legado/app/core/dict/VocabReviewScheduler.kt:224` `data class VocabEntry(` —— 生词复习调度条目。
- `core/src/test/java/io/legado/app/core/a2/lexicon2/Lexicon2Test.kt:11` `class Lexicon2Test`。
- `core/src/test/java/io/legado/app/core/anomaly/AnomalyLexiconTest.kt:23` `class AnomalyLexiconTest`。
- `core/src/test/java/io/legado/app/core/dict/VocabReviewSchedulerTest.kt:16` `class VocabReviewSchedulerTest`。

### 闸 ③ HEAD 树扫描

命令原文：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|lexicon|search)/'
```

同域邻近包（对照组，语义为既有倒排 / 词表 / 词典索引，与本三包裁剪、差分、分桶二分口径不同）：

- `core/src/main/java/io/legado/app/core/a2/inverted2/`（Posting.kt / Intersect.kt / InvertedStats.kt）
- `core/src/main/java/io/legado/app/core/a2/searchidx2/`（Invert.kt / Posting.kt / IdxStats.kt）
- `core/src/main/java/io/legado/app/core/a2/lexicon2/`（LexiconBuild.kt / LexiconOrder.kt / LexiconStats.kt）
- `core/src/main/java/io/legado/app/core/a2/lexindex/`（Bucket.kt / Entry.kt / Lookup.kt / LexStats.kt）
- `core/src/main/java/io/legado/app/core/a2/dict2/`（Lookup.kt / Parse.kt / DictStats.kt）
- `core/src/main/java/io/legado/app/core/a2/dictx2/`（Dedup.kt / Merge.kt / DictStats.kt）

### 闸 ④ origin/green 树扫描

命令原文：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(vocab|posting|dictbox)'
```

原文输出：空（grep exit=1，无命中）。

### 对照组台账（23 条，判废 0）

1. `core/src/main/java/io/legado/app/core/a2/inverted2/Posting.kt`
2. `core/src/main/java/io/legado/app/core/a2/inverted2/Intersect.kt`
3. `core/src/main/java/io/legado/app/core/a2/inverted2/InvertedStats.kt`
4. `core/src/main/java/io/legado/app/core/a2/searchidx2/Invert.kt`
5. `core/src/main/java/io/legado/app/core/a2/searchidx2/Posting.kt`
6. `core/src/main/java/io/legado/app/core/a2/searchidx2/IdxStats.kt`
7. `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconBuild.kt`
8. `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconOrder.kt`
9. `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconStats.kt`
10. `core/src/main/java/io/legado/app/core/a2/lexindex/Bucket.kt`
11. `core/src/main/java/io/legado/app/core/a2/lexindex/Entry.kt`
12. `core/src/main/java/io/legado/app/core/a2/lexindex/Lookup.kt`
13. `core/src/main/java/io/legado/app/core/a2/lexindex/LexStats.kt`
14. `core/src/main/java/io/legado/app/core/a2/dict2/Lookup.kt`
15. `core/src/main/java/io/legado/app/core/a2/dict2/Parse.kt`
16. `core/src/main/java/io/legado/app/core/a2/dict2/DictStats.kt`
17. `core/src/main/java/io/legado/app/core/a2/dictx2/Dedup.kt`
18. `core/src/main/java/io/legado/app/core/dict/VocabReviewScheduler.kt`
19. `core/src/main/java/io/legado/app/core/anomaly/AnomalyLexicon.kt`
20. `core/src/test/java/io/legado/app/core/a2/inverted2/Inverted2Test.kt`
21. `core/src/test/java/io/legado/app/core/a2/searchidx2/SearchIdx2Test.kt`
22. `core/src/test/java/io/legado/app/core/a2/lexicon2/Lexicon2Test.kt`
23. `core/src/test/java/io/legado/app/core/dict/VocabReviewSchedulerTest.kt`

## §三包契约

### `core/a2/vocab2/` 词表裁剪内核

- `Model.kt`（辅助件）：`VocabMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；`CutReason2 { THRESHOLD, COVERAGE, LENGTH, INVALID }`；条目 `VocabEntry2(term, freq)`；剔除留痕 `VocabDropped2(term, freq, reason)`；快照 `VocabPruneResult2(kept, dropped, beforeCount, afterCount, beforeTokens, afterTokens, coverageKept, mark)`。
- `VocabScore2.kt`（辅助件）：长词惩罚得分 `penalizedScore(freq, length, exponent) = freq / length^exponent`，非法口径归零；`termLength` 去空白计量；`isValid` 非空白且频次非负。
- `VocabPruner2.kt`（核心件）：`pruneByThreshold` 频次下界截断（含等号）；`pruneByCoverage` 按惩罚得分降序累计到目标覆盖率，目标钳 [0,1]、指数钳 [0,4]；`pruneByMaxLength` 词长硬切；同词重复条目先合并频次（后者累加前者），发生合并标 CLAMPED；空词 / 负频次剔除标 INVALID。
- `Vocab2Stats2.kt`：快照 `Vocab2Stats2(rounds, thresholdOps, coverageOps, lengthOps, droppedCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty }`；记录器 `recordThreshold / recordCoverage / recordLength(mark, drops)`，`snapshot()` 取冻结帧。

### `core/a2/posting2/` 倒排列表内核

- `Model.kt`（辅助件）：`PostingMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；归一表回执 `PostingList2(ids, mark)`；差分回执 `DeltaCode2(first, deltas, mark)`；集合结果 `PostingSet2(ids, empty, mark)`。
- `DeltaCodec2.kt`（辅助件）：`encode` 归一升序去重后取首元素 + 相邻差分；`decode` 首元素累加差分还原；空表 ASSUMED，负 id / 负差分 / 孤立首元素 INVALID，次序 / 重复被规整 CLAMPED。
- `PostingSet2.kt`（核心件）：`normalize` 排序去重；`intersect` 双指针归并求交；`union` 归并去重求并；`compressionRatio = encodedCount / rawCount`，原始计数非牢记 0.0。
- `Posting2Stats2.kt`：快照 `Posting2Stats2(rounds, encodeOps, decodeOps, intersectOps, unionOps, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty }`；记录器 `recordEncode / recordDecode / recordIntersect / recordUnion(mark)`，`snapshot()` 取冻结帧。

### `core/a2/dictbox2/` 词典装载内核

- `Model.kt`（辅助件）：`DictboxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；条目 `DictEntry2(key, value)`；查找回执 `DictLookup2(found, entry, bucket, probeIndex, mark)`；分桶词典 `DictBox2(buckets)`，附 `size()` / `bucketKeys()`；装载快照 `DictBoxBuild2(box, mark, invalidCount, duplicateCount)`。
- `BucketBuilder2.kt`（辅助件）：`bucketKey` 裁空白后取首字；`sortBucket` 键序再值序排序；`normalize` 键值裁首尾空白。
- `DictBoxLookup2.kt`（核心件）：`build` 按首字归桶、桶内排序、重复键后者覆盖；`lookup` 先定位桶，缺桶兜底 ASSUMED，桶内二分查找，命中 PLAIN、未命中返回插入点 ASSUMED；空白键 INVALID。
- `Dictbox2Stats2.kt`：快照 `Dictbox2Stats2(rounds, buildOps, lookupOps, bucketCount, hitCount, missCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty }`；记录器 `recordBuild(mark, buckets)` / `recordLookup(mark, hit)`，`snapshot()` 取冻结帧。

## §45 条测试清单

### vocab2（15 条，`Vocab2Test.kt`）

1. `thresholdKeepsFrequentTerms`（正例）：阈值 2 保留 书5 / 读3，籍1 按 THRESHOLD 剔除，覆盖率 8/9，PLAIN。
2. `thresholdBoundaryKeepsEqual`（正例）：频次恰等于阈值的条目保留（下界含等号）。
3. `coveragePrefixByScore`（正例）：覆盖率 0.75 截断，累计 16/20 达标，长词长词与表字先剔除。
4. `coverageFullTargetKeepsAll`（正例）：目标覆盖率 1.0 时全部条目保留。
5. `longWordPenaltyRanking`（正例）：手工回算 9/3²=1.0，4/2¹=2.0。
6. `maxLengthDropsLongWords`（正例）：长度 2 以内保留，三字词按 LENGTH 剔除。
7. `scoreHelperKnownValues`（正例）：8/2=4.0、4/2²=1.0；负频次 / 零长度 / 负指数均归 0.0。
8. `keptOrderFreqDescTermAsc`（正例）：同频按词形升序，频次降序在前。
9. `emptyInputAssumed`（边界）：空输入 ASSUMED，快照为 Empty 基线，覆盖率 0.0。
10. `negativeThresholdClamped`（边界）：负阈值钳到 0；同词重复合并频次 1+2=3，标 CLAMPED。
11. `coverageOutOfRangeClamped`（边界）：目标 1.5 钳到 1.0，全部保留，CLAMPED。
12. `maxLengthZeroKeepsNothing`（边界）：maxLength 0 时无合法长度条目保留，剔除原因 LENGTH。
13. `exponentZeroNoPenalty`（边界）：指数 0 得分等于频次，长词不因长度被摊薄，按频次优先保留。
14. `blankTermInvalid`（非法）：空词条目剔除标 INVALID，其余合法条目保留。
15. `negativeFreqInvalid`（非法）：负频次条目剔除标 INVALID，辅助件合法性判定同步落空。

### posting2（15 条，`Posting2Test.kt`）

1. `encodeKnownDeltas`（正例）：[10,12,15,20] 编码首元素 10，差分 [2,3,5]，PLAIN。
2. `decodeRoundtrip`（正例）：编码 → 解码回环还原递增表与原表一致。
3. `decodeKnownValues`（正例）：首元素 4、差分 [3,1] 还原为 [4,7,8]。
4. `intersectCommon`（正例）：求交 [1,3,5,7] 与 [3,5,9] 得 [3,5]；记录器分桶对账。
5. `unionMerged`（正例）：求并 [1,3] 与 [3,5] 归并去重为 [1,3,5]。
6. `normalizeSortedDistinct`（正例）：[5,1,3,1] 排序去重为 [1,3,5]，CLAMPED。
7. `compressionRatioKnown`（正例）：4/4=1.0，8/4=0.5，原始计数非牢记 0.0。
8. `singleElementRoundtrip`（正例）：单元素表编码首元素即该值、差分空，解码还原。
9. `emptyListAssumed`（边界）：空表编码 / 空差分解码 ASSUMED，快照为 Empty 基线。
10. `duplicatesClamped`（边界）：重复 id 归一去重为单元素，CLAMPED。
11. `unsortedClamped`（边界）：乱序表归一为升序，CLAMPED。
12. `intersectEmptyOther`（边界）：求交任一表为空，结果空集 ASSUMED。
13. `unionAllEmptyAssumed`（边界）：求并两表皆空，结果空集 ASSUMED。
14. `negativeIdInvalid`（非法）：负 id 归一 / 求交均 INVALID，结果不入集。
15. `negativeGapInvalid`（非法）：负差分不可还原 INVALID；孤立首元素（差分空、首元素非 0）INVALID。

### dictbox2（15 条，`Dictbox2Test.kt`）

1. `buildBucketsByFirstChar`（正例）：三个不同首字条目装入三个桶，全表条目数 3。
2. `bucketInSortedOrder`（正例）：同首字桶内按键升序，书写 先于 书香。
3. `lookupHitFound`（正例）：命中首字条目标 PLAIN，落点下标 0，值落位。
4. `lookupHitSecondEntry`（正例）：桶内第二条命中，二分落点下标 1。
5. `lookupMissingKeyInBucketAssumed`（正例）：桶内未命中，落点为插入点 1，ASSUMED 兜底。
6. `missingBucketAssumed`（正例）：缺桶兜底 ASSUMED，桶首字留痕，落点 -1。
7. `duplicateKeyLastWins`（正例）：重复键后者覆盖前者，CLAMPED，重复计数 1。
8. `binarySearchOrder`（正例）：三键桶内二分，中间键落点下标 1。
9. `emptyBoxAssumed`（边界）：空表查找兜底 ASSUMED，桶首字 null；快照为 Empty 基线。
10. `singleEntryBucket`（边界）：单条桶命中；同桶另一键未命中，插入点 1。
11. `exactMatchCaseSensitive`（边界）：简繁不同字视为缺桶，精确匹配不串桶。
12. `whitespaceNormalizedClamped`（边界）：键名首尾空白被裁后装载成功，CLAMPED，规整后可命中。
13. `blankEntrySkipped`（非法）：空白键条目剔除，计非法 1，INVALID，桶内无条目。
14. `blankLookupInvalid`（非法）：查找空白键 INVALID，不入桶查找。
15. `recorderBuckets`（非法 / 对账）：记录器三态分桶与命中 / 未命中计数对账。

## §四闸末行原文

- `kotlin-syntax-lint.py`（15 件）：`KOTLIN-LINT: PASS（15 个文件）`，lint_rc=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3231 个 .kt 无平台/androidx 与 ui 反向依赖`，purity_rc=0。
- `check-orphan-entries.py`（默认根）：`ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）`，orphan_rc=0。
- `check-line-budget.py`（15 件）：`LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）`，budget_rc=0，15 件全部 IN-BAND。

## §三态说明

三包三态口径一致，枚举行保留 PLAIN 作为正常通过态，与 assumed / clamped / invalid 三桶对账：

- **ASSUMED（推定）**：空表 / 空输入留基线空结果，不冒充有效产出；posting2 空表编码解码、dictbox2 空表与缺桶 / 桶内未命中、vocab2 空词表均归此桶。
- **CLAMPED（钳制）**：输入含可规整情形——参数越界钳到合法区间（负阈值、覆盖率越界、指数越界、负词长）、入参未排序 / 重复被归一、同词重复合并频次、键名首尾空白被裁、重复键后者覆盖；回执为规整后结果，原值口径在 KDoc 留痕。
- **INVALID（非法）**：结构不可比对或条目不可识——空词、负频次、负 id、负差分、孤立首元素、空白键；回执附原因枚举 / 落点占位，不丢弃原始条目留痕。

## §二三阶影响

- **二阶：对账可信度分桶**。推定值与钳制值若并入“有效”大桶，缺项补全的词会被当成原件通过复核，噪声词流入索引；三包回执把三态分开计数，上层可按桶抽检，ASSUMED 优先回源、CLAMPED 留痕复核、INVALID 逐条销号。
- **二阶：裁剪口径互相不串账**。vocab2 阈值、覆盖率、长词三条口径各自独立成件，覆盖率排序只消费 `VocabScore2` 的得分，不回写阈值 / 词长结论；后续若调惩罚指数，回归面限在辅助件打分公式，不动核心件截断循环。
- **二阶：差分与集合运算的次序依赖**。posting2 求交双指针、求并归并都假定内部已排序去重；入参次序不保证时核心件先归一到副本，不回写原表。若未来换成并发可变列表，归一副本这层隔离是唯一防线，不能省。
- **三阶：跨包复用边界**。三包互不 import，vocab2 的得分公式、posting2 的差分口径、dictbox2 的分桶二分各自封闭；后续若检索链路要把裁剪词表接到倒排查找，应由第四件编排层组合，不在本三包内互相引用，避免内核间耦合后单测边界崩坏。
- **三阶：规则表可扩展性**。长词惩罚指数、覆盖率目标、词长上限目前为调用方入参；遇到极端分布（西文长词、复合词）只会按口径截断，不会误判有效。扩口径时只动核心件入参校验，二阶回归面限在快照计数。
- **反例自检**：假设本包口径有误——覆盖率截断若按绝对频次而非占比裁剪，小词表会被误清空，故分母取总频次并记覆盖率；dictbox2 若按包含关系而非精确键匹配，简繁 / 子串会串桶，故二分按 `compareTo` 精确相等；posting2 差分若存绝对 id 而非间隔，压缩口径作废，故只存相邻间隔。同词重复条目初版会在保留表与剔除表之间悬空，已改为先合并频次再裁剪，反例用重复词合并测试锁定。

## §未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、方法签名与 45 条断言期望值待 green-next 测试轮验；本地仅过语法配平、纯净度、行数档与孤儿四道静态闸。
- 测试基线：`data_scripts` 测试基线文件本单未改；新增 45 条后基线抬升由调度侧同提交处理。
- 接线另单：本三层尚无 app/main 生产调用方；orphan 默认根不覆盖 `core/a2/vocab2|posting2|dictbox2`，接线后需回扫静态引用。
- 覆盖留白：posting2 解码累加溢出（超大差分越过 Int 上界）路径、dictbox2 同键多值排序路径、vocab2 频次合计为 0 的覆盖率边界本批未设专测；代码路径已落，断言补全留待后续批次。

域: core/a2/vocab2,core/a2/posting2,core/a2/dictbox2
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W367 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 23
