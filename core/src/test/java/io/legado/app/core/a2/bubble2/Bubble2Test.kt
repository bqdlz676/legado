package io.legado.app.core.a2.bubble2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bubble2 三件（Balloon / Tail / BubbleStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四向锚点按首选朝向摆位，越界坐标夹紧回视口并标 clamped；
 * 尾角长度 ≤0 判 invalid 取默认 12；画像收口定位/clamped/invalid 计数与合法尾角平均长度。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Bubble2Test {

    /** 正常：朝下锚点，气泡落在目标正下方，视口内不夹紧。 */
    @Test
    fun belowPlacesUnderTargetWithoutClamp() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 100.0, targetY = 80.0,
            width = 60.0, height = 40.0,
            side = AnchorSide.BELOW,
        )
        assertFalse(placement.clamped)
        assertEquals(AnchorSide.BELOW, placement.side)
        assertEquals(70.0, placement.x, 1e-9)
        assertEquals(80.0, placement.y, 1e-9)
    }

    /** 正常：朝上锚点，气泡底边贴目标点，纵向落在目标上方。 */
    @Test
    fun abovePlacesOverTarget() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 100.0, targetY = 80.0,
            width = 60.0, height = 40.0,
            side = AnchorSide.ABOVE,
        )
        assertFalse(placement.clamped)
        assertEquals(40.0, placement.y, 1e-9)
    }

    /** 正常：朝右锚点，气泡左边贴目标点，纵向按半幅居中。 */
    @Test
    fun rightPlacesBesideTarget() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 80.0, targetY = 100.0,
            width = 60.0, height = 40.0,
            side = AnchorSide.RIGHT,
        )
        assertFalse(placement.clamped)
        assertEquals(80.0, placement.x, 1e-9)
        assertEquals(80.0, placement.y, 1e-9)
    }

    /** 正常：朝左锚点，气泡右边贴目标点。 */
    @Test
    fun leftPlacesBesideTarget() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 120.0, targetY = 100.0,
            width = 60.0, height = 40.0,
            side = AnchorSide.LEFT,
        )
        assertFalse(placement.clamped)
        assertEquals(60.0, placement.x, 1e-9)
    }

    /** 边界：目标靠右，朝下气泡横向溢出右边界，夹紧到右缘并标 clamped。 */
    @Test
    fun rightOverflowClampsToRightEdge() {
        val placement = Balloon.place(
            viewportW = 100.0, viewportH = 200.0,
            targetX = 90.0, targetY = 40.0,
            width = 40.0, height = 40.0,
            side = AnchorSide.BELOW,
        )
        assertTrue(placement.clamped)
        assertEquals(60.0, placement.x, 1e-9)
        assertTrue(placement.x + placement.width <= 100.0 + 1e-9)
    }

    /** 边界：目标靠下，朝下气泡纵向溢出底边界，夹紧到底缘并标 clamped。 */
    @Test
    fun bottomOverflowClampsToBottomEdge() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 100.0,
            targetX = 50.0, targetY = 90.0,
            width = 40.0, height = 40.0,
            side = AnchorSide.BELOW,
        )
        assertTrue(placement.clamped)
        assertEquals(60.0, placement.y, 1e-9)
        assertTrue(placement.y + placement.height <= 100.0 + 1e-9)
    }

    /** 边界：目标靠左，朝左气泡横向溢出左边界，夹紧到原点并标 clamped。 */
    @Test
    fun leftOverflowClampsToOriginX() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 10.0, targetY = 100.0,
            width = 40.0, height = 40.0,
            side = AnchorSide.LEFT,
        )
        assertTrue(placement.clamped)
        assertEquals(0.0, placement.x, 1e-9)
    }

    /** 边界：目标靠上，朝上气泡纵向溢出上边界，夹紧到原点并标 clamped。 */
    @Test
    fun topOverflowClampsToOriginY() {
        val placement = Balloon.place(
            viewportW = 200.0, viewportH = 200.0,
            targetX = 100.0, targetY = 10.0,
            width = 40.0, height = 40.0,
            side = AnchorSide.ABOVE,
        )
        assertTrue(placement.clamped)
        assertEquals(0.0, placement.y, 1e-9)
    }

    /** 非法边界：视口比气泡窄，气泡贴回原点并标 clamped，不出负坐标。 */
    @Test
    fun viewportSmallerThanBalloonClampsToOrigin() {
        val placement = Balloon.place(
            viewportW = 30.0, viewportH = 30.0,
            targetX = 15.0, targetY = 15.0,
            width = 40.0, height = 40.0,
            side = AnchorSide.BELOW,
        )
        assertTrue(placement.clamped)
        assertEquals(0.0, placement.x, 1e-9)
        assertEquals(0.0, placement.y, 1e-9)
    }

    /** 正常：正长度尾角合法，长度与朝向原样保留。 */
    @Test
    fun positiveTailIsValid() {
        val tail = TailOps.make(TailDirection.UP, 10.0)
        assertFalse(tail.invalid)
        assertEquals(10.0, tail.length, 1e-9)
        assertEquals(TailDirection.UP, tail.direction)
    }

    /** 非法输入：尾长为 0 判 invalid，回退默认长度。 */
    @Test
    fun zeroTailLengthIsInvalidAndDefaults() {
        val tail = TailOps.make(TailDirection.DOWN, 0.0)
        assertTrue(tail.invalid)
        assertEquals(TailOps.DEFAULT_LENGTH, tail.length, 1e-9)
    }

    /** 非法输入：尾长为负判 invalid，同样回退默认长度，朝向仍保留。 */
    @Test
    fun negativeTailLengthIsInvalidAndKeepsDirection() {
        val tail = TailOps.make(TailDirection.LEFT, -4.0)
        assertTrue(tail.invalid)
        assertEquals(TailOps.DEFAULT_LENGTH, tail.length, 1e-9)
        assertEquals(TailDirection.LEFT, tail.direction)
    }

    /** 正常：画像收口定位/clamped/invalid 计数，平均尾长只摊合法尾角。 */
    @Test
    fun statsAggregateCountsAndAverageTail() {
        val recorder = BubbleStatsRecorder()
        recorder.record(
            Balloon.place(200.0, 200.0, 100.0, 80.0, 60.0, 40.0, AnchorSide.BELOW),
        )
        recorder.record(
            Balloon.place(100.0, 100.0, 90.0, 90.0, 40.0, 40.0, AnchorSide.BELOW),
        )
        recorder.record(TailOps.make(TailDirection.UP, 10.0))
        recorder.record(TailOps.make(TailDirection.UP, 20.0))
        recorder.record(TailOps.make(TailDirection.UP, 0.0))
        val stats = recorder.snapshot()
        assertEquals(2, stats.placements)
        assertEquals(1, stats.clamped)
        assertEquals(1, stats.invalidTails)
        assertEquals(15.0, stats.averageTailLength, 1e-9)
    }

    /** 边界：无定位无尾角，空基线六项口径归零，平均长度不除零。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        val stats = BubbleStatsRecorder().snapshot()
        assertEquals(BubbleStats.Empty, stats)
        assertEquals(0.0, stats.averageTailLength, 1e-9)
    }
}
