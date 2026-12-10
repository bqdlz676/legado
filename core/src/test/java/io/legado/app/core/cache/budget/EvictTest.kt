package io.legado.app.core.cache.budget.evict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EvictionPlanner] 淘汰决策纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：LRU 与命中率优先两档、超水位批量淘汰到水位、同刻 / 同率
 * 按 key 字典序确定性、留痕计数（条数 / 腾位 / 淘汰后占用）、各非法输入走 Rejected、
 * 0/0 命中率按 0.0 参与排序。每条用例标注「改坏哪条生产规则会让它红」。
 */
class EvictTestLegacy {

    /** 造候选：键 / 字节 / 访问序号 / 命中 / 未命中。 */
    private fun cand(key: String, bytes: Long, seq: Long, hits: Long = 0L, misses: Long = 0L) =
        EvictCandidate(key = key, bytes = bytes, lastAccessSeq = seq, hits = hits, misses = misses)

    /** 跑一轮决策；非 Released 分支直接断言失败。 */
    private fun release(
        items: List<EvictCandidate>,
        budget: Long = 300L,
        ratio: Double = 0.5,
        policy: EvictPolicy = EvictPolicy.LRU,
    ): EvictOutcome.Released {
        val outcome = EvictionPlanner.decide(items, budget, ratio, policy)
        assertTrue("应走 Released 分支", outcome is EvictOutcome.Released)
        return outcome as EvictOutcome.Released
    }

    @Test
    fun `LRU 最久未被访问者先淘汰`() {
        // 红点：排序键换成字节数或序号倒序，淘汰顺序立刻错位。
        val items = listOf(
            cand("a", 100L, seq = 3),
            cand("b", 100L, seq = 1),
            cand("c", 100L, seq = 2),
        )
        val result = release(items)
        assertEquals(listOf("b", "c"), result.evicted.map { it.key })
        assertEquals(100L, result.occupiedBytesAfter)
        assertEquals(200L, result.freedBytes)
        assertEquals(2, result.evictedCount)
    }

    @Test
    fun `LRU 同刻访问序号按 key 字典序兜底`() {
        // 红点：同刻并列时退回哈希序，淘汰键错位。
        val items = listOf(
            cand("z", 100L, seq = 1),
            cand("y", 100L, seq = 1),
            cand("x", 100L, seq = 1),
        )
        val result = release(items)
        assertEquals(listOf("x", "y"), result.evicted.map { it.key })
    }

    @Test
    fun `命中率优先档低命中者先淘汰并记低命中原因`() {
        // 红点：策略档被忽略，退回 LRU 排序；淘汰原因记成超预算。
        val items = listOf(
            cand("a", 100L, seq = 1, hits = 0L, misses = 10L),
            cand("b", 100L, seq = 2, hits = 5L, misses = 5L),
            cand("c", 100L, seq = 3, hits = 10L, misses = 0L),
        )
        val result = release(items, policy = EvictPolicy.HIT_RATE)
        assertEquals(listOf("a", "b"), result.evicted.map { it.key })
        assertEquals(EvictOutcome.DropReason.LOW_HIT, result.evicted.first().reason)
    }

    @Test
    fun `未超水位不触发淘汰`() {
        // 红点：水位比较被写反，宽松水位也先丢一轮。
        val items = listOf(cand("a", 100L, seq = 1), cand("b", 100L, seq = 2))
        val result = release(items, budget = 300L, ratio = 0.9)
        assertTrue(result.evicted.isEmpty())
        assertEquals(0, result.evictedCount)
        assertEquals(0L, result.freedBytes)
    }

    @Test
    fun `淘汰后占用不高于目标水位`() {
        // 红点：停止条件漏掉水位比较，淘汰多轮越过目标水位。
        val items = listOf(
            cand("a", 120L, seq = 1),
            cand("b", 120L, seq = 2),
            cand("c", 120L, seq = 3),
        )
        val result = release(items, budget = 300L, ratio = 0.5)
        assertTrue(result.occupiedBytesAfter <= 150L)
    }

    @Test
    fun `留痕计数与条目清单一致`() {
        // 红点：条数 / 腾位字节与实际淘汰条目对不上。
        val items = listOf(
            cand("a", 80L, seq = 1),
            cand("b", 90L, seq = 2),
            cand("c", 100L, seq = 3),
        )
        val result = release(items)
        assertEquals(result.evicted.size, result.evictedCount)
        assertEquals(result.evicted.sumOf { it.bytes }, result.freedBytes)
    }

    @Test
    fun `负预算走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("a", 10L, 1)), -1L, 0.5, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `水位比例越界走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("a", 10L, 1)), 100L, 1.5, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `水位比例 NaN 走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("a", 10L, 1)), 100L, Double.NaN, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `候选字节为负走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("a", -1L, 1)), 100L, 0.5, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `空白候选键走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("  ", 10L, 1)), 100L, 0.5, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `访问序号为负走拒绝分支`() {
        val outcome = EvictionPlanner.decide(listOf(cand("a", 10L, -1L)), 100L, 0.5, EvictPolicy.LRU)
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `命中计数为负走拒绝分支`() {
        val outcome = EvictionPlanner.decide(
            listOf(cand("a", 10L, 1, hits = -1L)),
            100L, 0.5, EvictPolicy.LRU,
        )
        assertTrue(outcome is EvictOutcome.Rejected)
    }

    @Test
    fun `候选全清后仍超水位照常返回全清清单`() {
        // 红点：清完仍超水位时另造异常分支或留下未淘汰条目。
        val result = release(listOf(cand("a", 1000L, seq = 1)), budget = 100L, ratio = 0.5)
        assertEquals(1, result.evictedCount)
        assertEquals(0L, result.occupiedBytesAfter)
    }

    @Test
    fun `零访问候选命中率按 0 参与排序同率按键序兜底`() {
        // 红点：0/0 命中率走除零分支，或并列时不按字典序。
        val items = listOf(cand("q", 100L, seq = 1), cand("p", 100L, seq = 1))
        val result = release(items, policy = EvictPolicy.HIT_RATE)
        assertEquals("p", result.evicted.first().key)
    }
}
