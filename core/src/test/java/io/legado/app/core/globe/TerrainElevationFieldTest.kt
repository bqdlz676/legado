package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

/**
 * 地形隆起高度场单测：平面采样、双线性中点插值、边界夹取、单峰中心 / 边缘衰减、
 * 双峰叠加、半径 0、负高度、超大网格抽稀降级、空场、非有限坐标、法线朝向、
 * 确定性、位移封顶饱和、网格坐标越界、边界退化，逐条收口到 sealed 分型。
 */
class TerrainElevationFieldTest {

    // 测试统一覆盖 [-10,10] 经纬度矩形；与主源码默认边界口径一致，便于断言夹取值。
    private val west = -10.0
    private val east = 10.0
    private val north = 10.0
    private val south = -10.0

    private fun constantGrid(value: Double, cols: Int = 2, rows: Int = 2): List<List<Double>> =
        List(rows) { List(cols) { value } }

    private fun build(
        heights: List<List<Double>>,
        peaks: List<ReliefPeak> = emptyList(),
        maxLift: Double = TerrainElevationField.DEFAULT_MAX_LIFT,
        saturationHeight: Double = TerrainElevationField.DEFAULT_SATURATION_HEIGHT,
    ): TerrainElevationField {
        val result = TerrainElevationField.create(
            heights = heights,
            west = west,
            east = east,
            north = north,
            south = south,
            peaks = peaks,
            maxLift = maxLift,
            saturationHeight = saturationHeight,
        )
        assertTrue("应 Built，实得 $result", result is FieldBuildResult.Built)
        return (result as FieldBuildResult.Built).field
    }

    private fun sampled(sample: TerrainSample): TerrainSample.Sampled {
        assertTrue("应 Sampled，实得 $sample", sample is TerrainSample.Sampled)
        return sample as TerrainSample.Sampled
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `flat plane samples constant height with up normal`() {
        val field = build(constantGrid(0.5))
        val sample = sampled(field.sampleAt(lat = 0.0, lng = 0.0))

        assertNear(0.5, sample.height, 1e-9)
        assertNear(0.0, sample.slopeRad, 1e-9)
        assertNear(0.0, sample.normal.x, 1e-9)
        assertNear(0.0, sample.normal.y, 1e-9)
        assertNear(1.0, sample.normal.z, 1e-9)
    }

    @Test
    fun `bilinear interpolation averages four corners at midpoint`() {
        // 四角：西北 0、东北 1、西南 2、东南 3；中点双线性结果 = (0+1+2+3)/4 = 1.5。
        val grid = listOf(
            listOf(0.0, 1.0),
            listOf(2.0, 3.0),
        )
        val field = build(grid)
        val sample = sampled(field.sampleAt(lat = 0.0, lng = 0.0))

        assertNear(1.5, sample.height, 1e-9)
    }

    @Test
    fun `out of bounds point clamps to edge and carries clamped point`() {
        val field = build(constantGrid(0.2))
        val sample = field.sampleAt(lat = 20.0, lng = 0.0)

        assertTrue("应 OutOfBounds，实得 $sample", sample is TerrainSample.OutOfBounds)
        val (clampedLat, clampedLng) = (sample as TerrainSample.OutOfBounds).clampedPoint
        assertNear(north, clampedLat, 1e-9)
        assertNear(0.0, clampedLng, 1e-9)
    }

    @Test
    fun `grid sampler out of range clamps back to edge lng`() {
        val field = build(constantGrid(0.2))
        val sample = field.sampleGrid(u = 1.5, v = 0.5)

        assertTrue("应 OutOfBounds，实得 $sample", sample is TerrainSample.OutOfBounds)
        val (clampedLat, clampedLng) = (sample as TerrainSample.OutOfBounds).clampedPoint
        assertNear(0.0, clampedLat, 1e-9)
        assertNear(east, clampedLng, 1e-9)
    }

    @Test
    fun `single peak reaches amplitude at its center`() {
        val peak = ReliefPeak(lat = 0.0, lng = 0.0, amplitude = 0.4, radiusDeg = 3.0)
        val field = build(constantGrid(0.0), peaks = listOf(peak))
        val sample = sampled(field.sampleAt(lat = 0.0, lng = 0.0))

        // 峰心 d=0，高斯核 = exp(0) = 1，总高度即幅度 0.4。
        assertNear(0.4, sample.height, 1e-9)
    }

    @Test
    fun `single peak relief fades to near zero at far edge`() {
        val peak = ReliefPeak(lat = 0.0, lng = 0.0, amplitude = 0.4, radiusDeg = 3.0)
        val field = build(constantGrid(0.0), peaks = listOf(peak))
        val sample = sampled(field.sampleAt(lat = 8.0, lng = 0.0))

        // d=8°，q=8/3，relief = 0.4·exp(-(8/3)²) ≈ 3.3e-4，远小于幅度的百分之一。
        assertTrue("边缘隆起应趋近 0，实得 ${sample.height}", sample.height < 0.01)
    }

    @Test
    fun `two peaks stack additively at midpoint`() {
        val peaks = listOf(
            ReliefPeak(lat = 0.0, lng = -2.0, amplitude = 0.2, radiusDeg = 3.0),
            ReliefPeak(lat = 0.0, lng = 2.0, amplitude = 0.2, radiusDeg = 3.0),
        )
        val field = build(constantGrid(0.0), peaks = peaks)
        val sample = sampled(field.sampleAt(lat = 0.0, lng = 0.0))

        // 距两峰各 2°：单峰贡献 = 0.2·exp(-(2/3)²)，双峰求和为其两倍。
        val single = 0.2 * exp(-(2.0 / 3.0) * (2.0 / 3.0))
        assertNear(2.0 * single, sample.height, 1e-9)
        assertTrue("双峰叠加应大于单峰贡献，实得 ${sample.height}", sample.height > single)
    }

    @Test
    fun `peak radius zero is rejected at build`() {
        val badPeak = ReliefPeak(lat = 0.0, lng = 0.0, amplitude = 0.2, radiusDeg = 0.0)
        val result = TerrainElevationField.create(
            heights = constantGrid(0.0),
            west = west, east = east, north = north, south = south,
            peaks = listOf(badPeak),
        )

        assertTrue("应 InsufficientData，实得 $result", result is FieldBuildResult.InsufficientData)
        assertEquals(
            TerrainElevationField.REASON_PEAK_RADIUS_ZERO,
            (result as FieldBuildResult.InsufficientData).reason,
        )
    }

    @Test
    fun `negative grid height is rejected at build`() {
        val grid = listOf(
            listOf(0.0, -1.0),
            listOf(0.0, 0.0),
        )
        val result = TerrainElevationField.create(
            heights = grid,
            west = west, east = east, north = north, south = south,
        )

        assertTrue("应 InsufficientData，实得 $result", result is FieldBuildResult.InsufficientData)
        assertEquals(
            TerrainElevationField.REASON_NEGATIVE_HEIGHT,
            (result as FieldBuildResult.InsufficientData).reason,
        )
    }

    @Test
    fun `empty grid builds to EmptyField`() {
        val result = TerrainElevationField.create(
            heights = emptyList(),
            west = west, east = east, north = north, south = south,
        )

        assertTrue("应 EmptyField，实得 $result", result is FieldBuildResult.EmptyField)
    }

    @Test
    fun `degenerate bounds west equals east is rejected`() {
        val result = TerrainElevationField.create(
            heights = constantGrid(0.0),
            west = 5.0, east = 5.0, north = north, south = south,
        )

        assertTrue("应 InsufficientData，实得 $result", result is FieldBuildResult.InsufficientData)
        assertEquals(
            TerrainElevationField.REASON_BOUNDS_INVALID,
            (result as FieldBuildResult.InsufficientData).reason,
        )
    }

    @Test
    fun `nonfinite sample coordinate returns InsufficientData`() {
        val field = build(constantGrid(0.3))
        val sample = field.sampleAt(lat = Double.NaN, lng = 0.0)

        assertTrue("应 InsufficientData，实得 $sample", sample is TerrainSample.InsufficientData)
        assertEquals(
            TerrainElevationField.REASON_NONFINITE_COORD,
            (sample as TerrainSample.InsufficientData).reason,
        )
    }

    @Test
    fun `oversized grid degrades by stride decimation`() {
        // 600 列 > MAX_COLS(512)：步长 = ceil(600/512) = 2，抽稀后 300 列。
        val grid = List(2) { List(600) { 0.0 } }
        val result = TerrainElevationField.create(
            heights = grid,
            west = west, east = east, north = north, south = south,
        )

        assertTrue("应 Built，实得 $result", result is FieldBuildResult.Built)
        val built = result as FieldBuildResult.Built
        assertTrue("超大网格应标记 degraded", built.degraded)
        assertEquals(300, built.field.cols)
        assertTrue("抽稀后行数应不大于原行数", built.field.rows <= 2)
    }

    @Test
    fun `normal tilts away from rising eastward slope`() {
        // 单行两列：西 0、东 1，高度向东递增；梯度 ∂h/∂u > 0，法线 x 分量为负（朝西倾）。
        val field = build(listOf(listOf(0.0, 1.0)))
        val sample = sampled(field.sampleGrid(u = 0.5, v = 0.5))

        assertTrue("东向抬升时法线 x 应朝西（负），实得 ${sample.normal.x}", sample.normal.x < 0.0)
        assertTrue("法线 z 分量应朝上（正），实得 ${sample.normal.z}", sample.normal.z > 0.0)
        assertTrue("有坡度时坡度角应 > 0，实得 ${sample.slopeRad}", sample.slopeRad > 0.0)
    }

    @Test
    fun `repeated sampling and rebuilt field are deterministic`() {
        val grid = listOf(
            listOf(0.1, 0.4),
            listOf(0.2, 0.3),
        )
        val first = build(grid)
        val second = build(grid)

        val a = sampled(first.sampleAt(lat = 0.0, lng = 0.0))
        val b = sampled(first.sampleAt(lat = 0.0, lng = 0.0))
        val c = sampled(second.sampleAt(lat = 0.0, lng = 0.0))

        assertNear(a.height, b.height, 1e-12)
        assertNear(a.height, c.height, 1e-12)
        assertNear(a.normal.x, c.normal.x, 1e-12)
        assertEquals(first.cols, second.cols)
        assertEquals(first.rows, second.rows)
    }

    @Test
    fun `displacement saturates at max lift and rejects negative height`() {
        val field = build(constantGrid(0.0))

        val half = field.reliefDisplacement(0.5)
        assertTrue("半高应 Ok，实得 $half", half is DisplacementResult.Ok)
        assertNear(0.05, (half as DisplacementResult.Ok).displacement, 1e-9)

        val saturated = field.reliefDisplacement(2.0)
        assertTrue("超高应饱和封顶，实得 $saturated", saturated is DisplacementResult.Ok)
        assertNear(TerrainElevationField.DEFAULT_MAX_LIFT, (saturated as DisplacementResult.Ok).displacement, 1e-9)

        val negative = field.reliefDisplacement(-0.2)
        assertTrue("负高度应 InsufficientData，实得 $negative", negative is DisplacementResult.InsufficientData)
        assertEquals(TerrainElevationField.REASON_NEGATIVE_HEIGHT,
            (negative as DisplacementResult.InsufficientData).reason)

        val nonfinite = field.reliefDisplacement(Double.NaN)
        assertTrue("非有限高度应 InsufficientData，实得 $nonfinite", nonfinite is DisplacementResult.InsufficientData)
    }
}
