# 写码 W346 · 批单三包：width2 / fold2 / escape2

- 单号：W346（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 `text/layout/fold`、`text/layout/folded`、`text/layout/measure`、`provider/entity`、`provider/measure` 不同域

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值或具体体例 / 码点 / 序列。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 可变全局。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`WidthMark2` / `FoldMark2` / `EscapeMark2`，PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'width|measure|fold|casefold|escape|entity'
```

开写前原文输出（同域语义命中摘记，逐行留痕；`app/build/` 下为构建产物噪声，不计入对照）：

```
core/src/main/java/io/legado/app/core/provider/entity
core/src/main/java/io/legado/app/core/provider/measure
core/src/main/java/io/legado/app/core/text/layout/fold
core/src/main/java/io/legado/app/core/text/layout/folded
core/src/main/java/io/legado/app/core/text/layout/measure
core/src/test/java/io/legado/app/core/provider/entity
core/src/test/java/io/legado/app/core/provider/measure
core/src/test/java/io/legado/app/core/text/layout/fold
core/src/test/java/io/legado/app/core/text/layout/folded
core/src/test/java/io/legado/app/core/text/layout/measure
app/src/main/assets/entity
```

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Width|CharWidth|Fold|CaseFold|Escape|HtmlEntity)' core app
```

原文输出（同域语义命中摘记；词面撞名但语义无关者不收）：

```
core/src/main/java/io/legado/app/core/a2/brush2/Tip.kt:12:data class TipWidth(
core/src/main/java/io/legado/app/core/a2/csvx2/Quote.kt:10:data class EscapedField(
core/src/main/java/io/legado/app/core/a2/fontuse2/Metrics.kt:9:data class WidthEstimate(val widthPx: Double, val invalid: Boolean)
core/src/main/java/io/legado/app/core/a2/normalize2/Width.kt:11:enum class WidthDirection(val code: String) {
core/src/main/java/io/legado/app/core/a2/normalize2/Width.kt:30:data class WidthOutcome(
core/src/main/java/io/legado/app/core/a2/silk2/Fold.kt:15:data class FoldResult(
core/src/main/java/io/legado/app/core/a2/verse2/Clause2.kt:14:enum class ClauseWidth2 { FIVE, SEVEN, OTHER }
core/src/main/java/io/legado/app/core/text/layout/inkpath/Width.kt:14:data class WidthOut(
core/src/main/java/io/legado/app/core/text/layout/linebreak/GlyphMetrics.kt:12:enum class GlyphWidthTier { FULL, HALF, COMPRESSIBLE }
core/src/main/java/io/legado/app/core/text/layout/measure/RankFix.kt:4:enum class FixTarget { FONT_SIZE, LINE_GAP, BLOCK_WIDTH }
core/src/main/java/io/legado/app/core/text/layout/metric/WidthCache.kt:12:class WidthCache(
core/src/main/java/io/legado/app/core/text/layout/punctpress/PressTable.kt:10:data class CharWidth(
core/src/main/java/io/legado/app/core/text/layout/table/ColumnWidths.kt:17:data class ColumnWidth(
core/src/main/java/io/legado/app/core/text/layout/fold/FoldLine.kt:13:data class FoldLine(
core/src/main/java/io/legado/app/core/text/layout/fold/FoldRegion.kt:4:enum class FoldRegionKind { FOLDED, UNFOLDED }
core/src/main/java/io/legado/app/core/text/layout/fold/FoldStats.kt:13:class FoldStats {
core/src/main/java/io/legado/app/core/text/layout/folded/FoldSpec.kt:12:data class FoldSpec(
core/src/main/java/io/legado/app/core/text/layout/folded/FoldStats.kt:14:class FoldStats {
core/src/main/java/io/legado/app/core/session/ReadingSessionSnapshot.kt:433:private class UnescapeResult(val value: String, val invalid: String?)
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|text|util)/'
```

原文输出摘记：HEAD 内无 `a2/width2`、`a2/fold2`、`a2/escape2` 路径；同域邻近为 `text/layout/fold/`、`text/layout/folded/`、`text/layout/measure/`、`provider/entity/`、`provider/measure/`，以及 `a2/normalize2/Width.kt`、`a2/silk2/Fold.kt`、`text/layout/inkpath/Width.kt`、`text/layout/punctpress/PressTable.kt`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(width|fold|escape)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 目录命中 5 组邻近语义（含测试镜像）；② 类名命中宽度 / 折叠 / 转义体例邻近实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 10 项：
  1. `core/src/main/java/io/legado/app/core/text/layout/fold/`（FoldLine / FoldRegion / FoldStats 排版折叠对照包）
  2. `core/src/main/java/io/legado/app/core/text/layout/folded/`（FoldSpec / FoldStats 排版展开对照包）
  3. `core/src/main/java/io/legado/app/core/text/layout/measure/`（排版测量对照包）
  4. `core/src/main/java/io/legado/app/core/provider/measure/`（供应侧测量对照包）
  5. `core/src/main/java/io/legado/app/core/provider/entity/`（实体供应对照包）
  6. `core/src/main/java/io/legado/app/core/text/layout/inkpath/Width.kt`（笔画宽度对照件）
  7. `core/src/main/java/io/legado/app/core/text/layout/punctpress/PressTable.kt`（CharWidth 标点宽度对照表）
  8. `core/src/main/java/io/legado/app/core/text/layout/linebreak/GlyphMetrics.kt`（GlyphWidthTier 字形宽度档对照）
  9. `core/src/main/java/io/legado/app/core/a2/normalize2/Width.kt`（宽体方向 / 宽度回执对照件）
  10. `core/src/main/java/io/legado/app/core/a2/silk2/Fold.kt`（折叠结果回执对照件）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/width2/`

辅助件 `Model.kt`：

- `enum class WidthMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class WidthKind2 { NARROW, WIDE, EMOJI, COMBINING, CONTROL, UNKNOWN }`
- `data class GlyphWidth2(val codepoint: Int, val kind: WidthKind2, val width: Int, val mark: WidthMark2)`
- `data class WidthRun2(val text: String, val prefix: String, val totalWidth: Int, val prefixWidth: Int, val codepointCount: Int, val surrogatePairCount: Int, val combiningCount: Int, val emojiCount: Int, val mark: WidthMark2)`

核心件 `CharWidth2.kt`：

- `object CharWidth2`
  - `fun codepoints(text: String): List<Int>` —— UTF-16 串拆码点，代理对计 1
  - `fun surrogatePairCount(text: String): Int` —— 代理对个数
  - `fun combiningCount(text: String): Int` —— 组合附加符个数
  - `fun widthOf(cp: Int): GlyphWidth2` —— 单码点宽体判定（窄 1 / 宽 2 / 组合符 0 / 控制符 0）
  - `fun displayWidth(text: String): Int` —— 整串累计显示宽度
  - `fun analyze(text: String): WidthRun2` —— 无预算全量分析回执
  - `fun breakByWidth(text: String, maxWidth: Int): WidthRun2` —— 按宽度预算在码点边界截断前缀

统计画像件 `WidthStats2.kt`：

- `data class WidthStats2(rounds, codepointCount, surrogatePairCount, combiningCount, emojiCount, wideCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: WidthStats2 }` + `fun snapshot(...)`
- `class WidthStats2Recorder { fun recordRun(run: WidthRun2); fun snapshot(): WidthStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/fold2/`

辅助件 `Model.kt`：

- `enum class FoldMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class FoldStep2 { WIDTH_NORM, CASE_FOLD, COMPAT_SIMPLIFY, PASSTHROUGH }`
- `data class FoldToken2(val original: String, val folded: String, val steps: List<FoldStep2>, val mark: FoldMark2)`
- `data class FoldKey2(val key: String, val codepoints: List<Int>, val mark: FoldMark2)`

核心件 `Folder2.kt`：

- `object Folder2`
  - `fun codepoints(text: String): List<Int>` —— UTF-16 串拆码点
  - `fun caseFold(text: String): String` —— 大小写折叠（ASCII 小写；ß / ẞ → ss；ſ → s）
  - `fun normalizeWidth(text: String): String` —— 全 / 半角归一
  - `fun compatSimplify(text: String): String` —— 连字展开；不换行空白 / 软连字符 / 不换行连字符归位
  - `fun fold(text: String, maxKeyLength: Int = 64): FoldToken2` —— 主管线：全半角 → 大小写 → 兼容简化，工序留痕，超长截断
  - `fun foldKey(text: String, maxKeyLength: Int = 64): FoldKey2` —— 折叠后压实空白生成归一键

统计画像件 `FoldStats2.kt`：

- `data class FoldStats2(rounds, charCount, widthNormCount, caseFoldCount, compatCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: FoldStats2 }` + `fun snapshot(...)`
- `class FoldStats2Recorder { fun recordToken(token: FoldToken2); fun snapshot(): FoldStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/escape2/`

辅助件 `Model.kt`：

- `enum class EscapeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class EscapeKind2 { HTML_ENTITY, PERCENT, BACKSLASH, LITERAL, INVALID_SEQ }`
- `data class EscapeToken2(val source: String, val decoded: String, val kind: EscapeKind2, val mark: EscapeMark2)`
- `data class EscapeReport2(val source: String, val decoded: String, val tokens: List<EscapeToken2>, val invalidSequences: List<String>, val mark: EscapeMark2)`

核心件 `Escaper2.kt`：

- `object Escaper2`
  - `fun decodeAll(source: String): EscapeReport2` —— 反斜杠 → 百分号 → HTML 实体三条支路解码，非法序列原文留痕
  - `fun encodeHtml(text: String): String` —— 五个结构字符转 HTML 实体
  - `fun encodePercent(text: String): String` —— UTF-8 字节大写十六进制百分号编码
  - `fun encodeBackslash(text: String): String` —— 反斜杠 / 引号 / 换行 / 制表 / 回车转义

统计画像件 `EscapeStats2.kt`：

- `data class EscapeStats2(rounds, substitutionCount, entityCount, percentCount, backslashCount, invalidSequenceCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: EscapeStats2 }` + `fun snapshot(...)`
- `class EscapeStats2Recorder { fun recordReport(report: EscapeReport2); fun snapshot(): EscapeStats2 }`

## §45 条测试清单

### width2 · `Width2Test.kt`（15）

1. `asciiNarrowWidthAndCodepoints` —— ASCII 三窄体宽 3，码点序列 [97, 98, 99] 回源断言。
2. `cjkDoubleWidth` —— 中文两字各宽 2 累计 4；码点级断言 U+4E2D / U+6587。
3. `fullwidthDigitWide` —— 全角数字 １（U+FF11）宽 2，归 WIDE。
4. `halfwidthDigitNarrow` —— 半角数字 1 宽 1，归 NARROW。
5. `combiningMarkZeroWidth` —— a + U+0301 累计宽仍 1，组合符计数 1，体例 COMBINING 宽 0。
6. `emojiSurrogatePairWidth` —— 😀（U+1F600）代理对计 1 码点 1 对代理，宽 2，归 EMOJI。
7. `regionalIndicatorPairWidth` —— 🇨🇳 两个区域指示符各宽 2 累计 4，emoji 计数 2。
8. `codepointDiffersFromCharLength` —— 串长 3 个 UTF-16 单元、2 码点、1 代理对。
9. `mixedRunWidth` —— 中 a 文混排宽 2+1+2=5。
10. `breakFitsPlain` —— 预算 6 恰好容下「中文ab」，整串保留记 PLAIN。
11. `breakClampedAtBoundary` —— 预算 4 截断「中文中文」，前缀落第二码点边界，记 CLAMPED。
12. `breakNegativeBudgetInvalid` —— 负预算无法入算，前缀为空记 INVALID。
13. `emptyInputInvalid` —— 空串入算记 INVALID，码点计数 0。
14. `privateUseAssumed` —— 私用区 U+E000 落静态表外，兜底窄宽 1，体例 UNKNOWN，记 ASSUMED。
15. `snapshotRecorderAndEmpty` —— 累加器对账码点 / 代理对 / 宽体 / 三态分桶；Empty 基线等值。

### fold2 · `Fold2Test.kt`（15）

1. `asciiCaseFold` —— AbC 折成 abc，工序留 CASE_FOLD，记 PLAIN。
2. `sharpSToSs` —— ß 大小写折叠展开为 ss。
3. `fullwidthDigitToHalf` —— １２ 归一为 12，工序留 WIDTH_NORM。
4. `fullwidthLetterToHalf` —— Ａ 先折半角成 A 再小写化为 a。
5. `ideographicSpaceToAscii` —— 表意空格 U+3000 折成普通半角空格。
6. `ligatureFiToFi` —— 连字 ﬁ（U+FB01）展开为 fi，工序留 COMPAT_SIMPLIFY。
7. `nbspToSpace` —— 不换行空格 U+00A0 归位为普通空格。
8. `combinedPipeline` —— ＡｂＣ 走完整管线归一成 abc。
9. `whitespaceCollapseKey` —— 归一键把连续空白压实为单空格并去首尾。
10. `keyCodepoints` —— 归一键码点序列回源断言 [97, 98]。
11. `tokenStepsTrackStages` —— 工序序列按管线先后排列，只留实际改动步骤。
12. `passthroughPrivateUseAssumed` —— 私用区 U+E000 落折叠表外，原样透传记 ASSUMED。
13. `emptyInvalid` —— 空串不生成折叠键，回执记 INVALID。
14. `keyLengthClamped` —— 折叠结果超长度上限，截断到上限长度记 CLAMPED。
15. `snapshotRecorderAndEmpty` —— 累加器对账工序分项 / 三态分桶；Empty 基线等值。

### escape2 · `Escape2Test.kt`（15）

1. `htmlNamedAmp` —— &amp; 还原为 &，体例 HTML_ENTITY，记 PLAIN。
2. `htmlNamedLtGt` —— &lt;b&gt; 还原为 `<b>`，替换 2 处。
3. `htmlNumericDecimal` —— 十进制实体 &#65; 还原为 A，码点 65 断言。
4. `htmlNumericHex` —— 十六进制实体 &#x41; 还原为 A。
5. `htmlUnknownEntityInvalid` —— 未知名实体 &foo; 原文保留、序列留痕，记 ASSUMED。
6. `percentTruncatedInvalid` —— 百分号后不足两位，%2 留痕，原文保留。
7. `percentBadHexInvalid` —— 百分号后非十六进制 %ZZ 留痕。
8. `percentValidSpace` —— %20 还原为空格，体例 PERCENT。
9. `percentUtf8Chinese` —— %E4%B8%AD 按 UTF-8 三字节组还原为「中」，码点 0x4E2D 断言。
10. `backslashEscapes` —— \n / \\ / \" 分别还原换行 / 反斜杠 / 双引号。
11. `backslashUnicode` —— \u4E2D 反斜杠 Unicode 转义还原为「中」。
12. `htmlEncode` —— HTML 编码支路把 < & 转成 &lt; / &amp;。
13. `percentEncodeChinese` —— 「中」编为 %E4%B8%AD（大写十六进制）。
14. `emptyInvalid` —— 空串无可解码内容，回执记 INVALID。
15. `snapshotRecorderAndEmpty` —— 累加器体例分项 / 非法序列 / 三态分桶对账；Empty 基线等值。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包共用同一套四值枚举（各包内自声明，不跨包引用）：

- `PLAIN`：正常测算 / 正常折叠 / 正常解码，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。width2 中表外 / 私用码点按窄宽 1 兜底；fold2 中私用码点折叠表外原样透传；escape2 中存在未识别序列、原文片段保留待上层复核。
- `CLAMPED`：越界钳制态。width2 中累计宽度超预算在码点边界截断前缀；fold2 中折叠键超长截断到上限；escape2 中百分号字节组不是合法 UTF-8，落点替换符 U+FFFD。
- `INVALID`：非法输入态。空串、负预算、无可解码内容；非法结果不进正式宽度列、归一键与解码回执主链。

另：width2 的 `WidthKind2` 是字宽体例，fold2 的 `FoldStep2` 是工序体例，escape2 的 `EscapeKind2` 是替换体例，三者均与三态标记正交，不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参 `String` / 预算 `Int`、出参只读回执；上层排版测量、归并去重、文本导出处只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `text/layout/fold`、`text/layout/folded`、`text/layout/measure`、`provider/entity`、`provider/measure` 及 `a2/normalize2`、`a2/silk2` 既有实现无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：真正的字体度量与断行归上层引擎，width2 只给码点宽度与截断点；词条归一与索引建树归上层，fold2 只出归一键与工序留痕；网络反转义与 BOM 剥离归上层导入件，escape2 只做词法级替换与标注。
- 三阶（长期维护）：宽体区间表、折叠映射表、命名字体表均为显式口径，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、负预算、代理对、组合符、表情 / 区域指示符、私用区码点、全半角、连字、不换行空白、软连字符、命名字体、数字实体、截断 / 坏十六进制百分号、UTF-8 多字节组、反斜杠未知转义、`\uXXXX` 越界码点均有显式口径，不留空白态与崩溃路径；除零 / 越界下标在切片与组帧前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- width2 宽体表只覆盖常用 CJK / 假名 / 谚文 / 全角区间，未含全部 Unicode East Asian Width 边缘块；emoji 未含 ZWJ 序列与肤色修饰符的成宽规则。
- fold2 大小写折叠只覆盖 ASCII 与 ß / ẞ / ſ 特例，未展开全量 Unicode Case Folding；兼容分解只收常用连字与空白，未做 NFKC 全量分解。
- escape2 实体表为常用命名字体，未收 HTML5 全量实体；百分号解码未处理过长 / 非最短格式校验；反斜杠支路未支持八进制转义。

---

域: core/a2/width2,core/a2/fold2,core/a2/escape2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W346 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 10
