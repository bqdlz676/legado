package io.legado.app.core.host.scentweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：逐条对照派单判据，断言排序方向、TopK 截断与贡献占比。
 * 覆盖两套方案切换、空批、单条、零极差、非法剔出、幂等与统计计数。
 */
class ScentweightHostTest {

    private fun host() = ScentweightHost()

    private fun batch() = listOf(
        ScentItem("A", durationHours = 18.0, laborMinutes = 20.0),
        ScentItem("B", durationHours = 12.0, laborMinutes = 10.0),
        ScentItem("C", durationHours = 24.0, laborMinutes = 40.0),
    )

    @Test
    fun `balanced scheme ranks balanced allround item first`() {
        val r = host().rank(batch(), k = 3)
        assertEquals(WeightScheme.BALANCED, r.scheme)
        assertEquals("A", r.ranked[0].item.id)
        assertEquals(1, r.ranked[0].rank)
    }

    @Test
    fun `duration first scheme ranks longest lasting item first`() {
        val h = host()
        h.setScheme(WeightScheme.DURATION_FIRST)
        val r = h.rank(batch(), k = 3)
        assertEquals(WeightScheme.DURATION_FIRST, r.scheme)
        assertEquals("C", r.ranked[0].item.id)
    }

    @Test
    fun `switching scheme changes leading item`() {
        val h = host()
        val balanced = h.rank(batch(), k = 1)
        h.setScheme(WeightScheme.DURATION_FIRST)
        val first = h.rank(batch(), k = 1)
        assertEquals("A", balanced.topK[0].item.id)
        assertEquals("C", first.topK[0].item.id)
    }

    @Test
    fun `top k truncates to requested size`() {
        val r = host().rank(batch(), k = 1)
        assertEquals(1, r.topK.size)
        assertEquals(r.ranked[0].item.id, r.topK[0].item.id)
    }

    @Test
    fun `non positive k leaves top k empty`() {
        val r = host().rank(batch(), k = 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(3, r.ranked.size)
    }

    @Test
    fun `empty batch returns empty result without throwing`() {
        val r = host().rank(emptyList(), k = 5)
        assertTrue(r.ranked.isEmpty())
        assertTrue(r.topK.isEmpty())
        assertTrue(r.invalidIds.isEmpty())
    }

    @Test
    fun `single item scores neutral half and ranks first`() {
        val r = host().rank(listOf(ScentItem("s", 9.0, 9.0)), k = 1)
        assertEquals(1, r.ranked.size)
        val s = r.ranked[0]
        assertEquals(0.5, s.durationScore, 1e-9)
        assertEquals(0.5, s.laborScore, 1e-9)
        assertEquals(1, s.rank)
    }

    @Test
    fun `zero spread batch keeps neutral scores without division by zero`() {
        val items = listOf(ScentItem("x", 10.0, 20.0), ScentItem("y", 10.0, 20.0))
        val r = host().rank(items, k = 2)
        assertTrue(r.ranked.all { it.durationScore == 0.5 })
        assertTrue(r.ranked.all { it.laborScore == 0.5 })
    }

    @Test
    fun `negative duration item is excluded to invalid ids`() {
        val items = batch() + ScentItem("bad", -1.0, 20.0)
        val r = host().rank(items, k = 5)
        assertEquals(listOf("bad"), r.invalidIds)
        assertEquals(3, r.ranked.size)
    }

    @Test
    fun `nan labor item is excluded to invalid ids`() {
        val items = batch() + ScentItem("nan", 10.0, Double.NaN)
        val r = host().rank(items, k = 5)
        assertEquals(listOf("nan"), r.invalidIds)
    }

    @Test
    fun `contribution shares add up to one`() {
        val r = host().rank(batch(), k = 3)
        r.ranked.forEach {
            assertEquals(1.0, it.durationShare + it.laborShare, 1e-9)
        }
    }

    @Test
    fun `duration first leading item share sits in duration segment`() {
        val h = host()
        h.setScheme(WeightScheme.DURATION_FIRST)
        val top = h.rank(batch(), k = 1).topK[0]
        assertEquals(1.0, top.durationShare, 1e-9)
        assertEquals(0.0, top.laborShare, 1e-9)
    }

    @Test
    fun `ranks are sequential one through n`() {
        val r = host().rank(batch(), k = 3)
        assertEquals(listOf(1, 2, 3), r.ranked.map { it.rank })
    }

    @Test
    fun `re rank same batch is idempotent`() {
        val h = host()
        val first = h.rank(batch(), k = 2)
        val second = h.rank(batch(), k = 2)
        assertEquals(first.ranked.map { it.item.id }, second.ranked.map { it.item.id })
    }

    @Test
    fun `stats snapshot counts batch items invalid scheme and top k`() {
        val h = host()
        h.rank(batch(), k = 1)
        h.setScheme(WeightScheme.DURATION_FIRST)
        h.rank(batch() + ScentItem("bad", -2.0, 5.0), k = 0)
        val s = h.stats()
        assertEquals(2, s.batchCount)
        assertEquals(7, s.itemCount)
        assertEquals(1, s.invalidItemCount)
        assertEquals(1, s.balancedRuns)
        assertEquals(1, s.durationFirstRuns)
        assertEquals(1, s.topKCalls)
    }

    // 主路径：A 留香 18 小时、工时 20 分钟，性价比为 18/20 = 0.9。
    @Test
    fun `efficiency is duration over labor`() {
        val h = host()
        assertEquals(0.9, h.efficiency(ScentItem("A", 18.0, 20.0)), 1e-9)
    }

    // 边界：空批分数极差回 0–0，不取极值不抛异常。
    @Test
    fun `empty batch score range falls back to zero`() {
        val h = host()
        h.rank(emptyList(), k = 3)
        val (low, high) = h.scoreRange()
        assertEquals(0.0, low, 1e-9)
        assertEquals(0.0, high, 1e-9)
    }
}
