# 写码 W362 · 批单三包：phon2 / tone2 / zhuyin2

- 单号：W362（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有拼音转换 / 拼音打分 / 注音索引实现并存；本单只做纯转写表，不与 complete2 拼音打分同域

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（音节边界、声母韵母、归一标记、三态枚举、调号字符、映射串、分桶计数）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 模块级可变全局（画像件累加器为 recorder 实例字段，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`PhonMark2` / `ToneMark2` / `ZhuMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'phon|pinyin|tone|zhuyin|bopomofo'
```

开写前原文输出摘记：

```
core/src/main/java/io/legado/app/core/a2/pinyin2
core/src/main/java/io/legado/app/core/text/layout/colophon
core/src/main/java/io/legado/app/core/text/layout/duotone
core/src/test/java/io/legado/app/core/a2/pinyin2
core/src/test/java/io/legado/app/core/text/layout/colophon
core/src/test/java/io/legado/app/core/text/layout/duotone
```

源码树无 `phon2` / `tone2` / `zhuyin2` 命名目录；`colophon` / `duotone` 为排版体例与双色映射，词面撞名、语义无关，且落在禁令范围 `core/text` 内，本单不触碰。本单落地后复跑 ① 出现的 `phon2` / `tone2` / `zhuyin2` 目录即本单自身产物。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Pinyin|Phonetic|Tone|Zhuyin|Bopomofo)' core app
```

同域语义命中摘记（逐行留痕）：`a2/pinyin2/Convert.kt`（`CharPinyin`）、`a2/pinyin2/PinyinStats.kt`（`PinyinStats` / `PinyinStatsRecorder`）、`a2/complete2/CompleteScorer.kt`（拼音打分）、`core/reading/notes/PhoneticIndex.kt`（`PhoneticScheme` / `Phonetic` / `PhoneticIndex`）、`core/dict/ci/CiPinyinIndex.kt`（`CiPinyinIndex`）、`core/lang/PolyphoneResolver.kt`（多音字邻接回执）。词面撞名但语义无关：`a2/verse2/Tone.kt`（平仄 `ToneKind`）、`core/lexicon/rhyme2/Tone.kt`（韵部 `Tone2`）、`core/chronicle/LuliTemperament.kt`（乐律 `enum Tone`）；`core/render/AmbientToneContract.kt`、`core/text/layout/duotone/TextRole.kt`、`core/text/layout/waterprint/Ink.kt` 等为渲染 / 墨色明度枚举，落在禁令范围，仅留痕。

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|complete|search)/'
```

原文输出摘记：HEAD 内无 `a2/phon2`、`a2/tone2`、`a2/zhuyin2` 路径；邻近命中为 `a2/pinyin2/{Convert,PinyinStats,Syllable}.kt`、`a2/complete2/{CompleteScorer,CompleteStats2,Model}.kt`、`a2/verse2/Tone.kt`、`a2/rhyme2/*` 与 `core/search/*`。复核命令 `git ls-tree HEAD | grep -iE 'a2/(phon2|tone2|zhuyin2)/'` 原文无命中，`exit=1`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(phon|tone|zhuyin)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径（分支存在，非缺失）。

### 查重判定

- ① 源码目录干净；② 类名邻近命中既有拼音转换 / 打分 / 注音索引 / 多音字与平仄韵部枚举；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 11 项：
  1. `core/src/main/java/io/legado/app/core/a2/pinyin2/Convert.kt`（汉字转拼音 `CharPinyin` 对照）
  2. `core/src/main/java/io/legado/app/core/a2/pinyin2/PinyinStats.kt`（拼音画像 `PinyinStats` 对照）
  3. `core/src/main/java/io/legado/app/core/a2/pinyin2/Syllable.kt`（音节拼合校验 `SyllableOutcome` 对照）
  4. `core/src/test/java/io/legado/app/core/a2/pinyin2/Pinyin2Test.kt`（既有拼音单测对照）
  5. `core/src/main/java/io/legado/app/core/a2/complete2/CompleteScorer.kt`（拼音打分对照，本单不同域）
  6. `core/src/main/java/io/legado/app/core/reading/notes/PhoneticIndex.kt`（注音索引 `Phonetic` 对照）
  7. `core/src/main/java/io/legado/app/core/dict/ci/CiPinyinIndex.kt`（词牌拼音索引对照）
  8. `core/src/main/java/io/legado/app/core/lang/PolyphoneResolver.kt`（多音字邻接回执对照）
  9. `core/src/main/java/io/legado/app/core/a2/verse2/Tone.kt`（平仄 `ToneKind` 词面撞名对照）
  10. `core/src/main/java/io/legado/app/core/lexicon/rhyme2/Tone.kt`（韵部 `Tone2` 词面撞名对照）
  11. `core/src/main/java/io/legado/app/core/chronicle/LuliTemperament.kt`（乐律 `enum Tone` 词面撞名对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/phon2/`

辅助件 `Model.kt`：

- `enum class PhonMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class Syllable2(val raw, normalized, onset, final, start, end, afterApostrophe, vowelInferred, mark, note)`
- `data class SplitResult2(val syllables, segmentCount, invalidCount, apostropheCount, inferredCount)`

辅助件 `Normalizer2.kt`：

- `internal object PhonTables2`：`ONSETS` / `FINALS` / `UMLAUT_ONSETS` / `CANONICAL` 不可变常量表
- `object Normalizer2 { data class NormOutcome2(normalized, inferredUmlaut); fun normalize(body: String): NormOutcome2; fun decompose(syllable: String): Pair<String,String> }` —— v→ü 确定性归一；j/q/x/y 后 u 推定 ü 记推定；字面 ü 保留

核心件 `Splitter2.kt`：

- `object Splitter2 { fun split(raw: String): SplitResult2 }` —— 最长前缀切分；隔音符 `'` 强制前界；尾调数字保留在 raw；拼不上的字符逐字落 INVALID；缺字母体的数字占位标 CLAMPED；空白为分隔符跳过

统计画像件 `PhonStats2.kt`：

- `data class PhonStats2(splitCount, syllableCount, invalidCount, apostropheCount, inferredCount, clampedCount)`；`companion object { val Empty: PhonStats2 }`
- `class PhonStats2Recorder { fun recordSplit(result: SplitResult2); fun snapshot(): PhonStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/tone2/`

辅助件 `Model.kt`：

- `enum class ToneMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ToneReading2(val base, originalTone, tone, digitForm, diacriticForm, sandhi, mark, note)`
- `data class ToneResult2(val readings, readingCount, invalidCount, assumedCount, sandhiCount)`

辅助件 `Transcriptor2.kt`：

- `object Transcriptor2 { fun decodeDiacritic(token: String): Pair<String,Int>?; fun placeMark(base: String, tone: Int): String; fun digitForm(base: String, tone: Int): String }` —— 调号落位 a/o/e 优先、iu/ui 落后者；轻声与缺失不标；数字 ↔ 符号双向互转

核心件 `ToneKernel2.kt`：

- `object ToneKernel2 { fun annotate(raw: String): ToneResult2 }` —— 先认调号再认尾调数字；缺失声调记 ASSUMED（-1）；越界数字钳到 [0,4] 标 CLAMPED；非法字符标 INVALID；变调标注三条规则：上声+上声首字变二声、「一」遇四声变二声遇其余变四声、「不」遇四声变二声

统计画像件 `ToneStats2.kt`：

- `data class ToneStats2(annotateCount, plainCount, assumedCount, clampedCount, invalidCount, neutralCount, sandhiCount)`；`companion object { val Empty: ToneStats2 }`
- `class ToneStats2Recorder { fun recordResult(result: ToneResult2); fun snapshot(): ToneStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/zhuyin2/`

辅助件 `Model.kt`：

- `enum class ZhuMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ZhuPair2(val source, mapped, pinyin, zhuyin, tone, mark, note)`
- `data class ZhuMapResult2(val pairs, pairCount, invalidCount, assumedCount)`

辅助件 `ZhuTable2.kt`：

- `object ZhuTable2 { val ZHUYIN_TO_PINYIN: Map<String,String>; fun zhuyinOf(pinyin: String): String?; fun pinyinOf(zhuyin: String): String?; fun toneSymbol(tone: Int): String; fun toneOfMark(mark: Char): Int? }` —— 拼音 ↔ 注音双向不可变表；一声不标，二声 ˊ，三声 ˇ，四声 ˋ，轻声 ·

核心件 `ZhuMapper2.kt`：

- `object ZhuMapper2 { fun toZhuyin(pinyinToken: String, tone: Int): ZhuPair2; fun toPinyin(zhuyinToken: String): ZhuPair2; fun mapSentence(raw: String, toZhuyin: Boolean): ZhuMapResult2 }` —— 双向查表；调号缀在注音符号之后；表外组合标 INVALID；声调缺失挂 ASSUMED；越界数字钳到边界标 CLAMPED

统计画像件 `ZhuStats2.kt`：

- `data class ZhuStats2(mapCount, pairCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: ZhuStats2 }`
- `class ZhuStats2Recorder { fun recordResult(result: ZhuMapResult2); fun snapshot(): ZhuStats2 }`

## §45 条测试清单

### phon2 · `Phon2Test.kt`（15）

1. `singleSyllablePlain` —— 正常：单音节命中，声母 zh、韵母 ong 拆对，PLAIN。
2. `twoSyllablesGreedy` —— 正常：连续串最长前缀切成 zhong / guo，顺序不变。
3. `apostropheForcesBoundary` —— 正常：隔音符强制前界，后音节记 afterApostrophe，隔音符计数 1。
4. `vNormalizedToUmlaut` —— 正常：v 确定性转写 ü（nü），不记推定。
5. `uAfterJInferredUmlaut` —— 推定：j 后 u 按 ü 推定归一（jü），ASSUMED，vowelInferred 真。
6. `literalUmlautKept` —— 正常：字面 ü 原样保留，PLAIN。
7. `onsetFinalDecompose` —— 正常：翘舌声母 sh 与韵母 ui 正确拆分。
8. `emptyStringReturnsEmpty` —— 边界：空串返空结果，不产占位音节。
9. `trailingDigitRetainedInRaw` —— 边界：尾调数字保留在 raw，不参与字母体匹配。
10. `caseInsensitive` —— 边界：大小写不敏感，归一到小写。
11. `whitespaceTrimmed` —— 边界：首尾空白剥离后再切分。
12. `apostropheOnlyCountsBoundary` —— 边界：纯隔音符只记边界，不产音节。
13. `digitOnlyClamped` —— 钳制：缺字母体的数字占位标 CLAMPED。
14. `unknownLettersInvalidThenRecover` —— 非法：拼不上的起首字符落 INVALID，后续合法音节照常命中。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：累加器对账轮次 / 音节 / 非法 / 隔音符 / 推定 / 钳制；Empty 基线全零。

### tone2 · `Tone2Test.kt`（15）

1. `digitTonePlain` —— 正常：数字标法解析三声，符号标法落位 a（hǎo）。
2. `explicitNeutral` —— 正常：轻声补 0，符号标法不标调号。
3. `diacriticDecode` —— 正常：符号标法反解字母体与三声，回写数字标法 hao3。
4. `diacriticVowelPriority` —— 正常：调号优先落 o（guó）。
5. `sandhiThirdToSecond` —— 变调：上声+上声首字变二声（ní），标 sandhi，次字不动。
6. `yiBeforeFourthToSecond` —— 变调：「一」遇四声变二声（yí）。
7. `buBeforeFourthToSecond` —— 变调：「不」遇四声变二声（bú）。
8. `yiBeforeLevelToFourth` —— 变调：「一」遇非四声变四声（yì）。
9. `missingToneAssumed` —— 推定：未带声调标 ASSUMED，原始声调 -1，不补实调值。
10. `overflowDigitClamped` —— 钳制：声调数字高于 4 钳到 4，CLAMPED。
11. `emptyStringReturnsEmpty` —— 边界：空串返空结果。
12. `whitespaceSplitOrder` —— 边界：空白分隔音节，顺序与原串一致。
13. `neutralDiacriticPlainVowel` —— 边界：轻声符号标法为原元音，不加调号。
14. `illegalLetterInvalid` —— 非法：字母体含非拼音字符，标 INVALID。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：累加器对账轮次 / 三态分桶 / 轻声 / 变调；Empty 基线全零。

### zhuyin2 · `Zhuyin2Test.kt`（15）

1. `pinyinToZhuyinPlain` —— 正常：拼音三声映射注音，调号 ˇ 缀符号后（ㄋㄧˇ）。
2. `pinyinToZhuyinSecondTone` —— 正常：二声调号 ˊ 落位（ㄍㄨㄛˊ）。
3. `pinyinToZhuyinNeutral` —— 正常：轻声调号 · 缀符号后（ㄇㄚ·）。
4. `zeroOnsetMapping` —— 正常：零声母音节命中表内（ㄧㄝˋ）。
5. `reverseZhuyinToPinyin` —— 正常：注音反查拼音，尾调数字回写 ni3。
6. `reverseNeutral` —— 正常：轻声注音反查补 0（ma0）。
7. `reverseRoundTrip` —— 往返：注音 → 拼音 → 注音结果一致（ㄏㄠˇ）。
8. `missingToneAssumed` —— 推定：拼音缺声调按缺失挂接，不标调号（ㄇㄚ）。
9. `reverseMissingAssumed` —— 推定：注音未带调号反查，记 ASSUMED。
10. `invalidComboInvalid` —— 非法：拼合不上的注音组合与表外拼音音节均判 INVALID。
11. `overflowToneClamped` —— 钳制：声调数字高于 4 钳到 4，CLAMPED（ㄇㄚˋ）。
12. `sentenceMappingOrder` —— 边界：整串拼音 → 注音，顺序与原串一致。
13. `reverseSentence` —— 边界：整串注音 → 拼音，尾调数字回写。
14. `firstToneNoMark` —— 边界：一声不标调号，缀符为空。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：累加器对账轮次 / 条目 / 三态分桶；Empty 基线全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（15 个文件；静态扫描无平台类型引用、无未用导入，实跑待 CI）
✓ core 纯净：12 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；PLAIN 为正常态，ASSUMED / CLAMPED / INVALID 为三态收口）：

- `PLAIN`：正常命中。phon2 最长前缀命中合法音节、元音按表内口径归一；tone2 声调数字 / 调号解析与变调规则按口径命中；zhuyin2 双向表内命中。
- `ASSUMED`：兜底 / 推定。phon2 j/q/x/y 后书写 u 按 ü 推定归一；tone2 输入未带声调，按缺失推定不猜实调值；zhuyin2 声调缺失按缺失挂接，注音未带调号反查同此。
- `CLAMPED`：越界 / 占位收口。phon2 缺字母体的声调数字占位、超长字母体钳到边界；tone2 声调数字越出 [0,4] 钳到最近边界；zhuyin2 声调越界钳到边界值。
- `INVALID`：非法输入 / 未消解情形。phon2 拼不上的字符逐字占位；tone2 字母体含非拼音字符；zhuyin2 表外组合（含拼合不上的声母韵母搭配）。非法回执占位（空串 / 原字符回落），不进正式排版与渲染口径。

体例标记与三态正交：`Syllable2.onset/final` 是音节切分体，`ToneReading2.originalTone/tone` 是声调位次，`ZhuPair2.pinyin/zhuyin` 是映射双侧，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参拼音串 / 音节 token / 注音 token，出参只读回执；上层注音展示、声调标注、检索分词只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 `pinyin2` 汉字转拼音、`complete2` 拼音打分、`reading/notes` 注音索引、`dict/ci` 词牌拼音索引、`lang` 多音字解析无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：汉字读音反查与多音字首选归上层数据件，phon2 只做音节边界与元音归一；变调口语惯例（如轻声叠词、儿化）归上层语料件，tone2 只钉三条确定性规则；全量音节与异读归上层数据包，zhuyin2 只做双向查表与调号落位。
- 三阶（长期维护）：合法音节族、声母韵母表、调号落位优先级、变调规则、双向映射表均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空串、纯隔音符、纯数字、首尾空白、大小写、v 代写、字面 ü、j/q/x/y 后 u、非法字符、缺声调、越界数字、表外组合、双向往返均有显式口径，不留空白态与崩溃路径；越界取值在渲染前先做边界收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- phon2 内置常用音节族为精简表，未覆盖全部 rare syllable 与异读；未做连写歧义消歧（如无隔音符时 `xian` 类串的两可切分），最长前缀为唯一口径。
- tone2 未覆盖「一」叠词轻声、儿化变调、连续上声链三段以上的递归变调；未做轻声两读与实词轻声辨析。
- zhuyin2 双向表为常用音节精选集，未收全部音节；未提供注音符号字体回退与竖排位置排版，调号位置仅给缀符口径。

---

域: core/a2/phon2,core/a2/tone2,core/a2/zhuyin2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W362 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 11
