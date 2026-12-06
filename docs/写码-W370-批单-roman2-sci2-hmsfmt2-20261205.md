# 写码 W370 · 批单三包：romanx2 / sci2 / hmsfmt2

- 单号：W370（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有同域实现并存
- 口径纠偏：派单第一包原名 `roman2/`，该目录已被 W368 占用并落盘四件一测，本单不复用该目录；第一包改道 `romanx2/`，语义照原派单（1–3999 互转、标准减法记法、超界与非标准标注），既有 `roman2/` 不删、不改、不判废。

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（罗马串与整数值、科学形尾数 / 指数 / 符号、时分秒段位与总秒数、三态分桶计数）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`RomanxMark2` / `SciMark2` / `HmsMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'roman|sci|hms|format2|fmt'
```

开写前源码树命中（剔除 `app/build` 构建产物中间目录后）：

```
core/src/main/java/io/legado/app/core/a2/numfmt2
core/src/main/java/io/legado/app/core/a2/roman2
core/src/test/java/io/legado/app/core/a2/numfmt2
core/src/test/java/io/legado/app/core/a2/roman2
```

开写前源码树无 `romanx2` / `sci2` / `hmsfmt2` 命名目录；本单落盘后重跑 ① 命中新增 `romanx2`、`sci2`、`hmsfmt2` 六个目录（main + test 各三），均为本单新建。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Roman|Scientific|TimeFormat|Duration)' core app
```

原文输出：

```
core/src/main/java/io/legado/app/core/a2/duration2/DurationStats2.kt:19:data class DurationStats2(
core/src/main/java/io/legado/app/core/a2/duration2/DurationStats2.kt:40:class DurationStats2Recorder {
core/src/main/java/io/legado/app/core/a2/hier2/Model.kt:20:enum class HierKind2 { ARABIC_DOT, CHINESE_DUN, PAREN_CHINESE, CIRCLED, ROMAN, NONE }
core/src/main/java/io/legado/app/core/a2/roman2/Model.kt:13:enum class RomanMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }
core/src/main/java/io/legado/app/core/a2/roman2/Model.kt:16:enum class RomanIssueKind2 {
core/src/main/java/io/legado/app/core/a2/roman2/Model.kt:30:data class RomanIssue2(
core/src/main/java/io/legado/app/core/a2/roman2/Model.kt:44:data class RomanOut2(
core/src/main/java/io/legado/app/core/a2/roman2/RomanStats2.kt:17:data class RomanStats2(
core/src/main/java/io/legado/app/core/a2/roman2/RomanStats2.kt:56:class RomanStats2Recorder {
core/src/main/java/io/legado/app/core/perf/FrameBudgetAllocator.kt:195:        data class InvalidFrameDuration(
core/src/main/java/io/legado/app/core/text/layout/pagenum/Roman.kt:13:data class Roman(
core/src/test/java/io/legado/app/core/a2/duration2/Duration2Test.kt:15:class Duration2Test {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:14:class Roman2Test {
core/src/test/java/io/legado/app/core/text/layout/pagenum/RomanTest.kt:13:class RomanTest {
app/src/test/java/io/legado/app/ui/about/ReadRecordDurationTest.kt:6:class ReadRecordDurationTest {
```

词面撞名但语义无关者不收：`perf/FrameBudgetAllocator.InvalidFrameDuration`（帧时长内部结构）、`app/ui/about/ReadRecordDurationTest`（阅读记录时长测试，属禁碰区词面撞名）、`hier2.HierKind2.ROMAN`（层级编号枚举标记位）。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(toRoman|fromRoman|scientific|parseHms|formatHms)' core app
```

原文输出：

```
core/src/main/java/io/legado/app/core/a2/numfmt2/NumFmtCore2.kt:78:    private fun formatScientific(bd: BigDecimal, decimals: Int): String {
core/src/main/java/io/legado/app/core/a2/numfmt2/NumFmtStats2.kt:65:    fun record(out: FmtOut2, scientific: Boolean) {
core/src/main/java/io/legado/app/core/a2/roman2/RomanCore2.kt:16:    fun toRoman(n: Int): RomanOut2 {
core/src/test/java/io/legado/app/core/a2/numfmt2/NumFmt2Test.kt:75:    fun scientificNotation() {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:18:    fun toRoman1994() {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:27:    fun toRoman58() {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:35:    fun toRoman3999UpperBound() {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:44:    fun toRoman1LowerBound() {
core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt:99:    fun toRomanSubtractiveEdges() {
```

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(roman|sci|hmsfmt)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 目录避让核验（口径纠偏两条命令原文）

命令 A：

```
ls core/src/main/java/io/legado/app/core/a2/roman2
```

原文输出（恰好 4 个 W368 原文件，本单一个字节未改）：

```
Model.kt
RomanCore2.kt
RomanRules2.kt
RomanStats2.kt
```

命令 B：

```
grep -rn 'package io.legado.app.core.a2.roman' core/src/main/java/io/legado/app/core/a2/romanx2
```

原文输出（4 行包声明均为 `romanx2`，无回指 `roman2`）：

```
core/src/main/java/io/legado/app/core/a2/romanx2/Model.kt:1:package io.legado.app.core.a2.romanx2
core/src/main/java/io/legado/app/core/a2/romanx2/RomanxCore2.kt:1:package io.legado.app.core.a2.romanx2
core/src/main/java/io/legado/app/core/a2/romanx2/RomanxRules2.kt:1:package io.legado.app.core.a2.romanx2
core/src/main/java/io/legado/app/core/a2/romanx2/RomanxStats2.kt:1:package io.legado.app.core.a2.romanx2
```

### 查重判定

- ① 源码目录开写前无本单三包命名；② 类名邻近命中既有罗马 / 科学计数 / 时长 / 时间标签实现；③ 符号层邻近命中既有 `toRoman` 与私有 `formatScientific`；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 14 项：
  1. `core/src/main/java/io/legado/app/core/a2/roman2/Model.kt`（W368 同域实现，并存不判废）
  2. `core/src/main/java/io/legado/app/core/a2/roman2/RomanCore2.kt`（W368 罗马互转对照）
  3. `core/src/main/java/io/legado/app/core/a2/roman2/RomanRules2.kt`（W368 减法形规则对照）
  4. `core/src/main/java/io/legado/app/core/a2/roman2/RomanStats2.kt`（W368 画像计数对照）
  5. `core/src/test/java/io/legado/app/core/a2/roman2/Roman2Test.kt`（W368 单测对照）
  6. `core/src/main/java/io/legado/app/core/a2/numfmt2/NumFmtCore2.kt`（科学计数通路对照）
  7. `core/src/main/java/io/legado/app/core/a2/numfmt2/NumFmtRules2.kt`（舍入 / 分组规则对照）
  8. `core/src/main/java/io/legado/app/core/a2/numfmt2/NumFmtStats2.kt`（科学计数通路计数对照）
  9. `core/src/main/java/io/legado/app/core/a2/duration2/IntervalCalc.kt`（时长区间算术对照）
  10. `core/src/main/java/io/legado/app/core/a2/duration2/Model.kt`（时长回执结构对照）
  11. `core/src/main/java/io/legado/app/core/a2/timelabel2/TimeLabeler.kt`（时间标签格式化对照）
  12. `core/src/main/java/io/legado/app/core/a2/timer2/TimerWheel2.kt`（时间轮刻度对照）
  13. `core/src/main/java/io/legado/app/core/a2/timeline2/Snap.kt`（时间轴对齐对照）
  14. `core/src/main/java/io/legado/app/core/text/layout/pagenum/Roman.kt`（Legado 排版层罗马页码对照，禁碰区）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/romanx2/`

辅助件 `Model.kt`：

- `enum class RomanxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class RomanxIssueKind2 { EMPTY, ILLEGAL_CHAR, BAD_SUBTRACT, OUT_OF_RANGE, ZERO_OR_NEG }`
- `data class RomanxIssue2(val kind: RomanxIssueKind2, val at: Int, val detail: String)`
- `data class RomanxOut2(val raw: String, val value: Int?, val text: String?, val mark: RomanxMark2, val issue: RomanxIssue2?)`

规则件 `RomanxRules2.kt`：

- `const val MIN: Int = 1` / `const val MAX: Int = 3999`
- `val CHAR_VALUES: Map<Char, Int>`（I/V/X/L/C/D/M 位值表）
- `val GREEDY_TABLE: List<Pair<Int, String>>`（含 CM/CD/XC/XL/IX/IV 减法对子）
- `val CANONICAL: Regex`（经典规范形正则）
- `fun charValue(ch: Char): Int?`
- `fun accumulate(upper: String): Int`
- `fun greedyBuild(n: Int): String`

核心件 `RomanxCore2.kt`：

- `fun toRoman(n: Int): RomanxOut2` —— ≤0 判 INVALID（ZERO_OR_NEG）；>3999 钳制到 3999 标 CLAMPED；区间内贪心拼串并往返回查
- `fun parse(text: String): RomanxOut2` —— 大小写不敏感、首尾空白推定；非法字符 / 非规范减法形 / 越界值返 INVALID
- `fun isValid(text: String): Boolean`

统计画像件 `RomanxStats2.kt`：

- `data class RomanxStats2(rounds, convertedCount, parsedCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: RomanxStats2 }` 与 `fun snapshot(...)`
- `class RomanxStats2Recorder { fun recordConvert(out: RomanxOut2); fun recordParse(out: RomanxOut2); fun snapshot(): RomanxStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/sci2/`

辅助件 `Model.kt`：

- `enum class SciMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class SciIssueKind2 { EMPTY, ILLEGAL_CHAR, BAD_SHAPE, BAD_EXPONENT, NON_FINITE, OUT_OF_RANGE }`
- `data class SciIssue2(val kind: SciIssueKind2, val at: Int, val detail: String)`
- `data class SciOut2(val raw: String, val mantissa: Double?, val exponent: Int?, val sign: Int, val text: String?, val mark: SciMark2, val issue: SciIssue2?)`

规则件 `SciRules2.kt`：

- `const val MAX_SIGNIFICANT: Int = 15` / `const val EXP_DIGIT_LIMIT: Int = 4`
- `fun roundSignificant(bd: BigDecimal, sig: Int): BigDecimal`
- `fun normalize(bd: BigDecimal, sig: Int = 0): Pair<BigDecimal, Int>`
- `fun canonicalText(mantissa: BigDecimal, exponent: Int, sign: Int): String`
- `fun zeroSignOf(rawMantPart: String): Int`

核心件 `SciCore2.kt`：

- `fun parse(text: String, sigDigits: Int = 0): SciOut2` —— `d.dddE±n` 解析；小写 e / 首尾空白 / 裸十进制推定；有效位舍入；超有限范围钳制 ±MAX_VALUE；负零符号保留
- `fun format(value: Double, sigDigits: Int = 3): SciOut2` —— 有限值生成规范科学形；NaN / Infinity 判 NON_FINITE
- `fun isValid(text: String): Boolean`

统计画像件 `SciStats2.kt`：

- `data class SciStats2(rounds, parseCount, formatCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: SciStats2 }` 与 `fun snapshot(...)`
- `class SciStats2Recorder { fun recordParse(out: SciOut2); fun recordFormat(out: SciOut2); fun snapshot(): SciStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/hmsfmt2/`

辅助件 `Model.kt`：

- `enum class HmsMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class HmsIssueKind2 { EMPTY, ILLEGAL_CHAR, BAD_SHAPE, BAD_RANGE }`
- `data class HmsIssue2(val kind: HmsIssueKind2, val at: Int, val detail: String)`
- `enum class HmsStyle2 { AUTO, SS, MM_SS, HH_MM_SS, D_HH_MM_SS }`
- `data class HmsOut2(val raw: String, val days: Int?, val hours: Int?, val minutes: Int?, val seconds: Int?, val totalSeconds: Long?, val text: String?, val negative: Boolean, val mark: HmsMark2, val issue: HmsIssue2?)`

规则件 `HmsRules2.kt`：

- 常量 `SECONDS_PER_MINUTE / SECONDS_PER_HOUR / SECONDS_PER_DAY / SUB_HOUR_MAX`
- `fun pad2(n: Int): String`
- `fun allDigits(seg: String): Boolean`
- `fun clampSubHour(v: Int): Int`
- `fun decompose(totalSeconds: Long): Decomposed`
- `data class Decomposed(days, hours, minutes, seconds)`

核心件 `HmsCore2.kt`：

- `fun parse(text: String): HmsOut2` —— 0/1/2/3 段分别推定 ss / mm:ss / hh:mm:ss / d:hh:mm:ss；空白 / 正号 / 负号推定；分秒越界夹回 0..59；非法串下标留痕
- `fun format(totalSeconds: Long, style: HmsStyle2 = HmsStyle2.AUTO): HmsOut2` —— 零填位规范形；AUTO 按时长量级选档；负总秒数留负号
- `fun isValid(text: String): Boolean`

统计画像件 `HmsFmtStats2.kt`：

- `data class HmsFmtStats2(rounds, parseCount, formatCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: HmsFmtStats2 }` 与 `fun snapshot(...)`
- `class HmsFmtStats2Recorder { fun recordParse(out: HmsOut2); fun recordFormat(out: HmsOut2); fun snapshot(): HmsFmtStats2 }`

## §45 条测试清单

### romanx2 · `Romanx2Test.kt`（15）

1. `toRoman1994` —— 正常：1994 → MCMXCIV，值 1994，PLAIN。
2. `toRoman58` —— 正常：58 → LVIII，累加形无减法对。
3. `toRoman3999UpperBound` —— 边界：上界 3999 → MMMCMXCIX，PLAIN。
4. `toRoman1LowerBound` —— 边界：下界 1 → I。
5. `parseXII` —— 正常：XII 解析 12，规范大写 PLAIN。
6. `parseMCMLXXXIV` —— 正常：MCMLXXXIV 解析 1984。
7. `parseLowercaseIsAssumed` —— 推定：`xii` 按大小写不敏感接受，回执 XII，ASSUMED。
8. `roundTripConsistent` —— 正常：1666 → MDCLXVI，解析回原数 1666。
9. `parseSubtractiveIV` —— 正常：减法对 IV = 4。
10. `parseSubtractiveCMXC` —— 正常：CMXC = 900 + 90 = 990。
11. `toRomanSubtractiveEdges` —— 边界：六组减法对 4/9/40/90/400/900 落位 IV/IX/XL/XC/CD/CM。
12. `parseMMMThousandBound` —— 边界：MMM = 3000，千位累加上限。
13. `emptyAndBlankInvalid` —— 非法：空串与纯空白判 EMPTY。
14. `illegalFormsInvalid` —— 非法：ABC 非法字符；VX 减位违规；IIII 连写超三次；`isValid("VX")` 为 false。
15. `zeroNegOverflowAndStats` —— 非法 / 钳制：0 与 -7 判 INVALID；4000 钳制 3999（MMMCMXCIX）；累加器对账轮次 / 转罗马 / 解析 / 三态分桶；Empty 全零。

### sci2 · `Sci2Test.kt`（15）

1. `parsePlainMantissaExponent` —— 正常：3.14E+2 → 尾数 3.14、指数 2、符号 +1、形 3.14E+2，PLAIN。
2. `parseLowercaseEIsAssumed` —— 推定：`3.14e2` 标 ASSUMED，回执规范大写形 3.14E+2。
3. `parseSurroundingWhitespaceAssumed` —— 推定：首尾空白剥离，标 ASSUMED，形 2.5E+1。
4. `parseNegativeMantissa` —— 正常：-6.02E+23，符号 -1、尾数 -6.02、指数 23。
5. `parsePositivePlusSign` —— 正常：+1.5E0，符号 +1、指数 0，PLAIN。
6. `parseNegativeZeroKept` —— 边界：-0.0E+0 保留负号，sign = -1，形 -0.0E+0。
7. `formatPlainNormalize` —— 正常：314.0 按 3 位有效位生成 3.14E+2。
8. `formatSmallNormalize` —— 正常：0.000123 归一 1.23E-4。
9. `parseSignificantDigitsRounding` —— 边界：3.14159 定标 3 位有效位舍入 3.14。
10. `parseIntegerMantissa` —— 正常：5E3 → 尾数 5.0、指数 3、形 5.0E+3，PLAIN。
11. `parseBareDecimalAssumed` —— 推定：裸十进制 12.5 无指数段，按指数 0 推定，归一 1.25E+1。
12. `parseOverflowClamped` —— 钳制：9.9E999 超有限范围，钳制 +MAX_VALUE，OUT_OF_RANGE。
13. `emptyBlankInvalid` —— 非法：空串与纯空白判 EMPTY。
14. `illegalFormsInvalid` —— 非法：abc 非法字符；3.14E 指数残缺；1.2E+xx 指数非数字；1.2.3E1 小数点重复。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：轮次 / 解析 / 生成与三态分桶对账；Empty 全零；生成→解析往返 314.0。

### hmsfmt2 · `HmsFmt2Test.kt`（15）

1. `parseSecondsPlain` —— 正常：45 → 总秒 45，形 45，PLAIN。
2. `parseMinuteSecondPlain` —— 正常：03:25 → 3 分 25 秒，总秒 205。
3. `parseHourMinuteSecondPlain` —— 正常：01:02:03 → 1 时 2 分 3 秒，总秒 3723。
4. `parseDayHourMinuteSecond` —— 正常：2:01:02:03 → 2 天 1 时 2 分 3 秒，总秒 176523。
5. `parseSurroundingWhitespaceAssumed` —— 推定：首尾空白剥离，总秒 750，ASSUMED。
6. `parseNegativeDuration` —— 边界：-02:03 总秒 -123，negative 留真，ASSUMED。
7. `clampSecondsOverflow` —— 钳制：秒段 75 夹回 59，总秒 59，BAD_RANGE 留痕。
8. `clampMinutesOverflow` —— 钳制：分段 61 夹回 59，总秒 3540，CLAMPED。
9. `parsePlusSignAssumed` —— 推定：+01:10 按推定接受，总秒 70，ASSUMED。
10. `formatSecondsAuto` —— 生成：45 秒 AUTO 选秒档，形 45，PLAIN。
11. `formatMinuteSecond` —— 生成：205 秒显式 mm:ss 档 → 03:25。
12. `formatHourMinuteSecond` —— 生成：3723 秒显式 hh:mm:ss 档 → 01:02:03。
13. `formatDayHourMinuteSecond` —— 生成：176523 秒显式 d:hh:mm:ss 档 → 2:01:02:03。
14. `illegalShapesInvalid` —— 非法：空串 EMPTY；ab:cd 非数字下标 0；五段冒号 BAD_SHAPE；12: 空时间段 BAD_SHAPE。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 计数：轮次 / 解析 / 生成与三态分桶对账；Empty 全零；生成→解析往返 205 秒。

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

- `PLAIN`：正常命中。romanx2 规范大写罗马串互转正常；sci2 规范 `d.dddE±n` 大写形；hmsfmt2 段位齐全、分秒在界内的直出时间串。
- `ASSUMED`：兜底 / 推定。romanx2 原文小写或带首尾空白，按不区分大小写 / 去空白推定；sci2 小写 e、首尾空白、裸十进制（无指数段按指数 0 推定）；hmsfmt2 首尾空白、显式正号、整段负号（带符号时长按推定接受，总秒数留负）。
- `CLAMPED`：越界 / 偏短收口。romanx2 整数超 3999 夹回 3999；sci2 解析值超 Double 有限范围钳制 ±MAX_VALUE；hmsfmt2 分 / 秒段超 59 夹回 0..59，被夹段与总秒数留痕。
- `INVALID`：非法输入 / 不可算口径。romanx2 空串、非法字符、非规范减法形（IIII / VX / IC 等）、解析值越界、入参 ≤0；sci2 空串、非法字符、尾数缺数字、指数段残缺 / 非数字、NaN / Infinity 字面量；hmsfmt2 空串、段内非数字、冒号段数超 0..3、空时间段。非法回执占位（null 值 / 0 值 / 空文本），不进正式排序与渲染口径。

体例枚举与三态标记正交：`HmsStyle2` 是输出档位选择，`Decomposed` 是拆解结构值，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参为数值或时间串、出参只读回执；上层章节编号、数值标注、时长展示只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` / `x2` 后缀，与 W368 `roman2`、`numfmt2`、`duration2`、`timelabel2`、`timer2`、`timeline2` 及排版层 `pagenum/Roman.kt` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，romanx2 只做罗马编号互转与减法形校验；数值科学形标注归上层数值件，sci2 只做尾数 / 指数归一与有效位舍入；钟点与时长展示归上层时间件，hmsfmt2 只做段位解析、零填位与越界夹取。
- 三阶（长期维护）：罗马位值表与减法对子、科学形有效位上限与指数位数上限、时间单位常量与档位口径均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：1–3999 上下界、六组减法对、小写 / 空白推定、负零区分、裸十进制推定、指数残缺 / 非数字、超有限范围钳制、秒 / 分 / 时 / 天四段、负时长、分秒越界夹回、空段与段数越界均有显式口径，不留空白态与崩溃路径；除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- romanx2 未提供千分位扩展记号（横线乘千）、未做小写变体持久化输出；sci2 未提供二进制 / 十六进制科学形、未做指数字段上下界可配；hmsfmt2 未提供毫秒段、未做闰秒与跨日钟点差口径（跨日间隔归 `duration2` 对照包）。

---

域: core/a2/romanx2,core/a2/sci2,core/a2/hmsfmt2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W370 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 14
