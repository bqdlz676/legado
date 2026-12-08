package io.legado.app.core.host.silkskeinweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：两方案切换、TopK 截断、贡献分解与非法条目剔除逐条断言。
 */
class SilkskeinweightHostTest {

    private fun host() = SilkskeinweightHost()

    private fun rank(
        h: SilkskeinweightHost,
        items: List<WeightItem>,
        scheme: WeightScheme = WeightScheme.BALANCED,
        topK: Int = 10,
        nowMs: Long = 0L,
    ) {
        h.dispatch(WeightEvent.Rank(items = items, scheme = scheme, topK = topK, nowMs = nowMs))
    }

    private fun item(id: String, stitches: Long, area: Double, thread: Double) =
        WeightItem(id = id, stitchCount = stitches, areaMm2 = area, threadLengthMm = thread)

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `balanced scheme ranks dense and thread items with id tie break`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertTrue(h.state.resolved)
        assertEquals(WeightScheme.BALANCED, h.state.scheme)
        assertEquals(2, h.state.entryCount)
        assertEquals("A", h.state.entries[0].id)
        assertEquals("B", h.state.entries[1].id)
        assertEquals(1, h.state.entries[0].rank)
        assertEquals(2, h.state.entries[1].rank)
    }

    @Test
    fun `fine first scheme favors dense embroidery`() {
        val h = host()
        rank(
            h,
            listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0), item("C", 40, 20.0, 200.0)),
            WeightScheme.FINE_FIRST,
        )
        assertEquals("A", h.state.entries[0].id)
        assertEquals("C", h.state.entries[2].id)
        assertEquals(0.7, h.state.entries[0].score, 1e-9)
        assertEquals(1.0, h.state.entries[0].densityShare, 1e-9)
        assertEquals(0.0, h.state.entries[0].threadShare, 1e-9)
    }

    @Test
    fun `top k truncates榜单 to requested size`() {
        val h = host()
        rank(
            h,
            listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0), item("C", 40, 20.0, 200.0)),
            topK = 2,
        )
        assertEquals(3, h.state.entryCount)
        assertEquals(2, h.state.topKCount)
        assertEquals(2, h.state.topEntries.size)
        assertEquals(h.state.entries[0].id, h.state.topEntries[0].id)
        assertEquals(h.state.entries[1].id, h.state.topEntries[1].id)
    }

    @Test
    fun `contribution shares add up to one`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        for (entry in h.state.entries) {
            assertEquals(1.0, entry.densityShare + entry.threadShare, 1e-9)
        }
    }

    @Test
    fun `empty batch reports empty reason`() {
        val h = host()
        rank(h, emptyList())
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.EMPTY_BATCH, h.state.reason)
        assertEquals("silkskeinweight-empty-batch", h.state.messageKey)
        assertEquals(WeightMark.EMPTY_BATCH, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative stitches item is excluded`() {
        val h = host()
        rank(h, listOf(item("A", -10, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals("B", h.state.entries[0].id)
        assertEquals(1, h.stats.invalidItemCount)
    }

    @Test
    fun `zero area item is excluded`() {
        val h = host()
        rank(h, listOf(item("A", 100, 0.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals(1, h.stats.invalidItemCount)
    }

    @Test
    fun `nan thread item is excluded while valid item stays ranked`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, Double.NaN), item("B", 50, 10.0, 100.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals("B", h.state.entries[0].id)
        assertEquals(1, h.stats.invalidItemCount)
    }

    @Test
    fun `all equal values normalize to half and keep equal scores`() {
        val h = host()
        rank(h, listOf(item("A", 60, 10.0, 80.0), item("B", 60, 10.0, 80.0)))
        assertEquals(2, h.state.entryCount)
        assertEquals(0.5, h.state.entries[0].score, 1e-9)
        assertEquals(0.5, h.state.entries[1].score, 1e-9)
        assertEquals("A", h.state.entries[0].id)
    }

    @Test
    fun `same batch twice yields identical order`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        val first = h.state.entries.map { it.id }
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertEquals(first, h.state.entries.map { it.id })
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears board but keeps stats`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0)))
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.entryCount)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `scheme counters accumulate separately`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0)), WeightScheme.BALANCED)
        rank(h, listOf(item("B", 50, 10.0, 100.0)), WeightScheme.FINE_FIRST)
        assertEquals(1, h.stats.balancedCount)
        assertEquals(1, h.stats.fineFirstCount)
    }

    @Test
    fun `single item ranks first`() {
        val h = host()
        rank(h, listOf(item(" solo ", 30, 5.0, 12.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals(1, h.state.entries[0].rank)
        assertEquals(6.0, h.state.entries[0].densityRaw, 1e-9)
        assertEquals(12.0, h.state.entries[0].threadRaw, 1e-9)
    }

    @Test
    fun `k larger than batch size returns all entries`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0)), topK = 50)
        assertEquals(1, h.state.topKCount)
        assertEquals(1, h.state.topEntries.size)
    }

    @Test
    fun `blank id item is excluded`() {
        val h = host()
        rank(h, listOf(item("  ", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals("B", h.state.entries[0].id)
        assertEquals(1, h.stats.invalidItemCount)
    }

    @Test
    fun `scheme label and weights expose scoring policy`() {
        val h = host()
        assertEquals("均衡", h.schemeLabel(WeightScheme.BALANCED))
        assertEquals("精细优先", h.schemeLabel(WeightScheme.FINE_FIRST))
        assertEquals(0.5, h.schemeWeights(WeightScheme.BALANCED).first, 1e-9)
        // BALANCED 两段各半（Model.kt:15 BALANCED(0.5,0.5)），second=0.5；0.3 为 FINE_FIRST 耗线权重。
        assertEquals(0.5, h.schemeWeights(WeightScheme.BALANCED).second, 1e-9)
        assertEquals(0.7, h.schemeWeights(WeightScheme.FINE_FIRST).first, 1e-9)
        assertEquals(0.3, h.schemeWeights(WeightScheme.FINE_FIRST).second, 1e-9)
    }

    @Test
    fun `average score empty batch stays zero and shares stay balanced`() {
        val h = host()
        assertEquals(0.0, h.averageScore(emptyList()), 1e-9)
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        assertTrue(h.averageScore(h.state.entries) > 0.0)
        assertTrue(h.sharesBalanced(h.state.entries))
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        rank(h, listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(2, snap["rankedItemTotal"])
        assertEquals(1, snap["balancedCount"])
        assertEquals(0, snap["fineFirstCount"])
    }

    // 主路径：针数 0、耗线 0 为下限等号（非负）合法保留，密度与耗线原值回读 0。
    @Test
    fun `zero stitches and zero thread lower bound stays ranked`() {
        val h = host()
        rank(h, listOf(item("Z", 0L, 10.0, 0.0)))
        assertEquals(1, h.state.entryCount)
        assertEquals(0.0, h.state.entries[0].densityRaw, 1e-9)
        assertEquals(0.0, h.state.entries[0].threadRaw, 1e-9)
    }

    // 边界：topK 0 为等号不拒，全量条目留存、前 K 为空。
    @Test
    fun `top k zero equal keeps full list empty top`() {
        val h = host()
        rank(
            h,
            listOf(item("A", 100, 10.0, 40.0), item("B", 50, 10.0, 100.0)),
            topK = 0,
        )
        assertEquals(2, h.state.entryCount)
        assertEquals(0, h.state.topKCount)
        assertTrue(h.state.topEntries.isEmpty())
    }
}
