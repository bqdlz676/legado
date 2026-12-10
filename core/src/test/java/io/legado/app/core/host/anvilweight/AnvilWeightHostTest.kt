package io.legado.app.core.host.anvilweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 耗能排序单测：正例（双权重两套排名）/ 边界（单点、K 超量、等值平局）/
 * 非法（空、K 非正、负值、NaN）/ 幂等四类齐，分解分量与名次均断言到具体值。
 */
class AnvilWeightHostTest {

    private fun host() = AnvilWeightHost()

    private fun item(name: String, mass: Double, capacity: Double, rise: Double) =
        AnvilWeightItem(name, mass, capacity, rise)

    private fun model(
        mode: AnvilWeightMode,
        k: Int,
        vararg items: AnvilWeightItem
    ) = AnvilWeightModel(items = items.toList(), mode = mode, k = k, nowMs = 1700000000000L)

    private fun readyStats(state: AnvilWeightState): AnvilWeightStats =
        (state as AnvilWeightState.Ready).stats

    private fun sampleItems() = arrayOf(
        item("甲", 10.0, 2.0, 100.0),
        item("乙", 20.0, 1.0, 100.0),
        item("丙", 5.0, 4.0, 100.0)
    )

    @Test
    fun `capacity first ranks capacity heavy item first`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(listOf("丙", "甲", "乙"), stats.topNames)
        assertEquals("丙", stats.dominantItem)
        assertEquals("乙", stats.leastItem)
    }

    @Test
    fun `mass first ranks material heavy item first`() {
        val state = host().resolve(model(AnvilWeightMode.MASS_FIRST, 3, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(listOf("乙", "甲", "丙"), stats.topNames)
    }

    @Test
    fun `top k truncates to requested size`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 2, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(2, stats.kActual)
        assertEquals(listOf("丙", "甲"), stats.topNames)
    }

    @Test
    fun `energy computes mass times capacity times rise`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(6000.0, stats.totalEnergy, 1e-9)
        assertEquals(2000.0, stats.averageEnergy, 1e-9)
        assertEquals(2000.0, stats.maxEnergy, 1e-9)
        assertEquals(2000.0, stats.minEnergy, 1e-9)
        assertEquals(0.0, stats.energySpread, 1e-9)
    }

    @Test
    fun `parts decompose sum back to score`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems()))
        val stats = readyStats(state)
        for (entry in stats.entries) {
            assertEquals(entry.score, entry.capacityPart + entry.massPart, 1e-9)
        }
    }

    @Test
    fun `empty sequence returns empty state`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3))
        assertTrue(state is AnvilWeightState.Empty)
    }

    @Test
    fun `non positive k fails invalid k`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 0, item("甲", 1.0, 1.0, 1.0)))
        assertTrue(state is AnvilWeightState.Failed)
        assertEquals(AnvilWeightStats.CODE_INVALID_K, (state as AnvilWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `negative mass fails negative check`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, item("甲", -1.0, 1.0, 1.0)))
        assertTrue(state is AnvilWeightState.Failed)
        assertEquals(AnvilWeightStats.CODE_NEGATIVE, (state as AnvilWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `nan capacity fails nonfinite`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, item("甲", 1.0, Double.NaN, 1.0)))
        assertTrue(state is AnvilWeightState.Failed)
        assertEquals(AnvilWeightStats.CODE_NONFINITE, (state as AnvilWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `k larger than entries returns all`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 10, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(3, stats.kActual)
        assertTrue(stats.kFullyCovered)
    }

    @Test
    fun `resolve twice yields identical snapshot`() {
        val m = model(AnvilWeightMode.MASS_FIRST, 3, *sampleItems())
        val first = readyStats(host().resolve(m)).snapshot()
        val second = readyStats(host().resolve(m)).snapshot()
        assertEquals(first, second)
    }

    @Test
    fun `energy shares sum to one`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems()))
        val stats = readyStats(state)
        assertEquals(1.0, stats.entries.sumOf { it.energyShare }, 1e-9)
    }

    @Test
    fun `equal score keeps input order on tie`() {
        val state = host().resolve(
            model(
                AnvilWeightMode.CAPACITY_FIRST, 3,
                item("丁", 10.0, 2.0, 100.0),
                item("戊", 10.0, 2.0, 100.0)
            )
        )
        val stats = readyStats(state)
        assertEquals(listOf("丁", "戊"), stats.entries.map { it.name })
    }

    @Test
    fun `single item takes first rank`() {
        val state = host().resolve(model(AnvilWeightMode.MASS_FIRST, 5, item("己", 4.0, 3.0, 50.0)))
        val stats = readyStats(state)
        assertEquals(1, stats.entryCount)
        assertEquals(1, stats.topK.first().rank)
        assertEquals(600.0, stats.totalEnergy, 1e-9)
    }

    @Test
    fun `negative rise fails negative check`() {
        val state = host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, item("甲", 1.0, 1.0, -2.0)))
        assertTrue(state is AnvilWeightState.Failed)
        assertEquals(AnvilWeightStats.CODE_NEGATIVE, (state as AnvilWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `weights follow selected mode`() {
        val capStats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        assertEquals(0.7, capStats.capacityWeight, 1e-9)
        assertEquals(0.3, capStats.massWeight, 1e-9)
        assertTrue(capStats.capacityDominant)
        val massStats = readyStats(host().resolve(model(AnvilWeightMode.MASS_FIRST, 3, *sampleItems())))
        assertEquals(0.3, massStats.capacityWeight, 1e-9)
        assertEquals(0.7, massStats.massWeight, 1e-9)
    }

    @Test
    fun `rank lookup returns rank or minus one`() {
        val stats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        assertEquals(1, host().rankOf(stats, "丙"))
        assertEquals(-1, host().rankOf(stats, "缺名"))
        assertEquals("甲", host().nameAtRank(stats, 2))
        assertEquals("", host().nameAtRank(stats, 9))
    }

    @Test
    fun `score gap spans top to bottom`() {
        val stats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        assertEquals(0.30, stats.scoreGap, 1e-9)
        assertEquals(0.775, stats.scoreMax, 1e-9)
        assertEquals(0.475, stats.scoreMin, 1e-9)
    }

    @Test
    fun `mode label reads Chinese`() {
        assertEquals("热容优先", host().modeLabel(AnvilWeightMode.CAPACITY_FIRST))
        assertEquals("投料优先", host().modeLabel(AnvilWeightMode.MASS_FIRST))
    }

    @Test
    fun `part totals match weighted normalization`() {
        val stats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        assertEquals(stats.capacityPartTotal + stats.massPartTotal, stats.totalNormCapacity * 0.7 + stats.totalNormMass * 0.3, 1e-9)
    }

    @Test
    fun `describe summary reads stable fields`() {
        val stats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        assertEquals("mode=CAPACITY_FIRST count=3 total=6000.0 top=3", stats.describe())
    }

    @Test
    fun `model helpers expose size names lookup and clamp`() {
        val m = model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())
        assertEquals(3, m.size())
        assertFalse(m.isEmpty())
        assertEquals(listOf("甲", "乙", "丙"), m.names())
        assertEquals("甲", m.at(0)?.name)
        assertEquals("甲", m.at(-1)?.name)
        assertEquals("丙", m.at(99)?.name)
        assertTrue(m.hasName("甲"))
        assertFalse(m.hasName("缺名"))
        val empty = model(AnvilWeightMode.CAPACITY_FIRST, 3)
        assertEquals(0, empty.size())
        assertTrue(empty.isEmpty())
        assertEquals(emptyList<String>(), empty.names())
        // 空列表取下标返 null，不抛 IllegalArgumentException（coerceIn 0..-1 会崩）
        assertTrue(empty.at(0) == null)
        assertTrue(empty.at(-1) == null)
    }

    @Test
    fun `entry and stats snapshot carry stable keys`() {
        val stats = readyStats(host().resolve(model(AnvilWeightMode.CAPACITY_FIRST, 3, *sampleItems())))
        val top = stats.entries.first()
        assertEquals("丙", top.snapshot()["name"])
        assertEquals(1, top.snapshot()["rank"])
        assertEquals(2000.0, top.snapshot()["energy"])
        val snap = stats.snapshot()
        assertEquals(3, snap["entryCount"])
        assertEquals(0, snap["errorCode"])
        assertEquals(listOf("丙", "甲", "乙"), snap["topNames"])
    }
}
