# 写码-W368-批单-roman2-numfmt2-nparse2-20261205

## §件头结论

单号 W368，批单制一单三包，在 `core/src/main/java/io/legado/app/core/a2/` 下新建三个互不 import 的纯算内核包：`roman2/`（罗马数字标准互转与减法形校验）、`numfmt2/`（千分位分组、小数位与舍入档、科学计数、分组宽度可配）、`nparse2/`（单位后缀万/亿/k/M、百分比、区间 a~b、溢出与空串标注）。每包结构为核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test，三包合计生产件 12、测试件 3，测试 `@Test` 共 45 条（每包 15，正例 / 边界 / 非法各有）。纯 Kotlin 标准库 + `java.math` + JUnit 4，main 内 `import android.` / `androidx.` / `io.legado.app.ui` 命中 0；无 IO、无线程、无可变全局；三态 assumed / clamped / invalid 以枚举承载；未使用 `String.format`，舍入与分隔符全部显式给定。本单未改既有 `.kt`，未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`；未跑本地编译，未做 git 写，未联网。

## §查重记录

开写前按派单四条命令原文执行，命中同域语义一律加 `2` 后缀并存，判废恒 0、禁删禁跳过。

### 闸 ① 目录名扫描

命令原文：

```
find core app -type d | grep -iE 'roman|numfmt|nparse|numberformat'
```

开写前原文输出：空（grep exit=1，无目录命中）。

### 闸 ② 类名扫描

命令原文：

```
grep -rn --include=*.kt -iE 'class .*(Roman|NumFmt|NumberFormat|NumberParser)' core app
```

开写前命中（对照组，均未改动）：

- `core/src/main/java/io/legado/app/core/text/layout/pagenum/Roman.kt:13` `data class Roman(` —— 排版页码层的整数 / 罗马互转，属禁碰域 `core/text`；其解析只做位值加减，不做减法形规范校验，且无三态回执。
- `core/src/test/java/io/legado/app/core/text/layout/pagenum/RomanTest.kt:13` `class RomanTest` —— 上述页码层件的对应测试。
- `core/src/main/java/io/legado/app/core/a2/hier2/Model.kt:20` `enum class HierKind2 { ARABIC_DOT, CHINESE_DUN, PAREN_CHINESE, CIRCLED, ROMAN, NONE }` —— 层级序号形态枚举常量，仅借 ROMAN 作形态标记，不做罗马数字换算。

### 闸 ③ HEAD 树扫描

命令原文：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|number2|unit2)/'
```

同域邻近包（对照组，语义为中文数字量词解析与量纲换算，非拉丁罗马数字 / 格式串 / 后缀阿拉伯数解析）：

- `core/src/main/java/io/legado/app/core/a2/number2/ChineseNumeral.kt`
- `core/src/main/java/io/legado/app/core/a2/number2/Model.kt`
- `core/src/main/java/io/legado/app/core/a2/number2/NumberStats2.kt`
- `core/src/test/java/io/legado/app/core/a2/number2/Number2Test.kt`
- `core/src/main/java/io/legado/app/core/a2/unit2/Model.kt`
- `core/src/main/java/io/legado/app/core/a2/unit2/UnitConverter2.kt`
- `core/src/main/java/io/legado/app/core/a2/unit2/UnitStats2.kt`
- `core/src/main/java/io/legado/app/core/a2/unit2/UnitTable2.kt`

### 闸 ④ origin/green 树扫描

命令原文：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(roman|numfmt|nparse)'
```

原文输出：空（grep exit=1，无命中）。

### 对照组台账（11 条，判废 0）

1. `core/src/main/java/io/legado/app/core/text/layout/pagenum/Roman.kt`
2. `core/src/test/java/io/legado/app/core/text/layout/pagenum/RomanTest.kt`
3. `core/src/main/java/io/legado/app/core/a2/hier2/Model.kt`
4. `core/src/main/java/io/legado/app/core/a2/number2/ChineseNumeral.kt`
5. `core/src/main/java/io/legado/app/core/a2/number2/Model.kt`
6. `core/src/main/java/io/legado/app/core/a2/number2/NumberStats2.kt`
7. `core/src/test/java/io/legado/app/core/a2/number2/Number2Test.kt`
8. `core/src/main/java/io/legado/app/core/a2/unit2/Model.kt`
9. `core/src/main/java/io/legado/app/core/a2/unit2/UnitConverter2.kt`
10. `core/src/main/java/io/legado/app/core/a2/unit2/UnitStats2.kt`
11. `core/src/main/java/io/legado/app/core/a2/unit2/UnitTable2.kt`

## §三包契约

### `core/a2/roman2/` 罗马数字内核

- `Model.kt`：`RomanMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；失败类别 `RomanIssueKind2 { EMPTY, ILLEGAL_CHAR, BAD_SUBTRACT, OUT_OF_RANGE, ZERO_OR_NEG }`；定位项 `RomanIssue2(kind, at, detail)`，`at` 为规范串内 0 基下标，-1 表示不可定位到单字符；回执 `RomanOut2(raw, value, text, mark, issue)`。
- `RomanRules2.kt`（辅助件）：范围常量 `MIN=1` / `MAX=3999`；字符位值表；贪心拼表（含 900/400/90/40/9/4 减法子类）；规范形正则 `M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})`；位值累加与贪心拼串。
- `RomanCore2.kt`（核心件）：`toRoman(n)` —— ≤0 判 ZERO_OR_NEG 非法，>3999 钳制到 3999 标 CLAMPED，区间内贪心生成并做往返断言；`parse(text)` —— 先字符表扫描，再过规范形正则，最后回查位值范围；小写 / 首尾空白推定剥离标 ASSUMED；`isValid(text)` 非非法态判定。
- `RomanStats2.kt`：快照 `RomanStats2(rounds, convertedCount, parsedCount, plainCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty }`；记录器 `RomanStats2Recorder.recordConvert / recordParse`，`snapshot()` 取冻结帧。

### `core/a2/numfmt2/` 数字格式内核

- `Model.kt`：`FmtMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；舍入档 `RoundMode2 { HALF_UP, HALF_EVEN, DOWN, UP }`；回执 `FmtOut2(raw, text, mark, issue)`。
- `NumFmtRules2.kt`（辅助件）：舍入档 → `RoundingMode` 显式映射；整数位按固定宽度从右切块分组；定标 BigDecimal 拆整数位 / 小数字符串（小数位补尾随零）。
- `NumFmtCore2.kt`（核心件）：`format(value, decimals, groupWidth, groupSep, decimalSep, mode, scientific)` —— NaN / 无穷 / 负小数位判 INVALID；分组宽度 <1 推定回默认 3 位标 ASSUMED；普通通路走符号 → 分组整数位 → 小数位；科学计数通路尾数定标到 decimals、指数按十进制位数迁移，尾数进位到 10 时指数补一；舍入走 BigDecimal 显式 RoundingMode，不串 Locale 默认行为。
- `NumFmtStats2.kt`：快照 `NumFmtStats2(rounds, formattedCount, plainCount, assumedCount, invalidCount, scientificCount)`，`companion object { val Empty }`；记录器 `NumFmtStats2Recorder.record(out, scientific)`，`snapshot()` 取冻结帧。

### `core/a2/nparse2/` 数字解析内核

- `Model.kt`：`NparseMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；单值回执 `NumOut2(raw, value, suffix, percent, mark, issue)`；区间回执 `RangeOut2(raw, low, high, mark, invalid, issue)`。
- `NparseRules2.kt`（辅助件）：后缀量级表（亿 1e8、万 1e4、M 1e6、k/K 1e3，长词优先）；区间分隔符表（～ ~ – — 到 至 -）；BigDecimal 安全落 Long（越界返 null）；区间切分（分隔符恰好一个，落在 0 位不作分隔符，同符 / 异符重复均拒）。
- `NparseCore2.kt`（核心件）：`parse(text)` —— 空串判非法；先剥百分号再剥尾部后缀，剩余段必须整体是带可选符号的数字，尾部残留字符判非法；乘积越出 Long 范围判溢出非法；首尾空白推定剥离标 ASSUMED。`parseRange(text)` —— 两端分别走单值解析，任一端非法则区间非法；下界大于上界标 CLAMPED 并置 invalid。
- `NparseStats2.kt`：快照 `NparseStats2(rounds, parsedCount, rangeCount, percentCount, suffixCount, assumedCount, clampedCount, invalidCount)`，`companion object { val Empty }`；记录器 `NparseStats2Recorder.recordNum / recordRange`，`snapshot()` 取冻结帧。

## §45 条测试清单

### roman2（15 条，`Roman2Test.kt`）

1. `toRoman1994`（正例）：1994 → MCMXCIV，值 1994，PLAIN。
2. `toRoman58`（正例）：58 → LVIII。
3. `toRoman3999UpperBound`（边界）：上界 3999 → MMMCMXCIX。
4. `toRoman1LowerBound`（边界）：下界 1 → I。
5. `parseXII`（正例）：XII → 12，规范大写 PLAIN。
6. `parseMCMLXXXIV`（正例）：MCMLXXXIV → 1984。
7. `parseLowercaseIsAssumed`（推定）：xii → 12，ASSUMED，回执留大写 XII。
8. `roundTripConsistent`（正例）：1666 → MDCLXVI，解析回 1666。
9. `parseSubtractiveIV`（正例）：IV = 4。
10. `parseSubtractiveCMXC`（正例）：CMXC = 990。
11. `toRomanSubtractiveEdges`（边界）：4/9/40/90/400/900 → IV/IX/XL/XC/CD/CM。
12. `parseMMMThousandBound`（边界）：MMM = 3000，千位累加上限。
13. `emptyAndBlankInvalid`（非法）：空串与纯空白 → INVALID，EMPTY。
14. `illegalFormsInvalid`（非法）：ABC 非法字符；VX 减位违规；IIII 连写超三次，均 INVALID。
15. `zeroNegOverflowAndStats`（非法 / 钳制）：0 与 -7 判 ZERO_OR_NEG；4000 钳制到 3999；累加器四项对账。

### numfmt2（15 条，`NumFmt2Test.kt`）

1. `plainGroupingDefault`（正例）：1234567，0 位 → 1,234,567。
2. `twoDecimalsHalfUp`（正例）：3.14159，2 位 → 3.14。
3. `halfUpRoundsAwayFromZero`（正例）：2.5，0 位 HALF_UP → 3。
4. `halfEvenRoundsToEven`（正例）：2.5 → 2，3.5 → 4（HALF_EVEN）。
5. `downTruncatesTowardZero`（正例）：2.9，0 位 DOWN → 2。
6. `upRoundsAwayFromZero`（正例）：2.1，0 位 UP → 3。
7. `groupWidthFour`（边界）：宽度 4，123456789 → 1,2345,6789。
8. `customSeparators`（正例）：分组符 `.`、小数点 `,`，1234.56 → 1.234,56。
9. `scientificNotation`（正例）：1234567，2 位科学计数 → 1.23e6。
10. `negativeWithGrouping`（正例）：-1234.5，2 位 → -1,234.50。
11. `zeroPaddedToDecimals`（边界）：0，2 位 → 0.00。
12. `decimalsZeroThousand`（边界）：1000，0 位 → 1,000。
13. `invalidWidthFallsBackAssumed`（推定）：宽度 0 推定回 3 位，ASSUMED，1,234。
14. `nonFiniteAndNegativeDecimalsInvalid`（非法）：NaN、正无穷、负小数位均 INVALID，text null。
15. `statsRecorderSnapshot`（统计）：普通 / 科学计数 / 非法三支路五项对账。

### nparse2（15 条，`Nparse2Test.kt`）

1. `plainDigits`（正例）：42 → 42L，无后缀无百分号，PLAIN。
2. `wanSuffix`（正例）：1.5万 → 15000L，后缀 万。
3. `yiSuffix`（正例）：2亿 → 200000000L，后缀 亿。
4. `kiloSuffix`（正例）：3k → 3000L，后缀 k。
5. `megaSuffix`（正例）：1M → 1000000L，后缀 M。
6. `percentSuffix`（正例）：50% → 50L，百分号留痕。
7. `rangeTilde`（正例）：1~10 → 1 / 10，非非法。
8. `rangeDash`（正例）：3-5 → 3 / 5。
9. `rangeDao`（正例）：100到200 → 100 / 200。
10. `zeroValue`（边界）：0 → 0L。
11. `fractionWan`（边界）：0.5万 → 5000L。
12. `trimmedInputIsAssumed`（推定）：" 42 " → 42L，ASSUMED。
13. `reversedRangeIsClamped`（钳制）：10~3 → 10 / 3，CLAMPED，invalid。
14. `emptyGarbageOverflowMultiSepInvalid`（非法）：空串、abc、99999999999999999999亿溢出、1-3-5 多分隔符均 INVALID。
15. `statsRecorderSnapshot`（统计）：单值 / 区间 / 百分比 / 后缀 / 钳制八项对账。

## §四闸末行原文

- `kotlin-syntax-lint.py`（15 件）：`KOTLIN-LINT: PASS（15 个文件）`，lint_rc=0。
- `check-core-purity.py`（全量 core）：`✓ core 纯净：3241 个 .kt 无平台/androidx 与 ui 反向依赖`，purity_rc=0。
- `check-orphan-entries.py`（默认根）：`ORPHAN-ENTRIES: PASS（扫描声明 19 个，孤儿 0）`，orphan_rc=0。
- `check-line-budget.py`（15 件）：`LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）`，budget_rc=0，15 件全部 IN-BAND。

## §三态说明

三包三态口径一致，枚举行保留 PLAIN 作为正常通过态，与 assumed / clamped / invalid 三桶对账：

- **ASSUMED（推定）**：原始信息不完整或带可剥离外皮，按上下文推定接受，回执附归一结果，不冒充原件。roman2 为小写 / 首尾空白推定接受；numfmt2 为分组宽度非法推定回默认 3 位；nparse2 为首尾空白剥离后解析成功。
- **CLAMPED（钳制）**：数值或区间越出可用边界，钳制到边界值 / 保留两端原值待上层纠偏。roman2 为 >3999 钳制到 3999；nparse2 为区间下界大于上界，标反转并置 invalid；numfmt2 预留 CLAMPED 枚举行，当前口径未触发。
- **INVALID（非法）**：结构不可比对或字符不可识——空串、非法字符、减法形违规、越界值、非有限数、负小数位、尾部残留、Long 溢出、区间分隔符缺失 / 重复；回执附类别枚举或说明，不丢弃原串。

## §二三阶影响

- **二阶：对账可信度分桶**。推定值与钳制值若并入“有效”大桶，小写页码、回退宽度、反转区间会被当成原件通过复核，错误流入目录与排序；三包回执把三态分开计数，上层可按桶抽检，ASSUMED 优先回源、CLAMPED 留痕复核、INVALID 逐条销号。
- **二阶：排序与区间口径**。nparse2 区间反转只标记不交换端点，低在上高在下的原值保留给编排层纠偏；若内核内自动反转，上层将无法区分“原件写反”与“解析器修正”，故当前口径只标 CLAMPED。roman2 生成串强制往返断言，贪心表一旦错位会在生成侧直接 check 拦下，不会把错形放到解析侧才暴露。
- **三阶：跨包复用边界**。三包互不 import，roman2 的规范形正则、numfmt2 的舍入档映射、nparse2 的后缀表各自封闭；后续若目录链路要把罗马号、格式串、后缀数统一编排，应由第四件编排层组合，不在本三包内互相引用，避免内核间耦合后单测边界崩坏。
- **三阶：规则表可扩展性**。后缀量级、区间分隔符、罗马字符位值目前为内置小表；遇到新后缀 / 新分隔符只会落空为 null / 标非法，不会误判有效。扩表时只动辅助件字典，不动核心件回执与三态口径，二阶回归面限在字典与快照计数。
- **反例自检**：假设本包口径有误——罗马串若只做位值累加不过规范形正则，`IIII` 会被当成 4、`VX` 会被当成 5，非经典写法混入章节号；故解析先过字符表再过正则最后回查范围。数字格式化若走 `String.format` 默认 Locale，德语区域会把小数点印成逗号；本包分隔符全部入参显式给定，舍入走 BigDecimal 显式 RoundingMode。后缀解析若按 Double 直接乘量级，极大数会有精度漂移；本包用 BigDecimal 算乘积再比对 Long 边界，溢出落空为 null 不兜底成 0。

## §未验证项

- 编译与单测执行留云端 CI：沙箱禁本地编译（gradlew / gradle / javac / kotlinc 一次未跑），类型解析、方法签名与 45 条断言期望值待 green-next 测试轮验；本地仅过语法配平、纯净度、孤儿、行数档四道静态闸。
- 测试基线：`data_scripts` 测试基线文件本单未改；新增 45 条后基线抬升由调度侧同提交处理。
- 接线另单：本三层尚无 app/main 生产调用方；orphan 默认根不覆盖 `core/a2/roman2|numfmt2|nparse2`，接线后需回扫静态引用。
- 覆盖留白：numfmt2 的 CLAMPED 分支、科学计数尾数进位到 10 的指数补一路径、nparse2 的负号区间（-5~5）与百分号 + 后缀叠用路径本批未设专测；代码路径已落，断言补全留待后续批次。

域: core/a2/roman2,core/a2/numfmt2,core/a2/nparse2
未验证: 编译+单测，待 green-next
state: 待验
RECEIPT: W368 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 11
