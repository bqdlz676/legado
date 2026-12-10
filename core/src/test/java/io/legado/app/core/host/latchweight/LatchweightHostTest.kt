package io.legado.app.core.host.latchweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁位排序权重纯 JVM 单测：逐条对照派单判据，分段贡献与名次均断言具体值。
 */
class LatchweightHostTest {

    private fun host() = LatchweightHost()

    private fun batch(
        h: LatchweightHost,
        entries: List<WeightEntry>,
        topK: Int,
        scheme: WeightScheme = WeightScheme.BALANCED,
        nowMs: Long = 0L,
    ) {
        h.dispatch(WeightEvent.ScoreBatch(entries = entries, topK = topK, scheme = scheme, nowMs = nowMs))
    }

    private fun entry(id: String, spring: Int, torque: Int) = WeightEntry(id = id, springCount = spring, torque = torque)

    @Test
    fun `initial state unresolved and empty`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightScheme.BALANCED, h.state.scheme)
        assertTrue(h.state.ranked.isEmpty())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `balanced scheme ranks torque heavy entry first`() {
        val h = host()
        batch(h, listOf(entry("a", 30, 100), entry("b", 100, 20)), 2)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.totalEntries)
        assertEquals(100, h.state.maxSpring)
        assertEquals(100, h.state.maxTorque)
        assertEquals(2, h.state.ranked.size)
        assertEquals(2, h.state.allScored.size)
        assertEquals("均衡", h.state.schemeLabel)
        assertEquals(0.5, h.state.springWeightUsed, 1e-9)
        assertEquals(0.5, h.state.torqueWeightUsed, 1e-9)
        assertEquals(0.65, h.state.topScore, 1e-9)
        assertEquals(0.6, h.state.floorScore, 1e-9)
        assertEquals(0.625, h.state.averageScore, 1e-9)
        val first = h.state.ranked[0]
        assertEquals("a", first.id)
        assertEquals(1, first.rank)
        assertEquals(0.15, first.springPart, 1e-9)
        assertEquals(0.5, first.torquePart, 1e-9)
        assertEquals(0.65, first.score, 1e-9)
        assertEquals(0.15 / 0.65, first.springShare, 1e-9)
        assertEquals(0.5 / 0.65, first.torqueShare, 1e-9)
        assertEquals("b", h.state.ranked[1].id)
        assertEquals(2, h.state.ranked[1].rank)
    }

    @Test
    fun `torque first scheme enlarges torque segment`() {
        val h = host()
        batch(h, listOf(entry("a", 30, 100), entry("b", 100, 20)), 2, WeightScheme.TORQUE_FIRST)
        assertEquals(WeightScheme.TORQUE_FIRST, h.state.scheme)
        assertEquals("力矩优先", h.state.schemeLabel)
        assertEquals(0.3, h.state.springWeightUsed, 1e-9)
        assertEquals(0.7, h.state.torqueWeightUsed, 1e-9)
        val first = h.state.ranked[0]
        assertEquals("a", first.id)
        assertEquals(0.09, first.springPart, 1e-9)
        assertEquals(0.7, first.torquePart, 1e-9)
        assertEquals(0.79, first.score, 1e-9)
        assertEquals(1, h.stats.torqueFirstCount)
    }

    @Test
    fun `decomposition parts sum to score`() {
        val h = host()
        batch(h, listOf(entry("a", 30, 100), entry("b", 100, 20)), 2)
        h.state.ranked.forEach { item ->
            assertEquals(item.score, item.springPart + item.torquePart, 1e-9)
            assertEquals(1.0, item.springShare + item.torqueShare, 1e-9)
        }
    }

    @Test
    fun `top k truncates ranked list`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10), entry("b", 20, 20), entry("c", 30, 30)), 2)
        assertEquals(3, h.state.totalEntries)
        assertEquals(2, h.state.ranked.size)
        assertEquals("c", h.state.ranked[0].id)
        assertEquals(1, h.state.ranked[0].rank)
        assertEquals("b", h.state.ranked[1].id)
        assertEquals(2, h.state.ranked[1].rank)
        assertEquals(2, h.stats.rankedCount)
    }

    @Test
    fun `empty batch reports empty stage`() {
        val h = host()
        batch(h, emptyList(), 3)
        assertFalse(h.state.resolved)
        assertTrue(h.state.ranked.isEmpty())
        assertEquals(WeightMark.EMPTY_BATCH, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyBatchCount)
    }

    @Test
    fun `negative spring entry fails`() {
        val h = host()
        batch(h, listOf(entry("a", -1, 10)), 2)
        assertFalse(h.state.resolved)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals("latchweight-invalid-entry", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative torque entry fails`() {
        val h = host()
        batch(h, listOf(entry("a", 10, -4)), 2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `top k below one fails`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10)), 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("latchweight-invalid-topk", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `all torque zero keeps zero torque part without divide crash`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 0), entry("b", 20, 0)), 2)
        assertTrue(h.state.resolved)
        assertEquals(0.0, h.state.ranked[0].torquePart, 1e-9)
        assertEquals("b", h.state.ranked[0].id)
        assertEquals(0.5, h.state.ranked[0].springPart, 1e-9)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10)), 1)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertTrue(h.state.ranked.isEmpty())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across batches`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10)), 1)
        batch(h, listOf(entry("b", 20, 20)), 1)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `scheme counts track balanced and torque first`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10)), 1, WeightScheme.BALANCED)
        batch(h, listOf(entry("b", 20, 20)), 1, WeightScheme.TORQUE_FIRST)
        assertEquals(1, h.stats.balancedCount)
        assertEquals(1, h.stats.torqueFirstCount)
    }

    @Test
    fun `ranking stays in descending score order`() {
        val h = host()
        batch(
            h,
            listOf(entry("a", 10, 100), entry("b", 50, 50), entry("c", 100, 10)),
            3,
        )
        val ranked = h.state.ranked
        for (i in 0 until ranked.size - 1) {
            assertTrue(ranked[i].score >= ranked[i + 1].score - 1e-9)
        }
        assertEquals(3, ranked.size)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10)), 1)
        batch(h, emptyList(), 1)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["emptyBatchCount"])
        assertEquals(1, snap["rankedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["balancedCount"])
        assertEquals(0, snap["torqueFirstCount"])
    }

    @Test
    fun `zero score entries counted when both norms zero`() {
        val h = host()
        batch(h, listOf(entry("a", 0, 0), entry("b", 0, 0)), 2)
        assertEquals(2, h.stats.zeroScoreCount)
        assertEquals(0.0, h.state.averageScore, 1e-9)
    }

    @Test
    fun `reset keeps empty batch tally`() {
        val h = host()
        batch(h, emptyList(), 3)
        h.dispatch(WeightEvent.Reset)
        assertEquals(1, h.stats.emptyBatchCount)
    }

    @Test
    fun `fresh host snapshot all zero`() {
        val snap = host().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `topK beyond batch truncates to all entries`() {
        val h = host()
        batch(h, listOf(entry("a", 10, 10), entry("b", 20, 20), entry("c", 30, 30)), 99)
        assertEquals(3, h.state.ranked.size)
    }
}
