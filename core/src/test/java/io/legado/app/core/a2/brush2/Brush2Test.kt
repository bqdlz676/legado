package io.legado.app.core.a2.brush2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * brush2 三包件（Tip / Stroke / BrushStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：快则细、压则粗；越界钳 0..1 标 clamped；
 * 低于发丝阈值标 hairline 走下限；重合点标 degenerate 跳过；点少于 2 判 invalid；
 * 统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Brush2Test {

    /** 正常：中速中压，笔宽落在合法段，不截断、不走发丝。 */
    @Test
    fun midTipNotHairline() {
        val r = Tip.width(speed = 0.5, pressure = 0.6)
        assertFalse(r.clamped)
        assertFalse(r.hairline)
        assertTrue(r.width in 0.2..1.0)
        assertEquals(0.5, r.speed, 1e-9)
        assertEquals(0.6, r.pressure, 1e-9)
    }

    /** 正常：同压力下快笔比慢笔细，速度是收窄项不是增益项。 */
    @Test
    fun fastTipThinnerThanSlowTip() {
        val fast = Tip.width(speed = 1.0, pressure = 0.8)
        val slow = Tip.width(speed = 0.0, pressure = 0.8)
        assertTrue(fast.width < slow.width)
    }

    /** 正常：同速度下重按比轻按粗，压力是开合主因。 */
    @Test
    fun pressedTipThickerThanLightTip() {
        val pressed = Tip.width(speed = 0.5, pressure = 0.9)
        val light = Tip.width(speed = 0.5, pressure = 0.3)
        assertTrue(pressed.width > light.width)
    }

    /** 边界·非法：速度 >1 被钳到 1.0 并标 clamped；不抛异常。 */
    @Test
    fun speedOutOfRangeClamped() {
        val r = Tip.width(speed = 2.0, pressure = 0.5)
        assertTrue(r.clamped)
        assertEquals(1.0, r.speed, 1e-9)
    }

    /** 边界·非法：压力为负被钳到 0.0 并标 clamped。 */
    @Test
    fun negativePressureClamped() {
        val r = Tip.width(speed = 0.2, pressure = -0.3)
        assertTrue(r.clamped)
        assertEquals(0.0, r.pressure, 1e-9)
    }

    /** 边界：零压力提笔，原始笔宽低于阈值标 hairline，走发丝下限。 */
    @Test
    fun zeroPressureTipIsHairlineFloor() {
        val r = Tip.width(speed = 0.0, pressure = 0.0)
        assertTrue(r.hairline)
        assertEquals(Tip.HAIRLINE_FLOOR, r.width, 1e-9)
        assertTrue(r.width < Tip.HAIRLINE_LIMIT)
    }

    /** 正常：三个不重合采样点成一条平滑轨迹，无重合点、不判 invalid。 */
    @Test
    fun threeDistinctPointsSmooth() {
        val points = listOf(StrokePoint(0.0, 0.0), StrokePoint(1.0, 1.0), StrokePoint(2.0, 0.0))
        val r = Stroke.smooth(points)
        assertFalse(r.invalid)
        assertEquals(0, r.degenerate)
        assertEquals(2, r.anchors.size)
        assertEquals(1, r.controls.size)
        assertEquals(1, r.segments)
    }

    /** 正常：相邻重合点标 degenerate 跳过，留存点仍成线。 */
    @Test
    fun duplicateAdjacentPointsSkipped() {
        val points = listOf(
            StrokePoint(0.0, 0.0),
            StrokePoint(0.0, 0.0),
            StrokePoint(1.0, 1.0),
            StrokePoint(2.0, 2.0),
        )
        val r = Stroke.smooth(points)
        assertFalse(r.invalid)
        assertEquals(1, r.degenerate)
        assertEquals(2, r.anchors.size)
        assertEquals(1, r.controls.size)
    }

    /** 非法输入：单个点构不成轨迹，判 invalid，锚点控制为空。 */
    @Test
    fun singlePointInvalid() {
        val r = Stroke.smooth(listOf(StrokePoint(3.0, 4.0)))
        assertTrue(r.invalid)
        assertTrue(r.anchors.isEmpty())
        assertTrue(r.controls.isEmpty())
        assertEquals(0, r.segments)
    }

    /** 非法输入：空列表判 invalid，不除零不空指针。 */
    @Test
    fun emptyListInvalid() {
        val r = Stroke.smooth(emptyList())
        assertTrue(r.invalid)
        assertEquals(0, r.degenerate)
    }

    /** 边界：全是重合点，跳过 degenerate 后无留存点，判 invalid。 */
    @Test
    fun allCoincidentPointsInvalid() {
        val points = listOf(
            StrokePoint(0.0, 0.0),
            StrokePoint(0.0, 0.0),
            StrokePoint(0.0, 0.0),
        )
        val r = Stroke.smooth(points)
        assertTrue(r.invalid)
        assertEquals(2, r.degenerate)
    }

    /** 正常：二次贝塞尔端点求值，t=0 归起点、t=1 归终点。 */
    @Test
    fun quadraticEndpointsMatchAnchors() {
        val a = StrokePoint(0.0, 0.0)
        val c = StrokePoint(1.0, 2.0)
        val b = StrokePoint(2.0, 0.0)
        assertEquals(a, Stroke.quadratic(a, c, b, 0.0))
        assertEquals(b, Stroke.quadratic(a, c, b, 1.0))
    }

    /** 对账：hairline / degenerate / invalid 支路标记逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = BrushStatsRecorder()
        recorder.recordTip(Tip.width(0.0, 0.0)) // hairline
        recorder.recordTip(Tip.width(0.5, 0.6))
        recorder.recordSmooth(Stroke.smooth(listOf(StrokePoint(0.0, 0.0)))) // invalid
        recorder.recordSmooth(
            Stroke.smooth(
                listOf(StrokePoint(0.0, 0.0), StrokePoint(0.0, 0.0), StrokePoint(1.0, 1.0))
            )
        ) // degenerate 1
        val stats = recorder.snapshot()
        assertEquals(2L, stats.strokeCount)
        assertEquals(1L, stats.hairline)
        assertEquals(1L, stats.degenerate)
        assertEquals(1L, stats.invalid)
    }

    /** 对账：两次采样的平均笔宽、平均速度与实报一致。 */
    @Test
    fun recorderAveragesMatchTips() {
        val recorder = BrushStatsRecorder()
        val first = Tip.width(0.2, 0.5)
        val second = Tip.width(0.8, 0.7)
        recorder.recordTip(first)
        recorder.recordTip(second)
        val stats = recorder.snapshot()
        assertEquals((first.width + second.width) / 2.0, stats.averageWidth, 1e-9)
        assertEquals((first.speed + second.speed) / 2.0, stats.averageSpeed, 1e-9)
    }

    /** 边界：空快照各项归零，均值 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, BrushStats.Empty.strokeCount)
        assertEquals(0L, BrushStats.Empty.hairline)
        assertEquals(0L, BrushStats.Empty.degenerate)
        assertEquals(0L, BrushStats.Empty.invalid)
        assertEquals(0.0, BrushStats.Empty.averageWidth, 1e-9)
        assertEquals(0.0, BrushStats.Empty.averageSpeed, 1e-9)
    }
}
