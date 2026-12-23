package io.legado.app.core.emptystate.skeleton.reveal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨架交接纯 JVM 校验（只用 org.junit）：最短显示时长、超时必切、留痕聚合与空样本除零保护。
 * 每条用例标注改坏哪条规则会让它红。
 */
class SkeletonRevealTest {

    private val plan = RevealPlan.DEFAULT
    private val guard = RevealGuard(RevealGuard.DEFAULT_MAX_SKELETON_MS)

    @Test
    fun `内容未就绪不开始交接`() {
        // 红点：未就绪被半成品内容顶掉，本用例红。
        assertFalse(plan.canHandOff(contentReady = false, shownMs = 500))
        assertFalse(guard.shouldSwitch(contentReady = false, shownMs = 500, plan = plan))
    }

    @Test
    fun `就绪但未挂够最短时长不交接`() {
        // 红点：回灌极快时骨架一闪而过页面晃动，本用例红。
        assertFalse(plan.canHandOff(contentReady = true, shownMs = 100))
        assertFalse(guard.shouldSwitch(contentReady = true, shownMs = 100, plan = plan))
    }

    @Test
    fun `就绪且挂够最短时长即交接`() {
        assertTrue(plan.canHandOff(contentReady = true, shownMs = 300))
        assertTrue(guard.shouldSwitch(contentReady = true, shownMs = 350, plan = plan))
    }

    @Test
    fun `触最长骨架上限强制切换不论是否就绪`() {
        // 红点：卡住时骨架一直呆住，本用例红。
        assertTrue(guard.forceSwitch(4000))
        assertTrue(guard.shouldSwitch(contentReady = false, shownMs = 4000, plan = plan))
        assertFalse(guard.forceSwitch(3999))
    }

    @Test
    fun `未到上限且未就绪保持骨架`() {
        assertFalse(guard.shouldSwitch(contentReady = false, shownMs = 1000, plan = plan))
    }

    @Test
    fun `留痕负时长钳零`() {
        val trace = RevealTrace.record(skeletonMs = -5, totalMs = -9, timedOut = false)
        assertEquals(0L, trace.skeletonMs)
        assertEquals(0L, trace.totalMs)
        assertFalse(trace.timedOut)
    }

    @Test
    fun `空样本统计全零不除零`() {
        // 红点：空表照常入会除零得 NaN，污染展示与判定，本用例红。
        val stats = RevealStats.record(emptyList())
        assertEquals(0, stats.sampleCount)
        assertEquals(0.0, stats.avgSkeletonMs, 1e-9)
        assertEquals(0.0, stats.avgTotalMs, 1e-9)
        assertEquals(0, stats.timeoutCount)
    }

    @Test
    fun `非空样本算平均并数超时条数`() {
        val traces = listOf(
            RevealTrace.record(100, 400, timedOut = false),
            RevealTrace.record(300, 700, timedOut = true),
        )
        val stats = RevealStats.record(traces)
        assertEquals(2, stats.sampleCount)
        assertEquals(200.0, stats.avgSkeletonMs, 1e-9)
        assertEquals(550.0, stats.avgTotalMs, 1e-9)
        assertEquals(1, stats.timeoutCount)
    }

    @Test
    fun `计划负时长归一钳零`() {
        val n = RevealPlan(fadeOutMs = -10, minDisplayMs = -5).normalized()
        assertEquals(0, n.fadeOutMs)
        assertEquals(0, n.minDisplayMs)
        assertTrue(n.canHandOff(contentReady = true, shownMs = 0))
    }

    @Test
    fun `护栏上限非法值兜底至少一毫秒`() {
        // 红点：上限归零变成立刻强切或永不强切，本用例红。
        val g = RevealGuard(0).normalized()
        assertEquals(1, g.maxSkeletonMs)
        assertFalse(g.forceSwitch(0))
        assertTrue(g.forceSwitch(1))
    }

    @Test
    fun `留痕超时标记原样保留`() {
        val trace = RevealTrace.record(4000, 4200, timedOut = true)
        assertTrue(trace.timedOut)
        assertEquals(4000L, trace.skeletonMs)
        assertEquals(4200L, trace.totalMs)
    }
}
