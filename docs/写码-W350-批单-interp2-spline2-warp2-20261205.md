# 写码 W350 · 批单三包：interp2 / spline2 / warp2

- 单号：W350（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件（`Model.kt`）+ 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有 transform2 / trend2 及禁碰区笔迹样条同域实现并存
- 禁令遵守：未本地编译（未跑 gradlew / gradle / javac / kotlinc）；未做 git 写操作；只新建 `.kt`，未改既有 `.kt`

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（浮点带容差 1e-9，R² 对账带 1e-6）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；main 数学库仅引 `kotlin.math`；无 IO / 流 / 线程 / 可变全局。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举 `Mark2`（PLAIN / ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'interp|spline|curve|warp|transform|matrix'
```

原文输出（同域语义命中摘记；`app/build/` 下为构建产物噪声，不计入对照）：

```
core/src/main/java/io/legado/app/core/a2/transform2
core/src/test/java/io/legado/app/core/a2/transform2
```

无 `interp` / `spline` / `warp` / `curve` / `matrix` 同名目录。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Interpolat|Spline|Curve|Warp|Affine|Matrix)' core app
```

同域语义命中摘记（逐行留痕；`AFFINE` 亲属称谓、`InterpolatorProxy` 视图插值器等词面撞名但语义无关者不收）：

```
core/src/main/java/io/legado/app/core/a2/transform2/Affine.kt:22:data class AffineTransform(
core/src/main/java/io/legado/app/core/chronicle/DynasticVitality.kt:64:data class RegimeCurve(
core/src/main/java/io/legado/app/core/chronicle/DynasticVitality.kt:81:data class Curved(
core/src/main/java/io/legado/app/core/globe/LodMorphContinuityResolver.kt:323:enum class BlendCurveStage {
core/src/main/java/io/legado/app/core/relativity/RelativityLabCurve.kt:27:class RelativityLabCurve(points: List<LabPoint>) {
core/src/main/java/io/legado/app/core/render/SilkVeilTransition.kt:48:data class VeilCurveSegment(
core/src/main/java/io/legado/app/core/render/SilkVeilTransition.kt:61:data class VeilConcentrationCurve(
core/src/main/java/io/legado/app/core/render/SilkWeavePattern.kt:61:data class PeriodSize(val warpThreads: Int, val weftThreads: Int)
core/src/main/java/io/legado/app/core/render/SilkWeavePattern.kt:87:data class WeaveMatrix(
core/src/main/java/io/legado/app/core/text/layout/inkpath/Spline.kt:25:data class SplineOut(
core/src/main/java/io/legado/app/core/text/layout/warmap/MarchCurve.kt:10:data class WarPoint(val x: Double, val y: Double)
core/src/main/java/io/legado/app/core/text/layout/warmap/MarchCurve.kt:20:data class CurveSample(
core/src/main/java/io/legado/app/core/topic/satellite/ClockLab.kt:40:data class LabCurvePoint(
core/src/test/java/io/legado/app/core/text/layout/inkpath/SplineTest.kt:11:class SplineTest {
core/src/test/java/io/legado/app/core/text/layout/spring2/SpringCurveTest.kt:15:class SpringCurveTest {
core/src/test/java/io/legado/app/core/text/layout/warmap/MarchCurveTest.kt:15:class MarchCurveTest {
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|component|globe)/'
```

原文输出摘记：HEAD 内无 `a2/interp2`、`a2/spline2`、`a2/warp2` 路径；同域邻近为 `a2/transform2/`（Affine / Polar / TransformStats）、`a2/trend2/`（Trend2 最小二乘）；`core/component/`、`core/globe/` 下无插值 / 样条 / 几何变换同域件。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(interp|spline|warp)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 目录邻近仅 transform2；② 类名邻近命中既有仿射 / 曲线 / 样条实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 7 项：
  1. `core/src/main/java/io/legado/app/core/a2/transform2/Affine.kt`（仿射矩阵 / 合成 / 求逆对照）
  2. `core/src/main/java/io/legado/app/core/a2/transform2/Polar.kt`（极坐标点变换对照）
  3. `core/src/main/java/io/legado/app/core/a2/transform2/TransformStats.kt`（变换画像快照对照）
  4. `core/src/main/java/io/legado/app/core/a2/trend2/Trend2.kt`（等距序号最小二乘趋势对照）
  5. `core/src/main/java/io/legado/app/core/text/layout/inkpath/Spline.kt`（笔迹样条对照；禁碰区仅留痕，未读未改）
  6. `core/src/test/java/io/legado/app/core/text/layout/inkpath/SplineTest.kt`（笔迹样条测试对照；禁碰区仅留痕）
  7. `core/src/main/java/io/legado/app/core/relativity/RelativityLabCurve.kt`（Lab 曲线对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/interp2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class InterpSample2(val value: Double, val mark: Mark2)`
- `data class InterpSeries2(val values: List<Double>, val marks: List<Mark2>, val mark: Mark2)`
- `data class FitLine2(val slope: Double, val intercept: Double, val meanX: Double, val meanY: Double, val rSquared: Double, val sampleCount: Int, val mark: Mark2)`

核心件 `Interp2.kt`：

- `object Interp2`
  - `fun linear(xs: List<Double>, ys: List<Double>, x: Double): InterpSample2` —— 分段线性；越界钳端点 CLAMPED，单点持平 ASSUMED
  - `fun cubicHermite(xs: List<Double>, ys: List<Double>, x: Double): InterpSample2` —— 三次 Hermite，有限差分斜率；两点退线性 ASSUMED
  - `fun leastSquaresLine(xs: List<Double>, ys: List<Double>): FitLine2` —— 显式 (x,y) 一元一次 LSQ；斜率 Sxy/Sxx，截距 ȳ − slope·x̄，R²=1−SSres/SStot
  - `fun fitValue(fit: FitLine2, x: Double): Double` —— 拟合线直接求值
  - `fun fitAt(fit: FitLine2, x: Double, xLo: Double, xHi: Double): InterpSample2` —— 区间内 PLAIN；区间外外延推定 ASSUMED
  - `fun linearSeries(xs: List<Double>, ys: List<Double>, targets: List<Double>): InterpSeries2` —— 批量线性插值，逐点对齐

统计画像件 `Interp2Stats2.kt`：

- `data class Interp2Stats2(rounds, sampleCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Interp2Stats2 }`
- `class Interp2Stats2Recorder { fun recordSample(sample: InterpSample2); fun recordFit(fit: FitLine2); fun snapshot(): Interp2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/spline2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `data class SplinePoint2(val x: Double, val y: Double)`
- `data class SplineSample2(val point: SplinePoint2, val mark: Mark2)`
- `data class Resample2(val points: List<SplinePoint2>, val count: Int, val mark: Mark2)`

核心件 `Spline2.kt`：

- `object Spline2`
  - `fun sample(points: List<SplinePoint2>, t: Double): SplineSample2` —— Catmull-Rom 取点；t∈[0,n−1]，段号取整、段内 u；端点幽灵点钳制
  - `fun chordLengths(points: List<SplinePoint2>): List<Double>` —— 累计弦长表，首项 0、末项总弧长
  - `fun resampleUniform(points: List<SplinePoint2>, count: Int): Resample2` —— 参数等距重采样；count≤0 INVALID，count=1 退中点 ASSUMED
  - `fun resampleByLength(points: List<SplinePoint2>, count: Int): Resample2` —— 弧长等距重采样；按累计弦长分数定位、段内直线插值

统计画像件 `Spline2Stats2.kt`：

- `data class Spline2Stats2(rounds, sampleCount, resampleCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Spline2Stats2 }`
- `class Spline2Stats2Recorder { fun recordSample(sample: SplineSample2); fun recordResample(result: Resample2); fun snapshot(): Spline2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/warp2/`

辅助件 `Model.kt`：

- `enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }`
- `enum class Boundary2 { WRAP, CLAMP, CROP }`
- `data class Pt2(val x: Double, val y: Double)`
- `data class WarpMatrix2(val m00: Double, val m01: Double, val m10: Double, val m11: Double, val tx: Double, val ty: Double, val singular: Boolean)`
- `data class Rect2(val xmin: Double, val ymin: Double, val xmax: Double, val ymax: Double)`
- `data class WarpPoint2(val point: Pt2, val inBounds: Boolean, val mark: Mark2)`
- `data class WarpField2(val points: List<WarpPoint2>, val mark: Mark2)`

核心件 `Warp2.kt`：

- `object Warp2`
  - `fun identity(): WarpMatrix2` —— 单位阵基线
  - `fun scale(sx: Double, sy: Double): WarpMatrix2` —— 缩放；零轴向标 singular
  - `fun translate(tx: Double, ty: Double): WarpMatrix2` —— 纯平移
  - `fun rotate(deg: Double): WarpMatrix2` —— 逆时针旋转（角度制）
  - `fun compose(left: WarpMatrix2, right: WarpMatrix2): WarpMatrix2` —— 合成 M = L·R，先右后左
  - `fun inverse(m: WarpMatrix2): WarpMatrix2` —— 求逆；行列式近 0 回单位阵标 singular
  - `fun apply(m: WarpMatrix2, p: Pt2): Pt2` —— 顺向映射
  - `fun applyBoundary(m: WarpMatrix2, p: Pt2, bounds: Rect2, policy: Boundary2): WarpPoint2` —— 单点变换 + 边界策略处置
  - `fun warpField(m: WarpMatrix2, points: List<Pt2>, bounds: Rect2, policy: Boundary2): WarpField2` —— 点列批量变换

统计画像件 `Warp2Stats2.kt`：

- `data class Warp2Stats2(rounds, pointCount, plainCount, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Warp2Stats2 }`
- `class Warp2Stats2Recorder { fun recordPoint(point: WarpPoint2); fun recordField(field: WarpField2); fun snapshot(): Warp2Stats2 }`

## §45 条测试清单

### interp2 · `Interp2Test.kt`（15）

1. `linearBetweenPoints` —— 两点直线中点取两端点均值 3.0，PLAIN。
2. `linearSegmentSlope` —— 三段折线在 [1,3] 段中点按段斜率插值得 6.0。
3. `cubicHermiteTriangleHalf` —— 三角折线 Hermite 段首半程取 1.25（差分斜率 2 / 0 / −2 对账）。
4. `lsPerfectLine` —— 完全直线 LSQ 斜率 2、截距 1、均值 x̄=1.5、ȳ=4、R²=1、样本 4。
5. `lsNoisyLine` —— 抖动序列斜率 1.1、截距 1.1、ȳ=2.75，R²≈0.69142857 介于 0 与 1。
6. `fitValueOnLine` —— 拟合线直接求值，x=5 得 11.0。
7. `linearSeriesTargets` —— 批量线性插值 targets 0/1/2 对齐 0/2/4，整批 PLAIN。
8. `cubicEndpointsTakeKnots` —— 三次插值取首尾结点值 0.0，端点钳回标 CLAMPED。
9. `singlePointAssumedConstant` —— 单点样本持平兜底，任意查询点返常数 7.0，ASSUMED。
10. `outOfRangeClampedLow` —— 查询点低于首结点，钳回首点 1.0，CLAMPED。
11. `outOfRangeClampedHigh` —— 查询点高于末结点，钳回末点 5.0，CLAMPED。
12. `fitExtrapolationMarkedAssumed` —— 区间内求值 PLAIN；区间外外延 x=10 得 21.0，ASSUMED。
13. `recorderSnapshotCounters` —— 累加器对账轮次 4 / 样本 4 / 三态分桶；Empty 基线等值。
14. `emptyAndMismatchAndNonMonotonicInvalid` —— 空序列、长度不齐、横坐标非严格递增均占位 NaN 标 INVALID。
15. `cubicTwoPointsLinearFallbackAssumed` —— 三次插值两点退线性得 3.0，标 ASSUMED，不崩不除零。

### spline2 · `Spline2Test.kt`（15）

1. `crEndpointsMatchKnots` —— CR 取首尾结点 (0,0) / (3,3)，t=0 与 n−1 端点钳回 CLAMPED。
2. `crReproducesStraightLine` —— 共线直线 CR 精确复现，t=1.5 取 (1.5, 1.5)，PLAIN。
3. `crSmoothBetween` —— 折线上凸段 CR 中段取 (1.375, 0.5)，基函数系数对账。
4. `resampleUniformCountEqualsKnots` —— 参数等距四点重采样恰还原四个结点。
5. `resampleUniformCountOdd` —— 奇数三点重采样，端点不动，中段 t=1.5 取 (1.5, 1.5)。
6. `chordLengthsSum` —— 水平四点累计弦长 [0,1,2,3]，总弧长 3。
7. `resampleByLengthEvenSpacing` —— 弧长等距四点在水平线上均匀落 0/1/2/3。
8. `resampleByLengthCountTwo` —— 两点直线弧长重采样三点，中点恰 (1,2)。
9. `twoPointsDegenerateLinear` —— 两点样本参数重采样退化为段内直线插值。
10. `resampleCountOneAssumed` —— 重采样仅取一点退化为参数中点 (1.5,1.5)，ASSUMED。
11. `endpointGhostClamp` —— 首段幽灵点钳制不崩；段内 PLAIN，t=0 端点钳回首点 CLAMPED。
12. `recorderSnapshotCounters` —— 累加器对账轮次 3 / 重采样点数 4 / 三态分桶；Empty 基线等值。
13. `emptyInvalid` —— 空序列取点占位 NaN；空序列重采样返空列表标 INVALID。
14. `resampleCountNonPositiveInvalid` —— 点数 0 或负返空列表标 INVALID，不崩不除零。
15. `nonMonotonicInvalid` —— 横坐标回退序列判 INVALID，不参与取点。

### warp2 · `Warp2Test.kt`（15）

1. `translateMovesPoint` —— 纯平移把原点移到 (2,3)。
2. `scalePoint` —— 缩放把 (1,2) 拉到 (2,6)。
3. `rotate90Deg` —— 逆时针 90° 把 (1,0) 转到 (0,1)。
4. `composeThenApply` —— 先缩放 2 倍再平移 (3,4)，(1,1) 落到 (5,6)。
5. `inverseOfScale` —— 缩放矩阵求逆，轴向因子 0.5 与 0.25，非 singular。
6. `inverseRoundTrip` —— 旋转加平移后逆变换把点还原到原值，容差 1e-9。
7. `wrapAround` —— 回绕策略 (12,−1) 折回 (2,9)，inBounds=true，PLAIN。
8. `clampInsideUnchanged` —— 边界内点钳制策略下保持原值 (3,4)，PLAIN。
9. `clampOutOfRange` —— 钳制策略越界点夹回 (10,0)，CLAMPED。
10. `cropRejectsOutside` —— 裁剪策略越界点 inBounds=false，标 INVALID 交上层丢弃。
11. `cropKeepsInside` —— 裁剪策略边界内点保留落点，PLAIN。
12. `recorderSnapshotCounters` —— 累加器对账轮次 2 / 点数 2 / 三态分桶；Empty 基线等值。
13. `singularScaleZeroInverseFallback` —— 零轴向缩放为奇异阵，求逆回单位阵标 singular。
14. `emptyFieldInvalid` —— 空点列批量变换返空列表，标 INVALID。
15. `invalidBoundsRejected` —— 边界框 min>max，单点与点列均判 INVALID，inBounds=false。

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

三包各包内自声明同一套四值枚举 `Mark2`（不跨包引用）：

- `PLAIN`：正常插值 / 正常取点 / 正常变换，无推定、钳制、非法情形。
- `ASSUMED`：兜底推定态。interp2 中单点样本持平、两点三次退线性、拟合线区间外外延；spline2 中单点持平、重采样仅取一点退中点；warp2 中保留奇异兜底占位语义（本包边界流程未产生推定回执，枚举位留作完备收口）。
- `CLAMPED`：越界钳制态。interp2 中查询点超出样本区间钳回最近端点；spline2 中参数超出 [0,n−1] 钳回首尾结点；warp2 中落点越出边界框夹回边界边。
- `INVALID`：非法输入态。空序列、横纵坐标长度不齐、横坐标非严格递增、重采样点数非正、空点列、边界框 min>max；非法回执占位（NaN / 空列表 / inBounds=false），不进正式统计与落点口径。

体例枚举与三态标记正交：`Boundary2`（回绕 / 钳制 / 裁剪）是边界处置策略，不与三态混用；WRAP 落点恒 PLAIN，CLAMP 越界记 CLAMPED，CROP 越界记 INVALID。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数入口，入参 `List<Double>` / `List<Pt2>` / 标量、出参只读回执；上层阅读曲线画像、轨迹平滑、坐标落点只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 transform2（仿射 / 极坐标）、trend2（等距序号 LSQ）及禁碰区笔迹样条无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与排版归上层引擎，interp2 只做一维插值与直线拟合；轨迹 / 笔划成形归上层，spline2 只做 CR 取点与重采样；渲染落点与拾取归上层，warp2 只做 2D 矩阵变换与边界处置。
- 三阶（长期维护）：Hermite 差分口径、CR 基函数系数、弧长分段定位、矩阵合成与求逆行列式阈值 1e-12 均为显式常量，策略调参不改内核；三态枚举把「推定 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空输入、单点、两点退化、横坐标回退、越界查询、重采样点数非正、零轴向奇异、边界框倒置、空点列均有显式口径，不留空白态与崩溃路径；除零 / 越界下标 / 非正分母在切片与归一前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- interp2 未提供牛顿 / 样条等更高阶插值、未给外推置信区间；cubic Hermite 不保证单调保形。spline2 未做闭合环处理、未按曲率自适应加密；弧长重采样在共线退化段按常数点占位。warp2 未提供错切 / 透视投影矩阵、未做多边形裁剪；WRAP 策略假设边界框宽高为正，零宽 / 零高框已回退到 min 边。

---

域: core/a2/interp2,core/a2/spline2,core/a2/warp2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W350 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 7
