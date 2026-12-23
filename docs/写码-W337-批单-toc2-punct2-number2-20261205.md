# 写码 W337 · 批单三包：toc2 / punct2 / number2

- 单号：W337（甲组纯计算）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`；`core/text/` 仅 grep 读契约，未改
- 包内结构（每包齐）：核心件 + 辅助件（数据模型 / 枚举）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import：main 内跨包 `import io.legado.app.core.a2.*` 命中为 0

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体区间。
- 三包 main 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；无 IO、无线程、无可变全局（累加器私有字段属实例状态，非全局）。
- 纯函数 + 不可变 data class；三态用包内自声明枚举 `Mark2` 表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，未删未改既有 `.kt`。

## §查重记录

### 1) 目录名层

命令：

```
find core app -type d | grep -iE 'toc|catalog|punct|number|numeral|chapter'
```

原文输出（本单新建目录已标注）：

```
core/src/main/java/io/legado/app/core/a2/chapter2
core/src/main/java/io/legado/app/core/a2/chapteridx2
core/src/main/java/io/legado/app/core/a2/number2        ← 本单新建
core/src/main/java/io/legado/app/core/a2/punct2          ← 本单新建
core/src/main/java/io/legado/app/core/a2/toc2            ← 本单新建
core/src/main/java/io/legado/app/core/a2/tocx2
core/src/main/java/io/legado/app/core/book/catalog
core/src/main/java/io/legado/app/core/sky/catalog
core/src/main/java/io/legado/app/core/text/layout/numbering2
core/src/main/java/io/legado/app/core/text/layout/punctpress
core/src/main/java/io/legado/app/core/text/layout/toc
core/src/main/java/io/legado/app/core/topics/catalog
core/src/test/java/io/legado/app/core/a2/chapter2
core/src/test/java/io/legado/app/core/a2/chapteridx2
core/src/test/java/io/legado/app/core/a2/number2         ← 本单新建
core/src/test/java/io/legado/app/core/a2/punct2          ← 本单新建
core/src/test/java/io/legado/app/core/a2/toc2            ← 本单新建
core/src/test/java/io/legado/app/core/a2/tocx2
core/src/test/java/io/legado/app/core/book/catalog
core/src/test/java/io/legado/app/core/sky/catalog
core/src/test/java/io/legado/app/core/text/layout/numbering2
core/src/test/java/io/legado/app/core/text/layout/punctpress
core/src/test/java/io/legado/app/core/text/layout/toc
core/src/test/java/io/legado/app/core/topics/catalog
app/src/main/java/io/legado/app/ui/book/toc
app/src/main/java/io/legado/app/ui/book/toc/rule
app/src/main/java/io/legado/app/ui/widget/number
app/src/test/java/io/legado/app/ui/book/toc
app/src/test/java/io/legado/app/ui/book/toc/rule
[exit=0]
```

### 2) 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Toc|Catalog|Punct|Number|Numeral|ChapterLevel)' core app
```

原文输出（同域语义命中摘记；本单新建类已标注，完整输出留档于本单工作轨迹）：

```
core/src/main/java/io/legado/app/core/a2/number2/Model.kt:19:enum class NumeralCase2
core/src/main/java/io/legado/app/core/a2/number2/Model.kt:45:data class NumberParse2
core/src/main/java/io/legado/app/core/a2/number2/Model.kt:62:data class NumberRange2
core/src/main/java/io/legado/app/core/a2/number2/NumberStats2.kt:20:data class NumberStats2
core/src/main/java/io/legado/app/core/a2/number2/NumberStats2.kt:67:class NumberStats2Recorder
core/src/main/java/io/legado/app/core/a2/punct2/Model.kt:26:data class PunctReport2
core/src/main/java/io/legado/app/core/a2/punct2/PunctStats2.kt:19:data class PunctStats2
core/src/main/java/io/legado/app/core/a2/punct2/PunctStats2.kt:63:class PunctStats2Recorder
core/src/main/java/io/legado/app/core/a2/toc2/Model.kt:50:data class TocLine2
core/src/main/java/io/legado/app/core/a2/toc2/Model.kt:69:data class TocNode2
core/src/main/java/io/legado/app/core/a2/toc2/Model.kt:88:data class TocTree2
core/src/main/java/io/legado/app/core/a2/toc2/TocStats2.kt:22:data class TocStats2
core/src/main/java/io/legado/app/core/a2/toc2/TocStats2.kt:75:class TocStats2Recorder
core/src/main/java/io/legado/app/core/a2/tocx2/TocStats.kt:17:data class TocStats
core/src/main/java/io/legado/app/core/a2/tocx2/TocStats.kt:39:class TocStatsRecorder
core/src/main/java/io/legado/app/core/a2/tocx2/Tree.kt:9:data class TocEntry
core/src/main/java/io/legado/app/core/a2/tocx2/Tree.kt:20:data class TocChapter
core/src/main/java/io/legado/app/core/a2/tocx2/Tree.kt:32:data class TocVolume
core/src/main/java/io/legado/app/core/book/catalog/BookCatalog.kt:17:class BookCatalog
core/src/main/java/io/legado/app/core/book/catalog/BookCatalogStats.kt:10:class BookCatalogStats
core/src/main/java/io/legado/app/core/compute/CatalogTreeContract.kt:42:data class CatalogRow
core/src/main/java/io/legado/app/core/compute/CatalogTreeContract.kt:151:data class CatalogTree
core/src/main/java/io/legado/app/core/compute/ChapterNumbering.kt:24:enum class NumberingScheme
```

### 3) 已入库层 HEAD（不受工作区污染影响）

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text|chapter)/'
```

原文输出（同域既有件摘记）：

```
core/src/main/java/io/legado/app/core/a2/chapter2/ChapterStats.kt
core/src/main/java/io/legado/app/core/a2/chapter2/SplitContract.kt
core/src/main/java/io/legado/app/core/a2/chapter2/Validator.kt
core/src/main/java/io/legado/app/core/a2/tocx2/Drift.kt
core/src/main/java/io/legado/app/core/a2/tocx2/TocStats.kt
core/src/main/java/io/legado/app/core/a2/tocx2/Tree.kt
core/src/main/java/io/legado/app/core/text/layout/numbering2/Assign.kt
core/src/main/java/io/legado/app/core/text/layout/numbering2/Audit.kt
core/src/main/java/io/legado/app/core/text/layout/numbering2/Kind.kt
core/src/main/java/io/legado/app/core/text/layout/numbering2/NumberingStats.kt
core/src/main/java/io/legado/app/core/text/layout/numbering2/Scheme.kt
core/src/main/java/io/legado/app/core/text/layout/punctpress/HangOut.kt
core/src/main/java/io/legado/app/core/text/layout/punctpress/PressRun.kt
core/src/main/java/io/legado/app/core/text/layout/punctpress/PressStats.kt
core/src/main/java/io/legado/app/core/text/layout/punctpress/PressTable.kt
core/src/main/java/io/legado/app/core/text/layout/punctpress/PunctClass.kt
core/src/main/java/io/legado/app/core/text/layout/toc/LeaderDots.kt
core/src/main/java/io/legado/app/core/text/layout/toc/TocEntry.kt
core/src/main/java/io/legado/app/core/text/layout/toc/TocIndent.kt
core/src/main/java/io/legado/app/core/text/layout/toc/TocPager.kt
core/src/main/java/io/legado/app/core/text/layout/toc/TocStats.kt
[exit=0]
```

HEAD 中无 `a2/toc2`、`a2/punct2`、`a2/number2` 路径。

### 4) 远支层 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(toc|punct|number)'
```

原文输出：

```
[exit=1]
```

远支 `origin/green` 无同域路径。

### 查重判定

- L1 / L2 / L3 均命中同域语义符号（既有目录树、章节分章、排版编号、标点挤压、书目目录实现）。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**；类名另起 `TocLine2 / TocNode2 / TocTree2 / PunctReport2 / NumberParse2 / NumberRange2` 等，与既有 `TocEntry / TocChapter / TocVolume / BookCatalog` 无符号重叠。
- 对照组 12 项：
  1. `core/src/main/java/io/legado/app/core/a2/chapter2/`（章节分章对照包）
  2. `core/src/main/java/io/legado/app/core/a2/tocx2/`（目录树对照包）
  3. `core/src/main/java/io/legado/app/core/text/layout/numbering2/`（排版编号对照，别线只读）
  4. `core/src/main/java/io/legado/app/core/text/layout/punctpress/`（标点挤压对照，别线只读）
  5. `core/src/main/java/io/legado/app/core/text/layout/toc/`（目录排版对照，别线只读）
  6. `core/src/main/java/io/legado/app/core/book/catalog/`（书目目录对照）
  7. `core/src/main/java/io/legado/app/core/sky/catalog/`（天幕目录对照）
  8. `core/src/main/java/io/legado/app/core/topics/catalog/`（专题目录对照）
  9. `core/src/main/java/io/legado/app/core/compute/CatalogTreeContract.kt`（目录树契约对照）
  10. `core/src/main/java/io/legado/app/core/compute/ChapterNumbering.kt`（章节编号对照）
  11. `app/src/main/java/io/legado/app/ui/book/toc/`（UI 层，禁碰）
  12. `core/src/main/java/io/legado/app/core/text/layout/qa/PunctCheck.kt`（标点校验对照，别线只读）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/toc2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class HeadingKind2 { VOLUME, CHAPTER, SECTION, FLAT, UNKNOWN }`
- `data class TocLine2(val raw: String, val indent: Int, val number: String?, val title: String, val kind: HeadingKind2, val level: Int, val mark: Mark2)`
- `data class TocNode2(val id: Int, val title: String, val level: Int, val kind: HeadingKind2, val children: MutableList<TocNode2> = mutableListOf())`
- `data class TocTree2(val roots: List<TocNode2>, val depth: Int, val repairedJumps: Int, val assumedCount: Int, val clampedCount: Int, val invalidCount: Int, val invalid: Boolean)`

核心件 `TocHierarchy.kt`：

- `object TocHierarchy`
  - `fun classify(raw: String): HeadingKind2` —— 序号词正则判定卷 / 部 / 章 / 回 / 节 / 集。
  - `fun splitNumber(raw: String): Pair<String?, String>` —— 剥离前导序号与类别字。
  - `fun inferLevel(kind: HeadingKind2, indent: Int): Int` —— 类别锚点层级优先，未知类别退缩进层级。
  - `fun repairJump(previousLevel: Int, currentLevel: Int): Pair<Int, Mark2>` —— 越级钳回前一层 +1。
  - `fun parseLine(raw: String, indent: Int): TocLine2` —— 单行解析为平铺条目。
  - `fun buildTree(lines: List<TocLine2>): TocTree2` —— 栈式挂载，平铺建树，跳变修补留痕。
  - `fun flatten(tree: TocTree2): List<TocLine2>` —— 前序 DFS 树拍平回平铺序列。

统计画像件 `TocStats2.kt`：

- `data class TocStats2(val rounds: Int, val lineCount: Int, val rootCount: Int, val maxDepth: Int, val volumeCount: Int, val chapterCount: Int, val sectionCount: Int, val repairedJumpCount: Int, val assumedCount: Int, val clampedCount: Int, val invalidCount: Int)`
  - `companion object { val Empty: TocStats2; fun snapshot(...): TocStats2 }`
- `class TocStats2Recorder { fun record(tree: TocTree2); fun snapshot(): TocStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/punct2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class PunctReport2(val original: String, val normalized: String, val fullWidthConverted: Int, val collapsedRuns: Int, val leadingIndentStripped: Int, val invisibleRemoved: Int, val whitespaceCompressed: Int, val mark: Mark2, val invalid: Boolean)`

核心件 `PunctNormalizer.kt`：

- `object PunctNormalizer`
  - `fun normalize(text: String): PunctReport2` —— 清不可见 → 剥段首缩进 → 压叠用标点 → 半角归全角 → 压段内空白。
  - `fun cleanInvisible(text: String): Pair<String, Int>`
  - `fun stripLeadingIndent(text: String): Pair<String, Int>`
  - `fun halfToFullPunctuation(ch: Char): Char?`
  - 私有步骤：`convertHalfFull`（夹在数字间的小数点保留）、`collapseRepeated`（点号串压「……」，其余叠用压到两个）、`compressInteriorWhitespace`（换行保留）。

统计画像件 `PunctStats2.kt`：

- `data class PunctStats2(val rounds: Int, val convertedCount: Int, val collapsedRunCount: Int, val strippedIndentCount: Int, val invisibleRemovedCount: Int, val compressedCount: Int, val assumedCount: Int, val clampedCount: Int, val invalidCount: Int)`
  - `companion object { val Empty: PunctStats2; fun snapshot(...): PunctStats2 }`
- `class PunctStats2Recorder { fun record(report: PunctReport2); fun snapshot(): PunctStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/number2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class NumeralCase2 { UPPER, LOWER, TRADITIONAL, DIGIT, UNKNOWN }`
- `data class NumberParse2(val raw: String, val value: Long?, val numeralCase: NumeralCase2, val unit: String?, val mark: Mark2)`
- `data class NumberRange2(val raw: String, val low: Long?, val high: Long?, val mark: Mark2, val invalid: Boolean)`

核心件 `ChineseNumeral.kt`：

- `object ChineseNumeral`
  - `fun parse(text: String): NumberParse2` —— 简繁 / 大小写 / 阿拉伯数字解析，尾部量词剥离。
  - `fun chapterOrdinal(text: String): NumberParse2` —— 章节序号解析；缺「第」字记推定态。
  - `fun parseRange(text: String): NumberRange2` —— 量词区间解析；单值区间上下界相等；反转 / 多分隔符判非法。
  - 私有 `parseChinese`：小单位（十百千）进当前段，万 / 亿级单位并入总数再清零；遇非法字符返 null。

统计画像件 `NumberStats2.kt`：

- `data class NumberStats2(val rounds: Int, val parsedCount: Int, val invalidCount: Int, val upperCount: Int, val lowerCount: Int, val traditionalCount: Int, val digitCount: Int, val rangeCount: Int, val assumedCount: Int, val clampedCount: Int)`
  - `companion object { val Empty: NumberStats2; fun snapshot(...): NumberStats2 }`
- `class NumberStats2Recorder { fun recordParse(parse: NumberParse2); fun recordRange(range: NumberRange2); fun snapshot(): NumberStats2 }`

## §45 条测试清单

### toc2 · `Toc2Test.kt`（15 条）

1. `volumeWithTwoChaptersNestsTwoLevels` —— 一卷两章挂两层，卷为根，两章为子节点，深度 2。
2. `huiIsClassifiedAsChapter` —— 「回」与「章」同归章类，层级 1。
3. `sectionsNestUnderChapter` —— 节挂章下，三层深度，两节并列。
4. `splitNumberStripsOrdinalAndKindWord` —— 序号与类别字剥离，标题正文不残留「章」。
5. `anchorLevelsAreVolumeZeroChapterOneSectionTwo` —— 锚点层级 卷 0 / 章 1 / 节 2。
6. `flattenRestoresPreorderTitles` —— 树拍平前序次序与标题一一对应。
7. `plainLinesStayTopLevel` —— 无序号平铺行全挂顶层，深度 1。
8. `unknownWithoutNumberIsAssumed` —— 无序号词且无序号文本标推定态，序号 null。
9. `levelJumpOverOneIsClampedToPreviousPlusOne` —— 越级 0→2 钳回 1，记一次跳变修补。
10. `negativeIndentClampsToZero` —— 负层级钳到 0，标记 CLAMPED。
11. `emptyTreeIsInvalidWithZeroDepth` —— 空序列空树，invalid=true，深度 0。
12. `unknownKindFallsBackToIndentLevel` —— 未知类别按缩进推定层级。
13. `sameLevelSiblingsStaySideBySide` —— 同层兄弟并列，第二章不挂第一章之下。
14. `recorderAccumulatesAcrossTrees` —— 累加器跨两轮累计，条目 / 章 / 卷分项对账。
15. `blankLineIsInvalidAndCounted` —— 空白行标 INVALID，整批全空回执 invalid。

### punct2 · `Punct2Test.kt`（15 条）

1. `halfWidthPunctuationConvertsToFullWidth` —— 半角逗号 / 叹号归全角，转换个数留痕，标记 ASSUMED。
2. `leadingIndentIsStripped` —— 段首全角缩进剥离，字符数留痕。
3. `invisibleCharsAreRemoved` —— 零宽符与 BOM 清除，个数留痕。
4. `repeatedExclamationIsCappedToTwo` —— 叠用叹号压到两个，记一次压缩段，标记 CLAMPED。
5. `dotRunBecomesEllipsis` —— 三点省略号压为中文省略号。
6. `interiorWhitespaceIsCompressed` —— 段内连续空白压成一个，被去掉字符数留痕。
7. `plainTextIsUnchanged` —— 无需规整正文原样，标记 PLAIN。
8. `decimalPointBetweenDigitsIsKept` —— 数字间小数点保留，不误转句号。
9. `halfWidthParenthesesConvert` —— 半角圆括号成对归全角。
10. `mixedTabAndSpaceIndentStripped` —— Tab 与空格混排段首缩进一并剥离。
11. `newlinePreservedWhileInteriorSpacesCompressed` —— 段落换行保留，行内叠空白压缩。
12. `canonicalEllipsisLeftAlone` —— 已规范双省略号不再重复压缩。
13. `recorderAccumulatesAcrossReports` —— 累加器跨两段累计，转换 / 压缩 / 推定 / 钳制分项对账。
14. `blankStringIsInvalid` —— 空串判非法，回执归一为空文本。
15. `whitespaceOnlyIsInvalid` —— 纯空白串按空串口径判非法。

### number2 · `Number2Test.kt`（15 条）

1. `lowerChineseTwentyFive` —— 「二十五」解析 25，体例 LOWER。
2. `bareTenIsTen` —— 单「十」按 10 计，不缺省为 1。
3. `oneHundredEight` —— 「一百零八」解析 108。
4. `arabicDigitsParseAsLong` —— 阿拉伯数字串解析 Long，体例 DIGIT。
5. `upperDigitSan` —— 大写「叁」解析 3，体例 UPPER。
6. `trailingUnitIsSplit` —— 尾部量词剥离留痕，数值不受量词影响。
7. `chapterOrdinalWithPrefix` —— 带「第」章节序号解析 PLAIN。
8. `chapterOrdinalWithoutPrefixIsAssumed` —— 缺「第」章节序号记推定态。
9. `chineseRangeLowHigh` —— 中文区间「三到五」上下界落位。
10. `digitRangeLowHigh` —— 阿拉伯区间「1-10」解析 1..10。
11. `singleValueRangeIsPointInterval` —— 单值区间上下界相等。
12. `wanScaleNumber` —— 万级「一万二千」解析 12000。
13. `traditionalWanScale` —— 繁体万「壹萬」解析 10000，体例 TRADITIONAL。
14. `reversedRangeIsClampedAndInvalid` —— 区间下界大于上界，CLAMPED 且 invalid。
15. `garbageAndEmptyAreInvalid` —— 纯符号 / 空串 / 多分隔符判非法；累加器单值与区间支路对账。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件）
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   ← toc2 main
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   ← punct2 main
✓ core 纯净：3 个 .kt 无平台/androidx 与 ui 反向依赖   ← number2 main
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖   ← toc2 test
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖   ← punct2 test
✓ core 纯净：1 个 .kt 无平台/androidx 与 ui 反向依赖   ← number2 test
ORPHAN-ENTRIES（g68 原文，corpus=app/src/main）: ORPHAN-ENTRIES: FAIL（扫描声明 20 个，孤儿 20 个）
补充层内审计（core main + test，grep 词边界 \b符号\b）: 20/20 符号在同包 main 或单测中有引用，层内孤儿 0；跨层调用方待 green-next 接线
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

说明：g68 `check-orphan-entries.py` 的引用语料按设计只扫 `app/src/main`（见脚本头注释 M1），结构上看不到 `core/a2` 层内与单测引用，故对本批纯计算新包原样跑会全量误报孤儿 20；这是扫描面口径限制，不是层内死链。层内引用覆盖由补充 grep 审计 20/20 兜底，跨层（目录页 / 阅读页 / 检索层）接线归 green-next。本单未改 `data_scripts`，未加白名单。

## §三态说明

三包各在包内自声明同一套四值枚举 `Mark2`（不跨包引用）：

- `PLAIN`：正常。toc2 类别与层级由序号 / 缩进直接判定；punct2 文本无需规整；number2 数字与量词解析明确。
- `ASSUMED`：兜底推定。toc2 标题序号缺失、层级由缩进或相邻条目推定；punct2 半角标点按中文语境启发式归全角；number2 章节序号缺「第」字按上下文推定。上层可据此降权展示，不当强结论。
- `CLAMPED`：越界钳制。toc2 层级越级钳回前一层 +1、负层级钳到 0；punct2 叠用标点长度压到上限；number2 区间下界大于上界标记反转待纠偏。
- `INVALID`：非法输入。toc2 空序列 / 空白行；punct2 空串 / 纯空白；number2 含不可解析字符、数字溢出、空输入、多分隔符区间。非法结果不进入正式目录树、正文排版与区间比较。

另：number2 体例枚举 `NumeralCase2` 表达书写体例层级（大写 / 小写 / 繁体 / 阿拉伯 / 未知），与三态标记正交，不混用；toc2 `HeadingKind2` 表达类别层级，同样与三态标记正交。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参不可变 data class、出参只读回执；上层（后续目录页、正文规整、章节检索）只需调用 `buildTree` / `normalize` / `parse·chapterOrdinal·parseRange` 三组对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `tocx2`、`chapter2`、`text/layout/numbering2`、`punctpress`、`text/layout/toc` 等既有实现无符号重叠；后续上层可逐包灰度对照口径，旧包不删不判废。
- 三阶（长期维护）：层级判定词表、全半角对照表、叠用上限、区间分隔符、数字单位表均收在包内常量 / 对照表，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增情形编译器可兜底检查。
- 三阶（边界兜底完备性）：空序列、空白行、空串、纯空白、纯符号、数字溢出、区间反转、多分隔符、负缩进、越级层级、数字间小数点、零宽 / BOM / 软连字符、换行边界均有显式口径，不留空白态与崩溃路径；除零在快照均分处做了归零保护（toc2 深度空树返 0，punct2 / number2 不做除法）。
- 二阶（并发与隔离）：三包互不 import，累加器私有字段属实例状态、无全局可变；多本书 / 多段文本并发喂入各自回执与累加器，不共享可变缓存。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- g68 孤儿门禁的引用语料限 `app/src/main`，本批 core 新包的跨层接线尚未发生；层内引用 20/20 由补充 grep 审计，跨层可达性归 green-next 验收。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- 中文数字解析覆盖常用 0–999999999 与常见单位（十百千万 / 拾佰仟 / 萬億）；生僻单位（秭、穰）与古异写（兩、〇）未收录，遇之返 INVALID 而不猜值。
- 标点全半角对照只收中文排版常用成对 / 句读符号；西文连写语境下的句号取舍未做上下文长程判断。

---

域: core/a2/toc2,core/a2/punct2,core/a2/number2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W337 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 12
