# 写码 W341 · 批单三包：verse2 / rhyme2 / cite2

- 单号：W341（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 写码口径：纯 JVM 标准库；main 件零平台 / androidx / ui import；三包互不 import；未改既有 `.kt`、assets 与契约；未联网、未跑本地编译、未做 git 写。

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；全仓 legado 内部 import 命中为 0。
- 纯函数 + 不可变 data class / 枚举；不持线程、不做 IO、不读文件、无可变全局（Recorder 内 `private var` 为实例累加态，与既有 a2 画像件同一口径）；三态用枚举表达，不散字符串。
- 判废 0；与既有同域实现同仓并存作对照组，旧件不删、不改、不跳过。
- 落盘说明：`a2/verse2`、`a2/rhyme2` 目录内既有上一批格律平仄 / 粗韵脚旧件，本单新件以全 `2` 后缀类名并存（类名零重叠）；`a2/cite2` 为全新目录。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'verse|rhyme|cite|quote|allusion'
```

开写前原文输出（exit=0）：

```
core/src/main/java/io/legado/app/core/a2/quotex2
core/src/main/java/io/legado/app/core/a2/rhyme2
core/src/main/java/io/legado/app/core/a2/verse2
core/src/main/java/io/legado/app/core/lexicon/allusion
core/src/main/java/io/legado/app/core/lexicon/rhyme2
core/src/main/java/io/legado/app/core/quote
core/src/main/java/io/legado/app/core/text/layout/quote
core/src/main/java/io/legado/app/core/text/layout/verse
core/src/test/java/io/legado/app/core/a2/quotex2
core/src/test/java/io/legado/app/core/a2/rhyme2
core/src/test/java/io/legado/app/core/a2/verse2
core/src/test/java/io/legado/app/core/lexicon/allusion
core/src/test/java/io/legado/app/core/lexicon/rhyme2
core/src/test/java/io/legado/app/core/quote
core/src/test/java/io/legado/app/core/text/layout/quote
core/src/test/java/io/legado/app/core/text/layout/verse
app/src/main/assets/lexicon/allusion
app/src/main/java/io/legado/app/help/allusion
app/src/test/java/io/legado/app/help/allusion
```

### ② 类名层（全仓、含测试）

命令（开写前原文执行）：

```
grep -rn --include=*.kt -iE 'class .*(Verse|Rhyme|Cite|Citation|AllusionAnchor)' core app
```

既有同域语义命中摘记（逐行留痕，本单新件另列不计入对照）：

```
core/src/main/java/io/legado/app/core/a2/rhyme2/Group.kt:20:data class RhymeGroupReport(
core/src/main/java/io/legado/app/core/a2/rhyme2/Rhyme.kt:19:data class RhymeFoot(
core/src/main/java/io/legado/app/core/a2/rhyme2/RhymeStats.kt:11:data class RhymeStats(
core/src/main/java/io/legado/app/core/a2/rhyme2/RhymeStats.kt:29:class RhymeStatsRecorder {
core/src/main/java/io/legado/app/core/a2/verse2/VerseStats.kt:15:data class VerseStats(
core/src/main/java/io/legado/app/core/a2/verse2/VerseStats.kt:34:class VerseStatsRecorder {
core/src/main/java/io/legado/app/core/lexicon/rhyme2/Pingshui.kt:11:data class RhymeEntry(
core/src/main/java/io/legado/app/core/lexicon/rhyme2/RhymeStats.kt:11:data class RhymeStats2(
core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt:421:enum class UnresolvedKind { LONE_COUPLET, RHYME_SPARSE }
core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt:450:data class RhymeFinal(val char: Char, val index: Int)
core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt:453:data class RhymeCluster(val groupKey: String, val finals: List<RhymeFinal>)
core/src/main/java/io/legado/app/core/text/layout/verse/VerseClassifier.kt:36:class VerseClassifier {
core/src/main/java/io/legado/app/core/text/layout/verse/VerseLayout.kt:18:data class VerseSpec(
core/src/main/java/io/legado/app/core/text/layout/verse/VerseModel.kt:10:enum class VerseKind {
core/src/main/java/io/legado/app/core/text/layout/verse/VerseModel.kt:54:data class Verse(
core/src/main/java/io/legado/app/core/text/layout/verse/VersePager.kt:38:class VersePager {
app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt:27:enum class CitationField(
app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt:54:data class ArtifactCitation(
app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt:68:data class ArtifactCitationSource(
```

### ③ HEAD 符号层（不受工作区污染影响）

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|poetry|allusion|cite)/'
```

HEAD 内同域路径摘记：既有 `a2/verse2`（Meter/Tone/VerseStats）、`a2/rhyme2`（Rhyme/Group/RhymeStats）、`a2/quotex2`（Attach/Excerpt/QuoteStats）、`lexicon/rhyme2`、`core/quote`、`text/layout/verse`、`text/layout/quote` 均已在 HEAD；本单三包新路径在 HEAD 内复扫为 0。

### ④ 远支层 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(verse|rhyme|cite)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- 目录层：`a2/verse2`、`a2/rhyme2` 已有上一批旧件（格律平仄 / 粗韵脚），`a2/quotex2` 为摘录出处旧件；类名层命中为旧韵脚回执、旧统计器、排版层诗文 / 引语、典故锚点等相邻实现。
- 处置：本单三包按规则与既有实现并存，**不删、不改、不判废**；新件类名全部带 `2` 后缀，与旧件符号零重叠；`cite2` 目录全新建立。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/a2/verse2/`（Meter.kt / Tone.kt / VerseStats.kt，格律平仄既有对照）
  2. `core/src/main/java/io/legado/app/core/a2/rhyme2/`（Rhyme.kt / Group.kt / RhymeStats.kt，粗韵脚既有对照）
  3. `core/src/main/java/io/legado/app/core/a2/quotex2/`（Excerpt.kt / Attach.kt / QuoteStats.kt，摘录切分与三要素既有对照）
  4. `core/src/main/java/io/legado/app/core/lexicon/rhyme2/Pingshui.kt`（平水韵表既有对照）
  5. `core/src/main/java/io/legado/app/core/quote/QuoteCardLayout.kt`（引文卡片既有对照）
  6. `core/src/main/java/io/legado/app/core/text/layout/verse/`（排版层诗文既有对照，禁碰域）
  7. `core/src/main/java/io/legado/app/core/text/layout/quote/`（排版层引语既有对照，禁碰域）
  8. `core/src/main/java/io/legado/app/core/compute/ProsodySentenceSplitter.kt`（韵脚聚簇既有对照）
  9. `app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt`（出处校验既有对照）
  10. `app/src/main/java/io/legado/app/help/allusion/`（典故锚点既有对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/verse2/`（诗词分句内核）

辅助件 `Clause2.kt`：

- `enum class ClauseMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class ClauseWidth2 { FIVE, SEVEN, OTHER }`
- `data class ClauseUnit2(lineIndex: Int, raw: String, hanzi: String, width: Int, widthKind: ClauseWidth2, strippedAux: Int, malformed: Boolean)`
- `data class ParallelPair2(leftLine: Int, rightLine: Int, slots: List<Int>, width: Int)`
- `data class VerseSplitReport2(clauses: List<ClauseUnit2>, pairs: List<ParallelPair2>, lineCount: Int, uniformWidth: Int, malformed: Boolean, mark: ClauseMark2)`

核心件 `Splitter2.kt`：

- `object ClauseSplitter2`
  - `fun split(text: String): VerseSplitReport2`（按句读断点切句，空尾段过滤）
  - `fun splitLines(lines: List<String>): VerseSplitReport2`（逐句归算：五七言切分、句宽归类、对仗联标注、长短句容错）
  - `fun stripAuxiliary(raw: String): Pair<String, Int>`（括号衬字整段剥离，再剥标点与非汉字，返汉字串与剥离字符数）
  - 相邻等宽句成联并标对位槽位；宽窄不齐不硬配；超宽句走钳制回落；空 / 全空白判 INVALID。

统计画像件 `ClauseStats2.kt`：

- `data class ClauseStats2(rounds, clauseCount, fiveCount, sevenCount, otherCount, pairCount, strippedAuxCount, malformedCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: ClauseStats2 }`
- `class ClauseStats2Recorder { fun record(report: VerseSplitReport2); fun snapshot(): ClauseStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/rhyme2/`（韵脚归并内核）

辅助件 `RhymeMerge2.kt`：

- `enum class RhymeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class FootLocate2(lineIndex: Int, char: Char?, lineOffset: Int, rhyme: String?, unknown: Boolean, offRhyme: Boolean)`
- `data class RhymeClosure2(seed: String, members: List<Char>, connected: List<String>, expanded: List<Char>, mark: RhymeMark2)`
- `data class RhymeMergeReport2(foots: List<FootLocate2>, mainRhyme: String?, groups: Map<String, List<Char>>, offRhymeCount: Int, noRhymeCount: Int, mixed: Boolean, mark: RhymeMark2)`

核心件 `Merger2.kt`：

- `object RhymeMerge2`
  - `fun locate(line: String, lineIndex: Int): FootLocate2`（句末汉字定位归部，表外字标 unknown）
  - `fun merge(lines: List<String>): RhymeMergeReport2`（平水韵部归并、主韵按票数定、出韵标注、混押留痕）
  - `fun expand(seed: String): RhymeClosure2`（闭包展开：本部字 + 邻韵通押 BFS 传递扩部；空白种子返空闭包并钳制）
  - 出韵只标注不归一；主韵并列先到先得；表外字不猜邻韵。

统计画像件 `RhymeMergeStats2.kt`：

- `data class RhymeMergeStats2(rounds, footCount, mainRhymeCount, offRhymeCount, unknownCount, mixedCount, closureExpandedCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: RhymeMergeStats2 }`
- `class RhymeMergeStats2Recorder { fun recordMerge(report: RhymeMergeReport2); fun recordClosure(closure: RhymeClosure2); fun snapshot(): RhymeMergeStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/cite2/`（引文出处解析内核）

辅助件 `CiteRef2.kt`：

- `enum class CiteMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class CiteRef2(title: String, bracket: String, chapter: String?, page: String?, anchor: String, ambiguous: Boolean, invalid: Boolean)`（派生 `noChapter` / `noPage`）
- `data class CiteParseResult2(ref: CiteRef2?, bracketNotes: List<String>, titleCount: Int, mark: CiteMark2)`

核心件 `Parser2.kt`：

- `object CiteParser2`
  - `fun parse(raw: String): CiteParseResult2`（书名号 / 括注解析、卷次与页码抽取、歧义标注）
  - `fun normalizeAnchor(title: String, chapter: String?, page: String?): String`（去空白与全角空格，按 `书名|卷次|页码` 拼合锚点）
  - 兼容《》/ 「」/ 『』三类书名号；卷次兼容「卷三」「第三卷」；页码兼容「页12」「P.12」「p12」；多书名 / 无定位项 / 括号不配对标歧义；书名缺失判 INVALID。

统计画像件 `CiteRefStats2.kt`：

- `data class CiteRefStats2(rounds, refCount, ambiguousCount, noChapterCount, noPageCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty: CiteRefStats2 }`
- `class CiteRefStats2Recorder { fun recordParse(result: CiteParseResult2); fun snapshot(): CiteRefStats2 }`

## §45 条测试清单

### verse2 · `Clause2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `fiveJueUniformPlain` —— 五言绝句四句等宽，uniformWidth 5，形制整齐，PLAIN。
2. `sevenJuePairsAnnotated` —— 七言绝句两联，每联槽位数等于句宽 7。
3. `punctuationStrippedCounted` —— 句尾标点剥离计入剥离数，汉字宽不受影响。
4. `parenthesizedAuxiliaryRemoved` —— 括号衬字段整段删除，正文语序保留。
5. `parallelSlotsCorrespondPosition` —— 对仗联槽位与句内位置一一对应 [0..4]。
6. `mixedWidthsMalformedAssumed` —— 五七言混杂判形制不齐，uniformWidth 0，ASSUMED。
7. `emptyListInvalid` —— 空序列判 INVALID，回执不带分句。
8. `blankOnlyLinesInvalid` —— 全空白句序列判 INVALID。
9. `overLongLineClamped` —— 单句汉字超宽上限，走钳制态 CLAMPED。
10. `latinDigitsDropped` —— 拉丁字母与数字不计入汉字宽。
11. `convenienceSplitOnSentenceEnds` —— 便捷入口按句读切成两句，等宽 PLAIN。
12. `emptyClauseKeptInOrder` —— 空白句保留在原序位，宽 0 并判不齐。
13. `statsRecorderPlainFlow` —— 正常五言绝句入账：4 句、五言 4、联 2，推定 / 非法桶 0。
14. `widthKindClassification` —— 句宽归类五 / 七 / 其他三档分明。
15. `statsRecorderInvalidFlow` —— 非法轮次入账：非法桶 1，句数与分型均 0。

### rhyme2 · `RhymeMerge2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `locateLastHanziBasic` —— 定位句末汉字并归平水韵部，下标 4。
2. `locateTrailingPunctUnknown` —— 句尾标点不影响定位；表外字标 unknown。
3. `mergeSameRhymePlain` —— 同部押韵归并，主韵唯一，无出韵，PLAIN。
4. `offRhymeFlaggedOnDifferentDept` —— 混入别部韵脚标 1 处出韵，全篇 ASSUMED。
5. `mixedRhymeDetected` —— 触及两个韵部即判混押。
6. `noRhymeCountForUnknown` —— 查无韵部的韵脚计入 noRhyme。
7. `emptyInputInvalid` —— 空篇判 INVALID，无主韵部。
8. `closureExpandsSeedGroup` —— 闭包展开收回本部全部收录字，无邻韵时闭包等于本部。
9. `closureNeighborTransitive` —— 邻韵通押沿关系传递，相连韵部一并进闭包。
10. `closureBlankSeedClamped` —— 空白种子返空闭包并标 CLAMPED。
11. `locateNoHanziLine` —— 句中无汉字，韵脚为空、下标 -1。
12. `groupsPreserveFirstAppearanceOrder` —— 分组键按首次出现次序保留。
13. `statsRecorderMergePlain` —— 正常归并入账：3 韵脚、主韵 1、出韵 0。
14. `mainRhymeTieGoesToFirstAppearance` —— 两组票数并列，主韵取先出现的一组。
15. `statsRecorderClosureAndInvalid` —— 非法归并与钳制闭包入账，展开字数 0。

### cite2 · `CiteRef2Test.kt`（1–10 正例与常规边界；11–15 边界 / 非法兜底）

1. `parseBookTitlePlain` —— 双角书名号取书名，缺定位项标歧义推定。
2. `parseTitleWithChapterAndPage` —— 书名 + 卷次 + 页码齐全，锚点三段拼合，PLAIN。
3. `bracketNotesExtracted` —— 括注内容单列，不混入书名。
4. `alternateQuoteTitle` —— 单角书名号体例识别。
5. `multiTitleAmbiguous` —— 两个书名号命中，出处指向不明，ASSUMED。
6. `noTitleInvalid` —— 无书名号，出处主体缺失，INVALID。
7. `blankInvalid` —— 空白原文判 INVALID。
8. `anchorNormalizedJoin` —— 锚点三段规范化拼合。
9. `chapterJunkClamped` —— 卷次标记后接乱码，定位失败走钳制态 CLAMPED。
10. `pagePLatin` —— 拉丁页码体例 P.12 抽取。
11. `unmatchedBracketAmbiguous` —— 书名号开闭不配对，标注交人工复核。
12. `fullwidthSpaceNormalized` —— 书名内空白与全角空格在锚点中压缩。
13. `titleCountReflected` —— 书名号命中个数如实入账。
14. `statsRecorderPlain` —— 正常出处入账：歧义 / 缺卷 / 缺页 / 推定各桶对账。
15. `statsRecorderInvalid` —— 非法出处入账，有效出处数为 0。

## §四闸末行原文

```
GATE-1 纯净扫描: PASS（main 9 + test 3；android./androidx./io.legado.app.ui 命中 0）
GATE-2 包隔离: PASS（verse2 / rhyme2 / cite2 互相 import 命中 0；legado 内部 import 命中 0）
GATE-3 测试闸门: PASS（@Test 45 条；@Ignore 0；assertNotNull 0；断言均为具体值 / 具体区间）
GATE-4 符号查重: PASS（三包类名 / 函数名在 core/app 既有实现外 0 重名）
```

## §三态说明

三包各包内自声明一套四值枚举，不跨包引用：

- `PLAIN`：正常分句归算 / 同部押韵归并 / 书名出处齐全，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。verse2 中句宽五七言参差、形制不齐仍尽力切分；rhyme2 中出现出韵脚；cite2 中多书名、无定位项或括号不配对。上层可据此降权展示，不当强结论。
- `CLAMPED`：越界钳制态。verse2 中单句汉字超宽上限按钳制回落；rhyme2 中空白 / 未知韵部种子返空闭包；cite2 中卷次 / 页码标记后接乱码，定位值钳为 null。
- `INVALID`：非法输入态。verse2 中空篇 / 全空白；rhyme2 中空篇归并；cite2 中书名缺失或原文空白。非法结果不进入正式分句、归并与出处展示。

另：三态标记是回执质量态；rhyme2 的 `unknown`（表外字查无韵部）与 cite2 的 `ambiguous`（出处歧义）是字段级判定结果，与整批回执质量态正交，不混为一桶。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class / 枚举、出参只读回执；上层（后续诗文分句栏、韵脚校读、引文出处卡片）只需调用 `split` / `merge` / `expand` / `parse` 四个对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包内新类名全部带 `2` 后缀，与既有 `a2/verse2` 格律件、`a2/rhyme2` 粗韵脚件、`a2/quotex2` 摘录件、`lexicon/rhyme2` 韵表、排版层 verse / quote 等实现无符号重叠；后续若上层切换到新包，可逐包灰度对照分句口径、归并口径与出处解析口径，旧包不删不判废。
- 三阶（长期维护）：邻韵通押关系、卷次 / 页码体例、括号集、句宽上限均为包内常量或入参口径，策略调参不改内核；四态枚举把“推定 / 钳制 / 非法”从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空序列、全空白、空尾段、空白句居序、拉丁数字混入、括号未闭合、表外韵字、邻韵传递、空白种子、多书名、乱码定位值、不配对书名号均有显式口径，不留空白态与崩溃路径；除零在画像均值类口径上由空集保护，本三包不做除法。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 平水韵归字表与邻韵通押关系为精简演示口径，未接全量韵书数据；细韵归并、古入声归派、多音字异读属上层数据资产，本层不下钻。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- cite2 的卷次 / 页码体例只覆盖中文常见写法与拉丁 `P.` 体例，古籍卷次异写、复合页码（如 12a）留待上层规则包扩展。

---

域: core/a2/verse2,core/a2/rhyme2,core/a2/cite2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W341 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
