# 写码 W342 · 批单三包：bracket2 / gloss2 / mark2

- 单号：W342（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 a2 各包不同域；本单包名 / 类名均带 `2` 后缀，与对照组并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0（main 侧零 import）。
- 纯函数 + 不可变 data class；不持线程、不做 IO、不读文件、无可变全局；三态用包内枚举表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'bracket|paren|gloss|annot|mark|markup'
```

原文输出（同域邻近目录摘记，逐行留痕；`app/build/intermediates/annotation_processor_list*` 为编译产物，不计入源码对照）：

```
core/src/main/java/io/legado/app/core/a2/annotate2
core/src/main/java/io/legado/app/core/a2/bookmark2
core/src/main/java/io/legado/app/core/annotate
core/src/main/java/io/legado/app/core/lexicon/gloss2
core/src/main/java/io/legado/app/core/text/glossary
core/src/main/java/io/legado/app/core/text/glossary/wire
core/src/main/java/io/legado/app/core/text/layout/annotate
core/src/main/java/io/legado/app/core/text/layout/bookmark
core/src/main/java/io/legado/app/core/text/layout/gloss
core/src/main/java/io/legado/app/core/text/layout/mark
core/src/test/java/io/legado/app/core/a2/annotate2
core/src/test/java/io/legado/app/core/a2/bookmark2
core/src/test/java/io/legado/app/core/annotate
core/src/test/java/io/legado/app/core/lexicon/gloss2
core/src/test/java/io/legado/app/core/text/glossary
core/src/test/java/io/legado/app/core/text/glossary/wire
core/src/test/java/io/legado/app/core/text/layout/annotate
core/src/test/java/io/legado/app/core/text/layout/bookmark
core/src/test/java/io/legado/app/core/text/layout/gloss
core/src/test/java/io/legado/app/core/text/layout/mark
app/src/main/assets/textmate/markdown/syntaxes
app/src/main/java/io/legado/app/ui/book/bookmark
app/src/main/java/io/legado/app/ui/map/globe/replay/marker
```

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Bracket|Paren|Gloss|Footnote|Markdown|Markup)' core app
```

原文输出（同域语义命中摘记）：

```
core/src/main/java/io/legado/app/core/a11y/ReadingFocusOrder.kt:342:enum class NoteKind { ANNOTATION, FOOTNOTE }
core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt:358:data class FootnoteMark(
core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt:372:data class FootnoteConfig(
core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt:416:data class FootnotePageLayout(
core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt:430:data class FootnoteSlot(
core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt:461:sealed class FootnoteFlowResult {
core/src/main/java/io/legado/app/core/compute/LayoutPipelineDirector.kt:237:        data class FootnoteBlock(
core/src/main/java/io/legado/app/core/compute/MarginNoteLayout.kt:464:data class FootnoteEntry(
core/src/main/java/io/legado/app/core/compute/MarginNoteLayout.kt:492:    data class Footnoted(
core/src/main/java/io/legado/app/core/lexicon/gloss2/GlossStats.kt:11:data class GlossStats2(
core/src/main/java/io/legado/app/core/link/InlineRefResolver.kt:152:        data class UnclosedBracket(val start: Int, val partial: String, val reason: String) : RefVerdict
core/src/main/java/io/legado/app/core/render/MetalSheenProfile.kt:127:    data class MetalGloss(
core/src/main/java/io/legado/app/core/render/MetalSheenProfile.kt:248:    private data class GlossProfile(
core/src/main/java/io/legado/app/core/text/glossary/GlossaryCache.kt:13:class GlossaryCache(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryCatalog.kt:172:    data class GlossaryBundle(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryEntryLoader.kt:12:data class GlossaryEntry(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryKind.kt:13:enum class GlossaryKind(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryPrewarm.kt:20:    data class Failure(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryPrewarm.kt:23:    data class Result(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryScanner.kt:13:class GlossaryScanner(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossaryScanner.kt:16:    data class GlossaryHit(...)
core/src/main/java/io/legado/app/core/text/glossary/GlossarySource.kt:11:data class GlossarySource(...)
core/src/main/java/io/legado/app/core/text/glossary/wire/GlossaryWiringCheck.kt:19:class GlossaryWiringCheck(...)
core/src/main/java/io/legado/app/core/text/layout/footnote/FootnoteStats.kt:11:data class FootnoteStats(...)
core/src/main/java/io/legado/app/core/text/layout/gloss/GlossBlock.kt:14:data class GlossBlock(...)
core/src/main/java/io/legado/app/core/text/layout/gloss/GlossLevel.kt:18:data class GlossLevel(...)
core/src/main/java/io/legado/app/core/text/layout/gloss/GlossStats.kt:16:data class GlossStats(...)
core/src/test/java/io/legado/app/core/compute/FootnoteFlowTest.kt:16:class FootnoteFlowTest {
core/src/test/java/io/legado/app/core/lexicon/gloss2/Gloss2Test.kt:13:class Gloss2Test {
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text|note)/'
```

原文输出判定：HEAD 内无 `a2/bracket2`、`a2/gloss2`、`a2/mark2` 路径；同域邻近为 `a2/annotate2/`、`a2/bookmark2/`、`a2/notex2/`、`a2/quotex2/`、`a2/punct2/`、`core/lexicon/gloss2/`、`core/text/layout/gloss/`、`core/text/layout/footnote/`、`core/text/layout/mark/`、`core/text/glossary/`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(bracket|gloss|mark)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 命中邻近目录（标注 / 书签 / 词典义项 / 排版级 gloss·footnote·mark）；② 命中邻近类名（脚注流、词条扫描、未闭合括号链接裁决）；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 11 项：
  1. `core/src/main/java/io/legado/app/core/lexicon/gloss2/`（词典义项登记去重：Sense / Rank / GlossStats2；词条域，非正文括注解析）
  2. `core/src/main/java/io/legado/app/core/a2/annotate2/`（标注区间相交：AnnotationSpan / SpanRelation / Style；高亮区间域）
  3. `core/src/main/java/io/legado/app/core/a2/notex2/`（用户笔记锚点：章节标识 + 偏移 + 片段；笔记落点域）
  4. `core/src/main/java/io/legado/app/core/a2/quotex2/`（引语句读硬切：Excerpt / Attach；引文切分域）
  5. `core/src/main/java/io/legado/app/core/a2/punct2/`（标点空白规整：PunctNormalizer；标点清洗域）
  6. `core/src/main/java/io/legado/app/core/text/layout/gloss/`（禁区对照：排版级 GlossBlock / GlossLevel / Cascade）
  7. `core/src/main/java/io/legado/app/core/text/layout/footnote/`（禁区对照：FootnotePlanner / NoteRef / FootArea）
  8. `core/src/main/java/io/legado/app/core/text/layout/mark/`（禁区对照：MarkPlacer / MarkSpan / MarkSplit）
  9. `core/src/main/java/io/legado/app/core/text/glossary/`（禁区对照：词条缓存 / 目录 / 扫描 / 预热）
  10. `core/src/main/java/io/legado/app/core/compute/FootnoteFlow.kt`（禁区对照：脚注流排版与槽位分配）
  11. `core/src/main/java/io/legado/app/core/link/InlineRefResolver.kt`（UnclosedBracket 链接回源裁决对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/bracket2/`

辅助件 `BracketModel.kt`：

- `enum class BracketKind2 { ROUND, SQUARE, CURLY, FULL_ROUND, FULL_SQUARE, BOX, BOOK, ANGLE, DOUBLE_QUOTE, SINGLE_QUOTE, CORNER, WHITE_CORNER }`
- `enum class BracketMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class BracketPair2(val kind, val openIndex, val closeIndex, val depth, val crossesLines)`
- `data class Unclosed2(val kind, val openIndex, val partial)`
- `data class Mismatch2(val index, val expected: BracketKind2?, val actual: Char)`
- `data class BracketReport2(val pairs, val unclosed, val mismatches, val maxDepth, val balance, val mark, val invalid)`

核心件 `BracketPairer.kt`：

- `object BracketPairer`
  - `fun pair(text: String): BracketReport2` —— 栈归位配对：固定字形开 / 闭同类弹出；异类 / 游离闭形落 mismatch；文末残帧入 unclosed；行号差判跨行续接；直引号交替定向记 ASSUMED。
  - `fun openerKind(ch: Char): BracketKind2?` —— 固定开形种类查询。
  - `fun closerKind(ch: Char): BracketKind2?` —— 固定闭形种类查询。

统计画像件 `BracketStats2.kt`：

- `data class BracketStats2(rounds, pairedPairs, unclosedOpeners, mismatchedClosers, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: BracketStats2 }`；`fun snapshot(...)`
- `class BracketStats2Recorder { fun record(report: BracketReport2); fun snapshot(): BracketStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/gloss2/`

辅助件 `GlossModel.kt`：

- `enum class GlossMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class GlossRef2(val id: String, val bodyIndex: Int, val raw: String)`
- `data class GlossEntry2(val id: String, val text: String, val sourceLine: Int?)`
- `data class InlineNote2(val keyword: String, val text: String, val start: Int, val end: Int)`
- `data class GlossReport2(val body, val inlineNotes, val refs, val mark, val invalid)`
- `data class GlossBind2(val matched: Map<String, String>, val danglingRefs, val orphanEntries)`

核心件 `GlossParser.kt`：

- `object GlossParser`
  - `fun parseInline(text: String): GlossReport2` —— 单段正文分流：纯数字括号走引用；注类关键字（译注 / 注 / 按 / 案 / 译 / 笺 / 疏 / 校 / 评 / 补 / 考）走行内括注；其余原样保留；圈码 ①..⑳ 与上标数字归一直方。
  - `fun parseEntryLine(line: String, sourceLine: Int? = null): GlossEntry2?` —— 条目行识别：`[1] 注文` / `1：注文` / `1. 注文` / `1) 注文` / `① 注文`；非条目返 null。
  - `fun bind(refs: List<GlossRef2>, entries: List<GlossEntry2>): GlossBind2` —— 注号回填：配平 map；悬空引用与孤儿条目分别标注，保序去重。

统计画像件 `GlossStats2.kt`：

- `data class GlossStats2(rounds, inlineNoteCount, refCount, entryCount, danglingCount, orphanCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: GlossStats2 }`；`fun snapshot(...)`
- `class GlossStats2Recorder { fun report(report: GlossReport2); fun bind(bind: GlossBind2); fun entry(entry: GlossEntry2?); fun snapshot(): GlossStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/mark2/`

辅助件 `MarkModel.kt`：

- `enum class LineKind2 { PLAIN, HEADING, UL_ITEM, OL_ITEM, QUOTE, ESCAPED }`
- `enum class MarkMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class MarkLine2(val kind, val level, val orderedIndex: Int?, val text, val escaped, val mark)`
- `data class MarkBlock2(val lines, val invalidCount, val mark)`

核心件 `MarkParser2.kt`：

- `object MarkParser2`
  - `fun parseLine(line: String): MarkLine2` —— 先判反斜杠转义，再判标题 / 无序 / 有序 / 引用；标题 `#` 串后须留白或行尾，缺空格判 INVALID；七级以上钳到六级记 CLAMPED；全角 ＃ / ＞ 推定归半角记 ASSUMED。
  - `fun parseBlock(lines: List<String>): MarkBlock2` —— 逐行归类后汇总三态：任一非法即 INVALID，否则按钳制 / 推定 / 正常降级。

统计画像件 `MarkStats2.kt`：

- `data class MarkStats2(rounds, headingCount, ulCount, olCount, quoteCount, escapedCount, invalidCount, assumedCount, clampedCount)`；`companion object { val Empty: MarkStats2 }`；`fun snapshot(...)`
- `class MarkStats2Recorder { fun record(line: MarkLine2); fun snapshot(): MarkStats2 }`

## §45 条测试清单

### bracket2 · `Bracket2Test.kt`（15）

1. `halfWidthRoundPairBalanced` —— 半角圆括号成对配平，深度 1、不跨行、净值 0、PLAIN。
2. `nestedBracketsTrackDepth` —— 多层嵌套内层深度 2，最大深度留痕，净值 0。
3. `fullWidthRoundPairRecognized` —— 全角圆括号成对识别，开闭下标留痕。
4. `cornerAndCurlyQuotesPair` —— 直角引号与全角弯引号各自成对，弯引号 PLAIN。
5. `boxAndBookTitlesPair` —— 方头括号与书名号并列成对，闭下标留痕。
6. `straightDoubleQuoteAlternationAssumed` —— 半角直双引号先开后闭交替定向，ASSUMED。
7. `pairSpanningNewLineContinues` —— 开闭分处两行，跨行续接标记 true。
8. `blankStringIsInvalid` —— 空串判 INVALID，回执各项归零。
9. `whitespaceOnlyIsInvalid` —— 纯空白串按空串口径判 INVALID。
10. `plainTextHasNoBrackets` —— 无括号正文原样通过，PLAIN、深度 0、净值 0。
11. `unclosedOpenerReported` —— 文末未闭合开形入 unclosed，残段回留，净值 1。
12. `strayCloserClamped` —— 栈空游离闭形落 mismatch，CLAMPED，净值 -1。
13. `mismatchedKindLeavesOpenerUnclosed` —— 异类闭形记 mismatch，原开形仍悬留，净值 0。
14. `siblingPairsDepthOne` —— 兄弟并列两对，最大深度仍为 1。
15. `recorderAccumulatesAndEmptySnapshot` —— 累加器跨三份回执分项对账；空基线各项归零。

### gloss2 · `Gloss2Test.kt`（15）

1. `inlineFullWidthNoteExtracted` —— 全角圆括注按「注」摘出，净正文只剩正文。
2. `nonNoteParenKeptInBody` —— 非注类括号内容原样保留在正文。
3. `halfWidthBracketRefExtracted` —— 半角方括注号 [1] 摘出，正文保留其余文字。
4. `circledRefExtracted` —— 圈码注号归一直方，ASSUMED。
5. `superscriptRefExtracted` —— 连续上标数字串归一直方。
6. `entryLineParsed` —— 条目行 `1：参见校本` 解析注号与注文。
7. `bindMatchesRefAndEntry` —— 引用与条目注号回填配平，matched 留文。
8. `danglingRefReported` —— 有引用无注文，列入 danglingRefs。
9. `orphanEntryReported` —— 有条目无引用，列入 orphanEntries。
10. `halfWidthParenthesisNoteRecognized` —— 半角圆括注按「按」摘出。
11. `translationNoteKeywordRecognized` —— 「译注」长关键字优先于「注」命中。
12. `fullWidthSquareRefRecognized` —— 全角方括注号 ［2］ 摘出归一直方。
13. `blankInputInvalid` —— 空串判 INVALID，净正文与清单为空。
14. `plainBodyNoMarkers` —— 无注记平白正文原样通过，PLAIN。
15. `recorderAccumulatesAndEmptySnapshot` —— 回执 / 条目 / 回填分项累计对账；空基线归零。

### mark2 · `Mark2Test.kt`（15）

1. `headingLevelOneRecognized` —— 一级标题识别，剥离 # 后回留正文。
2. `headingLevelThreeRecognized` —— 三级标题等级留痕。
3. `unorderedDashItem` —— 半角短横无序列表项识别。
4. `unorderedOtherMarksRecognized` —— 星号 / 加号 / 圆点无序列表标记均识别。
5. `orderedDotItem` —— 点号有序列表项，序号留痕。
6. `orderedParenItem` —— 括号有序列表项，序号留痕。
7. `quoteLineRecognized` —— 半角大于号引用块识别。
8. `escapedHashIsPlain` —— 反斜杠转义井号按普通文本留形，不判标题。
9. `fullWidthHeadingAssumed` —— 全角＃标题推定归并，ASSUMED。
10. `fullWidthQuoteAssumed` —— 全角＞引用块推定归并。
11. `headingLevelOverSixClamped` —— 七级标题钳到六级，CLAMPED。
12. `headingMissingSpaceIsInvalid` —— 标题标记后缺空格，判残缺 INVALID。
13. `plainLinePassesThrough` —— 无标记普通正文原样通过。
14. `blockAggregatesKindsAndInvalid` —— 混合行逐行归类，任一非法整块 INVALID。
15. `recorderAccumulatesAndEmptySnapshot` —— 各标记种类与三态分项累计对账；空基线归零。

## §四闸末行原文

```
GATE-A forbidden-import: PASS（main 9 + test 3，android./androidx./io.legado.app.ui 命中 0，grep exit=1）
GATE-B pure-compute: PASS（Thread/Runnable/volatile/GlobalScope/File/Reader/全局可变集合 命中 0，grep exit=1）
GATE-C test-spec: PASS（@Test 15+15+15=45；@Ignore 0；assertNotNull 0）
GATE-D untouched-existing: PASS（既有 .kt 零修改；本单仅 6 个新目录 12 个新文件，git 只读 status 核对）
```

## §三态说明

三包各自包内声明四值枚举，不跨包引用：

- `PLAIN`：正常配对 / 正常解析，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。bracket2 中半角直引号靠「先开后闭」交替定向；gloss2 中圈码 / 上标 / 全角括号注号启发式归一直方；mark2 中全角 ＃ / ＞ 按半角等价标记归并。
- `CLAMPED`：越界 / 残缺钳制态。bracket2 中游离 / 异类闭形被跳过以保住其余配对；mark2 中标题等级超过六级钳到六级；gloss2 预留档位供残缺注号截取口径。
- `INVALID`：非法输入态。空串 / 纯空白；mark2 标题标记后缺空格的残缺标记；非法结果不进正式排版与标签。

三态与「种类枚举」（BracketKind2 / LineKind2）正交：种类回答「是什么标记」，三态回答「识别可信度 / 处置方式」，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参字符串 / 不可变 data class、出参只读回执；上层排版引擎只需调用 `BracketPairer` / `GlossParser` / `MarkParser2` 对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `annotate2` / `notex2` / `quotex2` / `punct2` / `lexicon/gloss2` 及禁区内 `text/layout/gloss|footnote|mark`、`text/glossary`、`compute/FootnoteFlow` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文切分、分页、渲染归上层引擎与禁区既有件，本包只做配对判定、注记分流、行级标记分类。
- 三阶（长期维护）：括号字形表、注类关键字表、圈码 / 上标对照表、标记正则均为显式口径，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空串、纯空白、无括号正文、未闭合开形、游离闭形、异类错配、兄弟并列、跨行续接、悬空注号、孤儿条目、非注类括号、残缺条目行、转义标记、全角字形、越界标题等级、缺空格残缺标记、混合块汇总均有显式口径，不留空白态与崩溃路径；下标截取前先做存在性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- bracket2 直引号交替定向未处理英文撇号（apostrophe）语境；gloss2 注类关键字表未含外文注记前缀；mark2 未识别嵌套引用块与缩进层级（块级结构归上层排版层）。

---

域: core/a2/bracket2,core/a2/gloss2,core/a2/mark2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W342 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 11
