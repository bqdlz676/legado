# 写码 W378 · 批单三包：qss2 / pagenum2 / footnote2

- 单号：W378（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有引文 / 页码 / 脚注同域实现并存作对照组，不删不改不跳过

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确归一串、精确行号、精确下标、三态分桶、精确跳号 from/to）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（画像累加器私有字段为既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`QssMark2` / `PageNumMark2` / `NoteMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 未引正则、未引三方库；层级配对、标记识别、数值解析全部字符扫描自实现；判废 0，既有同域实现并存作对照组。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'pagenum|footnote|quote2|qss'
```

开写前原文输出：

```
core/src/main/java/io/legado/app/core/text/layout/footnote
core/src/main/java/io/legado/app/core/text/layout/pagenum
core/src/test/java/io/legado/app/core/text/layout/footnote
core/src/test/java/io/legado/app/core/text/layout/pagenum
```

开写前源码树无 `qss2` / `pagenum2` / `footnote2` 命名目录。（复跑时本单新建目录已出现在输出中，属开写后产物，不参与对照。）

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(PageNum|Footnote|Quotation)' core app
```

开写前既有命中（已剔除本单开写后新增符号）按域归组：

- 脚注流 / 版式既有实现：`core/compute/FootnoteFlow.kt`（FootnoteMark / FootnoteConfig / FootnotePageLayout / FootnoteSlot / FootnoteFlowResult）、`core/compute/LayoutPipelineDirector.kt`（FootnoteBlock）、`core/compute/MarginNoteLayout.kt`（FootnoteEntry / Footnoted）、`core/text/layout/footnote/FootnoteStats.kt`、`core/test/.../footnote/FootnotePlannerTest.kt`、`core/test/.../compute/FootnoteFlowTest.kt`。
- 页码既有实现：`core/text/layout/furniture/PageNumber.kt`、`core/text/layout/pagenum/PageNumStats.kt`、`core/test/.../pagenum/PageNumStatsTest.kt`。
- 引文既有实现：`app/help/artifact/QuotationNormalizer.kt`（QuotationEdit / InsufficientData）、`app/test/.../QuotationNormalizerTest.kt`、`app/test/.../QuotationProvenanceTest.kt`。
- 词面邻近：`core/a11y/ReadingFocusOrder.kt`（NoteKind 枚举含 FOOTNOTE），语义为读屏焦点分类，与脚注配对无关。

### ③ 函数名层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(parsePageNum|findFootnote|matchQuote)' core app
```

原文输出：空（exit=1，无命中）。

### ④ green 树层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(qss|pagenum2|footnote)'
```

原文输出：空（exit=1，无命中）。

### 对照组（并存，判废恒 0）

- 目录对照组：
  - `core/src/main/java/io/legado/app/core/text/layout/footnote/`（FootArea.kt / FootnoteBackshift.kt / FootnotePlanner.kt / FootnoteStats.kt / NoteRef.kt）
  - `core/src/test/java/io/legado/app/core/text/layout/footnote/`
  - `core/src/main/java/io/legado/app/core/text/layout/pagenum/`（Roman.kt / HanNumber.kt / PageNumStats.kt / Sequence.kt / Style.kt）
  - `core/src/test/java/io/legado/app/core/text/layout/pagenum/`
- 类名对照组：上文 ② 列 13 个既有 `.kt`。
- 同域姊妹包（既有，并存不动）：`core/a2/quoted2/`、`core/a2/quotex2/`、`core/a2/cite2/`、`core/a2/roman2/`。

## §三包契约

### 1. `core/a2/qss2/` 引文与释义内核

| 文件 | 职责 |
| --- | --- |
| `Model.kt` | `QssMark2` / `QssIssueKind2` 枚举；`QssIssue2` / `QuoteSpan2` / `NoteSpan2` / `QssDoc2` 不可变画像 |
| `QssRules2.kt` | 「」『』配对表与层级规则；〔〕引注括号；按栈深推算应有层级 |
| `QssCore2.kt` | 层级归属、〔〕抽取、多行续接拼回、未闭合 / 孤立闭引号 / 错配 / 未配平留痕 |
| `QssStats2.kt` | `QssStats2` 快照（Empty + snapshot）+ `QssStats2Recorder` 累加器 |
| `Qss2Test.kt` | 15 条纯 JVM 单测 |

口径：外层「」第 0 层、内层『』第 1 层；跨行续接标 ASSUMED；错层越界钳制标 CLAMPED；未闭合 / 孤立闭引号 / 错配 / 引注未配平判 INVALID。

### 2. `core/a2/pagenum2/` 页码识别内核

| 文件 | 职责 |
| --- | --- |
| `Model.kt` | `PageNumMark2` / `PageForm2`（DI_JIE / DASHED / FRACTION / ROMAN / HAN / NONE）/ `PageIssueKind2`；`PageNumOut2` / `SeqEntry2` / `Jump2` / `StripLine2` / `PageBlock2` |
| `PageNumRules2.kt` | 阿拉伯（半角 / 全角）、罗马、中文数字三条解析支路；位阶上界 9999 |
| `PageNumCore2.kt` | 五形态识别；序列非降序校验（跳号 / 回落 / 重复分账）；页眉页脚页码行剥离出正文 |
| `PageNumStats2.kt` | `PageNumStats2` 快照（Empty + snapshot）+ `PageNumStats2Recorder` 累加器 |
| `Pagenum2Test.kt` | 15 条纯 JVM 单测 |

口径：第N页 / - N - / N/M / 罗马 / 中文数字五形态；空白 / 小写 / 全角推定标 ASSUMED；越上界钳制标 CLAMPED；分数分子大于分母判 BAD_PAIR。

### 3. `core/a2/footnote2/` 脚注内核

| 文件 | 职责 |
| --- | --- |
| `Model.kt` | `NoteMark2` / `NoteKind2`（BRACKET / CIRCLED / STAR）/ `NoteIssueKind2`；`FootRef2` / `NoteEntry2` / `FootPair2` / `Mismatch2` / `FootDoc2` |
| `FootnoteRules2.kt` | ①-⑳ 圈码表（U+2460..U+2473）；半角 / 全角星号；方括号；注区标题词表 |
| `FootnoteCore2.kt` | 标记识别；注区起始判定（标题词优先，否则首条目行）；编号类按 id 配对、星号按序配对；双向失配留痕 |
| `FootnoteStats2.kt` | `FootnoteStats2` 快照（Empty + snapshot）+ `FootnoteStats2Recorder` 累加器 |
| `Footnote2Test.kt` | 15 条纯 JVM 单测 |

口径：`[1]` / `①` / `*` 三类标记；正文有标记无条目记 ORPHAN_REF，条目有正文无标记记 ORPHAN_ENTRY；全角星推定标 ASSUMED；未闭合判 INVALID。

## §45 条测试清单

### qss2（15）

1. `singleLinePlain` — 单行单层引文，文本 / 层级 / 行号逐字对账，PLAIN。
2. `nestedTwoLevel` — 双层嵌套，外层「」包内层『』，内层文本独立归属。
3. `multilineContinuation` — 跨行续接，闭引号落第二行标 ASSUMED，两段以换行衔接。
4. `noteExtraction` — 〔〕引注抽取，注文 / 行号 / 下标精确对账。
5. `multipleQuotesOneLine` — 一行多对引号，按开引号顺序归属，序号递增。
6. `noteInsideQuote` — 引注落在引文内部，两条记录各自独立成立。
7. `emptyInput` — 空入参记 EMPTY 留痕，无引文无引注。
8. `emptyQuote` — 空引号「」允许成立，文本为空串，PLAIN。
9. `unclosedAtEof` — 文末未闭合记 UNCLOSED，INVALID，闭引号行号记末行。
10. `orphanClose` — 孤立闭引号记 ORPHAN_CLOSE，不产生引文记录。
11. `badDepthClamped` — 第三层错层记 BAD_DEPTH，钳制入账标 CLAMPED。
12. `unbalancedNote` — 引注〔未配平，注文 INVALID 并留痕。
13. `mismatchedClose` — 闭引号与开引号错配，判 INVALID 并留痕。
14. `continuationThroughBlank` — 续接途中夹空行，闭引号落第三行，仍按续接推定。
15. `statsRecorder` — 三帧画像分项对账；Empty 基线各项归零。

### pagenum2（15）

1. `diJie` — 第N页形态，数值与形态逐字对账，PLAIN。
2. `dashed` — - N - 形态识别。
3. `fraction` — N/M 分数形态，分母入 total。
4. `roman` — 罗马页码 XII → 12。
5. `han` — 中文数字页 十二 → 12。
6. `consecutiveSequence` — 连续序列 1,2,3 无跳号 / 回落 / 重复。
7. `assumedWhitespace` — 首尾空白剥除后接受，标 ASSUMED。
8. `assumedLowerRoman` — 罗马小写按不区分大小写接受，标 ASSUMED。
9. `skipSequence` — 1 → 3 → 5 两次跳号，from/to/行号精确对账。
10. `repeatSequence` — 同值 2,2 记重复一次。
11. `stripHeaderFooter` — 页码行从正文分出，行号精确对账。
12. `fractionBadPair` — 分子大于分母判 BAD_PAIR，value 为 null。
13. `emptyLine` — 空行判 EMPTY。
14. `garbageLine` — 乱码行五形态均不匹配，判 NOT_PAGE_LINE。
15. `dropSequenceAndStats` — 3 → 2 回落记一笔；统计画像分项对账，Empty 基线归零。

### footnote2（15）

1. `bracketRef` — `[1]` 抽取，编号 / 类别 / 行号 / 下标精确对账。
2. `circledRef` — 圈码 ① 抽取为 CIRCLED，编号 1。
3. `starRef` — 半角星号 * 抽取为 STAR，PLAIN。
4. `entryParse` — 条目 `[1] 文选卷十六` 解析，注文剥除标记后对账。
5. `pairMatch` — 正文 [1] 与注区 [1] 配对，双方行号精确对账。
6. `areaStartHeading` — 标题词「注释」所在行即注区起始，0 基下标对账。
7. `multipleRefsOneLine` — 一行多个方括号标记，编号递增。
8. `circledTwenty` — 圈码 ⑳ 解析为编号 20。
9. `fullwidthStarAssumed` — 全角星 ＊ 归一接受，标 ASSUMED。
10. `starOrderPair` — 星号按序配对，正文两星 ↔ 条目两星，零失配。
11. `circledEntry` — 圈码条目 ① 解析为 CIRCLED 条目。
12. `orphanRef` — 正文 [2] 无对应条目，记 ORPHAN_REF 留痕。
13. `orphanEntry` — 注区 [3] 无对应正文标记，记 ORPHAN_ENTRY 留痕。
14. `unclosedBracket` — 未闭合 [1 判 INVALID。
15. `statsRecorder` — 配对画像分项对账；Empty 基线各项归零。

## §四闸末行原文

闸 1（禁 android / androidx / ui import）：

```
grep -rn --include=*.kt -E 'import (android|androidx|io\.legado\.app\.ui)' <三包 main 路径>
gate1-exit=1
```

闸 2（禁正则 / 正则库）：

```
grep -rn --include=*.kt -E 'toRegex|Regex\(|\.matches\(|java\.util\.regex' <三包 main 路径>
gate2-exit=1
```

闸 3（禁 IO / 线程 / 执行器）：

```
grep -rn --include=*.kt -E 'java\.io|Thread|ThreadLocal|Executor|File\(|Scanner|BufferedReader' <三包 main 路径>
gate3-exit=1
```

闸 4（测试条数与断言审计）：

```
== qss2: 15 @Test, Ignore=0, assertNotNull=0
== pagenum2: 15 @Test, Ignore=0, assertNotNull=0
== footnote2: 15 @Test, Ignore=0, assertNotNull=0
156 assertEquals / 7 assertNull / 10 assertTrue
```

## §三态说明

- `PLAIN`：原文即规范形，无推定、无钳制、无越界，值可直接信。
- `ASSUMED`：靠归一推定接受——qss2 为跨行续接拼回；pagenum2 为空白剥除 / 罗马小写 / 全角数字；footnote2 为全角星号。回执留归一后的值，上层对账须与原件规范分桶。
- `CLAMPED`：越界钳制入账——qss2 为错层开引号钳到当前层；pagenum2 为页码值超 9999 钳到上界；footnote2 编号超位阶预留同口径。钳制项须回源复核，不可当原件放过。
- `INVALID`：不可信——空入参、未闭合、孤立闭引号 / 闭括号、错配、非法字符、数值越界、分数错配、失配孤注；回执值为 null 或留痕，不参与配对 / 序列计算。

## §二三阶影响

- 一阶（直接）：三包为纯计算内核，当前不被既有链路引用，接入面为零；既有 `core/text/layout/**` 与 `core/compute/**` 页码 / 脚注 / 引文实现原样并存，无改动、无兼容层。
- 二阶（连带）：上层接入只需喂 `List<String>`，收各包 data class 画像（引文归属 / 页码序列 / 脚注配对）；画像件 `Recorder` 可被批量批扫复用，三态分桶口径与 `roman2` / `quoted2` 同构，上层对账可直接复用同一套分桶表。
- 三阶（长期）：三包字符扫描自实现，不依赖正则与三方库，后续排版引擎换皮不牵动本层；未闭合、失配、空入参等边界均有留痕不空态，避免上层再补兜底分支。
- 反例推演：若把推定串与原件混桶，跳号 / 失配会被静默放过；故三态强制分列计数。若在本层引入 IO 或线程，会破坏纯函数可重入口径，故闸 3 封死。

## §未验证项

- 编译与单测未在本地执行（本单禁令：禁本地编译，编译只走云端 CI）；以上结论均为静态自检（import / 正则 / IO / 测试条数 / 断言类型 / 跨包引用 / stats 契约）结果。
- 待 `green-next` 云端 CI 出编译与单测结果复核；若红，按最小改动修红后再复验。

域: core/a2/qss2,core/a2/pagenum2,core/a2/footnote2
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W378 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 17
