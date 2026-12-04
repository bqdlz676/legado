package io.legado.app.core.a2.scrollx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 惯性衰减/翻页判定/滚动统计单测：锁定摩擦系数合法域、停止阈 settled、步长兜底、
 * 翻页比例阈与回弹方向、非法参数口径、距离均值不除零与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Scrollx2Test {

    @Test
    fun `fling decays to settled below stop threshold`() {
        // 断言①：初速越阈，逐拍乘摩擦衰减，停住时末速已在阈内，步数与距离为正。
        val out = Fling.fling(initialVelocity = 300.0, friction = 0.8)
        val settled = out as FlingOutcome.Settled
        assertTrue(settled.steps > 0)
        assertTrue(settled.distance > 0.0)
        assertTrue(kotlin.math.abs(settled.finalVelocity) <= Fling.DEFAULT_STOP_VELOCITY)
    }

    @Test
    fun `fling below threshold settles with zero steps`() {
        // 断言②：初速已在停止阈内，零步 settled，距离记零。
        val out = Fling.fling(initialVelocity = 20.0, friction = 0.8)
        val settled = out as FlingOutcome.Settled
        assertEquals(0, settled.steps)
        assertEquals(0.0, settled.distance, 1e-9)
    }

    @Test
    fun `fling friction at or below zero invalid`() {
        // 断言③：摩擦 <=0 会让速度直接消失或换向，判 invalid。
        assertTrue(Fling.fling(300.0, friction = 0.0) is FlingOutcome.Invalid)
        assertTrue(Fling.fling(300.0, friction = -0.5) is FlingOutcome.Invalid)
    }

    @Test
    fun `fling friction at or above one invalid`() {
        // 断言④：摩擦 >=1 速度永不衰减停不下来，判 invalid。
        assertTrue(Fling.fling(300.0, friction = 1.0) is FlingOutcome.Invalid)
        assertTrue(Fling.fling(300.0, friction = 1.2) is FlingOutcome.Invalid)
    }

    @Test
    fun `fling non positive stop velocity invalid`() {
        // 断言⑤：停止阈 <=0 没有下界可落，判 invalid。
        assertTrue(Fling.fling(300.0, 0.8, stopVelocity = 0.0) is FlingOutcome.Invalid)
        assertTrue(Fling.fling(300.0, 0.8, stopVelocity = -1.0) is FlingOutcome.Invalid)
    }

    @Test
    fun `page flip past threshold forward`() {
        // 断言⑥：位移越页高比例阈，判翻页；正向距离记 forward。
        val out = Page.decide(pageHeight = 400.0, dragDistance = 160.0)
        val flip = out as PageOutcome.Flip
        assertTrue(flip.forward)
    }

    @Test
    fun `page under threshold springs back`() {
        // 断言⑦：位移未越阈，判回弹 SpringBack。
        val out = Page.decide(pageHeight = 400.0, dragDistance = 60.0)
        assertTrue(out is PageOutcome.SpringBack)
    }

    @Test
    fun `page flip backward keeps negative sign`() {
        // 断言⑧：反向越阈翻页，方向符号记为 backward。
        val out = Page.decide(pageHeight = 400.0, dragDistance = -160.0)
        assertEquals(false, (out as PageOutcome.Flip).forward)
    }

    @Test
    fun `page at exact threshold flips`() {
        // 断言⑨：恰好压阈算越阈（回弹用严格小于），边界口径唯一。
        val threshold = 400.0 * Page.DEFAULT_FLIP_RATIO
        val out = Page.decide(pageHeight = 400.0, dragDistance = threshold)
        assertTrue(out is PageOutcome.Flip)
    }

    @Test
    fun `page non positive height invalid`() {
        // 断言⑩：页高 <=0 无法算阈，判 invalid。
        assertTrue(Page.decide(0.0, 100.0) is PageOutcome.Invalid)
        assertTrue(Page.decide(-4.0, 100.0) is PageOutcome.Invalid)
    }

    @Test
    fun `page ratio outside open interval invalid`() {
        // 断言⑪：比例必须在 (0,1)；0 永不翻、1 整页才翻，口径退化，判 invalid。
        assertTrue(Page.decide(400.0, 100.0, ratio = 0.0) is PageOutcome.Invalid)
        assertTrue(Page.decide(400.0, 100.0, ratio = 1.0) is PageOutcome.Invalid)
        assertTrue(Page.decide(400.0, 100.0, ratio = 1.5) is PageOutcome.Invalid)
    }

    @Test
    fun `stats tally settled springback invalid and distance`() {
        // 断言⑫：惯性 settled 入账并累计距离，翻页回弹与非法分路，快照对账一致。
        val recorder = ScrollStatsRecorder()
        recorder.addFling(Fling.fling(300.0, 0.8))
        recorder.addPage(Page.decide(400.0, 60.0))
        recorder.addPage(Page.decide(0.0, 60.0))
        val stats = recorder.snapshot()
        assertEquals(3, stats.scrollCount)
        assertEquals(1, stats.settledCount)
        assertEquals(1, stats.springBackCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.totalDistance > 0.0)
    }

    @Test
    fun `stats average distance divides by event count`() {
        // 断言⑬：平均距离按事件总数摊；有事件时均值 = 总账 / 次数。
        val recorder = ScrollStatsRecorder()
        recorder.addFling(Fling.fling(300.0, 0.8))
        recorder.addFling(Fling.fling(120.0, 0.8))
        val stats = recorder.snapshot()
        assertEquals(stats.totalDistance / stats.scrollCount, stats.avgDistance, 1e-9)
    }

    @Test
    fun `stats empty baseline average zero without divide by zero`() {
        // 断言⑭：空集均值返 0，不除零；各计数归零。
        val stats = ScrollStats.Empty
        assertEquals(0, stats.scrollCount)
        assertEquals(0.0, stats.avgDistance, 1e-9)
        assertEquals(0, stats.settledCount)
        assertEquals(0, stats.springBackCount)
    }
}
