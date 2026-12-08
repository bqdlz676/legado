package io.legado.app.core.host.loadspanweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：覆盖入账校验、归一化防除零、两套权重切换、TopK 截榜、
 * 贡献分解占比、并列兜底次序、空榜、幂等与复位。
 */
class LoadspanweightHostTest {

    private fun host() = LoadspanweightHost()

    private fun add(h: LoadspanweightHost, id: String, span: Int, material: Int) {
        h.dispatch(WeightEvent.Add(id = id, spanMm = span, materialUnit = material, nowMs = 0L))
    }

    private fun rank(h: LoadspanweightHost, k: Int = 0, scheme: WeightScheme = WeightScheme.BALANCED) {
        h.dispatch(WeightEvent.Rank(k = k, scheme = scheme, nowMs = 0L))
    }

    private fun seedThree(h: LoadspanweightHost) {
        add(h, "A", 1200, 10)
        add(h, "B", 900, 4)
        add(h, "C", 1500, 14)
    }

    @Test
    fun `initial result empty and unresolved`() {
        val h = host()
        assertTrue(h.state.entries.isEmpty())
        assertEquals(WeightReason.EMPTY_LIST, h.state.reason)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `single item scores span weight with zero material share`() {
        val h = host()
        add(h, "only", 1000, 5)
        rank(h)
        assertEquals(1, h.state.entries.size)
        val e = h.state.entries.first()
        assertEquals(0.5, e.score, 1e-9)
        assertEquals(1.0, e.spanShare, 1e-9)
        assertEquals(0.0, e.materialShare, 1e-9)
    }

    @Test
    fun `balanced ranking order light middle first`() {
        val h = host()
        seedThree(h)
        rank(h)
        assertEquals(listOf("B", "A", "C"), h.state.entries.map { it.id })
    }

    @Test
    fun `material first scheme shifts scores and shares`() {
        val h = host()
        seedThree(h)
        rank(h, scheme = WeightScheme.BALANCED)
        val balancedA = h.state.entries.first { it.id == "A" }
        rank(h, scheme = WeightScheme.MATERIAL_FIRST)
        val materialA = h.state.entries.first { it.id == "A" }
        assertTrue(materialA.materialShare > balancedA.materialShare)
        assertTrue(materialA.score != balancedA.score)
    }

    @Test
    fun `share decomposition sums to one`() {
        val h = host()
        seedThree(h)
        rank(h)
        h.state.entries.forEach { e ->
            assertEquals(1.0, e.spanShare + e.materialShare, 1e-9)
        }
    }

    @Test
    fun `top k truncates list`() {
        val h = host()
        seedThree(h)
        rank(h, k = 2)
        assertEquals(2, h.state.entries.size)
        assertEquals(listOf("B", "A"), h.state.entries.map { it.id })
    }

    @Test
    fun `k zero returns full list`() {
        val h = host()
        seedThree(h)
        rank(h, k = 0)
        assertEquals(3, h.state.entries.size)
    }

    @Test
    fun `k larger than size returns full list`() {
        val h = host()
        seedThree(h)
        rank(h, k = 99)
        assertEquals(3, h.state.entries.size)
    }

    @Test
    fun `empty list rank returns empty result without throw`() {
        val h = host()
        rank(h)
        assertEquals(WeightReason.EMPTY_LIST, h.state.reason)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.emptyRankCount)
    }

    @Test
    fun `negative span rejected from ledger`() {
        val h = host()
        add(h, "bad", -100, 5)
        rank(h)
        assertEquals(0, h.state.total)
        assertEquals(1, h.stats.rejectedAddCount)
    }

    @Test
    fun `negative material rejected from ledger`() {
        val h = host()
        add(h, "bad", 1000, -1)
        rank(h)
        assertEquals(0, h.state.total)
        assertEquals(1, h.stats.rejectedAddCount)
    }

    @Test
    fun `blank id rejected from ledger`() {
        val h = host()
        add(h, "  ", 1000, 5)
        rank(h)
        assertEquals(0, h.state.total)
        assertEquals(1, h.stats.rejectedAddCount)
    }

    @Test
    fun `idempotent repeated rank keeps same order`() {
        val h = host()
        seedThree(h)
        rank(h)
        val first = h.state.entries.map { it.id }
        rank(h)
        assertEquals(first, h.state.entries.map { it.id })
        assertEquals(2, h.stats.rankCount)
    }

    @Test
    fun `reset clears ledger and yields empty rank`() {
        val h = host()
        seedThree(h)
        h.dispatch(WeightEvent.Reset)
        rank(h)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(1, h.stats.resetCount)
        // eventTotal 在 dispatch 入口对每条事件 +1（LoadspanweightHost.kt L45）：3 Add + Reset + Rank 共 5。
        assertEquals(5, h.stats.eventTotal)
    }

    @Test
    fun `tie breaks by id ascending`() {
        val h = host()
        add(h, "Q", 1000, 5)
        add(h, "P", 1000, 5)
        rank(h)
        assertEquals(listOf("P", "Q"), h.state.entries.map { it.id })
    }

    @Test
    fun `rank numbers start at one and follow order`() {
        val h = host()
        seedThree(h)
        rank(h)
        assertEquals(listOf(1, 2, 3), h.state.entries.map { it.rank })
        assertFalse(h.state.entries.any { it.score < 0.0 })
    }

    @Test
    fun `duplicate id rejected and counted separately`() {
        val h = host()
        add(h, "A", 1200, 10)
        add(h, "A", 1300, 11)
        rank(h)
        assertEquals(1, h.state.total)
        assertEquals(1, h.stats.duplicateCount)
    }

    @Test
    fun `comparison covers every ledger item under both schemes`() {
        val h = host()
        seedThree(h)
        rank(h)
        assertEquals(3, h.state.comparison.size)
        h.state.comparison.forEach { shift ->
            assertTrue(shift.rankBalanced >= 1)
            assertTrue(shift.rankMaterial >= 1)
            assertEquals(shift.rankBalanced - shift.rankMaterial, shift.rankDelta)
        }
    }

    @Test
    fun `comparison order follows balanced rank then id`() {
        val h = host()
        seedThree(h)
        rank(h)
        val ranks = h.state.comparison.map { it.rankBalanced }
        assertEquals(listOf(1, 2, 3), ranks)
    }

    @Test
    fun `summary records top runner up gap and average over full list`() {
        val h = host()
        seedThree(h)
        rank(h)
        assertEquals(3, h.state.summary.entryCount)
        assertEquals(h.state.entries.first().score, h.state.summary.topScore, 1e-9)
        assertTrue(h.state.summary.scoreGap >= 0.0)
        assertTrue(h.state.summary.averageScore >= 0.0)
    }

    @Test
    fun `every entry carries a non empty dominance label`() {
        val h = host()
        seedThree(h)
        rank(h)
        h.state.entries.forEach { e ->
            assertTrue(e.dominance.isNotBlank())
            assertTrue(e.dominance == "跨距主导" || e.dominance == "省材主导" || e.dominance == "均衡贡献")
        }
    }

    @Test
    fun `empty result summary stays all zero`() {
        val h = host()
        rank(h)
        assertEquals(0, h.state.summary.entryCount)
        assertEquals(0.0, h.state.summary.topScore, 1e-9)
        assertEquals(0.0, h.state.summary.scoreGap, 1e-9)
    }

    @Test
    fun `reset keeps accumulated add tally`() {
        val h = host()
        seedThree(h)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.addCount)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        add(h, "A", 1000, 5)
        rank(h)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty host snapshot all zero`() {
        val snap = host().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["addCount"])
        assertEquals(0, snap["rankCount"])
    }

    @Test
    fun `add count records successfully accepted ledger`() {
        val h = host()
        add(h, "A", 1000, 5)
        add(h, "B", 900, 4)
        assertEquals(2, h.stats.addCount)
    }

    @Test
    fun `snapshot exposes stable seven keys`() {
        val snap = host().stats.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("duplicateCount"))
        assertTrue(snap.containsKey("emptyRankCount"))
    }

    @Test
    fun `unknown scheme name falls back to balanced`() {
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromName("不存在方案"))
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromName(null))
    }
}
