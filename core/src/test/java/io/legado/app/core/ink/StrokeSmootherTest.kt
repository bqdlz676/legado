package io.legado.app.core.ink

import io.legado.app.core.ink.StrokeSmoother.BezierSegment
import io.legado.app.core.ink.StrokeSmoother.ClampRecord
import io.legado.app.core.ink.StrokeSmoother.InkPoint
import io.legado.app.core.ink.StrokeSmoother.Smoothed
import io.legado.app.core.ink.StrokeSmoother.StrokeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StrokeSmoother] 笔迹抽稀与平滑单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：共线点全抽、折点保留、首末保留、ε 变大点数不增、
 * 平滑段数 = 锚点数 - 1、点数不足（空 / 单点）、容差非法（0 / 负）、坐标 NaN / Inf、
 * 压力越界钳位留痕、超量拒绝、同输入确定性、控制点为原锚点、中点端点坐标、压力 NaN
 * 拒绝。每条用例标注「改坏哪条生产规则会让它红」。坐标断言一律带 delta，不只断点数。
 */
class StrokeSmootherTest {

    /** 坐标比对容差：Float 算术平均与投影后允许的误差带。 */
    private val delta = 1e-4f

    /** 夹具快捷构造触点；压感缺省取中位 0.5。 */
    private fun pt(x: Float, y: Float, pressure: Float = 0.5f): InkPoint =
        InkPoint(x = x, y = y, pressure = pressure)

    /** 夹具快捷发起加工，容差可覆写。 */
    private fun smooth(points: List<InkPoint>, tolerance: Float = StrokeSmoother.DEFAULT_TOLERANCE): StrokeResult =
        StrokeSmoother.smooth(points, tolerance)

    /** 取成功快照；非 [StrokeResult.Ok] 时断言失败（避免空快照继续往下断）。 */
    private fun requireOk(result: StrokeResult): Smoothed {
        assertTrue("应为 Ok 成功态，实际 $result", result is StrokeResult.Ok)
        return (result as StrokeResult.Ok).smoothed
    }

    /** 取压力越界快照；非 [StrokeResult.PressureOutOfRange] 时断言失败。 */
    private fun requirePressureOutOfRange(result: StrokeResult): Smoothed {
        assertTrue("应为 PressureOutOfRange 态，实际 $result", result is StrokeResult.PressureOutOfRange)
        return (result as StrokeResult.PressureOutOfRange).smoothed
    }

    /**
     * 三点共线：中间点落在首尾连线上、距离 0 < ε，应被抽掉，只留首末。
     * 改坏 RDP 距离判定（距离恒记最大）会让中间点被误保留而红。
     */
    @Test
    fun collinearPointsAreReduced() {
        val points = listOf(pt(0f, 0f), pt(1f, 0f), pt(2f, 0f))
        val snapshot = requireOk(smooth(points))
        assertEquals("共线应抽剩首末两点", 2, snapshot.anchors.size)
        assertEquals(0f, snapshot.anchors[0].x, delta)
        assertEquals(0f, snapshot.anchors[0].y, delta)
        assertEquals(2f, snapshot.anchors[1].x, delta)
        assertEquals(0f, snapshot.anchors[1].y, delta)
    }

    /**
     * 直角折点：中间点偏离首尾连线远超 ε，应保留；三点全留。
     * 改坏折点保留（偏离 > ε 才切段）会把折点抽掉而红。
     */
    @Test
    fun cornerPointIsKept() {
        val points = listOf(pt(0f, 0f), pt(0f, 10f), pt(10f, 10f))
        val snapshot = requireOk(smooth(points, tolerance = 1.5f))
        assertEquals("直角折点应保留", 3, snapshot.anchors.size)
        assertEquals(0f, snapshot.anchors[1].x, delta)
        assertEquals(10f, snapshot.anchors[1].y, delta)
    }

    /**
     * 首末点必保留：即便中间被大量抽稀，首末坐标与压感原样回显。
     * 改坏首末强制保留（keep 数组不置位）会让端点丢失而红。
     */
    @Test
    fun firstAndLastArePreserved() {
        val points = listOf(
            pt(0f, 0f, pressure = 0.2f),
            pt(1f, 0.1f),
            pt(2f, -0.1f),
            pt(10f, 10f, pressure = 0.9f),
        )
        val snapshot = requireOk(smooth(points))
        assertEquals(0f, snapshot.anchors.first().x, delta)
        assertEquals(0f, snapshot.anchors.first().y, delta)
        assertEquals(0.2f, snapshot.anchors.first().pressure, delta)
        assertEquals(10f, snapshot.anchors.last().x, delta)
        assertEquals(10f, snapshot.anchors.last().y, delta)
        assertEquals(0.9f, snapshot.anchors.last().pressure, delta)
    }

    /**
     * ε 变大，保留点数不得增加：容差放宽只会多抽、不会多留。
     * 改坏单调性（大 ε 反而保留更多点）会让点数反超而红。
     */
    @Test
    fun largerToleranceDoesNotIncreasePointCount() {
        val points = listOf(
            pt(0f, 0f),
            pt(1f, 0.2f),
            pt(2f, -0.2f),
            pt(3f, 0.1f),
            pt(10f, 10f),
        )
        val tight = requireOk(smooth(points, tolerance = 0.05f))
        val loose = requireOk(smooth(points, tolerance = 5f))
        assertTrue(
            "大容差保留点数 ${loose.anchors.size} 不应大于小容差 ${tight.anchors.size}",
            loose.anchors.size <= tight.anchors.size,
        )
    }

    /**
     * 平滑段数 = 锚点数 - 1：每对相邻锚点出一段。
     * 改坏段生成（多补首末段或漏段）会让段数偏离 anchors.size - 1 而红。
     */
    @Test
    fun segmentCountEqualsAnchorsMinusOne() {
        val points = listOf(
            pt(0f, 0f),
            pt(0f, 10f),
            pt(10f, 10f),
            pt(10f, 0f),
        )
        val snapshot = requireOk(smooth(points, tolerance = 0.1f))
        assertEquals(4, snapshot.anchors.size)
        assertEquals("段数应为锚点数 - 1", snapshot.anchors.size - 1, snapshot.segments.size)
    }

    /** 单点输入：无法构成线段，落 [StrokeResult.TooFewPoints]。 */
    @Test
    fun tooFewPoints_singlePoint() {
        val result = smooth(listOf(pt(0f, 0f)))
        assertTrue(result is StrokeResult.TooFewPoints)
        assertEquals(1, (result as StrokeResult.TooFewPoints).count)
    }

    /** 空列输入：落 [StrokeResult.TooFewPoints]，不返回空快照也不裸抛。 */
    @Test
    fun tooFewPoints_emptyList() {
        val result = smooth(emptyList())
        assertTrue(result is StrokeResult.TooFewPoints)
        assertEquals(0, (result as StrokeResult.TooFewPoints).count)
    }

    /** 容差为 0：非法先验拒绝，落 [StrokeResult.ToleranceInvalid]。 */
    @Test
    fun toleranceInvalid_zero() {
        val result = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = 0f)
        assertTrue(result is StrokeResult.ToleranceInvalid)
        assertEquals(0f, (result as StrokeResult.ToleranceInvalid).tolerance, delta)
    }

    /** 容差为负：非法先验拒绝，回显被拒容差值。 */
    @Test
    fun toleranceInvalid_negative() {
        val result = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = -1.5f)
        assertTrue(result is StrokeResult.ToleranceInvalid)
        assertEquals(-1.5f, (result as StrokeResult.ToleranceInvalid).tolerance, delta)
    }

    /** 坐标 NaN：非有限值拒绝，落 [StrokeResult.CoordinateInvalid] 并回显下标与原值。 */
    @Test
    fun coordinateInvalid_nanX() {
        val points = listOf(pt(0f, 0f), pt(Float.NaN, 5f), pt(10f, 10f))
        val result = smooth(points)
        assertTrue(result is StrokeResult.CoordinateInvalid)
        val invalid = result as StrokeResult.CoordinateInvalid
        assertEquals(1, invalid.index)
        assertTrue(invalid.point.x.isNaN())
    }

    /** 坐标 Inf：非有限值拒绝，落 [StrokeResult.CoordinateInvalid]。 */
    @Test
    fun coordinateInvalid_infY() {
        val points = listOf(pt(0f, 0f), pt(5f, Float.POSITIVE_INFINITY), pt(10f, 10f))
        val result = smooth(points)
        assertTrue(result is StrokeResult.CoordinateInvalid)
        assertEquals(1, (result as StrokeResult.CoordinateInvalid).index)
    }

    /**
     * 压力越界：>1 钳到 1、<0 钳到 0，逐条留痕；钳位后仍继续抽稀平滑，快照随
     * [StrokeResult.PressureOutOfRange] 回显。改坏钳位（直接拒收或不记痕）会红。
     */
    @Test
    fun pressureOutOfRange_clampedAndRecorded() {
        val points = listOf(
            pt(0f, 0f, pressure = 1.5f),
            pt(5f, 5f, pressure = 0.5f),
            pt(10f, 10f, pressure = -0.2f),
        )
        val result = smooth(points)
        val snapshot = requirePressureOutOfRange(result)
        assertEquals("越界点应留痕两条", 2, snapshot.clamped.size)
        val first: ClampRecord = snapshot.clamped[0]
        val last: ClampRecord = snapshot.clamped[1]
        assertEquals(1.5f, first.rawPressure, delta)
        assertEquals(1f, first.clampedPressure, delta)
        assertEquals(-0.2f, last.rawPressure, delta)
        assertEquals(0f, last.clampedPressure, delta)
        assertTrue("越界态仍应产出锚点", snapshot.anchors.isNotEmpty())
        assertTrue("越界态仍应产出平滑段", snapshot.segments.isNotEmpty())
    }

    /** 超量拒绝：点数 > [StrokeSmoother.MAX_POINTS] 落 [StrokeResult.TooManyPoints]。 */
    @Test
    fun tooManyPoints_rejected() {
        val over = StrokeSmoother.MAX_POINTS + 1
        val points = buildList {
            repeat(over) { index -> add(pt(index.toFloat(), 0f)) }
        }
        val result = smooth(points)
        assertTrue(result is StrokeResult.TooManyPoints)
        assertEquals(over, (result as StrokeResult.TooManyPoints).count)
    }

    /**
     * 确定性：同输入两次加工，锚点坐标 / 压感、段序列逐点逐段一致。
     * 引入随机源或顺序依赖会让两次结果漂移而红。
     */
    @Test
    fun deterministic_sameInputSameOutput() {
        val points = listOf(
            pt(0f, 0f),
            pt(1f, 0.3f),
            pt(2f, -0.2f),
            pt(8f, 6f),
            pt(10f, 10f),
        )
        val first = requireOk(smooth(points))
        val second = requireOk(smooth(points))
        assertEquals(first.anchors.size, second.anchors.size)
        first.anchors.forEachIndexed { index, anchor ->
            assertEquals(anchor.x, second.anchors[index].x, delta)
            assertEquals(anchor.y, second.anchors[index].y, delta)
            assertEquals(anchor.pressure, second.anchors[index].pressure, delta)
        }
        assertEquals(first.segments.size, second.segments.size)
        first.segments.forEachIndexed { index, segment ->
            assertEquals(segment.control.x, second.segments[index].control.x, delta)
            assertEquals(segment.control.y, second.segments[index].control.y, delta)
        }
    }

    /**
     * 控制点为原锚点：段 i 的控制点坐标等于锚点 i（原点作控制点口径）。
     * 改坏控制点派生（取中点或邻点）会让控制点坐标偏离原锚点而红。
     */
    @Test
    fun controlPointIsOriginalAnchor() {
        val points = listOf(
            pt(0f, 0f),
            pt(0f, 10f),
            pt(10f, 10f),
            pt(10f, 0f),
        )
        val snapshot = requireOk(smooth(points, tolerance = 0.1f))
        snapshot.segments.forEachIndexed { index, segment: BezierSegment ->
            assertEquals(snapshot.anchors[index].x, segment.control.x, delta)
            assertEquals(snapshot.anchors[index].y, segment.control.y, delta)
            assertEquals(snapshot.anchors[index].pressure, segment.control.pressure, delta)
        }
    }

    /**
     * 内部端点取相邻锚点中点：坐标与压力均为两锚点算术平均；末段终点退回原末锚点。
     * 改坏中点口径（端点取原锚点或外推）会让端点坐标偏离均值而红。
     */
    @Test
    fun midpointEndpointsMatchAverage() {
        val points = listOf(
            pt(0f, 0f, pressure = 0.2f),
            pt(0f, 10f, pressure = 0.6f),
            pt(10f, 10f, pressure = 0.8f),
            pt(10f, 0f, pressure = 0.4f),
        )
        val snapshot = requireOk(smooth(points, tolerance = 0.1f))
        val seg0 = snapshot.segments[0]
        assertEquals((0f + 0f) / 2f, seg0.end.x, delta)
        assertEquals((0f + 10f) / 2f, seg0.end.y, delta)
        assertEquals((0.2f + 0.6f) / 2f, seg0.end.pressure, delta)
        val seg1 = snapshot.segments[1]
        // seg1 起点 = 段 0 终点 = 锚点 0、1 的中点；x 两锚点均为 0。
        assertEquals((0f + 0f) / 2f, seg1.start.x, delta)
        assertEquals((10f + 10f) / 2f, seg1.end.y, delta)
        val last = snapshot.segments.last()
        assertEquals(snapshot.anchors.last().x, last.end.x, delta)
        assertEquals(snapshot.anchors.last().y, last.end.y, delta)
    }

    /** 合法无越界输入：成功态钳位留痕为空表。 */
    @Test
    fun okResultCarriesEmptyClamp() {
        val points = listOf(pt(0f, 0f, 0.3f), pt(5f, 5f, 0.7f), pt(10f, 10f, 0.5f))
        val snapshot = requireOk(smooth(points))
        assertTrue("合法输入不应有钳位留痕", snapshot.clamped.isEmpty())
    }

    /** 容差为无穷大：非有限值拒绝，落 [StrokeResult.ToleranceInvalid]。 */
    @Test
    fun toleranceInvalid_infinite() {
        val result = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = Float.POSITIVE_INFINITY)
        assertTrue(result is StrokeResult.ToleranceInvalid)
    }

    /** 压力边界 0.0 与 1.0 属合法区间，不产生钳位留痕。 */
    @Test
    fun pressureBoundaryValuesAreKeptWithoutClamp() {
        val points = listOf(pt(0f, 0f, pressure = 0f), pt(10f, 10f, pressure = 1f))
        val snapshot = requireOk(smooth(points))
        assertTrue("边界压力不应钳位", snapshot.clamped.isEmpty())
        assertEquals(0f, snapshot.anchors.first().pressure, delta)
        assertEquals(1f, snapshot.anchors.last().pressure, delta)
    }

    /** 压力 NaN：属非有限值，落 [StrokeResult.CoordinateInvalid]，不进入钳位分支。 */
    @Test
    fun pressureNanRejectedAsCoordinateInvalid() {
        val points = listOf(pt(0f, 0f), pt(5f, 5f, pressure = Float.NaN), pt(10f, 10f))
        val result = smooth(points)
        assertTrue(result is StrokeResult.CoordinateInvalid)
        assertEquals(1, (result as StrokeResult.CoordinateInvalid).index)
    }
}
