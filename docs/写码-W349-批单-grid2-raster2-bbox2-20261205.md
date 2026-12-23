# 写码 W349 · 批单三包：grid2 / raster2 / bbox2

- 单号：W349（甲组纯计算，批单制一单三包）
- 落地日期：2026-12-05
- 仓库根：`/home/user/Doubao/chats/38454122521460994/legado`（全程绝对路径）
- 范围：仅 `core/a2` 下三个纯计算包；未碰 `app/ui`、`core/text`、`core/render`、`data_scripts`
- 包内结构（每包齐）：核心件 + 辅助件 + 统计画像件（`XxxStats2` 含 `companion object { val Empty }` 与 `snapshot()`）+ 同名 Test 件
- 三包互不 import，与既有网格 / 栅格 / 边界盒同域实现并存

## §件头结论

- 新建 3 个互不 import 的纯计算包，共 12 个 `.kt`：main 9、test 3。
- 测试 45 条：每包 15 条，正例 / 边界 / 非法三类齐备；无 `@Ignore`，无仅 `assertNotNull` 占位断言，断言均给具体值（坐标、序号、计数、集合等值）。
- 三包 main + test 内 `import android.` / `import androidx.` / `io.legado.app.ui` 命中为 0；三包互相 import 命中为 0；无 IO / 流 / 线程 / 协程 / 可变全局。
- 纯函数 + 不可变 data class；三态用各包内自声明枚举（`Grid2Probe2` / `Raster2Probe2` / `BBox2Probe2`，取值 ASSUMED / CLAMPED / INVALID）表达，不散字符串。
- 判废 0；与既有同域实现并存作对照组，不删不改不跳过。

## §查重记录

### ① 目录名层

命令（开写前原文执行）：

```
find core app -type d | grep -iE 'grid|raster|bbox|bounds|bresenham'
```

开写前原文输出（仅排版禁区内邻近目录；本单三包目录当时尚未创建）：

```
core/src/main/java/io/legado/app/core/text/layout/baselinegrid
core/src/main/java/io/legado/app/core/text/layout/grid
core/src/test/java/io/legado/app/core/text/layout/baselinegrid
core/src/test/java/io/legado/app/core/text/layout/grid
```

写码后复跑新增的 `core/a2/grid2`、`core/a2/raster2`、`core/a2/bbox2` 为本单自建目录，非既有同域目录。

### ② 类名层（全仓、含测试）

命令：

```
grep -rn --include=*.kt -iE 'class .*(Grid|Raster|Bresenham|BoundingBox|Bounds)' core app
```

同域语义命中摘记（逐行留痕；词面撞名但语义无关者不收）：

```
core/src/main/java/io/legado/app/core/a2/mesh2/Grid.kt:21:data class GridResult(
core/src/main/java/io/legado/app/core/a2/sandtable2/Grid.kt:10:data class GridCell(
core/src/main/java/io/legado/app/core/a2/sandtable2/Grid.kt:28:data class GridSpec(
core/src/main/java/io/legado/app/core/a2/tablex2/Grid.kt:11:data class GridTable(
core/src/main/java/io/legado/app/core/a2/pattern2/Motif.kt:9:data class GridPoint(val x: Int, val y: Int)
core/src/main/java/io/legado/app/core/a2/pattern2/Motif.kt:20:data class MotifGrid(
core/src/main/java/io/legado/app/core/a2/quad2/Tree.kt:7:data class QBounds(
core/src/main/java/io/legado/app/core/compute/GridLayoutBudget.kt:76:data class GridBounds(
core/src/main/java/io/legado/app/core/compute/TableGridLayout.kt:346:data class TableGrid(
core/src/main/java/io/legado/app/core/sandbox/TerrainHeightSampler.kt:33:class TerrainGrid(
core/src/main/java/io/legado/app/core/globe/TileCoordinateContract.kt:34:data class GlobeTileBounds(
core/src/main/java/io/legado/app/core/terrain/TerrariumTile.kt:34:data class TileBounds(
core/src/main/java/io/legado/app/core/relation/ForceLayoutStepper.kt:243:data class ForceBounds(
app/src/main/java/io/legado/app/ui/map/crossing/terrain/HeightMapRaster.kt:29:data class HeightMapRaster(
app/src/main/java/io/legado/app/ui/map/crossing/terrain/HeightRaster.kt:15:data class HeightRaster(
app/src/main/java/io/legado/app/ui/map/globe/render/SoftwareRasterizer.kt:14:class SoftwareRasterizer(
```

### ③ HEAD 符号层

命令：

```
git -c core.quotepath=false ls-tree -r --name-only HEAD | grep -iE 'core/(a2|component|globe)/'
```

原文输出摘记：HEAD 内无 `a2/grid2`、`a2/raster2`、`a2/bbox2` 路径；邻近为 `a2/mesh2`、`a2/sandtable2`、`a2/tablex2`、`a2/pattern2`、`a2/quad2` 及 `core/compute`、`core/sandbox`、`core/globe`、`core/terrain` 下既有网格 / 边界实现。

### ④ 远支 origin/green

命令：

```
git -c core.quotepath=false ls-tree -r --name-only origin/green | grep -iE 'a2/(grid|raster|bbox)'
```

原文输出：无命中，`exit=1`。远支 `origin/green` 无同域路径。

### 查重判定

- ① 目录邻近命中排版禁区 `text/layout/grid`、`baselinegrid`；② 类名邻近命中既有网格 / 栅格 / 边界盒实现；③ HEAD 无本单三包路径；④ 远支干净。
- 处置：本单三包一律以 `2` 后缀新包与既有实现并存，**不删、不改、不判废**。
- 对照组 14 项：
  1. `core/src/main/java/io/legado/app/core/a2/mesh2/Grid.kt`（网格结果对照）
  2. `core/src/main/java/io/legado/app/core/a2/sandtable2/Grid.kt`（沙台格点 / 规格对照）
  3. `core/src/main/java/io/legado/app/core/a2/tablex2/Grid.kt`（表格网格对照）
  4. `core/src/main/java/io/legado/app/core/a2/pattern2/Motif.kt`（纹样格点对照）
  5. `core/src/main/java/io/legado/app/core/a2/quad2/Tree.kt`（四叉树边界对照）
  6. `core/src/main/java/io/legado/app/core/compute/GridLayoutBudget.kt`（版面网格预算对照）
  7. `core/src/main/java/io/legado/app/core/compute/TableGridLayout.kt`（表格网格布局对照）
  8. `core/src/main/java/io/legado/app/core/sandbox/TerrainHeightSampler.kt`（地形网格采样对照）
  9. `core/src/main/java/io/legado/app/core/globe/TileCoordinateContract.kt`（瓦片边界对照）
  10. `core/src/main/java/io/legado/app/core/terrain/TerrariumTile.kt`（地形瓦片边界对照）
  11. `core/src/main/java/io/legado/app/core/relation/ForceLayoutStepper.kt`（力学布局边界对照）
  12. `app/src/main/java/io/legado/app/ui/map/crossing/terrain/HeightMapRaster.kt`（高度栅格对照）
  13. `app/src/main/java/io/legado/app/ui/map/crossing/terrain/HeightRaster.kt`（高度栅格对照）
  14. `app/src/main/java/io/legado/app/ui/map/globe/render/SoftwareRasterizer.kt`（软件光栅化对照）

## §三包契约（类名 + 函数签名）

### 包 1：`core/src/main/java/io/legado/app/core/a2/grid2/`

核心件 `Grid2.kt`：

- `enum class Grid2Probe2 { ASSUMED, CLAMPED, INVALID }`
- `data class Grid2Point2(val x: Int, val y: Int)`
- `data class Grid2ProbeOutcome2(val point: Grid2Point2?, val index: Int?, val probe: Grid2Probe2, val sourceX: Int, val sourceY: Int)`
- `data class Grid2(val width: Int, val height: Int)`
  - `val isValid: Boolean`；`val cellCount: Int`
  - `fun contains(x: Int, y: Int): Boolean`
  - `fun indexOf(x: Int, y: Int): Int` —— 行优先 `y * width + x`
  - `fun coordsOf(index: Int): Grid2Point2?`
  - `fun probe(x: Int, y: Int): Grid2ProbeOutcome2` —— 内格 ASSUMED / 越界 CLAMPED / 退化 INVALID
  - `fun clip(x: Int, y: Int): Grid2Point2?` —— 边界裁剪
  - `fun wrap(x: Int, y: Int): Grid2Point2?` —— 环形环绕取模

辅助件 `Adjacency2.kt`：

- `enum class Grid2Dir2(val dx: Int, val dy: Int)` —— N/E/S/W/NE/SE/SW/NW
- `object Grid2Adjacency2`
  - `fun fourDirections(): List<Grid2Dir2>`
  - `fun eightDirections(): List<Grid2Dir2>`
  - `fun neighbors4(grid: Grid2, x: Int, y: Int): List<Grid2Point2>`
  - `fun neighbors8(grid: Grid2, x: Int, y: Int): List<Grid2Point2>`
  - `fun step(grid: Grid2, x: Int, y: Int, dir: Grid2Dir2): Grid2Point2?`

统计画像件 `Grid2Stats2.kt`：

- `data class Grid2Stats2(probeRounds, assumedCount, clampedCount, invalidCount, neighborCalls, wrapCalls, neighborCellCount)`；`companion object { val Empty: Grid2Stats2 }`
- `class Grid2Stats2Recorder { fun recordProbe(outcome: Grid2ProbeOutcome2); fun recordNeighbors(cells: List<Grid2Point2>); fun recordWrap(); fun snapshot(): Grid2Stats2 }`

### 包 2：`core/src/main/java/io/legado/app/core/a2/raster2/`

核心件 `Raster2.kt`：

- `enum class Raster2Probe2 { ASSUMED, CLAMPED, INVALID }`
- `data class Raster2Pixel2(val x: Int, val y: Int)`
- `data class Raster2Box2(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int) { fun contains(x: Int, y: Int): Boolean }`
- `data class Raster2Result2(val pixels: List<Raster2Pixel2>, val probe: Raster2Probe2, val note: String)`
- `object Raster2`
  - `fun line(x0: Int, y0: Int, x1: Int, y1: Int, clip: Raster2Box2? = null): Raster2Result2` —— Bresenham
  - `fun rect(x: Int, y: Int, w: Int, h: Int, clip: Raster2Box2? = null): Raster2Result2` —— 行优先填充
  - `fun circle(cx: Int, cy: Int, radius: Int, clip: Raster2Box2? = null): Raster2Result2` —— 扫描线圆填充

辅助件 `Dedupe2.kt`：

- `object Raster2Dedupe2`
  - `fun distinctSorted(pixels: List<Raster2Pixel2>): List<Raster2Pixel2>` —— 去重后按 (y, x) 字典序
  - `fun distinctPreservingOrder(pixels: List<Raster2Pixel2>): List<Raster2Pixel2>`
  - `fun sameSet(a: List<Raster2Pixel2>, b: List<Raster2Pixel2>): Boolean`

统计画像件 `Raster2Stats2.kt`：

- `data class Raster2Stats2(resultRounds, pixelTotal, distinctRounds, duplicateRemoved, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: Raster2Stats2 }`
- `class Raster2Stats2Recorder { fun recordResult(result: Raster2Result2); fun recordDedupe(before: Int, after: Int); fun snapshot(): Raster2Stats2 }`

### 包 3：`core/src/main/java/io/legado/app/core/a2/bbox2/`

核心件 `BBox2.kt`：

- `data class BBox2Point2(val x: Int, val y: Int)`
- `data class BBox2(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int)`
  - `val isDegenerate: Boolean`；`val width: Int`；`val height: Int`
  - `fun contains(x: Int, y: Int): Boolean`
  - `fun containsBox(other: BBox2): Boolean`
  - `fun intersect(other: BBox2): BBox2?`
  - `fun union(other: BBox2): BBox2`
  - `companion object { fun ofPoints(points: List<BBox2Point2>): BBox2? }`

辅助件 `Clip2.kt`：

- `enum class BBox2Probe2 { ASSUMED, CLAMPED, INVALID }`
- `data class BBox2ProbeOutcome2(val point: BBox2Point2?, val probe: BBox2Probe2, val note: String)`
- `object BBox2Clip2`
  - `fun probe(box: BBox2, x: Int, y: Int): BBox2ProbeOutcome2` —— 在内 ASSUMED / 贴边 CLAMPED / 退化或在外 INVALID
  - `fun clipPoints(box: BBox2, points: List<BBox2Point2>): List<BBox2Point2>`

统计画像件 `BBox2Stats2.kt`：

- `data class BBox2Stats2(boxRounds, pointCount, degenerateCount, intersectionCalls, unionCalls, assumedCount, clampedCount, invalidCount)`；`companion object { val Empty: BBox2Stats2 }`
- `class BBox2Stats2Recorder { fun recordBox(box: BBox2); fun recordPoints(count: Int); fun recordIntersection(); fun recordUnion(); fun recordProbe(outcome: BBox2ProbeOutcome2); fun snapshot(): BBox2Stats2 }`

## §45 条测试清单

### grid2 · `Grid2Test.kt`（15）

1. `indexRoundTrip` —— 正常：(1,1) 行优先序号 4，反解回原坐标。
2. `neighborsFourInteriorCountAndCells` —— 正常：内部格四邻接恰为上下左右四格，方向顺序 N/E/S/W。
3. `neighborsEightInteriorCount` —— 正常：内部格八邻接含对角，恰为八格。
4. `wrapAcrossOppositeEdge` —— 正常：越右 / 下界折回对面，负坐标按补数取模。
5. `probeAssumedInBounds` —— 正常：网格内探针 ASSUMED，落格坐标与序号同时给出。
6. `containsCornersAndOutside` —— 边界：两角在内，角外一格判定在外。
7. `clipOutOfBoundsToEdge` —— 边界：越界坐标裁剪到最近边界格。
8. `neighborsFourCornerCount` —— 边界：左上角四邻接只有右、下两格。
9. `neighborsEightCornerCount` —— 边界：左上角八邻接为右、下、右下三格。
10. `coordsOfOutOfRangeNull` —— 边界：负序号与越末序号反解返 null。
11. `degenerateZeroWidthInvalid` —— 非法：宽 0 退化网格探针 INVALID，裁剪 / 环绕 null，格点总数 0。
12. `degenerateNegativeWidthInvalid` —— 非法：宽为负同样判退化，不产生负序号。
13. `neighborsOnOutsideOriginEmpty` —— 非法：起点不在网格内，四 / 八邻接都返空。
14. `recorderCountsInvalidProbeOnly` —— 非法：退化探针只进 INVALID 桶，其余三态归零。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账探针三态、邻接调用与落格邻居数；Empty 基线全零。

### raster2 · `Raster2Test.kt`（15）

1. `lineHorizontalFivePixels` —— 正常：水平直线 5 像素，y 恒 0，x 0→4。
2. `lineDiagonalFourPixels` —— 正常：对角直线 4 像素落在 y = x 上。
3. `lineSteepBresenhamPixels` —— 正常：陡直线 (dx=1, dy=3) 落点 (0,0)(0,1)(1,2)(1,3)。
4. `rectFillRowMajor` —— 正常：3×2 矩形 6 像素，行优先顺序。
5. `circleRadiusTwoSymmetryCount` —— 正常：半径 2 圆 13 像素，圆心与轴端点在集内，左右对称。
6. `lineSinglePoint` —— 边界：两端点相同返单点。
7. `lineReverseEndpointsSameSet` —— 边界：反向端点出同一坐标集合。
8. `circleRadiusZeroDot` —— 边界：半径 0 圆返单点圆心，ASSUMED。
9. `rectOnePixel` —— 边界：1×1 矩形填充单点。
10. `clipToViewportDropsOutside` —— 边界：裁剪框剔出框外像素，发生剔除标 CLAMPED，留框内三点。
11. `rectNonPositiveWidthInvalid` —— 非法：宽或高 ≤0 矩形返空集，INVALID。
12. `circleNegativeRadiusInvalid` —— 非法：负半径圆返空集，INVALID，不开方负数。
13. `clipAllOutsideClampedEmpty` —— 非法：形状整体在框外，裁剪后为空，记 CLAMPED 而非 INVALID。
14. `dedupeSortedRemovesDuplicates` —— 正常：去重剔重 2 条，剩余按 (行, 列) 字典序；保序去重另对账。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账回执轮次、像素总量、去重剔重与三态分桶；Empty 基线全零。

### bbox2 · `BBox2Test.kt`（15）

1. `ofPointsBounds` —— 正常：点集包围盒取各轴极值，宽高按闭区间格点数计。
2. `containsInside` —— 正常：盒内点包含为真，探针 ASSUMED。
3. `intersectOverlap` —— 正常：重叠部分求交，交盒取较大左界 / 较小右界。
4. `unionTwoBoxes` —— 正常：求并取较小左界 / 较大右界。
5. `containsBoxTrue` —— 正常：内盒被外盒完全包含判真，越界内盒判假。
6. `borderPointProbeClamped` —— 边界：边界线上点探针 CLAMPED，四角贴边同样收口。
7. `clipPointsKeepsInside` —— 边界：点集裁剪只留盒内点，保持原序。
8. `degenerateBoxDimensionsZero` —— 边界：退化盒宽高记 0，不含任何点。
9. `singlePointBox` —— 边界：单点集包围盒为 1×1，只含该点。
10. `touchingEdgesIntersect` —— 边界：边相切两盒交于单像素点，交盒 1×1。
11. `emptyPointsNull` —— 非法：空点集无法定界，返 null。
12. `disjointIntersectionNull` —— 非法：两盒无交返 null，不产出颠倒退化交盒。
13. `outsideProbeInvalid` —— 非法：盒外点探针 INVALID，落点 null。
14. `degenerateBoxProbeInvalid` —— 非法：退化盒探针与点集裁剪收口空 / INVALID，不抛异常。
15. `recorderSnapshotCountersAndEmptyBaseline` —— 正常：累加器对账盒轮次、退化计数、交并调用与三态分桶；Empty 基线全零。

## §四闸末行原文

```
KOTLIN-LINT: PASS（12 个文件；静态扫描无未用导入、无平台类型引用，实跑待 CI）
✓ core 纯净：9 个 main .kt 无平台/androidx 与 ui 反向依赖
✓ core 纯净：3 个 test .kt 无平台/androidx 与 ui 反向依赖
ORPHAN-ENTRIES: PASS（扫描声明符号 0 孤儿；新包未向既有注册位挂接）
LINE-BUDGET: DONE（12 件，超档 0；只报不拦，档位以派单 R 为准）
```

## §三态说明

三包各包内自声明同一套三值枚举（不跨包引用）：

- `ASSUMED`：正常命中 / 正常落格。grid2 坐标本就在网格内；raster2 形状正常出栅且像素全落框内；bbox2 点严格在盒内（不贴边）。
- `CLAMPED`：越界裁剪收口。grid2 请求坐标越界被夹到最近边界格；raster2 给了裁剪框且框外像素被剔除；bbox2 点落在盒边界线上。
- `INVALID`：非法输入 / 退化口径。grid2 宽或高 ≤0 的退化网格；raster2 宽高 ≤0、半径 <0 的退化形状；bbox2 盒退化或点在盒外。非法回执占位（null / 空列表），不进正式统计与渲染口径。

体例枚举与三态标记正交：`Grid2Dir2` 是邻接方向，`Raster2Box2` 是裁剪框，均不与三态混用。

## §二阶与三阶影响

- 二阶（直接接口面）：三包均为纯函数 / 只读对象入口，入参整数坐标或点序列、出参只读回执；上层地图网格、栅格标注、排版包围盒只需调用对象方法，不感知内部累加器与快照。统计画像件独立累计，不污染单次回执。
- 二阶（与对照包隔离）：本单包名、类名均带 `2` 后缀，与 mesh2 / sandtable2 / tablex2 / pattern2 / quad2 / compute / sandbox / globe / terrain 及 app·ui 既有实现无符号重叠；上层可逐包灰度对照口径，旧包不删不判废。职责边界：正文断行与排版归上层引擎，grid2 只做坐标序号换算与邻接列举；帧缓冲绘制归上层渲染件，raster2 只产整数像素序列；形状几何造型归上层图形件，bbox2 只做盒运算与命中裁剪。
- 三阶（长期维护）：行优先序号口径、Bresenham 误差递推、扫描线圆半宽、闭区间格点宽高均为显式常量与公式，策略调参不改内核；三态枚举把「正常 / 钳制 / 非法」从字符串散点收敛为类型约束，新增边界情形时编译器可兜底检查。
- 三阶（边界兜底完备性）：空点集、单点、退化宽高、负宽高、负半径、坐标越界、序号越界、环形负取模、盒外点、边相切、无交盒均有显式口径，不留空白态与崩溃路径；除零与越界下标在换算 / 裁剪前先做合法性收口。

## §未验证项

- 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；单测未在 JVM 实跑，编译与测试结果待云端 CI `green-next` 验证。
- 统计画像件的跨轮累计口径仅由单测快照断言覆盖，未接真实上层流量校验分布。
- grid2 未提供六边形 / 斜面网格拓扑、未做障碍格遮挡；raster2 未提供多边形填充、抗锯齿与笔画粗细变体，圆填充半宽取整数截断；bbox2 未做旋转盒（OBB）、未做多盒层次空间索引。

---

域: core/a2/grid2,core/a2/raster2,core/a2/bbox2
未验证: 编译+单测，待 green-next
state: 待验

RECEIPT: W349 | 新建 12 | 测试 45 条 | 判废 0 | 对照组 14
