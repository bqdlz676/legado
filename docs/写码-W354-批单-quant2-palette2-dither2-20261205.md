# 写码 W354 · 批单三包：quant2 / palettex2 / dither2

- 单号：W354（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（`Model.kt`）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 命名仲裁：派单拟名 `palette2/` 与既有 `core/a2/palette2/` 同域目录占用，按仓库 `dict2/dictx2`、`csv2/csvx2`、`toc2/tocx2` 先例落 `palettex2/` 并存；`quant2/`、`dither2/` 在 a2 下无同名冲突
- 禁令遵守：未本地编译（未跑 gradlew / gradle / javac / kotlinc）；未做 git 写操作；只新建 `.kt`，未改既有 `.kt`

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（色值给 ARGB 整数，距离 / 误差给整数对账）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；main 数学库仅引 `kotlin.math`；无 IO / 流 / 线程 / 可变全局；未引 `android.graphics`、未碰 `Bitmap`，像素缓冲只用 `IntArray`。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Quant2Mark2` / `Palettex2Mark2` / `Dither2Mark2`，取值 PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'quant|palette|dither|color|colour'
```

原文输出（同域语义命中摘记；`app/build/` 下构建产物与 `app/src/main/res/color` 资源目录为噪声，不计入对照）：

```
core/src/main/java/io/legado/app/core/a2/palette2
core/src/main/java/io/legado/app/core/a2/solarcolor2
core/src/main/java/io/legado/app/core/text/layout/dither
core/src/main/java/io/legado/app/core/text/layout/palette
core/src/test/java/io/legado/app/core/a2/palette2
core/src/test/java/io/legado/app/core/a2/solarcolor2
core/src/test/java/io/legado/app/core/text/layout/dither
core/src/test/java/io/legado/app/core/text/layout/palette
```

无 `quant` / `dither` 同名 a2 目录；`palette2` 目录已被既有包占用，本单调色板包改落 `palettex2/`。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Quantiz|Palette|Dither|ColorSpace|ColorUtil)' core app
```

同域语义命中摘记（逐行留痕；词面撞名但语义无关者单列）：

```
core/src/main/java/io/legado/app/core/a2/palette2/PaletteStats.kt:17:data class PaletteStats(
core/src/main/java/io/legado/app/core/a2/palette2/PaletteStats.kt:37:class PaletteStatsRecorder {
core/src/main/java/io/legado/app/core/a2/palette2/Pick.kt:4:data class QuantizedColor(val argb: Int, val count: Long)
core/src/main/java/io/legado/app/core/a2/palette2/Quantize.kt:15:data class QuantizeResult(
core/src/main/java/io/legado/app/core/a2/theme2/Palette.kt:6:enum class PaletteSlot { BACKGROUND, BODY, ACCENT, MUTED }
core/src/main/java/io/legado/app/core/a2/theme2/Palette.kt:24:class Palette(input: Map<PaletteSlot, Int> = emptyMap()) {
core/src/main/java/io/legado/app/core/sky/SkyAtmosphereCoupler.kt:103:    enum class PaletteToken { INK, STONE_BLUE, GOLD, SILK, PAPER }
core/src/main/java/io/legado/app/core/sky/SkyAtmosphereCoupler.kt:150:    data class AtmospherePalette(
core/src/main/java/io/legado/app/core/text/layout/dither/DitherStats.kt:10:class DitherStats {
core/src/main/java/io/legado/app/core/text/layout/dither/DitherStats.kt:97:data class DitherStatsSnapshot(
core/src/main/java/io/legado/app/core/text/layout/dither/Quantize.kt:100:data class QuantizeResult(
core/src/main/java/io/legado/app/core/text/layout/palette/PaletteDerive.kt:83:data class DerivedPalette(
core/src/main/java/io/legado/app/core/text/layout/palette/PaletteStats.kt:9:class PaletteStats {
core/src/main/java/io/legado/app/core/text/layout/palette/PaletteStats.kt:64:data class PaletteStatsSnapshot(
core/src/main/java/io/legado/app/core/theme/InkPaletteContract.kt:94:    data class InkPalette(
core/src/main/java/io/legado/app/core/theme/InkPaletteContract.kt:131:    data class Rejected(val reason: String) : InkPaletteOutcome
core/src/main/java/io/legado/app/core/theme/InkPaletteContract.kt:134:    data class InsufficientData(val reason: String) : InkPaletteOutcome
core/src/test/java/io/legado/app/core/a2/palette2/Palette2Test.kt:15:class Palette2Test {
core/src/test/java/io/legado/app/core/text/layout/dither/DitherKernelTest.kt:15:class DitherKernelTest {
core/src/test/java/io/legado/app/core/text/layout/palette/PaletteDeriveTest.kt:13:class PaletteDeriveTest {
core/src/test/java/io/legado/app/core/text/layout/palette/PaletteStatsTest.kt:15:class PaletteStatsTest {
core/src/test/java/io/legado/app/core/theme/InkPaletteContractTest.kt:21:class InkPaletteContractTest {
app/src/main/java/io/legado/app/ui/components/inkslate/contract/InkPalette.kt:14:enum class InkPalette(
app/src/test/java/io/legado/app/ui/components/ComponentPaletteTest.kt:11:class ComponentPaletteTest {
app/src/test/java/io/legado/app/ui/components/ToastPaletteTest.kt:11:class ToastPaletteTest {
```

### ③ HEAD 树层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|render|component)/'
```

HEAD 内邻近命中（全量树较长，仅摘记同域 / 邻近路径）：

```
core/src/main/java/io/legado/app/core/a2/palette2/PaletteStats.kt
core/src/main/java/io/legado/app/core/a2/palette2/Pick.kt
core/src/main/java/io/legado/app/core/a2/palette2/Quantize.kt
core/src/main/java/io/legado/app/core/a2/solarcolor2/Jieqi.kt
core/src/main/java/io/legado/app/core/a2/solarcolor2/Named.kt
core/src/main/java/io/legado/app/core/a2/solarcolor2/SolarColorStats.kt
core/src/main/java/io/legado/app/core/a2/statx2/Quantile.kt
core/src/main/java/io/legado/app/core/a2/theme2/Palette.kt
core/src/test/java/io/legado/app/core/a2/palette2/Palette2Test.kt
core/src/test/java/io/legado/app/core/a2/solarcolor2/SolarColor2Test.kt
```

HEAD 内无 `a2/quant2`、`a2/dither2` 路径；`render/`、`component/` 下无量化 / 调色板 / 抖动同名件。

### ④ origin/green 树层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(quant|palette|dither)'
```

原文输出：空（exit=1，无命中）。

### 对照组留痕（判废恒 0，不删不改不跳过）

1. `core/src/main/java/io/legado/app/core/a2/palette2/`（既有中位切分 `Quantize.kt` + 加权主色挑选 `Pick.kt` + `PaletteStats.kt`；与本单 palettex2 同域对照）
2. `core/src/main/java/io/legado/app/core/a2/solarcolor2/`（节气色名 `Jieqi.kt` / `Named.kt` / `SolarColorStats.kt`；色名相邻对照）
3. `core/src/main/java/io/legado/app/core/text/layout/dither/`（禁碰区：`BayerMatrix.kt` / `DitherGate.kt` / `Quantize.kt` / `SeamCheck.kt`；对照不碰）
4. `core/src/main/java/io/legado/app/core/text/layout/palette/`（禁碰区：`Argb.kt` / `DominantHue.kt` / `PaletteDerive.kt` / `PaletteStats.kt`；对照不碰）
5. `core/src/main/java/io/legado/app/core/a2/theme2/Palette.kt`（槽位调色板 `PaletteSlot`；词面撞名、语义为主题槽位，不同域）
6. `core/src/main/java/io/legado/app/core/sky/SkyAtmosphereCoupler.kt`（`AtmospherePalette` / `PaletteToken`；天象词面对照）
7. `core/src/main/java/io/legado/app/core/theme/InkPaletteContract.kt`（墨色契约 `InkPalette`；主题词面对照）
8. `app/src/main/java/io/legado/app/ui/components/inkslate/contract/InkPalette.kt`（禁碰 ui 枚举；词面对照）

## §三包契约

### 包 1：`core/src/main/java/io/legado/app/core/a2/quant2/`（数值量化内核）

核心件 `Quant2.kt`：
- `fun scalar(value: Int, levels: Int): ScalarQuant2` —— 标量均匀量化就近落级，级代表值 `rep(k)=round(k·255/(levels−1))`；级数 <2 判 INVALID，值越界先钳回 0..255 标 CLAMPED。
- `fun quantizeColor(argb: Int, levels: Int): ArgbQuant2` —— R/G/B 三轴均匀量化，Alpha 原样保留；回执带三通道误差列表。
- `fun downgradeDepth(argb: Int, keptBits: Int): DepthDowngrade2` —— 按位掩码保留每通道高 keptBits 位，低位清零；keptBits 越界 [1,8] 判 INVALID。
- `fun errorMagnitude(sourceArgb: Int, outArgb: Int): Int` —— RGB 通道绝对差之和（曼哈顿距离），累计失真对账。
- `fun quantizeBatch(argbs: List<Int>, levels: Int): List<ArgbQuant2>` —— 批量色量化，顺序对齐入参。

辅助件 `Model.kt`：枚举 `Quant2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`；回执 data class `ScalarQuant2` / `ChannelOut2` / `ArgbQuant2` / `DepthDowngrade2`。

统计画像件 `Quant2Stats2.kt`：
- `data class Quant2Stats2(rounds, scalarRounds, colorRounds, depthRounds, plainCount, assumedCount, clampedCount, invalidCount, totalAbsError)`；`companion object { val Empty }`
- `class Quant2Stats2Recorder { fun recordScalar(s: ScalarQuant2); fun recordColor(c: ArgbQuant2); fun recordDepth(d: DepthDowngrade2); fun snapshot(): Quant2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/palettex2/`（调色板生成内核）

核心件 `Palettex2.kt`：
- `fun medianCut(argbs: List<Int>, requested: Int): Palettex2Out2` —— 中位切分：沿最宽轴排序对半切箱，箱质心通道平均；请求色数 ≤0 判 INVALID，像素少于请求标 CLAMPED。
- `fun trim(entries: List<FreqColor2>, minCount: Long, cap: Int): TrimOut2` —— 频次裁剪：剔低于下限，按频次降序（平局 ARGB 升序）取前 cap；minCount <0 或 cap ≤0 判 INVALID。
- `fun nearest(argb: Int, palette: List<Int>): Nearest2` —— 最近色查找，RGB 平方距离，平局取先出现标号；空板判 INVALID。
- `fun merge(a: List<Int>, b: List<Int>): MergedPalette2` —— 稳定去重合并，先左板后右板，重复色只留首次；两板皆空判 INVALID。

辅助件 `Model.kt`：枚举 `Palettex2Mark2`；`FreqColor2(argb, count)` / `Palettex2Out2` / `Nearest2` / `MergedPalette2` / `TrimOut2`。

统计画像件 `Palettex2Stats2.kt`：
- `data class Palettex2Stats2(rounds, medianRounds, trimRounds, nearestRounds, mergeRounds, plainCount, assumedCount, clampedCount, invalidCount, keptColors)`；`companion object { val Empty }`
- `class Palettex2Stats2Recorder { fun recordMedian(out: Palettex2Out2); fun recordTrim(out: TrimOut2); fun recordNearest(out: Nearest2); fun recordMerge(out: MergedPalette2); fun snapshot(): Palettex2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/dither2/`（抖动内核）

核心件 `Dither2.kt`：
- `fun bayer(order: Int): IntArray` —— 2×2 / 4×4 Bayer 矩阵副本；阶数非法返空数组。
- `fun ordered(gray: IntArray, width: Int, height: Int, levels: Int, order: Int): OrderedDither2` —— 有序抖动：按 Bayer 阈值调明暗，压到 levels 级；宽高 ≤0、级数 <2、尺寸不齐、阶数非法判 INVALID。
- `fun floydSteinberg(gray: IntArray, width: Int, height: Int, levels: Int): FsDither2` —— FS 误差扩散：右 7/16、左下 3/16、正下 5/16、右下 1/16；贴边不向外扩散，末行不向下扩散；回执带 `rowsDiffused`。
- `fun downwardDiffusionAllowed(row: Int, height: Int): Boolean` —— 边界行判定：末行与越出行不向下扩散误差，供帧边收口对账。

辅助件 `Model.kt`：枚举 `Dither2Mark2`；`OrderedDither2(pixels, width, height, mark)` / `FsDither2(pixels, width, height, rowsDiffused, mark)`。

统计画像件 `Dither2Stats2.kt`：
- `data class Dither2Stats2(rounds, orderedRounds, fsRounds, plainCount, assumedCount, clampedCount, invalidCount, keptPixels)`；`companion object { val Empty }`
- `class Dither2Stats2Recorder { fun recordOrdered(out: OrderedDither2); fun recordFs(out: FsDither2); fun snapshot(): Dither2Stats2 }`

## §45 条测试清单

### quant2 · `Quant2Test.kt`（15）

正例：
1. `scalarMidLevelQuarter` —— 128 量化 4 级落第 2 级，回代 170，误差 −42，PLAIN。
2. `scalarEndpointZero` —— 0 量化 2 级落第 0 级，回代 0，误差 0。
3. `colorQuarterLevelsMidGray` —— 中灰 4 级量化回代 `0xFFAAAAAA`，三通道误差均 −42。
4. `depthDowngradeFourBitsWhite` —— 白色 4 位深降级回代 `0xFFF0F0F0`，每通道误差 15。
5. `errorMagnitudeBlackWhite` —— 纯黑到纯白 RGB 曼哈顿距离 255×3=765。

边界：
6. `scalarEndpointMax` —— 255 量化 2 级落第 1 级，回代 255，误差 0。
7. `scalarNegativeClamped` —— 负值先钳回 0 再量化，CLAMPED，回代 0。
8. `scalarOverMaxClamped` —— 超 255 先钳回 255 再量化，CLAMPED，回代 255。
9. `depthDowngradeFiveBitsMixed` —— `0xFF123456` 5 位降级回代 `0xFF103050`，误差 [2,4,6]。
10. `statsRecorderSnapshotAccumulates` —— 批量顺序对齐；快照轮次 2 / 色 1 / 位深 1 / PLAIN 2 / 累计误差 171；Empty 基线全零。

非法：
11. `scalarInvalidLevelsOne` —— 级数 1 判 INVALID，回执占位 0。
12. `scalarInvalidLevelsZero` —— 级数 0 判 INVALID。
13. `colorInvalidLevelsOne` —— 色量化级数 <2 判 INVALID，误差列表为空。
14. `depthInvalidBitsZero` —— 位深 0 判 INVALID，误差列表为空。
15. `depthInvalidBitsNine` —— 位深 9 超 8 位通道判 INVALID。

### palettex2 · `Palettex2Test.kt`（15）

正例：
1. `medianCutTwoClustersSplitIntoTwo` —— 红 / 蓝两簇各十像素切两箱，质心分属两簇，PLAIN。
2. `medianCutSingleBoxOneColor` —— 单色十二像素出一个质心即原色。
3. `trimKeepsTopFrequent` —— 剔蓝色低频次，前两名红 / 绿保留，裁剪 1 条。
4. `nearestFindsClosest` —— 目标 `0xFF909090` 距中灰平方距离 768，近于黑 62208、白 36963，命中标号 2。
5. `mergeUnionDedup` —— 两板合并稳定去重，绿重复剔除 1 条，结果红 / 绿 / 蓝。

边界：
6. `medianCutFewerPixelsThanRequested` —— 像素少于请求色数按实截断，CLAMPED，actual 3。
7. `trimBoundaryCountEquality` —— 频次恰等于下限保留，低于下限剔除，裁剪 1 条。
8. `nearestTiebreakFirstIndex` —— 两候选同色平局取先出现标号 0，距离 0。
9. `mergeOneSideEmpty` —— 一侧空板合并即另一侧，无重复剔除。
10. `statsRecorderSnapshotAccumulates` —— 出板 / 查找 / 合并三类回执对账；快照轮次 3 / PLAIN 3 / 保留 6；Empty 基线全零。

非法：
11. `medianCutRequestedZero` —— 请求色数 0 判 INVALID，空列表。
12. `medianCutRequestedNegative` —— 请求色数为负判 INVALID。
13. `medianCutEmptyPixels` —— 候选像素为空判 INVALID。
14. `trimNegativeMinCount` —— 频次下限为负判 INVALID，保留空，裁剪条数等于候选总数。
15. `trimNonPositiveCap` —— 容量 cap 非正判 INVALID。

### dither2 · `Dither2Test.kt`（15）

正例：
1. `bayerMatrixOrderFourLengthSixteen` —— 4×4 矩阵长度 16，首行四值 0 / 8 / 2 / 10。
2. `orderedSinglePixelBlackStaysBlack` —— 单像素黑色 2 级有序抖动仍落黑，PLAIN。
3. `orderedTwoLevelRampMembership` —— 三段灰度压 2 级，每像素非黑即白，长度 3。
4. `fsSinglePixelNoLeak` —— FS 单像素无邻居可扩散，回执单像素不越界。
5. `fsTwoRowRampShape` —— 2×2 斜坡 FS 扩散后首像素落黑，右下两像素落白，长度 4。

边界：
6. `bayerOrderTwoLengthFour` —— 2×2 矩阵长度 4，值序 0 / 2 / 3 / 1。
7. `orderedBoundaryLastRowNoWrap` —— 2×2 帧有序抖动不发生列回绕，四像素非黑即白。
8. `fsBoundaryLastColumnNoRightLeak` —— FS 末列不向帧外右邻扩散，2×2 小帧正常出栅。
9. `fsRowsDiffusedCount` —— 3×1 帧仅前两行向下扩散，`rowsDiffused=2`，末行不向下扩散。
10. `statsRecorderSnapshotAccumulates` —— 有序 + 扩散两类回执对账；快照轮次 2 / 有序 1 / 扩散 1 / PLAIN 2 / 保留 7；Empty 基线全零。

非法：
11. `orderedWidthNonPositive` —— 帧宽 ≤0 判 INVALID，空数组。
12. `orderedLevelTooLow` —— 输出级数 <2 判 INVALID。
13. `orderedSizeMismatch` —— 像素长度与宽高不齐判 INVALID。
14. `fsHeightNonPositive` —— FS 帧高 ≤0 判 INVALID。
15. `fsSizeMismatch` —— FS 像素长度与宽高不齐判 INVALID。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖（命中 0）
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖（命中 0）
✓ 跨包隔离：三包互相 import 命中 0；main 数学库仅引 kotlin.math
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

扫描计数留痕：`main files: 9, test files: 3`；`platform-hits-main: 0, platform-hits-test: 0`；`cross-pkg-imports: 0`；`test-annotations: 45`；`ignore: 0`；`assert-not-null: 0`。

## §三态说明

三包各包内自声明同一套四值枚举（不跨包引用；`Quant2Mark2` / `Palettex2Mark2` / `Dither2Mark2`）：

- `PLAIN`：正常量化 / 正常出板 / 正常抖动，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。本三包边界流程未产生推定回执；枚举位留作完备收口，后续单点 / 退化样本持平口径可直接落此桶。
- `CLAMPED`：越界钳制 / 截断态。quant2 标量输入 <0 或 >255 先钳回端点；palettex2 候选像素少于请求色数按实有像素截断；dither2 贴边像素按框内口径处理、向外不扩散。
- `INVALID`：非法输入态。级数 <2、位深越界、请求色数 ≤0、频次下限 <0、容量 ≤0、宽高 ≤0、像素长度与尺寸不齐、矩阵阶数非法、空候选；非法回执占位（0 / 空列表 / 空数组 / 标号 −1），不进正式统计与渲染口径。

三态标记与处置策略正交：策略描述「怎么切 / 怎么扩散」，标记描述「这条回执落在哪类口径」，二者不混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参标量 / `List<Int>` / `IntArray`，出参只读回执；上层做色彩量化、主色挑选、帧抖动时只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀；palettex2 与既有 `a2/palette2`（中位切分 + 主色挑选）、禁碰区 `text/layout/palette`、`text/layout/dither` 无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：文字排版与翻页归上层引擎，quant2 只做数值 / 色通道量化，palettex2 只做色箱分组与选色合并，dither2 只做阈值抖动与误差扩散。
- 三阶（长期维护）：级代表值公式、Bayer 矩阵原值、FS 权重 7/16·3/16·5/16·1/16、频次平局排序口径均为显式常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、单点、单色簇、像素不足请求、频次等于下限、同色平局、一侧空板、末列 / 末行贴边、尺寸不齐、非正宽高、非法矩阵阶数均有显式口径，不留空白态与崩溃路径；除零 / 越界下标 / 非正分母在切片与归一前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- quant2 未提供非均匀量化、向量误差失真度量（如 CIE 色差）；色量化未做感知加权空间。palettex2 未做加权空间聚类、未给色板对比度校核；中位切分按 RGB 欧氏距离分组，不保证色相连续。dither2 未提供蓝噪声抖动、误差扩散的有序噪声注入；FS 扩散在整数截离差下可能出现轻微暗角，未做增益补偿。
- 三态中 `ASSUMED` 桶本批无生产回执落入，单测未直接覆盖；留待后续退化样本口径接入后补断言。

---

域: core/a2/quant2,core/a2/palettex2,core/a2/dither2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W354 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 8
