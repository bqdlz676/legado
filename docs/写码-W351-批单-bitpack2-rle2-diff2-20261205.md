# 写码 W351 · 批单三包：bitpack2 / rle2 / diff2

- 单号：W351（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 mobi 解压 / utils 压缩 / packx2 / zipx2 / wire2 / dict2 / replace2 同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 15 个 `.kt`：main 12、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（字节期望值给十六进制）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 可变全局。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`PackMark2` / `CompMark2` / `DiffMark2`，PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'bitpack|varint|rle|compress|diff|myers'
```

原文输出（开写前快照；本次新建包目录为写入后回显，不计入对照）：

```
app/src/main/java/io/legado/app/lib/mobi/decompress
app/src/main/java/io/legado/app/utils/compress
app/src/test/java/io/legado/app/utils/compress
```

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(BitWriter|BitReader|Varint|Rle|Compressor|Myers|TextDiff)' core app
```

开写前同域语义命中摘记：

```
app/src/main/java/io/legado/app/lib/mobi/decompress/HuffcdicDecompressor.kt:14:class HuffcdicDecompressor(
app/src/main/java/io/legado/app/lib/mobi/decompress/Lz77Decompressor.kt:5:class Lz77Decompressor(private val textRecordSize: Int) : Decompressor {
app/src/main/java/io/legado/app/lib/mobi/decompress/PlainDecompressor.kt:3:class PlainDecompressor : Decompressor {
app/src/main/java/io/legado/app/ui/book/read/page/provider/PunctuationCompress.kt:119:internal class PunctuationCompressor(private val paint: TextPaint) {
```

词面撞名不收：`core/render/PageCurlGeometry.kt` 的 `Curled`、`core/text/layout/glow/GlowTower.kt` 的 `TowerLevel` 仅因子串 "rle" 被正则扫中，语义无关。写入后回显的 `VarintRead2` / `RleRun2` / `RleOut2` / `Rle2Test` 为本单自声明件，非对照。

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|zip|util)/'
```

原文输出摘记：HEAD 内无 `a2/bitpack2`、`a2/rle2`、`a2/diff2` 路径；同域邻近为 `a2/packx2/`（Chunk / Verify / PackStats 分片打包对照）、`a2/zipx2/`（Zip 条目对照）、`a2/wire2/`（Codec / Frame 字节帧对照）、`a2/dict2/`（字典查找对照）、`a2/replace2/`（替换规则对照）、`core/zip/ArchiveImportSelector.kt`。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(bitpack|rle|diff)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 目录邻近命中 mobi/decompress 与 utils/compress；② 类名邻近命中三个 Decompressor 与一个排版标点压缩器；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 11 项：
  1. `app/src/main/java/io/legado/app/lib/mobi/decompress/HuffcdicDecompressor.kt`（MOBI Huffman 解压对照）
  2. `app/src/main/java/io/legado/app/lib/mobi/decompress/Lz77Decompressor.kt`（MOBI LZ77 解压对照）
  3. `app/src/main/java/io/legado/app/lib/mobi/decompress/PlainDecompressor.kt`（MOBI 直通解压对照）
  4. `app/src/main/java/io/legado/app/utils/compress/`（通用工具压缩目录对照）
  5. `app/src/test/java/io/legado/app/utils/compress/`（通用工具压缩测试目录对照）
  6. `app/src/main/java/io/legado/app/ui/book/read/page/provider/PunctuationCompress.kt`（排版标点压缩对照，未碰）
  7. `core/src/main/java/io/legado/app/core/a2/packx2/`（分片打包 / 校验对照）
  8. `core/src/main/java/io/legado/app/core/a2/zipx2/`（Zip 条目选取对照）
  9. `core/src/main/java/io/legado/app/core/a2/wire2/`（字节帧编解码对照）
  10. `core/src/main/java/io/legado/app/core/a2/dict2/`（字典查找解析对照）
  11. `core/src/main/java/io/legado/app/core/a2/replace2/`（文本替换规则对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/bitpack2/`

辅助件 `Model.kt`：

- `enum class PackMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class BitOrder2 { LSB_FIRST, MSB_FIRST }`
- `enum class Endian2 { LE, BE }`
- `data class FieldRead2(val value: Long, val mark: PackMark2)`
- `data class VarintRead2(val value: Long, val consumed: Int, val mark: PackMark2)`

核心件 `Bitpack2.kt`：

- `object Bitpack2`
  - `fun writeField(buf: ByteArray, bitOffset: Int, width: Int, value: Long, order: BitOrder2): PackMark2` —— 定长位域写入；超位域范围掩码截断标 CLAMPED；位宽 / 偏移越界标 INVALID 且不改写缓冲
  - `fun readField(buf: ByteArray, bitOffset: Int, width: Int, order: BitOrder2): FieldRead2` —— 定长位域读出
  - `fun writeInt16(buf: ByteArray, byteOffset: Int, value: Int, endian: Endian2): PackMark2`
  - `fun readInt16(buf: ByteArray, byteOffset: Int, endian: Endian2): FieldRead2`
  - `fun writeInt32(buf: ByteArray, byteOffset: Int, value: Int, endian: Endian2): PackMark2`
  - `fun readInt32(buf: ByteArray, byteOffset: Int, endian: Endian2): FieldRead2`

辅助件 `Varint2.kt`：

- `object Varint2`
  - `fun encodeUVarint(value: Long): ByteArray` —— LEB128 无符号变长整数
  - `fun decodeUVarint(bytes: ByteArray, offset: Int): VarintRead2` —— 续接截断 / 64 位溢出标 INVALID
  - `fun zigzagEncode(value: Long): Long` / `fun zigzagDecode(z: Long): Long`
  - `fun encodeZigzag(value: Long): ByteArray`
  - `fun decodeZigzag(bytes: ByteArray, offset: Int): VarintRead2`

统计画像件 `BitpackStats2.kt`：

- `data class BitpackStats2(rounds, fieldOps, intFieldOps, varintOps, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: BitpackStats2 }`
- `class BitpackStats2Recorder { fun recordField(mark: PackMark2); fun recordIntField(mark: PackMark2); fun recordVarint(mark: PackMark2); fun snapshot(): BitpackStats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/rle2/`

辅助件 `Model.kt`：

- `enum class CompMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class RleRun2(val value: Byte, val count: Int, val mark: CompMark2)`
- `data class CompressOut2(kind, bytes, originalSize, compressedSize, ratio, compressible, mark)`
- `data class RleOut2(val runs: List<RleRun2>, val restored: ByteArray, val mark: CompMark2)`

核心件 `Rle2.kt`：

- `object Rle2`
  - `fun analyze(bytes: ByteArray): List<RleRun2>` —— 游程切分
  - `fun encode(bytes: ByteArray): CompressOut2` —— RLE 编码；游程单段上限 255，超长拆分续接
  - `fun decode(bytes: ByteArray): RleOut2` —— RLE 解码；奇数长度 / 零计数游程标 INVALID

辅助件 `DictComp2.kt`：

- `object DictComp2`
  - `fun compress(bytes: ByteArray): CompressOut2` —— 频次 ≥2 的字节入字典，正文写下标；未命中走 ESC(0xFF) + 字面量；候选超 255 截断标 CLAMPED
  - `fun decompress(bytes: ByteArray): ByteArray` —— 字典解压；坏流就地截断不抛

统计画像件 `CompressStats2.kt`：

- `data class CompressStats2(rounds, rleBytes, dictBytes, runCount, tokenCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: CompressStats2 }`
- `class CompressStats2Recorder { fun recordRle(out: CompressOut2, runCount: Int); fun recordDict(out: CompressOut2, tokenCount: Int); fun snapshot(): CompressStats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/diff2/`

辅助件 `Model.kt`：

- `enum class DiffMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class DiffOp2 { KEEP, DELETE, INSERT }`
- `data class DiffBlock2(op, oldStart, oldEnd, newStart, newEnd, text)`
- `data class DiffResult2(blocks, commonPrefix, commonSuffix, lcsLength, degraded, mark)`

核心件 `Diff2.kt`：

- `object Diff2`
  - `fun diff(old: String, new: String, maxLcs: Int = 64): DiffResult2` —— 前后缀裁剪 → 中段 LCS 回溯 → 相邻同操作块合并；任一串超预算降级整段替换标 CLAMPED；预算非正标 INVALID
  - `fun mergeBlocks(blocks: List<DiffBlock2>): List<DiffBlock2>` —— 相邻同操作块文本拼接、区间外延

辅助件 `Lcs2.kt`：

- `object Lcs2`
  - `fun commonPrefix(a: CharSequence, b: CharSequence): Int`
  - `fun commonSuffix(a: CharSequence, b: CharSequence): Int`
  - `fun lcsLength(a: String, b: String): Int`
  - `fun lcsTable(a: String, b: String): Array<IntArray>` —— LCS 动态规划表

统计画像件 `DiffStats2.kt`：

- `data class DiffStats2(rounds, compareCount, keepBlocks, deleteBlocks, insertBlocks, degradedCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: DiffStats2 }`
- `class DiffStats2Recorder { fun recordDiff(result: DiffResult2); fun snapshot(): DiffStats2 }`

## §45 条测试清单

### bitpack2 · `Bitpack2Test.kt`（15）

1. `fieldLsbWritesByteValue` —— 8 位域 LSB 序写 0xAB，整字节落盘 AB，PLAIN。
2. `fieldMsbPackingOrder` —— 4 位域 MSB 序写 0xB（1011），位反转后低 nibble 为 0xD。
3. `fieldReadRoundtripLsb` —— 10 位域写读回环，读出 0x3A5 与写入一致。
4. `int16LittleEndianBytes` —— 16 位小端 0x1234 落盘 34 12，回读一致。
5. `int16BigEndianBytes` —— 16 位大端 0x1234 落盘 12 34，回读一致。
6. `int32LittleEndianBytes` —— 32 位小端 0x12345678 落盘 78 56 34 12。
7. `int32BigEndianBytes` —— 32 位大端 0x12345678 落盘 12 34 56 78。
8. `uvarintFixedEncodings` —— 0→00、127→7F、128→80 01、300→AC 02 固定编码对账。
9. `zigzagFixedEncodings` —— 0→00、-1→01、1→02、-2→03；03 逆映射回 -2，消费 1 字节。
10. `varintLargeRoundtrip` —— 123456789 无符号与 -987654 有符号写读回环，消费字节数等于编码长度。
11. `fieldSpanningTwoBytes` —— 12 位域从第 4 位起跨两字节，回环保持 0xFFF。
12. `overflowValueClampedToMask` —— 4 位域写超范围 0x1F 截断为 0xF 标 CLAMPED；16 位写 0x10000 低 16 位为 0 标 CLAMPED。
13. `recorderSnapshotCounters` —— 累加器对账轮次 / 位域 / 整数字段 / varint 条数与三态分桶；Empty 基线全零。
14. `illegalWidthAndOffsetInvalid` —— 位宽 0 / 65、偏移负、偏移越界均 INVALID，缓冲保持全零不改写。
15. `emptyAndTruncatedInputs` —— 空缓冲 ASSUMED 基线 0；varint 续接截断 INVALID；空 varint ASSUMED 消费 0；ZigZag 继承坏态。

### rle2 · `Rle2Test.kt`（15）

1. `rlePlainRuns` —— 三段游程 41×3、42×2、43×1，值与计数逐项对账，全 PLAIN。
2. `rleCompressedSizeRepeated` —— 8 个重复字节压成一对 (08,41)，压缩率 0.25，可压。
3. `rleDecodeRestoresMixed` —— 混合串 RLE 编解回环，还原串逐字节等于原始。
4. `longRunSplitIntoChunks` —— 300 个重复字节拆 255 + 45 两段，落盘 FF 77 / 2D 77，还原长度 300。
5. `dictPlainTokenReplace` —— 高频 0x41 入字典为 token 0，解压回环还原原始串。
6. `dictRoundtripMixed` —— 两个高频字节入字典、低频字节走转义，回环一致。
7. `dictCompressibleFlag` —— 紧凑重复可压；八个互异单次字节替换后变大，标不可压。
8. `analyzeRunsConcreteValues` —— 相邻不同字节各成一段，01×2、02×1 对账。
9. `rleSingleByte` —— 单字节编码为一对 (01,value)，体积翻倍，不可压。
10. `runBoundaryTwoHundredFiftyFive` —— 恰 255 个重复字节只落一段，计数 0xFF。
11. `recorderSnapshotCounters` —— 累加器对账轮次 / RLE 字节 / 字典字节 / 游程 / 命中 / 三态分桶；Empty 基线全零。
12. `rleEmptyInputAssumed` —— 空串压缩 ASSUMED，空结构、不可压、压缩率基线 1.0。
13. `rleDecodeOddLengthInvalid` —— 奇数长度 RLE 流 INVALID，还原空列表空串。
14. `rleDecodeZeroCountInvalid` —— 零计数游程跳过、整批复文号 INVALID，其余游程照常还原三枚 0x42。
15. `dictEmptyAssumedAndDecompressGuard` —— 字典空输入 ASSUMED；解压空串返空；转义符缺尾字节就地截断不崩。

### diff2 · `Diff2Test.kt`（15）

1. `identicalStringsKeepAll` —— 同串整段保留，前缀 = 全长，LCS 等于全长，无增删块。
2. `pureInsertBlock` —— 纯插入 X，前后缀各留 ab / c，块序列 INSERT X、KEEP c，重建 abXc。
3. `pureDeleteBlock` —— 纯删除 b，中段只出 DELETE 块，重建 ac。
4. `replaceMiddleLcsAndReconstruct` —— kitten → sitting，LCS 长度 4，块序列重建等于 sitting。
5. `commonPrefixTrimmed` —— 公共前缀「前缀相同」裁出，中段删甲插乙。
6. `commonSuffixTrimmed` —— 公共后缀「尾注」裁出，中段删甲插乙。
7. `lcsLengthKnown` —— ABCBDAB / BDCAB 经典用例 LCS 固定 4；空串两侧返 0。
8. `adjacentBlocksMerged` —— 两段相邻 INSERT 合并为一块，文本拼接 ab、新区间外延。
9. `reconstructFromBlocks` —— 花间一壶酒 → 花间两杯茶，块序列顺拼重建等于新串，前缀 2。
10. `suffixPrefixNoOverlap` —— 前后缀不重叠，prefix + suffix 不超过较短串长。
11. `singleCharPlain` —— 单字符比对前缀即全长，LCS 1，无差异块。
12. `recorderSnapshotCounters` —— 累加器对账轮次 / 各类块数 / 降级次数 / 三态分桶；Empty 基线全零。
13. `thresholdDegradeWholeReplace` —— 任一串超 LCS 预算，降级整段替换标 CLAMPED，块为 DELETE 旧 + INSERT 新。
14. `invalidThresholdFallbackWholeReplace` —— 预算阈值非正，兜底整段替换标 INVALID，降级位为真。
15. `oneSideEmptyAndBothEmpty` —— 一侧为空只出 INSERT / DELETE 块；双空 ASSUMED，块空、LCS 0、前后缀 0。

## §四闸末行原文

```
KOTLIN-LINT: PASS（15 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：12 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（15 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用）：`PackMark2` / `CompMark2` / `DiffMark2`。

- `PLAIN`：正常位打包 / 正常压缩编解 / 正常差异比对，无推定、钳制、非法情形。
- `ASSUMED`：空输入推定态。bitpack2 缓冲为空时回执留基线 0；rle2 空字节串回执空结构不冒充有效压缩；diff2 新旧串皆空留空回执。
- `CLAMPED`：越界钳制 / 阈值降级态。bitpack2 数值超位域无符号范围按掩码截断；rle2 字典候选超 255 截断、超出部分按字面量落盘；diff2 任一串超 LCS 预算整段降级为替换。
- `INVALID`：非法输入态。bitpack2 位宽 / 偏移越界、varint 续接截断或 64 位溢出；rle2 编码流奇数长度、零计数游程；diff2 LCS 预算阈值非正。非法回执占位（0 / 空列表 / 空串），不进正式统计与预测口径。

体例枚举与三态标记正交：`BitOrder2`（LSB / MSB）、`Endian2`（LE / BE）是位序与字节序体例，`DiffOp2`（KEEP / DELETE / INSERT）是差异操作体例，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参 `ByteArray` / `String` / 标量、出参只读回执；上层缓存回填、章节比对、更新提示只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 mobi 解压、utils 压缩、packx2 / zipx2 / wire2 / dict2 / replace2 既有实现无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行排版归上层引擎，bitpack2 只做位域 / 整数字段 / varint 编解码；网络与缓存策略归上层，rle2 只做游程与字典轻量压缩画像；章节级合并 / 文本三路比对归上层，diff2 只做前后缀裁剪、LCS 片段与块合并。
- 三阶（长期维护）：位宽上限 64、游程上限 255、字典频次阈值 2、ESC 预留 0xFF、LCS 默认预算 64 均为显式常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、单字节、全等退化、跨字节位域、超长游程拆分、字典超员、坏流缺尾、前后缀重叠、阈值降级、坏预算、一侧为空、双空均有显式口径，不留空白态与崩溃路径；越界下标、非正预算、坏编码续接在切片与回写前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- bitpack2 未提供 16 / 32 位以外的对齐批量打包、未做位域流指针复用；rle2 未做 LZ77 / 字典窗口回溯、压缩率未按字符集熵做上限预估；diff2 未做 Myers 线段差分、未输出操作脚本的持久化格式，LCS 表为 O(n·m) 内存，超长文本只走降级整段替换。

---

域: core/a2/bitpack2,core/a2/rle2,core/a2/diff2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W351 | 新建 15 | 测试 45 条 | 判废 0 | 对照组 11
