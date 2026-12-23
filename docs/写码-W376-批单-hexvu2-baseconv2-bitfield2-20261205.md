# 写码 W376 · 批单三包：hexvu2 / baseconv2 / bitfield2

- 单号：W376（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（模型 / 规则）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有位打包 / 位集 / base64 编码及既有十六进制辅助件并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（精确串 / 精确整数 / 精确字节序列）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局（累加器私有字段为画像件既定口径，非全局态）。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`HexMark2` / `ConvMark2` / `BitMark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'hex|base[0-9]*2|radix|bitfield|bits'
```

开写前源码树命中：

```
core/src/main/java/io/legado/app/core/a2/bitset2
core/src/test/java/io/legado/app/core/a2/bitset2
app/src/main/assets/map/heightmaps/battle/z10/hexi
app/src/main/assets/map/heightmaps/battle/z9/hexi
```

无 `hexvu2` / `baseconv2` / `bitfield2` 命名目录；`bitset2` 为既有位集包（已占，对照组）；`hexi` 为高度图资源目录，与代码语义无关。复查时新出现的 `a2/hexvu2`、`a2/baseconv2`、`a2/bitfield2` 为本单开写后新增，不参与对照。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Hex|Radix|BitField|BaseConvert)' core app
```

开写前命中：

```
core/src/main/java/io/legado/app/core/a2/bagua2/Hexagram.kt:27:data class HexagramResult(
core/src/main/java/io/legado/app/core/dedupe/ContentFingerprint.kt:83:    data class Fingerprint(val value: Long, val valueHex: String) {
```

`HexagramResult` 为八卦卦象结果（词面撞名，语义无关）；`valueHex` 为去重指纹的十六进制字段（语义无关）。无 Radix / BitField / BaseConvert 同域类名。

### ③ HEAD 符号层

命令：

```
grep -rn --include=*.kt -iE 'fun .*(toHex|fromHex|convertBase|readBits)' core app
```

开写前命中：

```
core/src/test/java/io/legado/app/core/a2/bagua2/Bagua2Test.kt:94:    fun invalidTrigramPropagatesToHexagram() {
app/src/main/java/io/legado/app/help/storage/LanBackupTransfer.kt:461:private fun ByteArray.toHex(): String = joinToString("") { byte ->
```

`invalidTrigramPropagatesToHexagram` 为卦象测试方法；`ByteArray.toHex()` 为既有局域网备份传输内的私有十六进制辅助件（对照组）。无进制互转 / 位域读写同名函数。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(hexvu|baseconv|bitfield)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 源码目录无本单三包命名；② 类名邻近命中卦象结果与指纹十六进制字段，语义无关；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 6 项：
  1. `core/src/main/java/io/legado/app/core/a2/bitpack2/`（位打包 / varint 位域对照，已占）
  2. `core/src/main/java/io/legado/app/core/a2/bitset2/`（位集段对照，已占）
  3. `core/src/main/java/io/legado/app/core/a2/enc64/`（base64 / Base32 编码对照，已占）
  4. `app/src/main/java/io/legado/app/help/storage/LanBackupTransfer.kt:461`（既有 `ByteArray.toHex()` 十六进制辅助件对照）
  5. `core/src/main/java/io/legado/app/core/a2/bagua2/Hexagram.kt`（`HexagramResult` 卦象词面撞名对照，语义无关）
  6. `core/src/main/java/io/legado/app/core/dedupe/ContentFingerprint.kt`（`valueHex` 指纹十六进制字段对照，语义无关）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/hexvu2/`

辅助件 `HexModel2.kt`：

- `enum class HexMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class HexDump2(val bytes: List<Int>, val grouped: String, val compact: String, val groupWidth: Int, val mark: HexMark2, val issue: String?)`
- `data class HexParse2(val bytes: List<Int>, val digitCount: Int, val invalidIndex: Int, val mark: HexMark2, val issue: String?)`

规则件 `HexRules2.kt`：

- `const val HEX_DIGITS: String`（0-9 A-F）
- `fun digitValue(c: Char): Int`（大小写不敏感，非法 -1）
- `fun digitChar(value: Int): Char`
- `fun isSeparator(c: Char): Boolean`（空格 / 制表 / 换行 / 回车 / 连字符 / 冒号）
- `fun byteToHexPair(b: Int): String`（高位在前，前导零保留）

核心件 `HexCore2.kt`：

- `const val DEFAULT_GROUP_WIDTH: Int = 1`
- `fun dump(bytes: ByteArray, groupWidth: Int = DEFAULT_GROUP_WIDTH): HexDump2` —— 分组形态 `00 1F A3` 与连续形态 `001FA3` 双出；宽度小于 1 夹取到 1 记 CLAMPED
- `fun parse(text: String, allowSeparators: Boolean = true): HexParse2` —— 大小写不敏感解码；分隔符可放行剔除；奇数数码高位补 0 记 ASSUMED；空串 / 剔除后空 / 非法字符 / 未放行分隔符记 INVALID 并留下标
- `fun roundTrip(bytes: ByteArray): Boolean` —— 转储再解码逐字节比对的可逆性校验

统计画像件 `Hexvu2Stats2.kt`：

- `data class Hexvu2Stats2(rounds, dumped, parsed, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Hexvu2Stats2 }`
- `class Hexvu2Stats2Recorder { fun recordDump(mark: HexMark2); fun recordParse(mark: HexMark2); fun snapshot(): Hexvu2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/baseconv2/`

辅助件 `ConvModel2.kt`：

- `enum class ConvMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class ConvOut2(val source: String, val fromRadix: Int, val toRadix: Int, val result: String?, val invalidIndex: Int, val mark: ConvMark2, val issue: String?)`

规则件 `ConvRules2.kt`：

- `const val MIN_RADIX: Int = 2`、`const val MAX_RADIX: Int = 36`
- `const val RADIX_DIGITS: String`（0-9 A-Z）
- `fun isValidRadix(radix: Int): Boolean`
- `fun digitValue(c: Char): Int`（大小写不敏感，非法 -1）
- `fun digitChar(value: Int): Char`
- `fun clampRadix(radix: Int): Int`（小于 2 归 2，大于 36 归 36）

核心件 `ConvCore2.kt`：

- `fun convert(source: String, fromRadix: Int, toRadix: Int, keepLeadingZeros: Boolean = false): ConvOut2` —— 2..36 任意进制互转；大数走 `BigInteger` 不经 Long 中间值；可带单个前导 `-` / `+` 符号；非法数码留下标；前导零默认剥离记 ASSUMED，保留口径按源串位宽补零对齐；进制越界夹取记 CLAMPED；空串 / 仅符号位 / 非法数码 / 数码超进制记 INVALID

统计画像件 `Baseconv2Stats2.kt`：

- `data class Baseconv2Stats2(rounds, converted, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Baseconv2Stats2 }`
- `class Baseconv2Stats2Recorder { fun record(out: ConvOut2); fun snapshot(): Baseconv2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/bitfield2/`

辅助件 `BitModel2.kt`：

- `enum class BitMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class FieldState2 { EMPTY, ALL_ZERO, ALL_ONE, MIXED }`（全零 / 全一互斥）
- `data class BitRead2(val value: Long, val width: Int, val mark: BitMark2, val issue: String?)`
- `data class BitWrite2(val bytes: List<Int>, val mark: BitMark2, val issue: String?)`
- `data class BitFieldCheck2(val state: FieldState2, val zeroBits: Int, val oneBits: Int, val mark: BitMark2, val issue: String?)`

规则件 `BitRules2.kt`：

- `fun mask(width: Int): Long`（低位全 1；>=64 全 1；<=0 为 0）
- `fun totalBits(bytes: List<Int>): Int`
- `fun byteIndexAt(bitStart: Int): Int`
- `fun bitOffsetInByte(bitStart: Int): Int`

核心件 `BitFieldCore2.kt`：

- `fun read(bytes: ByteArray, byteIndex: Int, bitOffset: Int, width: Int): BitRead2`
- `fun readAt(bytes: List<Int>, bitStart: Int, width: Int): BitRead2` —— 跨字节合并，位内低位先拼；起始越界 / 位宽小于 1 记 INVALID；超出末尾夹取剩余位记 CLAMPED
- `fun write(bytes: ByteArray, byteIndex: Int, bitOffset: Int, width: Int, value: Long): BitWrite2`
- `fun writeAt(bytes: List<Int>, bitStart: Int, width: Int, value: Long): BitWrite2` —— 写入值先按生效位宽掩码截断；返回副本不改入参
- `fun checkField(bytes: List<Int>, bitStart: Int, width: Int): BitFieldCheck2` —— 全零 / 全一 / 混合互斥校验，零位与一位分列计数；空序列记 ASSUMED 空位基线

统计画像件 `Bitfield2Stats2.kt`：

- `data class Bitfield2Stats2(rounds, readCount, writeCount, checkCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Bitfield2Stats2 }`
- `class Bitfield2Stats2Recorder { fun recordRead(mark: BitMark2); fun recordWrite(mark: BitMark2); fun recordCheck(mark: BitMark2); fun snapshot(): Bitfield2Stats2 }`

## §45 条测试清单

### hexvu2 · `Hexvu2Test.kt`（15）

1. `dumpSingleBytePair` —— 正例：单字节转储两位十六进制，分组与连续形态一致（`1F`）。
2. `dumpThreeBytesGrouped` —— 正例：三字节分组 `00 1F A3`，连续 `001FA3`。
3. `dumpLeadingZeroPreserved` —— 边界：零字节 `00` 与满字节 `FF` 前导零保留，不缩成单数码。
4. `dumpGroupWidthTwo` —— 正例：分组宽度 2，两字节并组 `001F A3B7`。
5. `parseGroupedString` —— 正例：分组形态串解码回 `[0,31,163]`，数码个数 6。
6. `parseCompactString` —— 正例：连续形态串解码与分组形态等价。
7. `parseMixedCaseLower` —— 正例：小写 `1f a3` 同形折叠解码 `[31,163]`。
8. `roundTripEquality` —— 正例：转储再解码逐字节可逆，含满字节与高位字节。
9. `parseOddNibbleAssumed` —— 推定：单数码 `A` 高位补零凑整字节 → `[10]`，ASSUMED 留痕。
10. `parseInvalidCharIndex` —— 非法：`0G` 留下标 1，回执空表，INVALID。
11. `parseEmptyStringInvalid` —— 非法：空串无可解码数码，INVALID。
12. `parseOnlySeparatorsInvalid` —— 非法：整串仅分隔符，剔除后数码为空，INVALID。
13. `parseSeparatorNotAllowed` —— 非法：分隔符未放行遇连字符留下标 2，INVALID。
14. `clampedGroupWidthZero` —— 钳制：宽度 0 夹取到 1，分组 `01 02`，CLAMPED 留痕。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 统计：直出 / 推定 / 钳制 / 非法分项对账；Empty 全零。

### baseconv2 · `Baseconv2Test.kt`（15）

1. `binaryToDecimal` —— 正例：二进制 `1010` → 十进制 `10`。
2. `decimalToBinary` —— 正例：十进制 `10` → 二进制 `1010`，双向可逆；零值结果 `0`。
3. `hexToOctal` —— 正例：十六进制 `FF` → 八进制 `377`；小写 `ff` → 十进制 `255`。
4. `octalToHex` —— 正例：八进制 `377` → 十六进制 `FF`。
5. `bigDecimalToHex` —— 正例：超大十进制数 → `18EE90FF6C373E0EE4E3F0AD2`，BigInteger 通路无长整型溢出。
6. `base36RoundTrip` —— 正例：36 进制与十进制双向可逆：`9IX` ↔ `12345`。
7. `invalidDigitAboveRadix` —— 非法：`12` 二进制，数码 `2` 超进制，留下标 1，INVALID。
8. `invalidIllegalChar` —— 非法：含非数码字符 `?`，留下标 1，INVALID。
9. `blankSourceInvalid` —— 非法：空源串无可解析数码，INVALID。
10. `signOnlyInvalid` —— 非法：仅符号位无可解析数码，INVALID。
11. `clampedRadixBounds` —— 钳制：源进制小于 2 夹取到 2；目标进制大于 36 夹取到 36。
12. `negativePreserved` —— 正例：负号保留到结果串 `-1010`。
13. `leadingZerosStrippedAssumed` —— 推定：默认口径剥离前导零，ASSUMED 留痕。
14. `keepLeadingZerosPadded` —— 边界：保留口径下结果按源串位宽补零对齐 → `0111`。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 统计：直出 / 推定 / 钳制 / 非法分项对账；Empty 全零。

### bitfield2 · `Bitfield2Test.kt`（15）

1. `readSingleBitLsb` —— 正例：最低位起第 1 位读出为 1（字节 `0b00001010`）。
2. `readNibbleLsb` —— 正例：低 4 位拼出半字节值 10，LSB 先拼。
3. `readCrossByteMerge` —— 正例：跨字节位域合并，bitStart=6 宽 4 读出值 10。
4. `writeSingleBit` —— 正例：单位置 1，副本第二位置位，入参不改动。
5. `writeCrossByte` —— 正例：跨字节写入值 10，副本首字节 128、次字节 2。
6. `maskGeneration` —— 边界：掩码 1 位 / 4 位 / 8 位全 1（1 / 15 / 255）。
7. `clampedWidthPastEnd` —— 钳制：位宽超出末尾夹取到剩余 8 位，值 170，CLAMPED。
8. `invalidNegativeStart` —— 非法：起始位为负，回执占位不写入，INVALID。
9. `invalidWidthZero` —— 非法：位宽小于 1，回执占位不写入，INVALID。
10. `checkAllZero` —— 校验：整字节全零，零位 8、一位 0，互斥成立。
11. `checkAllOne` —— 校验：整字节全一，零位 0、一位 8，互斥成立。
12. `checkMixed` —— 校验：高低半字节混合，零位 4、一位 4。
13. `checkEmptyAssumed` —— 推定：空序列为空位域基线，ASSUMED，不冒充有效读出值。
14. `readLinearPositionNormalization` —— 正例：线性位序与字节下标 + 偏移两种读法等价，最高位读出为 1。
15. `statsRecorderSnapshotAndEmptyBaseline` —— 统计：读出 / 写入 / 校验与三态分项对账；Empty 全零。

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

- `PLAIN`：正常命中。hexvu2 字节转储 / 数码解码直出；baseconv2 同进制链路解析换算无兜底；bitfield2 位区间读写与填充校验直出。
- `ASSUMED`：兜底 / 推定。hexvu2 数码个数为奇数高位补零凑整字节；baseconv2 前导零剥离（保留口径按位宽补零对齐）；bitfield2 空序列为空位域基线，不冒充有效读出值。
- `CLAMPED`：越界 / 偏短收口。hexvu2 分组宽度小于 1 夹取到 1；baseconv2 进制越出 2..36 夹取到边界进制；bitfield2 位域超出字节序列末尾夹取到剩余可用位。
- `INVALID`：非法输入 / 不可算口径。hexvu2 空串、剔除分隔后空、非法字符、未放行分隔符；baseconv2 空串、仅符号位、非法数码、数码超进制；bitfield2 起始越界、位宽小于 1、空序列读写。非法回执占位（空表 / null 值 / 零值），不进正式转储、换算与位域落盘口径。

体例枚举与三态标记正交：`FieldState2` 是位域填充状态选择，`Radix` 边界与掩码为规则结构，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参字节数组 / 数码串 / 源串与进制 / 位区间与值，出参只读回执；上层调试转储展示、进制换算工具、位域解析只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 bitpack2 / bitset2 / enc64 及局域网备份内 `toHex()` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与版面渲染归上层引擎，hexvu2 只做字节数组与十六进制串双向转储及可逆校验；码制编解码归对照包 enc64，baseconv2 只做 2..36 任意进制互转与前导零 / 越界口径；紧凑位打包归对照包 bitpack2，bitfield2 只做位区间读写、跨字节合并与全零全一校验。
- 三阶（长期维护）：数码表、进制边界、分组宽度、位序口径、掩码宽度、前导零策略、越界夹取阈值均为显式常量与流程，策略调参不改内核；三态枚举把「正常 / 推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空数组 / 空串 / 单数码 / 奇数数码 / 大小写 / 分隔符放行与否 / 前导零剥离与补零 / 符号位 / 负零 / 超大数 / 非法数码下标 / 进制越界 / 单位置位 / 跨字节合并 / 位宽超末尾夹取 / 起始越界 / 位宽零 / 全零全一混合 / 空位域基线均有显式口径，不留空白态与崩溃路径；除零、越界取值与超长写入在计算前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- hexvu2 未提供地址标注 / ASCII 侧栏等传统 hexdump 版式，未做 UTF-16 / UTF-8 码点级转储；baseconv2 未提供分数 / 小数进制转换，未做任意精度浮点通路；bitfield2 未提供位域批量抽取与位域重排（pack/unpack 结构体）通路。

---

域: core/a2/hexvu2,core/a2/baseconv2,core/a2/bitfield2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W376 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 6
