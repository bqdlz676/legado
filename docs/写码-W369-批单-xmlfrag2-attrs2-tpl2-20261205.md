# 写码 W369 · 批单三包：xmlfrag2 / attrs2 / tpl2

- 单号：W369（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 XML / 属性 / 模板占位同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（展开后字符串、映射键值、占位序号、计数与三态分桶）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`XmlFrag2Mark2` / `Attrs2Mark2` / `Tpl2Mark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 未引 XML / 正则三方库，标签、属性、占位全部字符扫描自实现；判废 0，与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'xmlfrag|attrs|tpl|template|placeholder'
```

原文输出：无命中，`exit=1`。开写前源码树无 `xmlfrag2` / `attrs2` / `tpl2` 命名目录。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Xml|Attr|Attribute|Template|Placeholder)' core app
```

原文输出共 65 行。词面撞名但语义无关者不收：`app/lib/prefs/*`、`app/lib/theme/view/*`、`app/ui/widget/*` 等一批 `AttributeSet` 是 Android 框架视图构造参数；`DialogueTurnSplitter.Attribution`、`EffectiveReadingAttributor.*`、`SkyAttributionLinkTest` 是内容归因（attribution）而非属性（attribute），均不收。同域语义邻近命中列于本节末「对照组」。本单三包自身符号（`XmlFragTag2` / `Attr2` / `Tpl2Slot2` 等）为开写后新增，不参与对照。

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|util|replace2)/'
```

HEAD 内无 `a2/xmlfrag2`、`a2/attrs2`、`a2/tpl2` 路径（追加 `grep -iE 'xmlfrag|attrs2|tpl2'` 退出码 1，无命中）。邻近同域为 `a2/replace2/`（规则链替换三件）、`a2/share2/ShareAttribution.kt` 各件。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(xmlfrag|attrs|tpl)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有模板 / 占位 / XML 解析 / 归因实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 12 项：
  1. `core/src/main/java/io/legado/app/core/a2/replace2/Apply.kt`（正则规则链替换对照）
  2. `core/src/main/java/io/legado/app/core/a2/replace2/Rule.kt`（替换规则与作用域对照）
  3. `core/src/main/java/io/legado/app/core/a2/share2/ShareAttribution.kt`（分享归因留痕对照）
  4. `core/src/main/java/io/legado/app/core/campaign/BattleReportComposer.kt`（内置战报模板对照）
  5. `core/src/main/java/io/legado/app/core/campaign/CampaignModeArbiter.kt`（活动属性结构对照）
  6. `core/src/main/java/io/legado/app/core/cover/CoverPlaceholderPlanner.kt`（封面占位规划对照）
  7. `core/src/main/java/io/legado/app/core/globe/TileLodContract.kt`（瓦片占位与占位原因对照）
  8. `core/src/main/java/io/legado/app/core/stats/EffectiveReadingAttributor.kt`（阅读归因数据对照）
  9. `app/src/main/java/io/legado/app/help/audio/bgm/BgmPlaceholderPool.kt`（音频背景占位池对照）
  10. `app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt`（SVG 图标模板对照）
  11. `app/src/main/java/io/legado/app/help/gsyVideo/BiliDanmukuParser.kt`（弹幕 XML 事件解析对照）
  12. `app/src/test/java/io/legado/app/help/config/ReaderInfoTemplateTest.kt`（读者信息模板测试对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/xmlfrag2/`

辅助件 `Model.kt`：

- `enum class XmlFrag2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class XmlFragAttr2(val name: String, val value: String, val quoted: Boolean, val mark: XmlFrag2Mark2)`
- `data class XmlFragTag2(val name: String, val attrs: List<XmlFragAttr2>, val selfClosed: Boolean, val index: Int, val mark: XmlFrag2Mark2)`
- `data class XmlFragFragment2(val tags: List<XmlFragTag2>, val textSegments: List<String>, val balanced: Boolean, val unclosed: List<String>, val illegalNesting: List<String>, val mark: XmlFrag2Mark2)`

辅助件 `Entity2.kt`：

- `fun expand(text: String): Pair<String, XmlFrag2Mark2>` —— 命名实体 / 十进制 / 十六进制字符引用展开；未知实体与未闭合实体字面保留记 ASSUMED
- `internal fun decode(token: String): String?` —— 单实体 token 解码，不可还原返 null

核心件 `XmlFragParser2.kt`：

- `fun parse(fragment: String): XmlFragFragment2` —— 标签栈平衡对账、属性抽取、实体展开、自闭合识别、注释与处理指令跳过、非法嵌套 / stray 闭合留痕；未闭合标签、非法标签名记 INVALID，引号未闭合记 CLAMPED

统计画像件 `XmlFrag2Stats2.kt`：

- `data class XmlFrag2Stats2(rounds, tagCount, attrCount, textSegmentCount, selfClosedCount, unclosedCount, illegalNestingCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: XmlFrag2Stats2 }`
- `class XmlFrag2Stats2Recorder { fun recordResult(fragment: XmlFragFragment2); fun snapshot(): XmlFrag2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/attrs2/`

辅助件 `Model.kt`：

- `enum class Attrs2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Attr2(val key: String, val value: String, val quoted: Boolean, val duplicate: Boolean, val mark: Attrs2Mark2)`
- `data class Attrs2Result2(val entries: List<Attr2>, val map: Map<String, String>, val duplicateKeys: List<String>, val emptyKeys: List<String>, val mark: Attrs2Mark2)`

辅助件 `QuoteEscape2.kt`：

- `fun decodeQuotedInner(inner: String): Pair<String, Attrs2Mark2>` —— `\"` `\'` `\\` `\n` `\t` 转义还原；未知转义字面保留记 ASSUMED
- `fun isEmptyValue(value: String): Boolean` —— 空值判定（空串即空，不做 trim）

核心件 `AttrsParser2.kt`：

- `fun parse(source: String): Attrs2Result2` —— 空白分隔键值切分；成对引号包裹；重复键末次写入映射并留 duplicate 标记；空值键名单留痕；裸记号按布尔属性落空值记 ASSUMED；未闭合引号记 CLAMPED；空键 / 整串空白记 INVALID

统计画像件 `Attrs2Stats2.kt`：

- `data class Attrs2Stats2(rounds, entryCount, quotedCount, duplicateCount, emptyValueCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Attrs2Stats2 }`
- `class Attrs2Stats2Recorder { fun recordResult(result: Attrs2Result2); fun snapshot(): Attrs2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/tpl2/`

辅助件 `Model.kt`：

- `enum class Tpl2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Tpl2Slot2(val name: String, val raw: String, val index: Int, val resolved: Boolean, val mark: Tpl2Mark2)`
- `data class Tpl2Result2(val output: String, val slots: List<Tpl2Slot2>, val replacedCount: Int, val missingCount: Int, val illegalCount: Int, val mark: Tpl2Mark2)`

辅助件 `Name2.kt`：

- `const val MAX_NAME_LEN: Int = 32` —— 占位名长度上限
- `fun isValidName(name: String): Boolean` —— 首字符字母 / 下划线，其余字母 / 数字 / `_` / `-`
- `fun clampName(name: String): String` —— 超长截断到上限，未超长原样返回

核心件 `TplKernel2.kt`：

- `fun render(template: String, vars: Map<String, String>, fallback: String = ""): Tpl2Result2` —— `${name}` 单次替换收口；缺值走兜底串；插入值与兜底串不回扫；未闭合 / 空名 / 嵌套占位记 INVALID；超长名截断记 CLAMPED

统计画像件 `Tpl2Stats2.kt`：

- `data class Tpl2Stats2(rounds, slotCount, replacedCount, missingCount, illegalCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Tpl2Stats2 }`
- `class Tpl2Stats2Recorder { fun recordResult(result: Tpl2Result2); fun snapshot(): Tpl2Stats2 }`

## §45 条测试清单

### xmlfrag2 · `XmlFrag2Test.kt`（15）

1. `plainBalancedTags` —— 正常：成对开闭标签平衡，文本段「文本」落位，PLAIN。
2. `attributesExtractedQuoted` —— 正常：双引号 `id="x"` 与单引号 `cls='y'` 都成对抽取，引号不进值。
3. `entityExpandedInText` —— 正常：文本内 `&amp;` 展开为 `&`，段文 `A & B`。
4. `entityExpandedInAttribute` —— 正常：属性值内 `&lt;` 展开为 `<`，值 `a<b`。
5. `selfClosedBalanced` —— 正常：`<br/>` 自闭合不进栈，单独成签且平衡，PLAIN。
6. `commentAndProcessingInstructionSkipped` —— 正常：注释与 `<?pi?>` 整体跳过，只余文本段 `x`。
7. `charReferenceDecimalAndHex` —— 正常：`&#65;` 与 `&#x42;` 分别展开为 A、B，PLAIN。
8. `unknownEntityKeptLiteralAssumed` —— 推定：`&foo;` 字面保留，栈仍平衡，记 ASSUMED。
9. `unterminatedQuoteClamped` —— 钳制：属性引号到标签尾未闭合，值 `abc` 夹回边界，记 CLAMPED。
10. `booleanAttributeEmptyValue` —— 边界：无 `=` 的布尔属性落为空值，不补引号，PLAIN。
11. `nestedBalancedTags` —— 正常：两层嵌套标签全部对账命中，4 签平衡。
12. `textSegmentsSplitAtTagBoundary` —— 边界：标签两侧纯文本 `x`、`y` 分别成段，不合并。
13. `unclosedTagsInvalid` —— 非法：文末未闭合 `a`、`b`，栈留痕，不平衡，记 INVALID。
14. `illegalNestingCrossCloseInvalid` —— 非法：交叉闭合先记 `open:b close:a`，余留 stray 闭合再记 `open:~ close:b`。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：累加器对账标签 3 / 属性 1 / 自闭合 1 / 文本段 1 与三态分桶；Empty 全零。

### attrs2 · `Attrs2Test.kt`（15）

1. `plainTwoAttrs` —— 正常：`a=1 b=2` 切两条，映射 `a→1`、`b→2`，PLAIN。
2. `doubleQuotedValueWithSpace` —— 正常：双引号值 `x y` 含空格，整体落单值，quoted。
3. `singleQuotedValue` —— 正常：单引号值 `z` 成对抽取，quoted。
4. `backslashEscapedQuote` —— 正常：引号内 `\"` 还原为单个双引号，值 `he said "hi"`。
5. `unquotedValue` —— 正常：无引号值 `abc` 读到空白为止，不记 quoted。
6. `repeatedWhitespaceSeparated` —— 正常：多空格与制表符混合分隔，三条属性全部落位。
7. `bareTokenAssumed` —— 推定：裸记号 `flag` 无 `=`，按布尔属性落空值，记 ASSUMED。
8. `duplicateKeyLastWins` —— 重复：`a=1 a=2` 第二条 duplicate，映射末次写入 `2`，duplicateKeys `[a]`。
9. `emptyValueAttr` —— 边界：`a=` 落空值，emptyKeys `[a]`。
10. `unterminatedQuoteClamped` —— 钳制：引号到串尾未闭合，值 `xyz` 夹回串尾，记 CLAMPED。
11. `escapedBackslashAndNewline` —— 正常：`\\` 还原反斜杠、`\n` 还原换行，值 `x\y` + LF + `z`。
12. `unknownEscapeAssumed` —— 推定：未知转义 `\q` 不吞反斜杠，字面保留，记 ASSUMED。
13. `emptyKeyInvalid` —— 非法：等号前无键，条目与整串记 INVALID。
14. `blankSourceInvalid` —— 非法：整串空白无可切分属性，回执空条目，记 INVALID。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：累加器对账条目 3 / 重复 1 / 空值 1 / 推定 1；Empty 全零。

### tpl2 · `Tpl2Test.kt`（15）

1. `plainSingleSlot` —— 正常：`你好，${name}！` 命中 `李白`，成品 `你好，李白！`，PLAIN。
2. `twoSlots` —— 正常：`${a}-${b}` 分别命中 1、2，成品 `1-2`，替换 2 处。
3. `missingSlotUsesFallback` —— 推定：变量缺省走兜底串「缺」，missing 1，记 ASSUMED。
4. `missingSlotEmptyFallback` —— 推定：缺省且兜底为空，成品 `[]`，missing 1。
5. `literalDollarNotSlot` —— 正常：裸 `$5` 后不接 `{`，不识别占位，原文保留，PLAIN。
6. `slotValueNotRescanned` —— 单次收口：变量值 `${evil}` 不再回扫出第二占位，slots 1、resolved。
7. `placeholderNameUnderscoreDash` —— 正常：占位名 `user-name` 含连字符，合法命中 `ok`。
8. `repeatedSlotReplacedEach` —— 正常：同一占位重复出现，各自替换一次，成品 `77`。
9. `emptyTemplatePlain` —— 边界：空模板直出，无占位，PLAIN。
10. `longNameClamped` —— 钳制：33 字符占位名截断到 32，槽位与回执记 CLAMPED。
11. `fallbackDoesNotRescan` —— 单次收口：兜底串 `回 ${x} 退` 不回扫额外占位，slots 1、missing 1。
12. `unterminatedPlaceholderInvalid` —— 非法：`${name` 到尾未闭合，原始片段保留，记 INVALID。
13. `emptyNameInvalid` —— 非法：空占位名 `${}`，记 INVALID，原文保留。
14. `nestedPlaceholderInvalid` —— 非法：占位内部再嵌 `${...}`，记嵌套非法，原文保留。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：累加器对账占位 3 / 命中 2 / 缺省 1 / 非法 0；Empty 全零。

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

- `PLAIN`：正常命中。xmlfrag2 标签栈平衡、属性与实体直出；attrs2 键值切分与转义无兜底；tpl2 占位单次替换收口。
- `ASSUMED`：兜底 / 推定。xmlfrag2 未知实体名或未闭合实体按字面保留；attrs2 裸记号按布尔属性落空值、未知转义序列字面保留；tpl2 变量缺省按兜底串落位。
- `CLAMPED`：越界 / 偏短收口。xmlfrag2 属性引号到标签尾未闭合，取值夹回标签边界；attrs2 引号到串尾未闭合，取值夹回串尾；tpl2 占位名超出 32 字符上限，截断到上限内保留。
- `INVALID`：非法输入 / 不可解析口径。xmlfrag2 标签名非法、文末未闭合、交叉嵌套或 stray 闭合；attrs2 空键、整串空白无可切分；tpl2 未闭合占位、空名 / 非法名字符、嵌套占位。非法回执占位（空列表 / 空串 / 原文留痕），不进正式渲染口径。

体例枚举与三态标记正交：`Name2.MAX_NAME_LEN` 是长度常量，`XmlFragAttr2.quoted` / `Attr2.duplicate` 是结构布尔，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参有序字符串或变量表、出参只读回执；上层章节标题拼装、元数据属性挂载、目录模板填充只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `a2/replace2` 规则链替换、campaign 战报模板、cover / globe 占位件、BiliDanmuku XML 处理器无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，xmlfrag2 只做片段级标签平衡与合法性标注；控件属性与主题样式归上层视图件，attrs2 只做键值切分与重复合并；规则正则替换归 replace2，tpl2 只做具名占位单次收口。
- 三阶（长期维护）：实体表、转义序列表、占位名字符集、超长截断阈值、兜底串口径均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：平衡 / 嵌套 / 自闭合 / 注释 / 处理指令 / 未知实体 / 未闭合实体 / 未闭合引号 / 布尔属性 / 空值 / 裸记号 / 重复键 / 缺省兜底 / 裸美元符 / 值不回扫 / 兜底不回扫 / 未闭合占位 / 空名 / 嵌套占位 / 超长名均有显式口径，不留空白态与崩溃路径；除空除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- xmlfrag2 未提供 DTD / 命名空间校验、未做 CDATA 段解析、未保留注释原文；attrs2 未做属性值内实体二次展开、未做键名大小写规范化；tpl2 未提供默认值内联语法（如 `${name|-}`）、未做占位名点路径取参（`a.b`）与条件分支表达式。

---

域: core/a2/xmlfrag2,core/a2/attrs2,core/a2/tpl2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W369 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 12
