package io.legado.app.core.host.thumb.plan

import io.legado.app.core.host.thumb.size.ThumbQuality
import io.legado.app.core.host.thumb.size.ThumbSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 编排与统计单测：可视优先、去重升级、预取窗口夹边界、命中计数逐条对照判据。
 */
class ThumbPlanTest {

    private fun request(bookId: String, priority: RequestPriority) =
        ThumbRequest(bookId, ThumbSpec(100, 150, ThumbQuality.MEDIUM), priority)

    @Test
    fun `visible requests sort before prefetch`() {
        val planned = ThumbPlanner.plan(
            listOf(
                request("p", RequestPriority.PREFETCH),
                request("v", RequestPriority.VISIBLE),
            ),
        )
        assertEquals(listOf("v", "p"), planned.map { it.bookId })
    }

    @Test
    fun `dedup keeps single entry for same book and spec`() {
        val planned = ThumbPlanner.plan(
            listOf(
                request("a", RequestPriority.VISIBLE),
                request("a", RequestPriority.VISIBLE),
            ),
        )
        assertEquals(1, planned.size)
    }

    @Test
    fun `dedup upgrades prefetch to visible when visible arrives later`() {
        val planned = ThumbPlanner.plan(
            listOf(
                request("a", RequestPriority.PREFETCH),
                request("a", RequestPriority.VISIBLE),
            ),
        )
        assertEquals(1, planned.size)
        assertEquals(RequestPriority.VISIBLE, planned.first().priority)
    }

    @Test
    fun `planner keeps stable order within each tier`() {
        val planned = ThumbPlanner.plan(
            listOf(
                request("v1", RequestPriority.VISIBLE),
                request("p1", RequestPriority.PREFETCH),
                request("v2", RequestPriority.VISIBLE),
                request("p2", RequestPriority.PREFETCH),
            ),
        )
        assertEquals(listOf("v1", "v2", "p1", "p2"), planned.map { it.bookId })
    }

    @Test
    fun `breakdown counts visible and prefetch after dedup`() {
        val (visible, prefetch) = ThumbPlanner.breakdown(
            listOf(
                request("v1", RequestPriority.VISIBLE),
                request("p1", RequestPriority.PREFETCH),
                request("p2", RequestPriority.PREFETCH),
            ),
        )
        assertEquals(1, visible)
        assertEquals(2, prefetch)
    }

    @Test
    fun `prefetch window lists next prev next prev around center`() {
        assertEquals(listOf(6, 4, 7, 3), ThumbPrefetch.window(5, 20, 2, 2))
    }

    @Test
    fun `prefetch clamps lower boundary and drops negatives`() {
        assertEquals(listOf(1, 2), ThumbPrefetch.around(0, 20, 2))
    }

    @Test
    fun `prefetch clamps upper boundary and drops overflow`() {
        assertEquals(listOf(18, 17), ThumbPrefetch.around(19, 20, 2))
    }

    @Test
    fun `prefetch returns empty when count is non-positive`() {
        assertEquals(emptyList<Int>(), ThumbPrefetch.around(5, 0, 2))
    }

    @Test
    fun `prefetch negative window size treated as zero`() {
        assertEquals(listOf(6), ThumbPrefetch.window(5, 20, -1, 1))
    }

    @Test
    fun `stats record hit miss evict counts`() {
        val stats = ThumbStats()
        stats.recordHit()
        stats.recordHit()
        stats.recordMiss()
        stats.recordEvict()
        val snap = stats.snapshot()
        assertEquals(2, snap.hits)
        assertEquals(1, snap.misses)
        assertEquals(1, snap.evictions)
    }

    @Test
    fun `hit rate computed and empty requests stay safe`() {
        val stats = ThumbStats()
        stats.recordHit()
        stats.recordHit()
        stats.recordHit()
        stats.recordMiss()
        assertEquals(0.75, stats.snapshot().hitRate, 1e-9)
        assertEquals(0.0, ThumbStats.Empty.hitRate, 1e-9)
        assertEquals(0, ThumbStats.Empty.requests)
    }

    @Test
    fun `request rejects blank book id`() {
        assertThrows(IllegalArgumentException::class.java) {
            ThumbRequest("  ", ThumbSpec(100, 100, ThumbQuality.LOW), RequestPriority.VISIBLE)
        }
    }
}
