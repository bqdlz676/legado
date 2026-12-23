# 写码-W372-批单-quoted2-dash2-encl2-20261205

## §件头结论
`core/src/main/java/io/legado/app/core/a2/` 一次交付三个互不 import 的纯 JVM 内核包：`quoted2/`（中英引号配对 / 嵌套层级 / 直引号转全角 / 缺配错序标注）、`dash2/`（破折号 / 间隔号 / 省略号规范化、`--`→`——`、重复标点压缩、非法标注）、`encl2/`（`()（）[]【】{}《》<>` 混配、深度上限、跨行容错、错配下标留痕）。三包各 3 件主件（模型 + 字形辅助 + 内核）+ 1 件统计画像 + 1 件测试，共 12 主件 3 测试件；主件零 import（仅 JDK / Kotlin  stdlib），测试仅 JUnit 4；零 android / androidx / ui 反向依赖，无 IO、无线程、无可变全局，无三方库与正则，全部字符扫描自实现。本单未改既有 .kt、未碰 app/ui、core/text、core/render、data_scripts；未跑本地编译（gradlew/gradle/javac/kotlinc 一次未跑）、未做 git 写、未联网。

## §查重记录（开写前跑完，命令原文 + 原文输出）

**命令①** `find core app -type d | grep -iE 'quote|dash|encl|paren|bracket2'`
```
core/src/main/java/io/legado/app/core/a2/bracket2
core/src/main/java/io/legado/app/core/a2/quotex2
core/src/main/java/io/legado/app/core/quote
core/src/main/java/io/legado/app/core/text/layout/quote
core/src/test/java/io/legado/app/core/a2/bracket2
core/src/test/java/io/legado/app/core/a2/quotex2
core/src/test/java/io/legado/app/core/quote
core/src/test/java/io/legado/app/core/text/layout/quote
```
（无 `quoted2` / `dash2` / `encl2` 目录；bracket2 已被 W342 占用，本单用 encl2 避开。）

**命令②** `grep -rn --include=*.kt -iE 'class .*(Quote|Dash|Enclosure|Pair)' core app`
- 同域相关既有命中：`a2/bracket2/BracketModel.kt:66 data class BracketPair2`、`a2/quotex2/QuoteStats.kt:15/33 QuoteStats / QuoteStatsRecorder`、`core/quote/QuoteCardLayout.kt:243 起 QuoteDirection/QuoteBackground/QuoteCardInput…`、`core/text/layout/quote/QuoteDetect.kt:33 class QuoteDetect` 等；其余 `Pair` 命中属字体配对 / 日程冲突 / 索引位移等无关域。
- 本单新件命名避让：内核对象 `QuotePairer2` / `DashNormalizer2` / `EnclPairer2`，模型件后缀 `2`，不与上述既有类同名。

**命令③** `grep -rn --include=*.kt -iE 'fun .*(normalizeQuote|pairBracket|normalizeDash)' core app`
```
app/src/main/java/io/legado/app/help/artifact/ArtifactCitationCheck.kt:301:    internal fun normalizeQuote(raw: String): String {
```
（既有 `normalizeQuote` 在 app 帮助层；本单内核入口另命名为 `QuotePairer2.pair` / `DashNormalizer2.normalize` / `EnclPairer2.pair`，函数名不撞。）

**命令④** `git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(quoted|dash|encl)'`
```
（空输出，grep_exit=1：green 树枝无 a2/quoted、a2/dash、a2/encl 任何路径）
```

判废恒 0：本单未判废、未删除、未跳过任何既有件；既有同域件一律作对照组并存。

## §三包契约

### 包一 `quoted2/` 引号样式内核
1. `QuoteModel2.kt`（107 行）：`QuoteKind2` 六类（弯双 / 弯单 / 直角 / 白直角 / 直双 / 直单）；`QuoteMark2` 四态；`QuotePair2`（种类、开 / 闭下标、深度、是否转写、是否跨行）；`UnmatchedOpen2`（种类、下标、残段）；`Misordered2`（下标、期待种类、实际字形）；`QuoteReport2`（配对清单、悬空开形、错序闭形、转写成品串、最大深度、开合计数、标记、非法位）。
2. `QuoteGlyph2.kt`（58 行，辅助件）：固定开 / 闭形查表；直引号交替定向后的全角开 / 闭形；各类规范全角字形；纯字典无过程。
3. `QuotePairer2.kt`（186 行，核心件）：栈归位配对；直双 / 直单引号先开后闭交替定向并同步转全角；嵌套分层；跨行按行号差留痕；异类 / 游离闭形落 misordered；空串 / 纯空白判 INVALID。
4. `QuoteStats2.kt`（97 行，画像件）：`QuoteStats2` 含 `companion object { val Empty }` 与 `snapshot(...)`；`QuoteStats2Recorder` 逐份回执就地累加，`snapshot()` 冻结上报；不挂全局单例。

### 包二 `dash2/` 破折与连字内核
1. `DashModel2.kt`（73 行）：`DashKind2` 四类（破折 / 间隔 / 省略 / 重复标点）；`DashMark2` 四态；`DashRewrite2`（起点下标、种类、原始串、成品串、丢弃数、口径简述）；`DashReport2`（成品串、改写清单、破折对 / 间隔 / 省略 / 压缩串计数、标记、非法位）。
2. `DashGlyph2.kt`（33 行，辅助件）：规范间隔号 `·`；重复保留上限 2；间隔异写集合；可压缩句末标点集合；纯字典。
3. `DashNormalizer2.kt`（212 行，核心件）：连字 `--`→`——`；单 `—` 补足成对；破折超长串压一对；间隔异写归一中点；`...`→`……`、单 `…` 补足成对；句末重复超两枚压缩；丢弃字符记钳制，语境补足记推定；空串 / 纯空白判 INVALID。
4. `DashStats2.kt`（97 行，画像件）：`DashStats2` 含 `Empty` 与 `snapshot(...)`；`DashStats2Recorder` 分项累加出快照。

### 包三 `encl2/` 括号配对内核
1. `EnclModel2.kt`（118 行）：`EnclKind2` 六族（圆 / 方 / 方头 / 花 / 书名 / 尖）；`EnclMark2` 四态；`EnclPair2`（种类、开 / 闭下标、深度、是否跨行、是否半全角混写）；`UnclosedEncl2`；`EnclMismatch2`；`Overflow2`（下标、种类、深度上限）；`EnclReport2`（配对、悬空、错配、超深清单、最大深度、净值、标记、非法位）。
2. `EnclGlyph2.kt`（45 行，辅助件）：八开八闭形归族查表；半 / 全角判定；半全角同族混配字典。
3. `EnclPairer2.kt`（122 行，核心件）：栈归位配对；默认深度上限 3（入参 <1 回落默认），超深开形截留入 overflow；跨行容错不拒配；异类 / 游离闭形落 mismatch；半全角混写留 widthMixed 痕；空串 / 纯空白判 INVALID。
4. `EnclStats2.kt`（98 行，画像件）：`EnclStats2` 含 `Empty` 与 `snapshot(...)`；`EnclStats2Recorder` 分项累加出快照。

## §45 条测试清单（每包 15 条，正例 / 边界 / 非法三线；无 @Ignore、无只 assertNotNull）

### quoted2/Quote2Test.kt（15）
1. 正例 `curlyDoublePairBalanced`：弯双引号成对，下标 0/2，深度 1，未转写不跨行，PLAIN。
2. 正例 `curlySinglePairRecognized`：弯单引号成对，下标 0/2。
3. 正例 `cornerPairRecognized`：直角引号成对，下标 0/2。
4. 正例 `whiteCornerPairRecognized`：白直角引号成对，下标 0/2。
5. 正例 `nestedDoubleAroundSingle`：双包单嵌套，内层深度 2、外层深度 1。
6. 正例 `siblingPairsDepthOne`：兄弟并列两对，最大深度 1，开合净值 0。
7. 推定 `straightDoubleConvertedAssumed`：直双引号转全角，成品串 `他说“好吧”`，下标 2/5，ASSUMED。
8. 推定 `straightSingleConvertedAssumed`：直单引号转全角，成品串 `他‘行’`，下标 1/3，ASSUMED。
9. 边界 `nestedDepthTracked`：嵌套最大深度 2，外层闭下标 6。
10. 边界 `pairSpanningNewLineContinues`：跨行配对 crossesLines=true，净值 0。
11. 边界 `unmatchedOpenReported`：悬空开形入 unmatched，残段 `abc`，开 1 闭 0。
12. 钳制 `strayCloserClamped`：栈空游离闭形，expected=null，净值 -1，CLAMPED。
13. 错序 `misorderedKindLeavesOpenerUnmatched`：`’` 配 `“` 记 mismatch，原开形悬空，净值 0。
14. 非法 `blankStringIsInvalid`：空串与纯空白均 INVALID，成品串空、清单归零。
15. 统计 `recorderAccumulatesAndEmptySnapshot`：三份回执分项对账；Empty 基线归零。

### dash2/Dash2Test.kt（15）
1. 正例 `doubleHyphenLigatureToDashPair`：`--`→`——`，改写 raw `--` fixed `——`，丢弃 0，PLAIN。
2. 推定 `loneDashExpandedAssumed`：单 `—`→`——`，ASSUMED。
3. 正例 `dashPairKeptAsIs`：既有 `——` 原样保留，无改写回执。
4. 正例 `bulletInterpunctCanonicalized`：`•`→`·`，间隔计数 1。
5. 正例 `otherInterpunctVariantsCanonicalized`：`・∙`→`··`，间隔计数 2。
6. 正例 `threeDotsToEllipsisPair`：`...`→`……`，省略计数 1。
7. 推定 `loneEllipsisExpandedAssumed`：单 `…`→`……`，ASSUMED。
8. 正例 `ellipsisPairKeptAsIs`：既有 `……` 原样保留，无改写回执。
9. 钳制 `repeatedExclamationCompressed`：`！！！！`→`！！`，压缩 1 串，丢弃 2，CLAMPED。
10. 钳制 `repeatedQuestionCompressed`：`？？？`→`？？`，丢弃 1。
11. 钳制 `hyphenRunClamped`：`---`→`——`，丢弃 1，CLAMPED。
12. 钳制 `emDashRunClamped`：`———`→`——`，丢弃 1，CLAMPED。
13. 边界 `mixedSentenceNormalized`：`他--走了•・...！！！`→`他——走了··……！！`，改写 5 条，分项 1/2/1/1，CLAMPED。
14. 非法 `blankStringIsInvalid`：空串与纯空白均 INVALID，计数归零。
15. 统计 `recorderAccumulatesAndEmptySnapshot`：三份回执分项对账；Empty 基线归零。

### encl2/Encl2Test.kt（15）
1. 正例 `halfRoundPairBalanced`：半角圆括号下标 0/4，深度 1，不跨行非混宽，PLAIN。
2. 正例 `fullRoundPairRecognized`：全角圆括号下标 0/3。
3. 边界 `widthMixedRoundPair`：半角开配全角闭，同族混配成功，widthMixed=true。
4. 正例 `squarePairRecognized`：方括号下标 0/2。
5. 正例 `boxPairRecognized`：方头括号下标 0/2。
6. 正例 `curlyPairRecognized`：花括号下标 0/2。
7. 正例 `bookPairRecognized`：书名号下标 0/2。
8. 正例 `anglePairRecognized`：尖括号下标 0/2。
9. 正例 `nestedBracketsTrackDepth`：两层嵌套，内层深度 2，外层闭下标 4。
10. 钳制 `depthCapOverflowsSecondOpener`：上限 1，第二层开形截留 overflow，错配 1 条，CLAMPED。
11. 边界 `pairSpanningNewLineTolerated`：跨行容错不拒配，crossesLines=true，净值 0。
12. 错配 `mismatchedKindLeavesOpenerUnclosed`：`]` 配 `(` 记 mismatch，原开形悬空，净值 0。
13. 钳制 `strayCloserClamped`：栈空游离闭形，expected=null，净值 -1，CLAMPED。
14. 非法 `blankStringIsInvalid`：空串与纯空白均 INVALID，清单归零。
15. 统计 `recorderAccumulatesAndEmptySnapshot`：三份回执分项对账；Empty 基线归零。

## §四闸末行原文
- `kotlin-syntax-lint.py`（15 件）：`KOTLIN-LINT: PASS（15 个文件）`
- `check-core-purity.py`（分包扫描，各 4 主件）：`✓ core 纯净：4 个 .kt 无平台/androidx 与 ui 反向依赖`（quoted2 / dash2 / encl2 三包各一行同文）
- `check-line-budget.py`（15 件）：`LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）`，十五件全部 IN-BAND
- 孤儿入口闸 `check-orphan-entries.py`：本批为新写未接线层，口径同既有 core/a2 各包；脚本默认根 astro/host 不覆盖 core/a2，未跑；接线后另跑引用回扫（见 §未验证项）。

## §三态说明
- 三包枚举口径一致：`PLAIN` 规范成对 / 未触发启发式；`ASSUMED` 推定——直引号交替定向、单破折 / 单省略号语境补足，结论可被上层复核；`CLAMPED` 钳制——游离 / 异类闭形跳过、超长串压缩丢弃多余字符、超深开形截留；`INVALID` 非法——空串或纯空白，配对 / 规范化不可用。encl2 的 `ASSUMED` 为预留态，本内核不依赖交替启发式，回执不落此态。
- 三态只做标记不改写业务数据：回执内同时保留成品串、原始下标与残段，上层可按标记决定是否二次复核或回退原文。

## §二三阶影响与反例边界
- 引号支路（quoted2）若把直引号方向判反：整段对话的开合号会镜像，后续排版的缩进、段首悬挂全跟着错；故直引号只走交替定向并单列 `converted` 痕，成品串与原始下标同时留档，上层复核时可回源。反例：嵌套引号内夹一个直单引号，交替标志与栈顶种类可能不一致；实现里闭形先对栈顶同族校验，不符即落 misordered，不强行配平。
- 破折支路（dash2）若把连字符一律当破折：复合词、外文译名里的 `-` 会被误吞；故单连字符保留不动，只有双连字 `--` 才补成对破折，单点串长分档避免一刀切。反例：三个以上连续破折若不压上限，排版行宽会被长破折串撑乱；超长串压缩为一对并挂丢弃数，压缩动作可归因回扫。
- 括号支路（encl2）若不设深度上限：病态深嵌套会让配对栈线性膨胀，极端输入下栈帧堆积；故超深开形截留入 overflow 而非压栈，保住既有配对。反例：半角 `(` 配全角 `）` 若按字形严格分族，合法混写会被误判错配；实现按同族归并、宽形差异另列 `widthMixed`，不误伤混排。
- 分工边界：三包均无 IO、无缓存持有、无平台调用；配对 / 规范化是纯函数式扫描，不做趋势预测、不持久化；真实接线（排版引擎消费回执、上层复核启发式标记）归后续单。三包互不 import，任一包改名 / 调口径不波及其余两包。

## §未验证项
- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew/gradle/javac/kotlinc 一次未跑），类型解析与 45 条断言期望值待 CI 测试轮验。
- 本层尚无 app/main 生产调用方；孤儿入口静态回扫待接线后补跑。
- 直引号交替定向、单破折 / 单省略号补足属启发式结论，真实语料命中率未测；回执已留痕，复核支路归上层。
- 间隔号 / 省略号的异体字（如波浪省略号、居中点其他码位）未穷举，现表覆盖常见异写；遇新字形再补字典。

域: core/a2/quoted2,core/a2/dash2,core/a2/encl2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W372 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 6
