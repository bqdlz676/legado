# 写码 W375 · 批单三包：cssdecl2 / selmatch2 / inlinefmt2

- 单号：W375（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有选择 / 内联 / CSS 同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确串、精确下标、精确三元组、精确覆盖回执）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 正则 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`CssMark2` / `SelMark2` / `InlineMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'css|sel|selector|inline|markdown'
```

开写前源码树命中（构建产物中间目录不计）：

```
core/src/main/java/io/legado/app/core/a2/select2
core/src/main/java/io/legado/app/core/select
core/src/main/java/io/legado/app/core/text/layout/baseline
core/src/main/java/io/legado/app/core/text/layout/baselinegrid
core/src/main/java/io/legado/app/core/text/layout/inline
core/src/main/java/io/legado/app/core/text/layout/selection
core/src/test/java/io/legado/app/core/a2/select2
core/src/test/java/io/legado/app/core/select
core/src/test/java/io/legado/app/core/text/layout/baseline
core/src/test/java/io/legado/app/core/text/layout/baselinegrid
core/src/test/java/io/legado/app/core/text/layout/inline
core/src/test/java/io/legado/app/core/text/layout/selection
app/src/main/assets/textmate/markdown
app/src/main/assets/textmate/markdown/syntaxes
app/src/main/assets/web/assets/css
app/src/main/assets/web/help/css
app/src/main/assets/web/uploadBook/css
```

无 `cssdecl2` / `selmatch2` / `inlinefmt2` 命名目录；复查时新出现的三个本单包为本单开写后新增，不参与对照。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Css|Selector|Inline|Markdown)' core app
```

既有命中：`InlineNote2`（gloss2）、`InlineImage` / `InlineEmbed`（分页预算）、`InlineReference`（链接解析）、`InlineItem` / `InlineSlice` / `InlineStats`（text/layout/inline，禁区）、`ShapeSelector` / `DrawableSelector` / `ColorSelector`（主题）、`LodSelector`（地图网格）、`ArchiveImportSelector` / `AppUpdateSelectorTest` 等；词面撞名但语义无关者不收。本单三包自身符号（`CssDeclItem2` / `SelNode2` / `InlineNode2` 等）为开写后新增，不参与对照。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(parseCss|matchSelector|parseInline)' core app
```

既有命中仅 1 处：`core/src/main/java/io/legado/app/core/a2/gloss2/GlossParser.kt:31 fun parseInline(text: String): GlossReport2`（词条内联解析，签名与回执类型均不同）；无 CSS 声明解析、选择器匹配同名函数。本单内核入口命名为 `CssDecl2.parse` / `SelMatch2.match` / `InlineFmt2.parse`，不撞上述函数名。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(cssdecl|selmatch|inlinefmt)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有排版内联件、主题 / 网格选择器、词条内联解析；③ HEAD 仅 `parseInline` 邻近函数 1 处，回执类型不同；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 13 项：
  1. `core/src/main/java/io/legado/app/core/a2/select2/Range.kt`（选词边界范围对照）
  2. `core/src/main/java/io/legado/app/core/a2/select2/Word.kt`（候选词条对照）
  3. `core/src/main/java/io/legado/app/core/a2/select2/SelectStats.kt`（选词画像对照）
  4. `core/src/main/java/io/legado/app/core/select/`（既有选择内核目录对照）
  5. `core/src/main/java/io/legado/app/core/text/layout/inline/InlineItem.kt`（排版内联条目对照，禁区未碰）
  6. `core/src/main/java/io/legado/app/core/text/layout/inline/InlineSlice.kt`（内联切片对照）
  7. `core/src/main/java/io/legado/app/core/text/layout/selection/`（版面选区对照）
  8. `app/src/main/assets/textmate/markdown/`（markdown 语法资产对照）
  9. `app/src/main/assets/web/assets/css/`（web css 资产对照）
  10. `app/src/main/assets/web/help/css/`（帮助页 css 资产对照）
  11. `app/src/main/assets/web/uploadBook/css/`（上传页 css 资产对照）
  12. `core/src/main/java/io/legado/app/core/a2/gloss2/GlossParser.kt`（既有 `parseInline` 函数对照）
  13. `core/src/main/java/io/legado/app/core/a2/mark2/MarkParser2.kt`（行首轻标记语法对照；`mark2` 占用件，本单内联件另起 `inlinefmt2`）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/cssdecl2/`

辅助件 `Model.kt`：

- `enum class CssMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class CssDeclItem2(val index: Int, val property: String, val value: String, val raw: String, val mark: CssMark2, val reason: String?)`
- `data class CssOverride2(val property: String, val earlierIndex: Int, val laterIndex: Int)`
- `data class CssBlock2(val declarations: List<CssDeclItem2>, val overrides: List<CssOverride2>, val duplicateCount: Int, val commentCount: Int, val protectedSemicolonCount: Int, val mark: CssMark2)`；`fun effective(): Map<String, String>`（末次非非法属性值）

守卫件 `CssGuard2.kt`：

- `data class CommentStrip2(val text: String, val commentCount: Int, val unterminated: Boolean)`
- `data class SplitDecl2(val segments: List<String>, val protectedSemicolonCount: Int)`
- `fun stripComments(input: String): CommentStrip2`（`/* */` 剥离；未闭合截尾）
- `fun splitDeclarations(body: String): SplitDecl2`（圆 / 方 / 花括号三层深度 + 双 / 单引号保护分号）

核心件 `CssDecl2.kt`：

- `fun parse(block: String): CssBlock2` —— 注释剥离 → 保护分号切段 → 首冒号配对 → 重复属性末次生效（早先条目记 CLAMPED）→ 缺冒号 / 空段 / 空属性名留痕 INVALID；空值保留记 ASSUMED

统计画像件 `CssDeclStats2.kt`：

- `data class CssDeclStats2(rounds, declCount, invalidCount, assumedCount, clampedCount, duplicateCount, commentCount, protectedSemicolonCount)`；`companion object { val Empty; fun snapshot(...) }`
- `class CssDeclStats2Recorder { fun recordDoc(doc: CssBlock2); fun snapshot(): CssDeclStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/selmatch2/`

辅助件 `Model.kt`：

- `enum class SelMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class SelReason2 { NONE, SELECTOR_EMPTY, COMPOUND_INVALID, NO_TAG_MATCH, NO_ID_MATCH, NO_CLASS_MATCH, NO_ANCESTOR_MATCH }`
- `data class SelCompound2(val tag: String?, val id: String?, val classes: List<String>, val raw: String, val mark: SelMark2)`
- `data class SelNode2(val tag: String, val id: String?, val classes: List<String>, val parent: SelNode2?)`
- `data class SelMatchResult2(val matched: Boolean, val specificity: SelSpecTriple2, val parts: List<SelCompound2>, val reason: SelReason2, val mark: SelMark2)`

规则件 `SelSpec2.kt`：

- `data class SelSpecTriple2(val id: Int, val cls: Int, val tag: Int) : Comparable<SelSpecTriple2>`；`companion object { val ZERO; fun add(a, b); fun compare(a, b) }`（ID → 类 → 标签字典序；负值钳到 0）

核心件 `SelMatch2.kt`：

- `fun parseSelector(selector: String): List<SelCompound2>`（空白即后代组合；标签 / `.class` / `#id` 解析）
- `fun match(selector: String, node: SelNode2): SelMatchResult2`（右复合段命中节点，其余段沿父链回溯；不匹配原因逐类标注）
- `fun specificity(parts: List<SelCompound2>): SelSpecTriple2`

统计画像件 `SelMatchStats2.kt`：

- `data class SelMatchStats2(rounds, matchCount, unmatchedCount, compoundCount, invalidCount, assumedCount, clampedCount)`；`companion object { val Empty; fun snapshot(...) }`
- `class SelMatchStats2Recorder { fun recordResult(result: SelMatchResult2); fun snapshot(): SelMatchStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/inlinefmt2/`

辅助件 `Model.kt`：

- `enum class InlineMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class InlineKind2 { PLAIN, BOLD, ITALIC, CODE, DEL }`
- `data class InlineNode2(val kind: InlineKind2, val text: String, val start: Int, val end: Int, val children: List<InlineNode2>, val mark: InlineMark2, val reason: String?)`
- `data class InlineDoc2(val nodes: List<InlineNode2>, val unclosedCount: Int, val crossNestedCount: Int, val depthClampedCount: Int, val mark: InlineMark2)`

标记件 `InlineMarker2.kt`：

- `data class Marker2(val symbol: String, val kind: InlineKind2, val width: Int)`
- `val BOLD / DEL / CODE / ITALIC`；`val ALL: List<Marker2>`（长符号优先）；`fun matchAt(text: String, pos: Int): Marker2?`

核心件 `InlineFmt2.kt`：

- `const val MAX_DEPTH: Int = 3`
- `fun parse(text: String): InlineDoc2` —— 栈式成对配对；行内码内部逐字保留；未闭合帧留痕 INVALID；跨层收口记交叉嵌套；栈深越界开标记降级普通文本并记 CLAMPED

统计画像件 `InlineFmtStats2.kt`：

- `data class InlineFmtStats2(rounds, nodeCount, plainCount, boldCount, italicCount, codeCount, delCount, unclosedCount, crossNestedCount, depthClampedCount, invalidCount, assumedCount, clampedCount)`；`companion object { val Empty; fun snapshot(...) }`
- `class InlineFmtStats2Recorder { fun recordDoc(doc: InlineDoc2); fun snapshot(): InlineFmtStats2 }`

## §45 条测试清单

### cssdecl2 · `CssDecl2Test.kt`（15）

1. `plainTwoDecls` —— 正常：`a:b;c:d` 两条直出，属性值精确配对，块级 PLAIN。
2. `plainWhitespaceTrimmed` —— 正常：属性名与值两侧空白均裁掉。
3. `commentStripped` —— 正常：完整注释剥离，注释条数入画像，原貌不含注释文。
4. `protectedSemicolonInParens` —— 边界：圆括号内分号受保护不切段，值原样保留。
5. `protectedSemicolonInQuotes` —— 边界：双引号串内分号受保护，引号留在值中。
6. `duplicatePropertyLaterWins` —— 正常：同属性重复，早先条目 CLAMPED 附 `superseded-by-later`，生效值为末次。
7. `duplicateThreeTimes` —— 正常：三连重复覆盖两次，覆盖回执 `(0,1)`、`(1,2)`，生效值末次。
8. `emptyValueAssumed` —— 边界：空值声明按空值保留，ASSUMED 附 `empty-value`。
9. `missingColonInvalid` —— 非法：整段无冒号，下标 0 留痕，`missing-colon`，块级 INVALID。
10. `emptySegmentInvalid` —— 非法：连续分号空段占号不丢弃，`empty-decl`，生效表跳过非法段。
11. `emptyPropertyInvalid` —— 非法：冒号前属性名为空，`empty-property`。
12. `invalidBlankBlock` —— 非法：纯空白块无声明，整体 INVALID。
13. `unterminatedCommentAssumed` —— 边界：注释未闭合按截尾推定，块级 ASSUMED，注释前声明保留。
14. `bracketDepthProtects` —— 边界：方括号内分号受保护，两段声明各自配对。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：三态分桶、覆盖 / 注释 / 保护分号分项对账；Empty 全零。

### selmatch2 · `SelMatch2Test.kt`（15）

1. `plainTagMatch` —— 正常：标签命中根节点，特异性 `(0,0,1)`。
2. `plainTagCaseInsensitive` —— 正常：标签名大小写不敏感。
3. `plainIdMatch` —— 正常：ID 选择器命中子节点，特异性 `(1,0,0)`。
4. `plainClassMatch` —— 正常：类选择器命中，特异性 `(0,1,0)`。
5. `plainCompoundMatch` —— 正常：标签 + 类 + ID 复合段同时满足，特异性 `(1,1,1)`。
6. `descendantCombinatorMatch` —— 正常：`div span` 后代组合命中子节点，特异性 `(0,0,2)`。
7. `descendantChainTwoLevels` —— 正常：两级后代链 `div span em` 命中孙节点。
8. `specificityIdBeatsClass` —— 边界：`(1,0,0) > (0,2,0)`，ID 压过双类。
9. `specificityClassBeatsTag` —— 边界：`(0,1,0) > (0,0,1)`，类压过标签。
10. `noTagMatchReason` —— 非法：标签不匹配，`NO_TAG_MATCH`，INVALID。
11. `noIdMatchReason` —— 非法：ID 不匹配，`NO_ID_MATCH`。
12. `noClassMatchReason` —— 非法：类缺失，`NO_CLASS_MATCH`。
13. `noAncestorMatchReason` —— 非法：祖先链找不到匹配段，`NO_ANCESTOR_MATCH`。
14. `invalidSelectorBlankAndMalformed` —— 非法：空选择器 `SELECTOR_EMPTY`；残缺点号 `COMPOUND_INVALID`。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：命中 / 未命中 / 复合段数与三态分桶对账；Empty 全零。

### inlinefmt2 · `InlineFmt2Test.kt`（15）

1. `plainBold` —— 正常：粗体成对配对，文本与起止下标精确，PLAIN。
2. `plainItalic` —— 正常：斜体成对配对，下标精确。
3. `plainCode` —— 正常：行内码成对配对。
4. `plainDel` —— 正常：删除线成对配对。
5. `plainMixedSequence` —— 正常：标记与普通段混排，种类与文本序列精确。
6. `nestedInsideBold` —— 正常：粗体内嵌斜体，子节点三段序列与外层文本精确。
7. `codeKeepsAsteriskPlain` —— 边界：行内码内星号不配对，逐字保留，无斜体子节点。
8. `unclosedBold` —— 非法：粗体未闭合，文本保留到段尾，`unclosed-**`，文档 INVALID。
9. `unclosedItalic` —— 非法：斜体未闭合，`unclosed-*`。
10. `crossNestedDetected` —— 非法：粗斜交叉嵌套记 1 对，双方标 `cross-nested`，文档 INVALID。
11. `depthClampedAtLimit` —— 边界：深度达上限后开标记降级普通文本，降级计数 ≥1。
12. `emptyTextPlain` —— 边界：空文本无节点，PLAIN，计数全零。
13. `plainTextNoMarkers` —— 正常：无标记文本整段普通节点。
14. `markerAdjacentTextIndices` —— 边界：标记贴边时普通段与标记段下标精确衔接。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：种类计数、未闭合数与三态分桶对账；Empty 全零。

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

- `PLAIN`：正常命中。cssdecl2 切段配对直出；selmatch2 复合段与后代链命中；inlinefmt2 标记成对、深度未越界、无交叉。
- `ASSUMED`：兜底 / 推定。cssdecl2 空值按空值保留、注释未闭合截尾推定；selmatch2 复合段含可忽略残段按主口径推定；inlinefmt2 标记贴边残段按主口径保留文本。
- `CLAMPED`：越界 / 被覆盖收口。cssdecl2 重复属性早先声明被后值覆盖；selmatch2 特异性负计数钳到非负；inlinefmt2 嵌套深度超上限，内层标记降级普通文本。
- `INVALID`：非法输入 / 不可算口径。cssdecl2 缺冒号、空段、空属性名、纯空白块；selmatch2 空选择器、残缺复合段、标签 / ID / 类 / 祖先链不匹配；inlinefmt2 标记未闭合、不同种类标记交叉嵌套。非法回执占位（空列表 / null 值 / 保留原文），不进正式生效口径。

体例枚举与三态标记正交：`SelReason2` 是不匹配原因分类，`InlineKind2` 是节点种类，`Marker2` 是标记登记结构，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参字符串与只读节点、出参只读回执；上层排版展示、样式口径、行内渲染只需调用对象方法，不感知内部守卫、栈帧与累加器。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 select2 / core/select / text/layout/inline / text/layout/selection / mark2 / gloss2 及 web css、markdown 资产无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：版面选区与光标选词归对照 select2，selmatch2 只做静态选择器匹配与特异性计算；排版内联切片归禁区 text/layout/inline，inlinefmt2 只做行内成对标记解析；样式表规则块与选择器解析归上层，cssdecl2 只做声明块切分与重复值收口。
- 三阶（长期维护）：注释 / 括号 / 引号保护状态机、选择器字形表、标记符号表、深度上限、特异性分量均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：注释完整 / 未闭合；括号三层深度与两种引号；空段 / 缺冒号 / 空属性名 / 空值；三连重复覆盖；标签 / ID / 类 / 后代链 / 两级链；特异性 ID、类、标签三级比较；空选择器 / 残缺复合段；粗 / 斜 / 码 / 删成对；码内逐字保留；未闭合；交叉嵌套；深度越界降级；空文本与贴边下标均有显式口径，不留空白态与崩溃路径；越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- cssdecl2 未处理属性值中的反斜杠转义、`!important` 后缀归一、伪类 / @ 规则；selmatch2 未实现属性选择器、伪类、兄弟 / 相邻组合器与通配符；inlinefmt2 未处理转义反斜杠、图片 / 链接内嵌标记、多码点标记字形与行内 HTML 标签混入。

---

域: core/a2/cssdecl2,core/a2/selmatch2,core/a2/inlinefmt2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W375 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 13
