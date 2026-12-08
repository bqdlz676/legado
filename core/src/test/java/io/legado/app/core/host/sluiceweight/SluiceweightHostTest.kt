package io.legado.app.core.host.sluiceweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：两套口径顺序、TopK、贡献分解、非法段剔出逐条锁死。
 */
class SluiceweightHostTest {

    private fun host() = SluiceweightHost()

    private fun rank(
        h: SluiceweightHost,
        segments: List<SluiceSegment>,
        kind: WeightSchemeKind = WeightSchemeKind.DISCHARGE_FIRST,
        k: Int = 3,
    ) {
        h.dispatch(SluiceWeightEvent.Rank(segments, kind, k, 0L))
    }

    private fun sample() = listOf(
        SluiceSegment("A", 10.0, 0.1),
        SluiceSegment("B", 8.0, 0.5),
        SluiceSegment("C", 6.0, 0.2),
    )

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(SluiceWeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `discharge first ranks by water output`() {
        val h = host()
        rank(h, sample())
        assertEquals(listOf("A", "B", "C"), h.state.scores.map { it.id })
        assertEquals(1, h.state.scores.first().rank)
    }

    @Test
    fun `topK slices to requested size`() {
        val h = host()
        rank(h, sample(), k = 2)
        assertEquals(2, h.state.topScores.size)
        assertEquals(listOf("A", "B"), h.state.topScores.map { it.id })
    }

    @Test
    fun `leakage first reorders leaky segments down`() {
        val h = host()
        rank(h, sample(), WeightSchemeKind.LEAKAGE_FIRST)
        assertEquals(listOf("A", "C", "B"), h.state.scores.map { it.id })
    }

    @Test
    fun `scheme switch is recorded in stats`() {
        val h = host()
        rank(h, sample(), WeightSchemeKind.DISCHARGE_FIRST)
        rank(h, sample(), WeightSchemeKind.LEAKAGE_FIRST)
        assertEquals(1, h.stats.schemeSwitchCount)
    }

    @Test
    fun `score decomposes into discharge part and leak part`() {
        val h = host()
        rank(h, sample())
        val a = h.state.scores.first()
        assertEquals(a.dischargePart + a.leakPart, a.score, 1e-12)
    }

    @Test
    fun `leak part is non positive`() {
        val h = host()
        rank(h, sample())
        assertTrue(h.state.scores.all { it.leakPart <= 0.0 })
    }

    @Test
    fun `empty segment list fails`() {
        val h = host()
        rank(h, emptyList())
        assertEquals(SluiceWeightReason.EMPTY_LIST, h.state.reason)
    }

    @Test
    fun `all invalid segments fail`() {
        val h = host()
        rank(h, listOf(SluiceSegment("X", -1.0, 0.5)))
        assertEquals(SluiceWeightReason.ALL_INVALID, h.state.reason)
    }

    @Test
    fun `invalid segments are excluded and counted`() {
        val h = host()
        rank(h, listOf(SluiceSegment("A", 10.0, 0.1), SluiceSegment("B", 3.0, 1.5)))
        assertEquals(1, h.state.invalidCount)
        assertEquals(listOf("A"), h.state.scores.map { it.id })
    }

    @Test
    fun `zero discharge list does not crash`() {
        val h = host()
        rank(h, listOf(SluiceSegment("A", 0.0, 0.2), SluiceSegment("B", 0.0, 0.4)))
        assertTrue(h.state.resolved)
        assertTrue(h.state.scores.all { !it.score.isNaN() })
    }

    @Test
    fun `tie scores break by id ascending`() {
        val h = host()
        rank(h, listOf(SluiceSegment("Y", 5.0, 0.0), SluiceSegment("X", 5.0, 0.0)))
        assertEquals(listOf("X", "Y"), h.state.scores.map { it.id })
    }

    @Test
    fun `repeated rank is idempotent`() {
        val h = host()
        rank(h, sample())
        val first = h.state.scores.map { it.id }
        rank(h, sample())
        assertEquals(first, h.state.scores.map { it.id })
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset keeps batch stats`() {
        val h = host()
        rank(h, sample())
        h.dispatch(SluiceWeightEvent.Reset)
        assertEquals(SluiceWeightStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `k larger than segment count clamps`() {
        val h = host()
        rank(h, sample(), k = 99)
        assertEquals(3, h.state.topK)
        assertEquals(3, h.state.topScores.size)
    }

    @Test
    fun `negative discharge segment excluded`() {
        val h = host()
        rank(h, listOf(SluiceSegment("A", 4.0, 0.1), SluiceSegment("B", -2.0, 0.1)))
        assertEquals(listOf("A"), h.state.scores.map { it.id })
    }

    @Test
    fun `mean discharge and leakage over valid segments`() {
        val h = host()
        rank(h, sample())
        assertEquals((10.0 + 8.0 + 6.0) / 3.0, h.state.meanDischarge, 1e-9)
        assertEquals((0.1 + 0.5 + 0.2) / 3.0, h.state.meanLeakage, 1e-9)
    }

    // 主路径：渗漏率 0.0 为下限等号合法，参与排序不剔出。
    @Test
    fun `leakage zero lower bound accepted`() {
        val h = host()
        rank(h, listOf(SluiceSegment("A", 5.0, 0.0)))
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.invalidCount)
        assertEquals(listOf("A"), h.state.scores.map { it.id })
    }

    // 边界：渗漏率 1.0 为上限等号合法，参与排序不剔出。
    @Test
    fun `leakage one upper bound accepted`() {
        val h = host()
        rank(h, listOf(SluiceSegment("A", 5.0, 1.0)))
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.invalidCount)
        assertEquals(listOf("A"), h.state.scores.map { it.id })
    }
}
