# 写码 W373 · 批单三包：kwicwin2 / snippetx2 / ellips2

- 单号：W373（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 kwic2 / snippet2 / trunc2 等同域实现并存，判废 0

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（展开后字符串、区间下标对、词面列表、计数与三态分桶）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`MarkW2` / `MarkX2` / `MarkE2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 未引正则与三方库：词切分、区间合并、转义裁剪全部字符扫描自实现；main 唯一外部 stdlib 依赖为 `kotlin.math.floor`。判废 0，与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'kwic|snippet|ellips|trunc'
```

开写前原文输出（6 行）：

```
core/src/main/java/io/legado/app/core/a2/kwic2
core/src/main/java/io/legado/app/core/a2/snippet2
core/src/main/java/io/legado/app/core/a2/trunc2
core/src/test/java/io/legado/app/core/a2/kwic2
core/src/test/java/io/legado/app/core/a2/snippet2
core/src/test/java/io/legado/app/core/a2/trunc2
```

既有目录为 kwic2（字符级上下文窗）、snippet2（命中片段窗口分组）、trunc2（显示宽度前缀截断）；源码树无 `kwicwin2` / `snippetx2` / `ellips2` 命名目录。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Kwic|Snippet|Ellipsis|Truncate)' core app
```

开写前原文输出共 31 行。词面邻近命中既有异域件：`a2/kwic2/KwicStats2.kt`、`a2/kwic2/Model.kt`（`KwicWindow2` / `KwicHit2`）、`a2/snippet2/Model.kt`（`SnippetWindow` / `SnippetResult`）、`a2/snippet2/SnippetStats2.kt`、`core/compute/SearchSnippetBuilder.kt`（`SnippetHitRange` / `SnippetHighlight` / `Snippet` / `SnippetResult`）、`core/search/HitSnippetCutter.kt`（`CutSnippet`）、`core/text/layout/search/Snippet.kt`、`a2/cardx2/Truncate.kt`（`TruncateResult`）、`core/annotate/AnnotationExport.kt`、`core/shelf/ShelfGroupPolicy.kt` 内嵌套 `Truncated`。本单三包自身符号（`KwicWin2` / `WinToken2` / `WinWindow2` / `SnippetX2` / `XRange2` / `Ellips2` 等）为开写后新增，不参与对照。

### ③ 符号层（函数名）

命令：

```
grep -rn --include=*.kt -iE 'fun .*(highlight|ellipsize|contextWindow)' core app
```

原文输出 291 行，均为既有异域件：UI 高亮绘制 / 点击命中、笔记区间解析、设置搜索索引、语料词典扫描、地图标签省略等；与本三包「词级窗口切片 / 区间标记插入 / 首尾比例裁剪」职责不重叠。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(kwicwin|snippetx|ellips)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有字符级窗 / 片段分组 / 宽度截断实现；③ 函数名命中既有高亮绘制与笔记解析异域件；④ 远支干净。
- 处置：本单三包一律以区分名新包与既有实现并存，**不删、不改、不判废、不跳过**。
- 对照组 13 项：
  1. `core/src/main/java/io/legado/app/core/a2/kwic2/Kwic2.kt`（字符级上下文窗内核对照）
  2. `core/src/main/java/io/legado/app/core/a2/kwic2/Model.kt`（字符窗口 / 命中回执模型对照）
  3. `core/src/main/java/io/legado/app/core/a2/kwic2/KwicStats2.kt`（字符窗画像件对照）
  4. `core/src/main/java/io/legado/app/core/a2/snippet2/SnippetCutter.kt`（邻近命中分组与窗口裁剪对照）
  5. `core/src/main/java/io/legado/app/core/a2/snippet2/Model.kt`（片段窗口模型对照）
  6. `core/src/main/java/io/legado/app/core/a2/snippet2/SnippetStats2.kt`（片段画像件对照）
  7. `core/src/main/java/io/legado/app/core/a2/trunc2/Truncator2.kt`（显示宽度预算前缀截断对照）
  8. `core/src/main/java/io/legado/app/core/a2/trunc2/Model.kt`（截断回执模型对照）
  9. `core/src/main/java/io/legado/app/core/a2/trunc2/TruncStats2.kt`（截断画像件对照）
  10. `core/src/main/java/io/legado/app/core/compute/SearchSnippetBuilder.kt`（搜索片段构建与高亮区间对照）
  11. `core/src/main/java/io/legado/app/core/search/HitSnippetCutter.kt`（命中片段裁切对照）
  12. `core/src/main/java/io/legado/app/core/a2/cardx2/Truncate.kt`（卡片截断回执对照）
  13. `core/src/main/java/io/legado/app/core/text/layout/search/Snippet.kt`（版式搜索片段模型对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/kwicwin2/`

辅助件 `Model.kt`：

- `enum class MarkW2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class WinToken2(val index: Int, val text: String, val start: Int, val end: Int)`
- `data class WinWindow2(val center: Int, val centerToken: WinToken2?, val left: List<WinToken2>, val right: List<WinToken2>, val start: Int, val end: Int, val hitStart: Int, val hitEnd: Int, val mark: MarkW2)`；`tokenCount` 派生属性

辅助件 `Tokenizer2.kt`：

- `fun splitWords(text: String): List<WinToken2>` —— 连续非空白字符成词元，记录字符偏移；空串 / 纯空白返回空表

核心件 `KwicWin2.kt`：

- `fun window(text: String, hitStart: Int, hitEnd: Int, leftWords: Int, rightWords: Int): WinWindow2` —— 中心词定位、左右取词、词缝最近邻回退、边界截断留痕；负取词数钳 0；空文本 / 区间反转 / 越界 / 纯空白判 INVALID
- `fun render(text: String, window: WinWindow2): String` —— 窗口原文切片，保留原始空白与标点
- `fun mergeWindows(windows: List<WinWindow2>): List<WinWindow2>` —— 重叠 / 相接窗合并，并集词元按序号去重排序，标记取最严口径

统计画像件 `KwicWinStats2.kt`：

- `data class KwicWinStats2(rounds, windowCount, mergedCount, tokenCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: KwicWinStats2; fun snapshot(...) }`
- `class KwicWinStats2Recorder { fun recordWindow(w: WinWindow2); fun recordMerge(mergedList: List<WinWindow2>); fun snapshot(): KwicWinStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/snippetx2/`

辅助件 `Model.kt`：

- `enum class MarkX2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class XRange2(val start: Int, val end: Int, val mark: MarkX2)`
- `data class XSegment2(val text: String, val highlighted: Boolean)`
- `data class MarkedX2(val segments: List<XSegment2>, val marked: String, val rangeCount: Int, val escapedCount: Int, val mark: MarkX2)`

辅助件 `MarkEscape2.kt`：

- `const val DEFAULT_ESCAPE: Char = '\\'`
- `fun escapeLiteral(text: String, literal: String, esc: Char = DEFAULT_ESCAPE): Pair<String, Int>` —— 正文侧标记字面量加转义前缀，返回转义后串与处数；字面量为空原样返回

核心件 `SnippetX2.kt`：

- `fun mergeRanges(ranges: List<XRange2>): List<XRange2>` —— 反转区间剔除，重叠 / 相接区间合并，标记取最严口径
- `fun clampRanges(ranges: List<XRange2>, textLen: Int): List<XRange2>` —— 区间钳回 [0, textLen]，挪动过记 CLAMPED，夹空剔除
- `fun mark(text: String, ranges: List<XRange2>, open: String = DEFAULT_OPEN, close: String = DEFAULT_CLOSE, escape: Boolean = true): MarkedX2` —— 夹取 → 合并 → 分段 → 正文侧双签转义 → 拼接成品串；高亮段内容原样保留；空文本 / 全区间夹空判 INVALID

统计画像件 `SnippetXStats2.kt`：

- `data class SnippetXStats2(rounds, rangeCount, mergedCount, escapedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: SnippetXStats2; fun snapshot(...) }`
- `class SnippetXStats2Recorder { fun recordResult(result: MarkedX2); fun recordMerge(merged: List<XRange2>); fun snapshot(): SnippetXStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/ellips2/`

辅助件 `Model.kt`：

- `enum class MarkE2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class EllipsMetric2 { CHAR, WORD }`
- `enum class EllipsStyle2(val symbol: String) { SINGLE("…"), DOUBLE("···"), DASH("——"), ASCII("..."), BRACKET("【…】") }`
- `enum class ClipSide2 { BOTH, HEAD_ONLY, TAIL_ONLY }`
- `data class EllipsResult2(val text: String, val head: String, val tail: String, val ellipsis: String, val keptHead: Int, val keptTail: Int, val metric: EllipsMetric2, val side: ClipSide2, val mark: MarkE2)`

辅助件 `Words2.kt`：

- `fun splitWords(text: String): List<String>` —— 按空白切词，只取词面不记偏移
- `fun wordCount(text: String): Int` —— 词数统计

核心件 `Ellips2.kt`：

- `fun clip(text: String, maxLen: Int, headRatio: Double = 0.5, tailRatio: Double = 0.5, metric: EllipsMetric2 = EllipsMetric2.CHAR, style: EllipsStyle2 = EllipsStyle2.SINGLE, side: ClipSide2 = ClipSide2.BOTH): EllipsResult2` —— 预算按头 / 尾比例分配；字符 / 词双口径；五种省略号样式；保头保尾 / 只保头 / 只保尾；词口径断点不足回退字符口径记 ASSUMED；零预算夹空记 CLAMPED；空文本 / 负预算 / 比例越界判 INVALID

统计画像件 `EllipsStats2.kt`：

- `data class EllipsStats2(rounds, clippedCount, charMetricCount, wordMetricCount, fallbackCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: EllipsStats2; fun snapshot(...) }`
- `class EllipsStats2Recorder { fun record(result: EllipsResult2); fun snapshot(): EllipsStats2 }`

## §45 条测试清单

### kwicwin2 · `KwicWin2Test.kt`（15）

1. `plainCenterWindow` —— 正常：中心词左右各一词，左 quick、右 fox，字符区间 [4,19)，PLAIN，词元 3。
2. `twoLeftOneRight` —— 正常：左二右一，左 [the, quick]、右 [fox]，窗口从串首起。
3. `renderKeepsOriginalSeparators` —— 正常：原文切片保留原始空白，成品 `quick brown fox`。
4. `cjkNonWhitespaceRunIsOneToken` —— 正常：CJK 无空白整段成词元，左右各一词落位。
5. `zeroWordWindowCenterOnly` —— 正常：左右取词数 0，窗口只含中心词，词元 1。
6. `wholeTextNoCut` —— 正常：取词数大于词表余量，整串覆盖且不记截断，PLAIN。
7. `hitInGapSnapsToNearestAssumed` —— 推定：命中落在词间空白缝，最近邻回退左侧 alpha，记 ASSUMED。
8. `headBoundaryClamped` —— 钳制：中心词左侧尚有语词但左取词数 0，首侧截断记 CLAMPED。
9. `tailBoundaryClamped` —— 钳制：中心词在串首，右取词数 0，尾侧截断记 CLAMPED。
10. `negativeWordCountsClamped` —— 钳制：负取词数钳为 0，回执记 CLAMPED。
11. `overlappingWindowsMerged` —— 边界：两重叠窗合并为一段，并集词元 a b c d e。
12. `adjacentWindowsMerged` —— 边界：端点相接两窗合并为一段，区间 [0,5)。
13. `surrogatePairKeptWhole` —— 边界：emoji 代理对整体成词元，不在高低代理中间切开。
14. `invalidInputsReturnInvalid` —— 非法：空文本、区间反转、终点超长、纯空白四种口径均 INVALID。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：窗口 3 / 合并段 1 / 词元 4 / 钳制 1 / 非法 1；Empty 全零。

### snippetx2 · `SnippetX2Test.kt`（15）

1. `singleRangeMarked` —— 正常：单区间包夹，普通段 ab、高亮段 cd、普通段 ef，成品 `ab<m>cd</m>ef`，PLAIN。
2. `twoRangesMarked` —— 正常：两区间各自包夹，中间普通段 cd 保留，成品 `<m>ab</m>cd<m>ef</m>`。
3. `adjacentRangesMerged` —— 正常：端点相接两区间合并为一对标签，成品 `<m>abcd</m>ef`。
4. `overlappingRangesMerged` —— 正常：重叠两区间合并，并集高亮 bcdef，成品 `a<m>bcdef</m>`。
5. `escapeOpenLiteralInPlain` —— 正常：正文侧出现开签字面量，转义后不被读成标签，转义处记 1。
6. `escapeCloseLiteralInPlain` —— 正常：正文侧出现闭签字面量，转义后不被读成闭合标签。
7. `wholeTextHighlighted` —— 正常：整串高亮，成品一对标签包住全文，单高亮段。
8. `outOfRangeStartClamped` —— 钳制：起点为负夹回串首，区间 [0,2)，记 CLAMPED。
9. `outOfRangeEndClamped` —— 钳制：终点超长夹回串尾，区间 [4,6)，记 CLAMPED。
10. `gapBetweenRangesKept` —— 边界：两区间之间普通段 c 保留，不被合并吞掉。
11. `highlightKeepsRawLiteral` —— 边界：高亮段内标记字面量原样保留，不做正文转义。
12. `emptyRangesPlainPassThrough` —— 边界：空区间列表原样透传全文，PLAIN，区间数 0。
13. `reversedRangeDroppedInvalid` —— 非法：唯一区间反转，合并后为空，回执 INVALID。
14. `emptyTextInvalid` —— 非法：空文本判 INVALID。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：区间 2 / 合并段 1 / 转义 0 / 钳制 1 / 非法 1；Empty 全零。

### ellips2 · `Ellips2Test.kt`（15）

1. `fitsNoEllipsis` —— 正常：预算充足整串保留，不挂省略号，PLAIN。
2. `charBothKeepHeadTail` —— 正常：字符口径保头二字、保尾二字，成品 `ab…gh`，PLAIN。
3. `charHeadOnly` —— 正常：只保头，头部三字挂尾省略号，尾部为空，成品 `abc…`。
4. `charTailOnly` —— 正常：只保尾，尾部三字挂首省略号，头部为空，成品 `…fgh`。
5. `wordBothKeep` —— 正常：词口径保头两词、保尾两词，成品 `the quick…fox jumps`。
6. `styleAscii` —— 正常：ASCII 三点样式落位，成品 `ab...gh`。
7. `styleBracket` —— 正常：括号包裹样式落位，成品 `ab【…】gh`。
8. `exactFitNoEllipsis` —— 边界：单位数恰等于预算，原样保留不裁剪。
9. `wordFallbackToCharAssumed` —— 推定：单词串无头尾断点，词口径回退字符口径，记 ASSUMED，成品 `sup…tic`。
10. `wordTailOnly` —— 边界：词口径只保尾，尾部两词落位 `fox jumps`。
11. `headHeavyRatioSplit` —— 边界：头重比例分配，头部三字 / 尾一字，成品 `abc…h`。
12. `zeroBudgetClamped` —— 钳制：预算为 0，双侧保留被夹空，回执记 CLAMPED。
13. `emptyTextInvalid` —— 非法：空文本判 INVALID。
14. `negativeMaxLenAndBadRatioInvalid` —— 非法：负预算与比例越界均判 INVALID。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：裁剪 1 / 字符口径 3 / 词口径 0 / 回退 1 / 推定 1 / 非法 1；Empty 全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（15 个文件）
✓ core 纯净：12 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）
```

- 语法预检命令：`python3 data_scripts/kotlin-syntax-lint.py <15 个新 .kt>`，末行 `KOTLIN-LINT: PASS（15 个文件）`，lint-exit=0。
- 纯净度命令：`python3 data_scripts/check-core-purity.py <各包 main / test 目录>`，六次均 `✓ core 纯净`，purity-exit=0。

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。kwicwin2 词级窗口完整落位；snippetx2 区间标记直出；ellips2 裁剪落刀无兜底。
- `ASSUMED`：兜底 / 推定。kwicwin2 命中落在词间空白缝，中心词按最近邻词回退；ellips2 词口径下断点不足（单词串）回退字符口径；snippetx2 预留档位，本层无缺省回落场景。
- `CLAMPED`：越界 / 偏短收口。kwicwin2 左右取词数为负钳 0、可扩展语词被文本边界截断；snippetx2 区间起点 / 终点被文本边界夹回；ellips2 预算为 0 或单侧保留数被文本长度夹空。
- `INVALID`：非法输入 / 不可用口径。kwicwin2 空文本、命中起点为负、终点超长、区间反转、纯空白无词；snippetx2 空文本、全部区间反转或夹空；ellips2 空文本、负预算、头 / 尾比例越界。非法回执占位（空列表 / 空串 / 原文留痕），不进正式渲染口径。

体例枚举与三态标记正交：`EllipsMetric2` / `ClipSide2` / `EllipsStyle2` 是口径与样式枚举，`WinToken2.index`、`XSegment2.highlighted` 是结构字段，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参为有序字符串与区间 / 预算参数，出参只读回执；上层检索结果卡、章节内高亮、目录与卡片摘要拼装只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带区分后缀，与 `a2/kwic2` 字符级窗、`a2/snippet2` 邻近分组、`a2/trunc2` 宽度截断、compute / search 既有片段构建件无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，kwicwin2 只做词元级切片与合并；标签绘制与点击命中归上层视图件，snippetx2 只做区间到标记串的插入与转义；显示宽度测算归 trunc2，ellips2 只做头 / 尾保留比例裁剪与省略号落位。
- 三阶（长期维护）：词切分空白口径、转义前缀字符、默认开 / 闭签、比例分配取整方式、省略号样式表均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：词缝回退、双侧边界截断、负取词数、代理对保整、重叠 / 相接合并、区间夹空剔除、开闭签双路转义、高亮段原样保留、空区间透传、词 / 字双口径、保头 / 保尾 / 双侧保留、五种省略号样式、零预算夹空、负预算与比例越界均有显式口径，不留空白态与崩溃路径；除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- kwicwin2 词切分以空白为唯一断点，未做中文逐字成词、标点粘附剥离；跨语种分词边界（连字符、缩约词）未判。
- snippetx2 未提供标签样式属性挂载（颜色 / 字号），只产出段序列与标记串；转义前缀固定为反斜杠，未做转义字符可配置以外的反转义口径。
- ellips2 预算只计保留内容单位数，省略号本身不占宽度预算；未做显示宽度预留（宽度口径归 trunc2）；比例分配取整用向下取整，余数归尾部。

---

域: core/a2/kwicwin2,core/a2/snippetx2,core/a2/ellips2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W373 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 13
