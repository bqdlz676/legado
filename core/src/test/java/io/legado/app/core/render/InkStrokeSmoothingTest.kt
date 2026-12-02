package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔迹平滑内核单测：主路径（两点直线 / 去抖滤近点 / 拐点保真 / 贝塞尔段数 / 压感笔锋 /
 * 起收笔渐细 / 快笔枯墨 / 慢笔润墨 / 确定性复现）+ 边界（空列 / 单点 / 时间倒挂 /
 * 压感越界 / 容限 0 / 细分用尽超限）。单测只写不跑，留 B 段云端 CI 执行。
 */
class InkStrokeSmoothingTest {

    /** 推演门面：默认配置；调参用 copy 覆盖。 */
    private fun smooth(
        pts: List<StrokePointInput>,
        config: InkSmoothingConfig = InkSmoothingConfig.Default,
    ): StrokeSmoothResult = InkStrokeSmoothing.smooth(pts, config)

    /** 构造采样点；压感 / 时间戳缺省走对应反推模型。 */
    private fun pt(
        x: Double,
        y: Double,
        pressure: Double? = 0.6,
        t: Double? = null,
    ): StrokePointInput = StrokePointInput(x = x, y = y, pressure = pressure, elapsedSeconds = t)

    /** 取已出笔笔迹；落在拒入 / 数据不足态时直接让 error 抛出，测试即失败，不做假兜底。 */
    private fun strokeOf(result: StrokeSmoothResult): SmoothStroke = when (result) {
        is StrokeSmoothResult.Smoothed -> result.stroke
        is StrokeSmoothResult.Thinned -> result.stroke
        is StrokeSmoothResult.Rejected -> result.stroke
        is StrokeSmoothResult.InsufficientData -> error("预期出笔，实得 InsufficientData：${result.detail}")
    }

    /** 取贝塞尔分段；非 Smoothed / Thinned 态同样直接抛错，不兜底空列。 */
    private fun segmentsOf(result: StrokeSmoothResult): List<CubicSegment> = when (result) {
        is StrokeSmoothResult.Smoothed -> result.segments
        is StrokeSmoothResult.Thinned -> result.segments
        is StrokeSmoothResult.Rejected -> error("预期出笔，实得 Rejected：${result.detail}")
        is StrokeSmoothResult.InsufficientData -> error("预期出笔，实得 InsufficientData：${result.detail}")
    }

    @Test
    fun `two points form a straight cubic segment`() {
        val result = smooth(listOf(pt(0.0, 0.0, t = 0.0), pt(10.0, 0.0, t = 0.1)))
        assertTrue(result is StrokeSmoothResult.Smoothed)
        val segments = segmentsOf(result)
        assertEquals(1, segments.size)
        val seg = segments[0]
        // 两点直线：端点即首尾采样点，两个控制点都落在弦（x 轴）上，无纵向偏移。
        assertEquals(0.0, seg.p0x, EPS)
        assertEquals(0.0, seg.p0y, EPS)
        assertEquals(10.0, seg.p3x, EPS)
        assertEquals(0.0, seg.p3y, EPS)
        assertEquals(0.0, seg.c1y, EPS)
        assertEquals(0.0, seg.c2y, EPS)
    }

    @Test
    fun `near duplicate samples are filtered by distance and time`() {
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(0.01, 0.0, t = 0.001),
            pt(0.02, 0.0, t = 0.002),
            pt(10.0, 0.0, t = 0.1),
        )
        val result = smooth(pts)
        assertTrue(result is StrokeSmoothResult.Thinned)
        val thinned = result as StrokeSmoothResult.Thinned
        assertEquals(ThinReason.DEJITTER_DISTANCE_TIME, thinned.reason)
        assertEquals(2, thinned.dropped)
        assertEquals(4, thinned.stroke.originalCount)
        assertEquals(2, thinned.stroke.keptCount)
        // 首尾端点必须保留：去抖不得把起笔 / 收笔点剔掉。
        val kept = thinned.stroke.points
        assertEquals(0.0, kept.first().x, EPS)
        assertEquals(10.0, kept.last().x, EPS)
    }

    @Test
    fun `sharp corner is preserved instead of rounded away`() {
        // 直角 L 形：拐点 (5,0)，入段 +x、出段 +y，夹角 90° 远超 35° 阈值。
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(5.0, 0.0, t = 0.05),
            pt(5.0, 5.0, t = 0.1),
        )
        val result = smooth(pts)
        assertTrue(result is StrokeSmoothResult.Smoothed)
        val segments = segmentsOf(result)
        // 拐点强制切段：两段贝塞尔，拐点作为两段公共端点保留，不外推圆化字角。
        assertEquals(2, segments.size)
        val stroke = strokeOf(result)
        assertEquals(3, stroke.points.size)
        assertEquals(5.0, stroke.points[1].x, EPS)
        assertEquals(0.0, stroke.points[1].y, EPS)
    }

    @Test
    fun `loose tolerance yields fewer bezier segments than tight tolerance`() {
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(1.0, 0.6, t = 0.01),
            pt(2.0, 0.8, t = 0.02),
            pt(3.0, 0.6, t = 0.03),
            pt(4.0, 0.0, t = 0.04),
        )
        val loose = smooth(pts, InkSmoothingConfig(maxDeviation = 2.0))
        val tight = smooth(pts, InkSmoothingConfig(maxDeviation = 0.02))
        val looseSegments = segmentsOf(loose)
        val tightSegments = segmentsOf(tight)
        assertTrue(tightSegments.size > looseSegments.size)
        // 紧容限下曲线必须被拆成多段，否则「容限驱动分段」的行为没有被钉住。
        assertTrue(tightSegments.size > 1)
    }

    @Test
    fun `higher pressure yields wider brush width`() {
        fun stroke(pressure: Double): SmoothStroke {
            val pts = listOf(
                pt(0.0, 0.0, pressure = pressure, t = 0.0),
                pt(5.0, 0.0, pressure = pressure, t = 0.05),
                pt(10.0, 0.0, pressure = pressure, t = 0.1),
            )
            return strokeOf(smooth(pts))
        }
        val light = stroke(0.2)
        val heavy = stroke(0.9)
        // 取中段点：起收笔渐细只作用于首尾，中段宽度差异纯由压感映射给出。
        assertTrue(heavy.points[1].widthRatio > light.points[1].widthRatio)
    }

    @Test
    fun `stroke tapers thinner at onset and release`() {
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(5.0, 0.0, t = 0.025),
            pt(10.0, 0.0, t = 0.05),
            pt(15.0, 0.0, t = 0.075),
            pt(20.0, 0.0, t = 0.1),
        )
        val stroke = strokeOf(smooth(pts))
        val middle = stroke.points[2].widthRatio
        assertTrue(stroke.points.first().widthRatio < middle)
        assertTrue(stroke.points.last().widthRatio < middle)
    }

    @Test
    fun `fast stroke lays drier ink than slow stroke`() {
        // 无压感纯速度模型：快笔段长 / 短间隔 → 高速 → 墨量低；慢笔反之。
        val fast = strokeOf(smooth(listOf(
            pt(0.0, 0.0, pressure = null, t = 0.0),
            pt(10.0, 0.0, pressure = null, t = 0.01),
            pt(20.0, 0.0, pressure = null, t = 0.02),
        )))
        val slow = strokeOf(smooth(listOf(
            pt(0.0, 0.0, pressure = null, t = 0.0),
            pt(10.0, 0.0, pressure = null, t = 1.0),
            pt(20.0, 0.0, pressure = null, t = 2.0),
        )))
        assertTrue(fast.points[1].inkRatio < slow.points[1].inkRatio)
        assertTrue(fast.points[1].inkRatio < 0.3)
    }

    @Test
    fun `slow stroke lays wetter ink than fast stroke`() {
        val fast = strokeOf(smooth(listOf(
            pt(0.0, 0.0, pressure = null, t = 0.0),
            pt(10.0, 0.0, pressure = null, t = 0.01),
            pt(20.0, 0.0, pressure = null, t = 0.02),
        )))
        val slow = strokeOf(smooth(listOf(
            pt(0.0, 0.0, pressure = null, t = 0.0),
            pt(10.0, 0.0, pressure = null, t = 1.0),
            pt(20.0, 0.0, pressure = null, t = 2.0),
        )))
        assertTrue(slow.points[1].inkRatio > fast.points[1].inkRatio)
        assertTrue(slow.points[1].inkRatio > fast.points[1].inkRatio + 0.2)
    }

    @Test
    fun `single point is insufficient data`() {
        val result = smooth(listOf(pt(3.0, 4.0)))
        assertTrue(result is StrokeSmoothResult.InsufficientData)
        assertEquals(StrokeSmoothingInsufficientReason.SINGLE_POINT, (result as StrokeSmoothResult.InsufficientData).reason)
    }

    @Test
    fun `decreasing timestamp is rejected`() {
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(1.0, 0.0, t = 0.05),
            pt(2.0, 0.0, t = 0.02),
        )
        val result = smooth(pts)
        assertTrue(result is StrokeSmoothResult.Rejected)
        assertEquals(StrokeSmoothingRejectionReason.TIMESTAMP_NON_MONOTONIC, (result as StrokeSmoothResult.Rejected).reason)
    }

    @Test
    fun `pressure out of range is rejected`() {
        val high = smooth(listOf(
            pt(0.0, 0.0, pressure = 1.5, t = 0.0),
            pt(1.0, 0.0, pressure = 1.5, t = 0.05),
        ))
        assertTrue(high is StrokeSmoothResult.Rejected)
        assertEquals(StrokeSmoothingRejectionReason.PRESSURE_OUT_OF_RANGE, (high as StrokeSmoothResult.Rejected).reason)

        val low = smooth(listOf(
            pt(0.0, 0.0, pressure = -0.2, t = 0.0),
            pt(1.0, 0.0, pressure = -0.2, t = 0.05),
        ))
        assertTrue(low is StrokeSmoothResult.Rejected)
        assertEquals(StrokeSmoothingRejectionReason.PRESSURE_OUT_OF_RANGE, (low as StrokeSmoothResult.Rejected).reason)
    }

    @Test
    fun `non-positive tolerance is rejected`() {
        val pts = listOf(pt(0.0, 0.0, t = 0.0), pt(10.0, 0.0, t = 0.1))
        val result = smooth(pts, InkSmoothingConfig(maxDeviation = 0.0))
        assertTrue(result is StrokeSmoothResult.Rejected)
        assertEquals(StrokeSmoothingRejectionReason.TOLERANCE_NON_POSITIVE, (result as StrokeSmoothResult.Rejected).reason)
    }

    @Test
    fun `same input replays identically`() {
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(1.0, 0.6, t = 0.01),
            pt(2.0, 0.8, t = 0.02),
            pt(3.0, 0.6, t = 0.03),
            pt(4.0, 0.0, t = 0.04),
        )
        val first = smooth(pts)
        val second = smooth(pts)
        assertEquals(first, second)
        assertEquals(segmentsOf(first).size, segmentsOf(second).size)
    }

    @Test
    fun `empty point list is insufficient data`() {
        val result = smooth(emptyList())
        assertTrue(result is StrokeSmoothResult.InsufficientData)
        assertEquals(StrokeSmoothingInsufficientReason.EMPTY_STROKE, (result as StrokeSmoothResult.InsufficientData).reason)
    }

    @Test
    fun `unreconcilable deviation after subdivision is rejected`() {
        // 容限极小且细分深度 0：一段三次曲线无法贴合波动折线，深度用尽仍超限 → 拒入。
        val pts = listOf(
            pt(0.0, 0.0, t = 0.0),
            pt(1.0, 0.6, t = 0.01),
            pt(2.0, 0.8, t = 0.02),
            pt(3.0, 0.6, t = 0.03),
            pt(4.0, 0.0, t = 0.04),
        )
        val result = smooth(
            pts,
            InkSmoothingConfig(maxDeviation = 1e-6, maxSubdivisionDepth = 0),
        )
        assertTrue(result is StrokeSmoothResult.Rejected)
        assertEquals(StrokeSmoothingRejectionReason.DEVIATION_EXCEEDED, (result as StrokeSmoothResult.Rejected).reason)
    }

    private companion object {
        /** 坐标 / 比值断言容差：纯 JVM 双精度比较，不绑屏幕像素。 */
        const val EPS: Double = 1e-9
    }
}
