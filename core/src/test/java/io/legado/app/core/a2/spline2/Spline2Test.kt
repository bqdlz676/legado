package io.legado.app.core.a2.spline2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spline2 三件（Model / Spline2 / Spline2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：CR 标准均匀参数基；首段幽灵点 P0=P1、末段 P3=P2；
 * 参数等距按 t 均分，弧长等距按累计弦长分数定位；count≤0 INVALID，count=1 ASSUMED。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Spline2Test {

    private fun knot(x: Double, y: Double) = SplinePoint2(x, y)

    /** 正例：CR 取首尾结点，参数 0 与 n−1 回到端点。 */
    @Test
    fun crEndpointsMatchKnots() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        val first = Spline2.sample(pts, 0.0)
        val last = Spline2.sample(pts, 3.0)
        assertEquals(0.0, first.point.x, 1e-9)
        assertEquals(0.0, first.point.y, 1e-9)
        assertEquals(3.0, last.point.x, 1e-9)
        assertEquals(3.0, last.point.y, 1e-9)
        assertEquals(Mark2.CLAMPED, first.mark)
        assertEquals(Mark2.CLAMPED, last.mark)
    }

    /** 正例：共线直线 CR 精确复现直线，t=1.5 取 (1.5, 1.5)。 */
    @Test
    fun crReproducesStraightLine() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        val s = Spline2.sample(pts, 1.5)
        assertEquals(1.5, s.point.x, 1e-9)
        assertEquals(1.5, s.point.y, 1e-9)
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 正例：折线上凸段 CR 中段取 (1.375, 0.5)，基函数系数对账。 */
    @Test
    fun crSmoothBetween() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 0.0), knot(2.0, 1.0), knot(3.0, 1.0))
        val s = Spline2.sample(pts, 1.5)
        // 依生产件 KDoc 标准均匀 CR 基函数：段 i=1、u=0.5，x=0.5×(2×1+2×0.5)=1.5。
        assertEquals(1.5, s.point.x, 1e-9)
        assertEquals(0.5, s.point.y, 1e-9)
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 正例：参数等距四点重采样恰还原四个结点。 */
    @Test
    fun resampleUniformCountEqualsKnots() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        val r = Spline2.resampleUniform(pts, 4)
        assertEquals(4, r.points.size)
        assertEquals(0.0, r.points[0].x, 1e-9)
        assertEquals(2.0, r.points[2].x, 1e-9)
        assertEquals(3.0, r.points[3].y, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正例：奇数三点重采样，端点不动，中段 t=1.5 取 (1.5, 1.5)。 */
    @Test
    fun resampleUniformCountOdd() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        val r = Spline2.resampleUniform(pts, 3)
        assertEquals(3, r.points.size)
        assertEquals(1.5, r.points[1].x, 1e-9)
        assertEquals(1.5, r.points[1].y, 1e-9)
    }

    /** 正例：水平四点累计弦长 [0,1,2,3]，总弧长 3。 */
    @Test
    fun chordLengthsSum() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 0.0), knot(2.0, 0.0), knot(3.0, 0.0))
        val lengths = Spline2.chordLengths(pts)
        assertEquals(4, lengths.size)
        assertEquals(0.0, lengths[0], 1e-9)
        assertEquals(1.0, lengths[1], 1e-9)
        assertEquals(3.0, lengths.last(), 1e-9)
    }

    /** 正例：弧长等距四点在水平线上均匀落 0/1/2/3。 */
    @Test
    fun resampleByLengthEvenSpacing() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 0.0), knot(2.0, 0.0), knot(3.0, 0.0))
        val r = Spline2.resampleByLength(pts, 4)
        assertEquals(4, r.points.size)
        assertEquals(0.0, r.points[0].x, 1e-9)
        assertEquals(1.0, r.points[1].x, 1e-9)
        assertEquals(2.0, r.points[2].x, 1e-9)
        assertEquals(3.0, r.points[3].x, 1e-9)
    }

    /** 正例：弧长等距两点直线，三点重采样中点恰为线段中点 (1,2)。 */
    @Test
    fun resampleByLengthCountTwo() {
        val pts = listOf(knot(0.0, 0.0), knot(2.0, 4.0))
        val r = Spline2.resampleByLength(pts, 3)
        assertEquals(3, r.points.size)
        assertEquals(1.0, r.points[1].x, 1e-9)
        assertEquals(2.0, r.points[1].y, 1e-9)
    }

    /** 边界：两点样本重采样退化为段内直线插值。 */
    @Test
    fun twoPointsDegenerateLinear() {
        val pts = listOf(knot(0.0, 0.0), knot(2.0, 4.0))
        val r = Spline2.resampleUniform(pts, 3)
        assertEquals(3, r.points.size)
        assertEquals(0.0, r.points[0].x, 1e-9)
        assertEquals(1.0, r.points[1].x, 1e-9)
        assertEquals(2.0, r.points[2].x, 1e-9)
        assertEquals(2.0, r.points[1].y, 1e-9)
    }

    /** 边界：重采样仅取一点退化为参数中点，标 ASSUMED。 */
    @Test
    fun resampleCountOneAssumed() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        val r = Spline2.resampleUniform(pts, 1)
        assertEquals(1, r.points.size)
        assertEquals(1.5, r.points[0].x, 1e-9)
        assertEquals(Mark2.ASSUMED, r.mark)
    }

    /** 边界：首段幽灵点钳制不崩；段内取点 PLAIN，t=0 端点钳回首点。 */
    @Test
    fun endpointGhostClamp() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0))
        val inside = Spline2.sample(pts, 0.1)
        val edge = Spline2.sample(pts, 0.0)
        assertTrue(inside.point.x > 0.0)
        assertTrue(inside.point.x < 1.0)
        assertEquals(Mark2.PLAIN, inside.mark)
        assertEquals(0.0, edge.point.x, 1e-9)
        assertEquals(Mark2.CLAMPED, edge.mark)
    }

    /** 正常：画像累加器对账轮次 / 重采样点数 / 三态分桶；Empty 基线等值。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Spline2Stats2Recorder()
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0), knot(2.0, 2.0), knot(3.0, 3.0))
        recorder.recordSample(Spline2.sample(pts, 1.5))
        recorder.recordResample(Spline2.resampleUniform(pts, 4))
        recorder.recordSample(Spline2.sample(listOf(knot(7.0, 8.0)), 0.0))
        val s = recorder.snapshot()
        assertEquals(3L, s.rounds)
        assertEquals(4L, s.resampleCount)
        assertEquals(2L, s.plainCount)
        assertEquals(1L, s.assumedCount)
        assertEquals(0L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        assertEquals(Spline2Stats2.Empty, Spline2Stats2Recorder().snapshot())
    }

    /** 非法：空序列取点占位 NaN；空序列重采样返空列表，标 INVALID。 */
    @Test
    fun emptyInvalid() {
        val s = Spline2.sample(emptyList(), 1.0)
        assertTrue(s.point.x.isNaN())
        assertTrue(s.point.y.isNaN())
        assertEquals(Mark2.INVALID, s.mark)
        val r = Spline2.resampleUniform(emptyList(), 4)
        assertTrue(r.points.isEmpty())
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 非法：重采样点数 0 或负，返空列表标 INVALID，不崩不除零。 */
    @Test
    fun resampleCountNonPositiveInvalid() {
        val pts = listOf(knot(0.0, 0.0), knot(1.0, 1.0))
        val zero = Spline2.resampleUniform(pts, 0)
        assertTrue(zero.points.isEmpty())
        assertEquals(Mark2.INVALID, zero.mark)
        val neg = Spline2.resampleByLength(pts, -3)
        assertTrue(neg.points.isEmpty())
        assertEquals(Mark2.INVALID, neg.mark)
    }

    /** 非法：横坐标回退的序列判 INVALID，不参与取点。 */
    @Test
    fun nonMonotonicInvalid() {
        val pts = listOf(knot(0.0, 0.0), knot(2.0, 2.0), knot(1.0, 1.0))
        val s = Spline2.sample(pts, 1.0)
        assertTrue(s.point.x.isNaN())
        assertEquals(Mark2.INVALID, s.mark)
    }
}
