# 写码 W377 · 批单三包：tabled2 / listmk2 / definite2

- 单号：W377（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有表格 / 列表标记 / 释义同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确归一串、精确行号、精确列数、三态分桶）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Table2Mark2` / `List2Mark2` / `Definite2Mark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 未引正则、未引三方库；管道切分、标记识别、冒号配对全部字符扫描自实现；判废 0，与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'table|list|defin'
```

开写前原文输出（已剔除 `app/build` 构建产物目录）：

```
core/src/main/java/io/legado/app/core/a2/sandtable2
core/src/main/java/io/legado/app/core/a2/tablex2
core/src/main/java/io/legado/app/core/chronicle/table2
core/src/main/java/io/legado/app/core/text/layout/table
core/src/test/java/io/legado/app/core/a2/sandtable2
core/src/test/java/io/legado/app/core/a2/tablex2
core/src/test/java/io/legado/app/core/chronicle/table2
core/src/test/java/io/legado/app/core/text/layout/table
```

开写前源码树无 `tabled2` / `listmk2` / `definite2` 命名目录；`list` 词面命中均为 `app/build` 下符号清单构建产物，语义无关不收。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Table|ListMarker|Definition)' core app
```

原文输出共 133 行（含本单开写后新增符号；新增符号不参与对照）。既有同域邻近命中按域归组：表格矩阵 / 行模型 / 分页器（tablex2、sandtable2、chronicle/table2、text/layout/table、compute/TableGridLayout、data/parse/TsvTable）；层级与标记既有实现（mark2、hier2、indent2）；注释 / 词典 / 词表既有实现（gloss2、lexicon2、dict2）。其余 `Unacceptable` / `NotAcceptable` / `MutableBucket` 等为各仲裁器私有态与词面 `Table` 子串，语义无关不收。同域语义邻近命中列于本节末「对照组」。

### ③ 函数名层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(parseTable|parseList|parseDefinite)' core app
```

原文输出：无命中，`exit=1`。仓内无同名表格 / 列表 / 定义解析函数。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(tabled|listmk|definite)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有表格 / 标记 / 释义实现；③ 函数名干净；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**，判废恒 0。
- 对照组 15 项：
  1. `core/src/main/java/io/legado/app/core/a2/tablex2/Grid.kt`（表格矩阵规整对照）
  2. `core/src/main/java/io/legado/app/core/a2/tablex2/Align.kt`（列对齐形态对照）
  3. `core/src/main/java/io/legado/app/core/a2/tablex2/TableStats.kt`（表格画像快照对照）
  4. `core/src/main/java/io/legado/app/core/a2/sandtable2/Sandtable2.kt`（沙盘表格内核对照）
  5. `core/src/main/java/io/legado/app/core/chronicle/table2/TableStats.kt`（纪年表行列统计对照）
  6. `core/src/main/java/io/legado/app/core/text/layout/table/TableModel.kt`（排版层表格行模型对照）
  7. `core/src/main/java/io/legado/app/core/text/layout/table/TablePager.kt`（表格分页器对照）
  8. `core/src/main/java/io/legado/app/core/compute/TableGridLayout.kt`（网格布局表格对照）
  9. `core/src/main/java/io/legado/app/core/data/parse/TsvTable.kt`（TSV 表格解析对照）
  10. `core/src/main/java/io/legado/app/core/a2/mark2/MarkParser2.kt`（行内标记解析对照）
  11. `core/src/main/java/io/legado/app/core/a2/hier2/Hierarchy2.kt`（层级推断对照）
  12. `core/src/main/java/io/legado/app/core/a2/indent2/IndentKernel2.kt`（缩进单位与层级修补对照）
  13. `core/src/main/java/io/legado/app/core/a2/gloss2/GlossParser.kt`（注释译注配对对照）
  14. `core/src/main/java/io/legado/app/core/a2/lexicon2/LexiconBuild.kt`（词表构建对照）
  15. `core/src/main/java/io/legado/app/core/a2/dict2/Parse.kt`（词典词条解析对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/tabled2/`

辅助件 `Model.kt`：

- `enum class Table2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class CellAlign2 { LEFT, CENTER, RIGHT, NONE }`
- `data class TableCell2(val text: String, val raw: String, val escaped: Boolean, val empty: Boolean)`
- `data class TableRow2(val index: Int, val cells: List<TableCell2>, val raw: String)`
- `data class TableAlign2(val aligns: List<CellAlign2>)`
- `data class TableBlock2(val header: TableRow2, val align: TableAlign2, val rows: List<TableRow2>, val colCount: Int, val paddedRows: Int, val clampedRows: Int, val emptyCells: Int, val mark: Table2Mark2, val issues: List<String>)`
- `data class TableScan2(val blocks: List<TableBlock2>, val scannedLines: Int, val nonTableLines: Int)`

辅助件 `PipeRow2.kt`（`internal object`）：

- `fun splitPipe(line: String): List<String>` —— 按未转义竖线切分，首尾裸竖线空段各剥一段
- `fun unescape(raw: String): Pair<String, Boolean>` —— `\|` → `|`、`\\` → `\`，返回还原文本与转义命中标记
- `fun cellOf(raw: String): TableCell2` —— 裁剪 + 还原 + 空单元格判定
- `fun isAlignSegment(segment: String): Boolean` / `fun alignOf(segment: String): CellAlign2`
- `fun isAlignRow(line: String): Boolean` / `fun hasUnescapedPipe(line: String): Boolean`

核心件 `TableKernel2.kt`：

- `fun parseRow(line: String, index: Int): TableRow2`
- `fun parseBlock(lines: List<String>, start: Int): TableBlock2?` —— 表头 + 对齐行 + 数据行；列不足补空（ASSUMED）、列超出截断（CLAMPED）；空行 / 非管道行终止块；表头拆不出列判 INVALID
- `fun scan(lines: List<String>): TableScan2` —— 逐行试探表格块，块外行计 `nonTableLines`

统计画像件 `Table2Stats2.kt`：

- `data class Table2Stats2(rounds, blockCount, rowCount, cellCount, paddedRowCount, clampedRowCount, emptyCellCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Table2Stats2 }`
- `class Table2Stats2Recorder { fun record(block: TableBlock2); fun snapshot(): Table2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/listmk2/`

辅助件 `Model.kt`：

- `enum class List2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class MarkerKind2 { UNORDERED, ORDERED }`
- `enum class Tightness2 { TIGHT, LOOSE }`
- `data class ListMarker2(val kind: MarkerKind2, val bullet: Char, val number: Int?, val indent: Int, val level: Int)`
- `data class ListItem2(val index: Int, val marker: ListMarker2, val text: String, val raw: String)`
- `data class ListBlock2(val items: List<ListItem2>, val startNumber: Int?, val tightness: Tightness2, val maxLevel: Int, val mixedBullets: Boolean, val consumedLines: Int, val mark: List2Mark2, val issues: List<String>)`
- `data class ListScan2(val blocks: List<ListBlock2>, val scannedLines: Int, val nonItemLines: Int)`

辅助件 `ListMark2.kt`（`internal object`）：

- `const val BASE_UNIT: Int = 2`
- `fun leadingSpaces(line: String): Int`
- `fun matchMarker(line: String): MarkerMatch?` —— `-` / `*` / `+` 无序；数字 + `.` / `)` 有序
- `fun levelOf(indent: Int, baseIndent: Int): Pair<Int, Boolean>` —— 层级与整除残差标记
- `internal data class MarkerMatch(val indent: Int, val kind: MarkerKind2, val bullet: Char, val number: Int?, val text: String)`

核心件 `ListKernel2.kt`：

- `fun parseBlock(lines: List<String>, start: Int): ListBlock2?` —— 有序 / 无序识别；基准缩进层级换算；起始序号取首个有序条目；空行记松散不终止；非条目行 / 回缩进终止；层级跳变收回上一层 +1（CLAMPED）；残差 / 符号混用（ASSUMED）；序号非正（INVALID）
- `fun scan(lines: List<String>): ListScan2`

统计画像件 `List2Stats2.kt`：

- `data class List2Stats2(rounds, blockCount, itemCount, orderedCount, unorderedCount, looseCount, nestedCount, mixedBulletCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: List2Stats2 }`
- `class List2Stats2Recorder { fun record(block: ListBlock2); fun snapshot(): List2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/definite2/`

辅助件 `Model.kt`：

- `enum class Definite2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class DefEntry2(val index: Int, val term: String, val definition: List<String>, val joined: String, val level: Int, val emptyDef: Boolean, val inline: Boolean, val mark: Definite2Mark2, val rawTerm: String)`
- `data class DefBlock2(val entries: List<DefEntry2>, val baseIndent: Int, val consumedLines: Int, val mark: Definite2Mark2, val issues: List<String>)`
- `data class DefScan2(val blocks: List<DefBlock2>, val scannedLines: Int, val nonEntryLines: Int)`

辅助件 `DefPair2.kt`（`internal object`）：

- `const val CONTINUE_MIN_INDENT: Int = 2`
- `fun leadingSpaces(line: String): Int`
- `fun splitInline(line: String): Pair<String, String>?` —— 首个 ASCII / 全角冒号切分术语与释义
- `fun isContinuation(line: String, termIndent: Int): Boolean` —— 缩进深于术语行即续行（内容可空）

核心件 `DefKernel2.kt`：

- `fun parseBlock(lines: List<String>, start: Int): DefBlock2?` —— 内联冒号配对 / 两行续行归并；续行空格合并；空释义标注；层级按缩进差除以续行单位，跳过多层收回 1 层；空行 / 回缩进 / 块外文本终止
- `fun scan(lines: List<String>): DefScan2`

统计画像件 `Definite2Stats2.kt`：

- `data class Definite2Stats2(rounds, blockCount, entryCount, emptyDefCount, continuationCount, inlineCount, nestedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Definite2Stats2 }`
- `class Definite2Stats2Recorder { fun record(block: DefBlock2); fun snapshot(): Definite2Stats2 }`

## §45 条测试清单

### tabled2 · `Tabled2Test.kt`（15）

1. `plainTwoColHeaderAlignRows` —— 正常：两列表头 + 左右对齐 + 一行数据，列数一致，PLAIN。
2. `alignCenterDetected` —— 正常：中对齐 `:-:` 识别为 CENTER。
3. `plainThreeColsTwoRows` —— 正常：三列两行数据，行列各 3 单元格，空单元格 0。
4. `shortRowPaddedAssumed` —— 边界：数据行 1 列补空到 2 列，补位行 1，标 ASSUMED。
5. `longRowClamped` —— 边界：数据行 3 列超出表头 2 列，截断多余列，标 CLAMPED。
6. `escapedPipeInCell` —— 正常：转义竖线 `\|` 还原为字面竖线，转义标记落位。
7. `emptyCellDetected` —— 正常：相邻双竖线空单元格判定，表头与数据行各计一个空单元格。
8. `trimCellSpaces` —— 边界：单元格首尾空白裁剪，原始片段保留供回源。
9. `alignRowFourVariants` —— 正常：四种对齐族 `:--` / `:-:` / `--:` / `--` 逐列落位。
10. `boundaryStopsAtBlankAndParagraph` —— 边界：空行与块外段落触发收口，扫描只入账一个块，非表格行 2。
11. `scanTwoBlocks` —— 正常：两个被空行隔开的表格块分别入账。
12. `missingAlignRowNotTable` —— 非法：管道行后次行非对齐行，不构成表格块，两行均计非表格。
13. `headerNoColumnInvalid` —— 非法：整行裸竖线拆不出列，返回 INVALID 占位回执。
14. `alignLongClamped` —— 边界：对齐行列数多于表头，多余对齐列丢弃，标 CLAMPED。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：轮次 2 / 块数 2 / 行数 3 / 单元格 9 / 非法 1；Empty 基线全零。

### listmk2 · `Listmk2Test.kt`（15）

1. `plainUnorderedDash` —— 正常：两个 `-` 无序条目，紧密列表，无起始序号，PLAIN。
2. `orderedStartNumber` —— 正常：有序 `.` 编号，起始序号 1，序号 1 / 2 逐条目落位。
3. `orderedParenDelimiter` —— 正常：`)` 分隔有序编号识别为有序族。
4. `orderedStartFive` —— 正常：非 1 起始有序列表，起始序号 5 原样保留。
5. `nestedLevel` —— 正常：两级嵌套，子级缩进 2 空格落层级 1，最大层级 1。
6. `looseBlankBetween` —— 边界：条目间空行记松散，不终止块；块占去 3 行。
7. `mixedBulletsAssumed` —— 推定：`-` 与 `*` 符号混用，mixedBullets 落位，标 ASSUMED。
8. `indentResidualAssumed` —— 推定：子级缩进 3 空格不能被单位 2 整除，残差记 ASSUMED。
9. `overJumpClamped` —— 钳制：一层直跳四层（8 空格），收回为上一层 +1，标 CLAMPED。
10. `starBulletPlain` —— 正常：`*` 同符号两条目识别为无序，不记混用。
11. `boundaryStopsAtPlain` —— 边界：非条目段落触发收口，块外段落计非条目行。
12. `orderedZeroInvalid` —— 非法：有序序号 0 非正，判 INVALID 并留痕。
13. `dedentEndsBlock` —— 边界：子级之后回缩进的普通行终止列表块。
14. `scanTwoBlocks` —— 正常：段落隔开两个列表块分别入账。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：轮次 2 / 块数 2 / 条目 4 / 无序 4 / 混用 1 / 推定 1；Empty 基线全零。

### definite2 · `Definite2Test.kt`（15）

1. `inlineColonAscii` —— 正常：ASCII 冒号内联配对，术语 / 释义落位，内联形态，PLAIN。
2. `inlineFullwidthColon` —— 正常：全角冒号 `：` 内联配对同样切分。
3. `twoLineContinuation` —— 正常：两行形态，术语行后缩进续行并入释义，层级 1。
4. `multiLineContinuationJoined` —— 正常：两条续行按顺序入账，合并文本以空格连接。
5. `emptyInlineDefAssumed` —— 边界：内联冒号后空白，空释义标注成立，标 ASSUMED 并留痕。
6. `emptyContinuationDef` —— 边界：续行仅有缩进空白，释义为空，空释义标注成立。
7. `continuationResidualAssumed` —— 推定：续行缩进 3 空格不能被单位 2 整除，残差记 ASSUMED。
8. `twoEntriesInBlock` —— 正常：块内两条内联条目顺序入账。
9. `multipleColonsDefKept` —— 边界：释义内含第二个冒号，只按首个冒号切分，释义原样保留。
10. `boundaryStopsAtPlain` —— 边界：块外普通段落触发收口，段落计非条目行。
11. `twoLineThenInlineEntry` —— 正常：两行形态条目后接内联条目，两种形态同块并存。
12. `blankTermInvalid` —— 非法：冒号前术语为空，判 INVALID。
13. `continuationDeepClamped` —— 钳制：续行缩进 6 空格（层级 3）收回为 1 层，标 CLAMPED。
14. `scanTwoBlocks` —— 正常：段落隔开两个定义块分别入账。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：轮次 2 / 块数 2 / 条目 3 / 内联 3 / 非法 1；Empty 基线全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（15 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：12 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。tabled2 表头 / 对齐 / 数据行列数一致、转义与空单元格直出；listmk2 标记族、层级、起始序号、松紧度直出；definite2 术语释义配对、续行合并、层级推断直出。
- `ASSUMED`：兜底 / 推定。tabled2 数据行列不足补空、对齐列不足补 NONE；listmk2 缩进残差、无序符号混用；definite2 空释义标注、续行缩进残差、冒号口径兜底推定。
- `CLAMPED`：越界收口。tabled2 数据行列超出截断、对齐列超出丢弃；listmk2 层级跳过多层收回上一层 +1；definite2 续行层级跳过多层收回 1 层。
- `INVALID`：非法输入 / 不可解析口径。tabled2 表头拆不出列；listmk2 块内无条目、有序序号非正；definite2 术语为空、块内无条目。非法回执占位（空列表 / 空串 / 原文留痕），不进正式排版口径。

体例枚举与三态标记正交：`CellAlign2` 对齐族、`MarkerKind2` 标记族、`Tightness2` 松紧度、`DefEntry2.inline` 内联形态、`emptyDef` 空释义布尔，均为结构枚举 / 布尔，不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参有序字符串行表、出参只读回执；上层目录归集、笔记解析、释义清洗只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `a2/tablex2` 表格规整、`a2/sandtable2` 沙盘表格、`text/layout/table` 排版层表格、`a2/mark2` 行内标记、`a2/hier2` 层级、`a2/gloss2` 注释配对、`a2/lexicon2` 词表、`a2/dict2` 词条解析无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：版面分页与渲染归排版层，tabled2 只做行级管道切分与对齐识别；条目正文折叠与续段归上层，listmk2 只做标记与层级判定；词典查询与词条归并归 dict2 / lexicon2，definite2 只做术语释义静态配对。
- 三阶（长期维护）：缩进单位、续行最小缩进、对齐族、符号族、分隔符族均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：首尾裸竖线、转义竖线 / 反斜杠、空单元格、对齐四族、列不足补位、列超出截断、对齐列不齐、空行与段落边界、双块分隔、缺对齐行、裸竖线空表头；无序三符号、有序两分隔符、多位数序号、非 1 起始、两级嵌套、松散空行、符号混用、缩进残差、层级跳变、回缩进终止、序号非正；内联 ASCII / 全角冒号、两行续行、多行空格合并、空内联释义、空白续行、续行残差、双条目、释义内次冒号、两行 + 内联混排、空术语、深层续行钳制、双块分隔均有显式口径，不留空白态与崩溃路径；除空除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- tabled2 未支持合并单元格 / 表头跨列、未处理转义反斜杠后跟竖线之外的其他转义序列；listmk2 未支持嵌套无序 / 有序混排的序号续接（起始序号只取首条）、未处理制表符缩进；definite2 未支持 `*` / `-` 前缀的项目符号式定义列表、未处理释义多段之间的空行分段合并。

---

域: core/a2/tabled2,core/a2/listmk2,core/a2/definite2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W377 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 15
