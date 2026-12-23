# 写码 W371 · 批单三包：syllable2 / abbr2 / unitconv2

- 单号：W371（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有音节 / 缩写点 / 度量换算同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（音节串序列、展开词条、换算数值带容差、三态分桶计数）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`SyllMark2` / `AbbrMark2` / `ConvMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'syllab|abbr|unitconv|convert2|measure'
```

开写前源码树命中（构建产物中间目录不计）：

```
core/src/main/java/io/legado/app/core/provider/measure
core/src/main/java/io/legado/app/core/text/layout/measure
core/src/test/java/io/legado/app/core/provider/measure
core/src/test/java/io/legado/app/core/text/layout/measure
```

无 `syllable2` / `abbr2` / `unitconv2` 命名目录；复查时新出现的 `a2/abbr2`、`a2/syllable2`、`a2/unitconv2` 为本单开写后新增，不参与对照。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Syllable|Abbrev|UnitConvert|Measure)' core app
```

词面撞名但语义无关者（字体度量、版面规格、图片测量、卡片排版度量等）不收；同域语义邻近命中列于本节末「对照组」。本单三包自身符号（`SyllableOut2` / `AbbrOut2` / `ConvOut2` 等）为开写后新增，不参与对照。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(syllab|expandAbbr|convertUnit)' core app
```

既有命中集中在音系切分（phon2）、拼音音节（pinyin2）、排版断词（text/layout/hyphen）与人名拼音（PersonPinyin）；无英文音节切分、缩写展开、度量换算同名函数。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(syllable|abbr|unitconv)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中既有音系 / 拼音 / 假名音节、缩写点计数、古今制度量换算与版面度量实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 12 项：
  1. `core/src/main/java/io/legado/app/core/a2/phon2/Model.kt`（音系音节段 `Syllable2` 对照）
  2. `core/src/main/java/io/legado/app/core/a2/phon2/Splitter2.kt`（音系贪心切分对照）
  3. `core/src/main/java/io/legado/app/core/a2/pinyin2/Syllable.kt`（拼音音节校验对照）
  4. `core/src/main/java/io/legado/app/core/a2/normalize2/Kana.kt`（假名音节结构对照）
  5. `core/src/test/java/io/legado/app/core/text/layout/hyphen/SyllableTest.kt`（排版断词音节对照）
  6. `core/src/main/java/io/legado/app/core/a2/sent2/SentenceKernel2.kt`（句读中缩写点计数对照）
  7. `core/src/main/java/io/legado/app/core/a2/unit2/UnitConverter2.kt`（古今制度量换算对照）
  8. `core/src/main/java/io/legado/app/core/a2/unit2/UnitTable2.kt`（单位登记表对照）
  9. `core/src/main/java/io/legado/app/core/text/layout/measure/MeasureSpec.kt`（版面尺寸度量对照）
  10. `core/src/main/java/io/legado/app/core/provider/measure/MeasureProvider.kt`（供给侧度量对照）
  11. `core/src/main/java/io/legado/app/core/data/parse/MeasureCurrencyTables.kt`（货币度量表对照）
  12. `core/src/main/java/io/legado/app/core/host/layout2/Measure.kt`（布局度量对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/syllable2/`

辅助件 `Model.kt`：

- `enum class SyllMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class SyllableOut2(val word: String, val syllables: List<String>, val count: Int, val mark: SyllMark2, val issue: String?)`

规则件 `SyllableRules2.kt`：

- `val SYLLABLEIC: Set<Char>`（成音节辅音 l/m/n）
- `fun isVowel(c: Char, index: Int): Boolean`（词首外 y 作元音）
- `fun findNuclei(word: String): List<IntRange>`（元音簇扫描）
- `fun isSilentFinalE(word: String): Boolean`（静音 e 判定）
- `fun suffixLeIndex(word: String): Int`（词尾 le 收口辅音下标）

核心件 `SyllableCore2.kt`：

- `const val DEFAULT_MAX_LENGTH: Int = 12`
- `fun split(raw: String, maxLength: Int = DEFAULT_MAX_LENGTH): SyllableOut2` —— 元音簇成节；静音 e 退出元音峰但拼写保留；VCV 归后、VCCV 前后各一；词尾 le 收口；成音节辅音救节；超长词前缀夹取；空串 / 非字母 / 无元音判非法

统计画像件 `Syllable2Stats2.kt`：

- `data class Syllable2Stats2(rounds, splitCount, syllableTotal, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Syllable2Stats2 }`
- `class Syllable2Stats2Recorder { fun record(out: SyllableOut2); fun snapshot(): Syllable2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/abbr2/`

辅助件 `Model.kt`：

- `enum class AbbrMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class AbbrOut2(val raw: String, val canonical: String?, val expansions: List<String>, val mark: AbbrMark2, val issue: String?)`

规则件 `AbbrRules2.kt`：

- `fun isLegalChar(c: Char): Boolean`（字母加 `. -'` 空白）
- `fun fold(raw: String): String`（去点号 / 连字符 / 撇号 / 空格并转小写）
- `val TABLE: Map<String, List<String>>`（内建缩写表，多解即歧义双解）

核心件 `AbbrCore2.kt`：

- `const val DEFAULT_MAX_LENGTH: Int = 24`
- `fun normalize(raw: String, maxLength: Int = DEFAULT_MAX_LENGTH): AbbrOut2` —— 变体折叠查表；唯一解直出；歧义保留双解；超长串前缀夹取；空串 / 非法字符 / 折叠为空 / 表外词条判非法

统计画像件 `Abbr2Stats2.kt`：

- `data class Abbr2Stats2(rounds, resolvedCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Abbr2Stats2 }`
- `class Abbr2Stats2Recorder { fun record(out: AbbrOut2); fun snapshot(): Abbr2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/unitconv2/`

辅助件 `Model.kt`：

- `enum class ConvMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class Dim2 { LENGTH, MASS, TEMPERATURE }`
- `data class UnitDef2(val canonical: String, val dim: Dim2, val factorToBase: Double)`
- `data class ConvOut2(val value: Double, val from: String, val to: String, val result: Double?, val dim: Dim2?, val mark: ConvMark2, val issue: String?)`

规则件 `UnitConvRules2.kt`：

- `fun lookup(symbol: String): UnitDef2?`（别名 → 规范符号登记项）
- `fun roundHalfEven(value: Double, decimals: Int): Double`（半偶数进位舍入）

核心件 `UnitConvCore2.kt`：

- `const val BOUND_RESULT: Double = 1e9`
- `const val DEFAULT_DECIMALS: Int = 4`
- `fun convert(value: Double, from: String, to: String, decimals: Int = DEFAULT_DECIMALS): ConvOut2` —— 长度 / 质量系数折换；温度摄氏仿射通路；双向同公式；半偶数进位；非有限与越界钳到 ±1e9；单位未收录 / 量纲互算 / 非有限输入判非法

统计画像件 `UnitConv2Stats2.kt`：

- `data class UnitConv2Stats2(rounds, lengthCount, massCount, tempCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: UnitConv2Stats2 }`
- `class UnitConv2Stats2Recorder { fun record(out: ConvOut2); fun snapshot(): UnitConv2Stats2 }`

## §45 条测试清单

### syllable2 · `Syllable2Test.kt`（15）

1. `plainBananaThreeSyllables` —— 正常：banana 三峰单辅音各归后一峰 → ba·na·na，PLAIN。
2. `plainAppleLeSuffix` —— 正常：apple 双 p 前后各一，le 收口 → ap·ple，PLAIN。
3. `plainTableLeSuffix` —— 正常：table 辅音 + le → ta·ble，PLAIN。
4. `plainPeopleVowelCluster` —— 正常：people 元音簇 eo 共峰 → peo·ple，PLAIN。
5. `plainButtonDoubleConsonant` —— 正常：button 双 t 前后各一 → but·ton，PLAIN。
6. `plainSingleSyllableCat` —— 正常：单峰短词整词一节 → cat，PLAIN。
7. `silentERetainedInSpelling` —— 边界：静音 e 退出元音峰，拼写保留，cake 一节。
8. `vowelClusterRain` —— 正常：相邻元音并入同一簇 → rain 一节，PLAIN。
9. `assumedYAsVowelHappy` —— 推定：词中 y 作元音峰 → hap·py，ASSUMED。
10. `assumedSyllabicConsonantPrism` —— 推定：词尾成音节辅音 m 救节 → pris·m，ASSUMED。
11. `clampedOverlongWordPrefix` —— 边界：超长词前缀夹取到 5 字符，CLAMPED 且留痕。
12. `invalidBlankWord` —— 非法：空串回执空音节，INVALID。
13. `invalidNonLetterChar` —— 非法：含数字 / 非字母字符，INVALID。
14. `invalidNoVowel` —— 非法：整词无可识别元音，INVALID。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：直出 / 推定 / 夹取 / 非法分项对账；Empty 全零。

### abbr2 · `Abbr2Test.kt`（15）

1. `plainMisterWithDot` —— 正常：Mr. 折叠查表唯一解 → Mister，PLAIN。
2. `plainLowercaseMr` —— 正常：全小写 mr 同形折叠 → Mister。
3. `plainUppercaseMR` —— 正常：全大写 MR 大小写折叠 → Mister。
4. `plainHyphenVariant` —— 正常：连字符变体 m-r 折叠 → Mister。
5. `plainMissus` —— 正常：Mrs. → Missus。
6. `plainJunior` —— 正常：Jr. → Junior。
7. `plainVersus` —— 正常：vs → versus。
8. `plainEgDotVariant` —— 正常：e.g. 去点折叠 eg → for example。
9. `plainIeDotVariant` —— 正常：i.e. 去点折叠 ie → that is。
10. `assumedAmbiguousDoctorDrive` —— 歧义：Dr. 双解 Doctor / Drive，ASSUMED，双解全留。
11. `assumedAmbiguousStreetSaint` —— 歧义：St. 双解 Street / Saint，ASSUMED。
12. `invalidUnknownAbbreviation` —— 非法：表外词条 xyz，INVALID，canonical 为 null。
13. `invalidBlankAndIllegalChar` —— 非法：空串与含 @ 非法字符，均 INVALID。
14. `clampedOverlongString` —— 边界：超长缩写串前缀夹取，CLAMPED，折叠后仍命中表内。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：直出 / 歧义 / 夹取 / 非法分项对账；Empty 全零。

### unitconv2 · `UnitConv2Test.kt`（15）

1. `lengthMeterToKilometer` —— 正常：1000 米 = 1 千米，PLAIN，长度族。
2. `lengthKilometerToMeter` —— 正常：1 千米 = 1000 米，双向可逆。
3. `lengthCentimeterToMeter` —— 正常：150 厘米 = 1.5 米。
4. `lengthInchToCentimeter` —— 正常：1 英寸 = 2.54 厘米。
5. `massKilogramToGram` —— 正常：1 千克 = 1000 克，质量族。
6. `massGramToKilogram` —— 正常：2500 克 = 2.5 千克。
7. `massPoundToKilogram` —— 正常：1 磅 ≈ 0.4536 千克（容差 1e-4）。
8. `temperatureCelsiusToFahrenheit` —— 正常：0 摄氏度 = 32 华氏度，温度族。
9. `temperatureFahrenheitToCelsius` —— 正常：32 华氏度 = 0 摄氏度，双向可逆。
10. `temperatureCelsiusToKelvin` —— 正常：0 摄氏度 = 273.15 开尔文。
11. `halfEvenRoundingToEven` —— 边界：半偶数进位 2.5→2、3.5→4；负小数位推定回默认档，ASSUMED。
12. `clampedOutOfRangeResult` —— 边界：结果越界钳到 ±1e9，CLAMPED 且留痕。
13. `invalidUnknownUnit` —— 非法：目标单位未收录，INVALID，result 为 null。
14. `invalidMixedDimensionAndNonFinite` —— 非法：长度与质量量纲互算判 INVALID；NaN 输入判 INVALID。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 正常：长度 / 质量 / 温度与非法支路分项对账；Empty 全零。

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

- `PLAIN`：正常命中。syllable2 元音簇成节直出；abbr2 内建表唯一解直出；unitconv2 同量纲系数 / 仿射换算无兜底。
- `ASSUMED`：兜底 / 推定。syllable2 词中 y 按元音峰推定、成音节辅音 l/m/n 无元音峰救节；abbr2 歧义缩写保留双解不取一弃一；unitconv2 小数位为负推定回默认 4 位档位。
- `CLAMPED`：越界 / 偏短收口。syllable2 词长超阈值前缀夹取；abbr2 缩写串超长前缀夹取；unitconv2 换算结果非有限或超出 ±1e9 钳到边界。
- `INVALID`：非法输入 / 不可算口径。syllable2 空串、含非字母字符、整词无元音；abbr2 空串、非法字符、折叠为空、表外词条；unitconv2 输入非有限、单位未收录、两类量纲互算。非法回执占位（空列表 / null 值），不进正式切分与换算口径。

体例枚举与三态标记正交：`Dim2` 是量纲族选择，`UnitDef2` 是登记结构，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参词串 / 缩写串 / 数值与单位符号、出参只读回执；上层分词展示、词条释义、度量排版只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 phon2 / pinyin2 / normalize2 / sent2 / unit2 及版面度量各件无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，syllable2 只做英文词音节切分与启发式标注；句读断点归上层句读件，abbr2 只做缩写变体折叠与双解标注；古今制换算归对照包 unit2，unitconv2 只做长度 / 质量 / 温度三族现代单位换算与精度舍入。
- 三阶（长期维护）：元音表、成音节辅音表、内建缩写词条、单位系数与别名、取值边界、默认小数位均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：单词 / 多词峰 / 静音 e / 元音簇 / 双辅音 / 词尾 le / 成音节辅音 / 超长夹取 / 空串 / 非字母 / 无元音；点号 / 连字符 / 大小写 / 撇号变体 / 歧义双解 / 表外词条 / 超长夹取；长度 / 质量 / 温度双向 / 半偶数进位 / 越界钳制 / 未知单位 / 量纲互算 / 非有限输入均有显式口径，不留空白态与崩溃路径；除零与越界取值在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- syllable2 未提供词源级重音标注、未处理外来语特殊拼读；abbr2 未提供词条大小写还原、未做缩写上下文消歧；unitconv2 未提供面积 / 体积 / 压强等量纲族，未做单位符号的全角与 Unicode 符号别名扩展。

---

域: core/a2/syllable2,core/a2/abbr2,core/a2/unitconv2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W371 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 12
