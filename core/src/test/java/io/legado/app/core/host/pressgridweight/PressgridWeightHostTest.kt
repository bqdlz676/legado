package io.legado.app.core.host.pressgridweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、两套方案切换、贡献分解。
 */
class PressgridWeightHostTest {

    private fun host() = PressgridWeightHost()

    private fun sample() = listOf(
        PressgridItem("A", 100.0, 2.0),
        PressgridItem("B", 50.0, 1.0),
        PressgridItem("C", 80.0, 3.0),
    )

    @Test
    fun `balanced scheme orders by composite score`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals(3, r.validItems)
        assertEquals(listOf("A", "B", "C"), r.entries.map { it.id })
        assertEquals(1, r.entries[0].rank)
    }

    @Test
    fun `press first scheme lifts high pressure item`() {
        val r = host().evaluate(sample(), WeightScheme.PRESS_FIRST, 3)
        // 压纸优先下 C 的压强权重占比更高，排到 B 之前。
        assertEquals(listOf("A", "C", "B"), r.entries.map { it.id })
    }

    @Test
    fun `top k truncates list to requested size`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.entries.size)
        assertEquals(listOf("A", "B"), r.entries.map { it.id })
    }

    @Test
    fun `top k zero returns empty entries`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 0)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `empty list returns determined empty result`() {
        val r = host().evaluate(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(0, r.totalItems)
        assertEquals(0, r.validItems)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `nan item is excluded and counted invalid`() {
        val items = listOf(
            PressgridItem("A", 100.0, 2.0),
            PressgridItem("B", Double.NaN, 1.0),
        )
        val r = host().evaluate(items, WeightScheme.BALANCED, 5)
        assertEquals(2, r.totalItems)
        assertEquals(1, r.validItems)
        assertEquals(1, r.invalidItems)
        assertEquals("A", r.entries[0].id)
    }

    @Test
    fun `negative pressure item is excluded`() {
        val items = listOf(PressgridItem("B", -10.0, 1.0))
        val r = host().evaluate(items, WeightScheme.BALANCED, 5)
        assertEquals(1, r.invalidItems)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `contribution shares sum to one`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 3)
        r.entries.forEach { entry ->
            assertEquals(1.0, entry.pressureShare + entry.laborShare, 1e-9)
        }
    }

    @Test
    fun `single item normalizes to full pressure score`() {
        val r = host().evaluate(listOf(PressgridItem("X", 10.0, 2.0)), WeightScheme.BALANCED, 1)
        val e = r.entries[0]
        assertEquals(1.0, e.pressureNorm, 1e-9)
        assertEquals(0.0, e.laborNorm, 1e-9)
    }

    @Test
    fun `zero pressure batch does not divide by zero`() {
        val items = listOf(
            PressgridItem("A", 0.0, 1.0),
            PressgridItem("B", 0.0, 2.0),
        )
        val r = host().evaluate(items, WeightScheme.BALANCED, 2)
        assertEquals(2, r.validItems)
        assertTrue(r.entries[0].score >= 0.0)
    }

    @Test
    fun `k larger than size returns all entries`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 10)
        assertEquals(3, r.entries.size)
    }

    @Test
    fun `repeated evaluate is idempotent`() {
        val h = host()
        val first = h.evaluate(sample(), WeightScheme.BALANCED, 3)
        val second = h.evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals(first.entries, second.entries)
        assertEquals(2, h.stats().eventTotal)
    }

    @Test
    fun `fresh host starts from empty state and zero stats`() {
        val h = host()
        assertTrue(h.state.entries.isEmpty())
        assertEquals(PressgridWeightStats.Empty, h.stats())
    }

    @Test
    fun `stats split scheme batches and invalid items`() {
        val h = host()
        h.evaluate(sample(), WeightScheme.BALANCED, 3)
        h.evaluate(listOf(PressgridItem("Z", Double.NaN, 1.0)), WeightScheme.PRESS_FIRST, 3)
        val s = h.stats()
        assertEquals(2, s.eventTotal)
        assertEquals(1, s.balancedCount)
        assertEquals(1, s.pressFirstCount)
        assertEquals(1, s.invalidItemTotal)
        assertEquals(3, s.validItemTotal)
    }

    @Test
    fun `empty batch counts as empty batch`() {
        val h = host()
        h.evaluate(emptyList(), WeightScheme.PRESS_FIRST, 3)
        assertEquals(1, h.stats().emptyBatchCount)
    }

    // 手算：判定式 pressurePa/laborHours >=0.0 才合法，工时恰为 0 属非负有限，合法入账；
    // 单条批 maxHours=0，laborNorm 走 `maxHours>0` 否则 0.0 兜底，不除零。
    @Test
    fun `zero labor hours item stays valid`() {
        val items = listOf(PressgridItem("Z", 40.0, 0.0))
        val r = host().evaluate(items, WeightScheme.BALANCED, 1)
        assertEquals(1, r.validItems)
        assertEquals(0, r.invalidItems)
    }

    @Test
    fun `blank id item is excluded and counted`() {
        val items = listOf(
            PressgridItem("A", 100.0, 2.0),
            PressgridItem("  ", 80.0, 1.0),
        )
        val r = host().evaluate(items, WeightScheme.BALANCED, 5)
        assertEquals(1, r.validItems)
        assertEquals(1, r.blankIdTotal)
        assertEquals("A", r.entries[0].id)
    }

    @Test
    fun `best and worst id match ordered ends`() {
        val r = host().evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals("A", r.bestId)
        assertEquals("C", r.worstId)
    }

    @Test
    fun `stats ratios split valid invalid and schemes`() {
        val h = host()
        h.evaluate(sample(), WeightScheme.BALANCED, 3)
        h.evaluate(listOf(PressgridItem("Z", Double.NaN, 1.0)), WeightScheme.PRESS_FIRST, 3)
        val s = h.stats()
        assertEquals(0.75, s.validRatio(), 1e-9)
        assertEquals(0.25, s.invalidRatio(), 1e-9)
        assertEquals(0.5, s.balancedRatio(), 1e-9)
        assertEquals(0.5, s.pressFirstRatio(), 1e-9)
    }
}
