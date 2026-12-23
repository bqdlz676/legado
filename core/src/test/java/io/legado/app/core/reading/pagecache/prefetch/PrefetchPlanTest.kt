package io.legado.app.core.reading.pagecache.prefetch

import io.legado.app.core.reading.pagecache.key.PageKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * prefetch 子包单测（纯 JVM，只用 org.junit）：预取序与边界不补远端、方向优先级、
 * 快速翻页门禁降级、统计空样本不除零。
 */
class PrefetchPlanTest {

    private fun key(chapter: Int, page: Int) = PageKey.of(chapter, page)

    @Test
    fun `正向排出后三页`() {
        val plan = PrefetchPlan.plan(key(0, 3), PrefetchDirection.FORWARD, pagesInChapter = 20)
        assertEquals(4, plan.size)
        assertEquals(key(0, 4), plan[0].key)
        assertEquals(key(0, 5), plan[1].key)
        assertEquals(key(0, 6), plan[2].key)
        assertEquals(key(0, 2), plan[3].key)
    }

    @Test
    fun `章尾边界不足不补远端`() {
        val plan = PrefetchPlan.plan(key(0, 9), PrefetchDirection.FORWARD, pagesInChapter = 10)
        assertEquals(1, plan.size)
        assertEquals(key(0, 8), plan[0].key)
        assertEquals(PrefetchDirection.BACKWARD, plan[0].direction)
    }

    @Test
    fun `章首反向不足不补远端`() {
        val plan = PrefetchPlan.plan(key(0, 0), PrefetchDirection.BACKWARD, pagesInChapter = 10)
        assertEquals(3, plan.size)
        assertEquals(key(0, 1), plan[0].key)
        assertEquals(key(0, 3), plan[2].key)
        assertFalse(plan.any { it.direction == PrefetchDirection.BACKWARD })
    }

    @Test
    fun `正向翻页时正向侧高优先级`() {
        val plan = PrefetchPlan.plan(key(0, 3), PrefetchDirection.FORWARD, pagesInChapter = 20)
        assertEquals(PrefetchPriority.HIGH, plan[0].priority)
        assertEquals(PrefetchPriority.NORMAL, plan[3].priority)
    }

    @Test
    fun `反向翻页时反向侧高优先级`() {
        val plan = PrefetchPlan.plan(key(0, 3), PrefetchDirection.BACKWARD, pagesInChapter = 20)
        assertEquals(PrefetchPriority.HIGH, plan[3].priority)
        assertEquals(PrefetchPriority.NORMAL, plan[0].priority)
    }

    @Test
    fun `中心页本身不进计划`() {
        val plan = PrefetchPlan.plan(key(0, 3), PrefetchDirection.FORWARD, pagesInChapter = 20)
        assertFalse(plan.any { it.key == key(0, 3) })
    }

    @Test
    fun `空拓扑返空表`() {
        assertTrue(PrefetchPlan.plan(key(0, 0), PrefetchDirection.FORWARD, pagesInChapter = 0).isEmpty())
    }

    @Test
    fun `非法中心返空表`() {
        assertTrue(PrefetchPlan.plan(PageKey.Invalid, PrefetchDirection.FORWARD, pagesInChapter = 10).isEmpty())
    }

    @Test
    fun `非法键不出请求`() {
        assertNull(PrefetchRequest.of(PageKey.Invalid, PrefetchDirection.FORWARD, PrefetchPriority.HIGH))
    }

    @Test
    fun `快速连续翻页降级不批量预取`() {
        val decision = PrefetchGate.decide(lastTurnMs = 100, nowMs = 150, thresholdMs = 200)
        assertFalse(decision.prefetch)
        assertEquals("fast-flip", decision.reason)
        assertFalse(PrefetchGate.shouldPrefetch(100, 150, 200))
    }

    @Test
    fun `间隔达阈值放行预取`() {
        assertTrue(PrefetchGate.shouldPrefetch(100, 300, 200))
        assertEquals("steady", PrefetchGate.decide(100, 300, 200).reason)
    }

    @Test
    fun `首次翻页放行`() {
        assertTrue(PrefetchGate.shouldPrefetch(lastTurnMs = -1, nowMs = 5, thresholdMs = 200))
    }

    @Test
    fun `阈值非正视为不抑制`() {
        assertTrue(PrefetchGate.shouldPrefetch(100, 101, thresholdMs = 0))
        assertTrue(PrefetchGate.shouldPrefetch(100, 101, thresholdMs = -10))
    }

    @Test
    fun `空样本统计比率返 0 不除零`() {
        assertEquals(0.0, PrefetchStats.hitRate(0, 0), 1e-9)
        assertEquals(0.0, PrefetchStats.wasteRatio(0, 0), 1e-9)
        assertEquals(PrefetchStats.Empty, PrefetchStatsRecorder().snapshot())
    }

    @Test
    fun `命中率与浪费率按请求计`() {
        val recorder = PrefetchStatsRecorder()
        repeat(5) { recorder.recordRequest() }
        repeat(3) { recorder.recordHit() }
        repeat(2) { recorder.recordWaste() }
        assertEquals(3.0 / 5.0, recorder.hitRate(), 1e-9)
        assertEquals(2.0 / 5.0, recorder.wasteRatio(), 1e-9)
        val snapshot = recorder.snapshot()
        assertEquals(5, snapshot.requests)
        assertEquals(3, snapshot.hits)
        assertEquals(2, snapshot.wasted)
    }
}
