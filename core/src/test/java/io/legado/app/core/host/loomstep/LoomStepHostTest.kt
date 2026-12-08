package io.legado.app.core.host.loomstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烧成分段单测：正例（五段齐全）/ 边界（四条等值边界、段内邻近值、单点）/
 * 非法（空、NaN、越下限）/ 幂等四类齐，等值归属按写死口径断言到段下标。
 */
class LoomStepHostTest {

    private fun host() = LoomStepHost()

    private fun model(vararg temps: Double) = LoomStepModel(temperatures = temps.toList(), nowMs = 1700000000000L)

    private fun readyStats(state: LoomStepState): LoomStepStats =
        (state as LoomStepState.Ready).stats

    @Test
    fun `ready sequence splits into five bands`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        assertTrue(state is LoomStepState.Ready)
        val stats = readyStats(state)
        assertEquals(9, stats.total)
        assertEquals(listOf(1, 2, 2, 2, 2), stats.counts)
    }

    @Test
    fun `boundary two hundred belongs to oxidation`() {
        assertEquals(1, host().segmentOf(200.0))
    }

    @Test
    fun `boundary five hundred belongs to reduction`() {
        assertEquals(2, host().segmentOf(500.0))
    }

    @Test
    fun `boundary eight hundred belongs to hold`() {
        assertEquals(3, host().segmentOf(800.0))
    }

    @Test
    fun `boundary one thousand belongs to cool`() {
        assertEquals(4, host().segmentOf(1000.0))
    }

    @Test
    fun `just under first boundary stays preheat`() {
        assertEquals(0, host().segmentOf(199.99))
    }

    @Test
    fun `interior values sit in their bands`() {
        assertEquals(1, host().segmentOf(499.99))
        assertEquals(2, host().segmentOf(799.99))
        assertEquals(3, host().segmentOf(999.99))
        assertEquals(4, host().segmentOf(1500.0))
    }

    @Test
    fun `empty sequence returns empty state`() {
        val state = host().resolve(model())
        assertTrue(state is LoomStepState.Empty)
    }

    @Test
    fun `nan temperature fails nonfinite`() {
        val state = host().resolve(model(100.0, Double.NaN))
        assertTrue(state is LoomStepState.Failed)
        assertEquals(LoomStepStats.CODE_NONFINITE, (state as LoomStepState.Failed).stats.errorCode)
    }

    @Test
    fun `below absolute zero fails out of range`() {
        val state = host().resolve(model(100.0, -300.0))
        assertTrue(state is LoomStepState.Failed)
        assertEquals(LoomStepStats.CODE_OUTOFRANGE, (state as LoomStepState.Failed).stats.errorCode)
    }

    @Test
    fun `tie count dominant keeps lower index`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertEquals(1, stats.dominant)
        assertEquals("氧化", stats.dominantLabel)
    }

    @Test
    fun `full coverage flags every band present`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertTrue(stats.fullCoverage)
        assertEquals(5, stats.coveredBandCount)
        assertEquals(1.0, stats.coverageRatio, 1e-9)
    }

    @Test
    fun `shares sum to one`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertEquals(1.0, stats.shares.sum(), 1e-9)
        assertEquals(1.0 / 5.0, stats.avgShare, 1e-9)
    }

    @Test
    fun `resolve twice yields identical snapshot`() {
        val m = model(100.0, 300.0, 600.0, 900.0, 1200.0)
        val first = readyStats(host().resolve(m)).snapshot()
        val second = readyStats(host().resolve(m)).snapshot()
        assertEquals(first, second)
    }

    @Test
    fun `climbing sequence is ascending not descending`() {
        val state = host().resolve(model(100.0, 300.0, 600.0, 900.0, 1200.0))
        val stats = readyStats(state)
        assertTrue(stats.ascending)
        assertFalse(stats.descending)
    }

    @Test
    fun `runs and cross band transitions are counted`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertEquals(5, stats.runCount)
        assertEquals(listOf(0, 1, 2, 3, 4), stats.runBands)
        assertEquals(listOf(1, 2, 2, 2, 2), stats.runLengths)
        assertEquals(4, stats.crossBandCount)
    }

    @Test
    fun `boundary hits tally each boundary once`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertEquals(listOf(1, 1, 1, 1), stats.boundaryHits)
    }

    @Test
    fun `band means average inside each band`() {
        val state = host().resolve(
            model(100.0, 200.0, 300.0, 500.0, 600.0, 800.0, 900.0, 1000.0, 1200.0)
        )
        val stats = readyStats(state)
        assertEquals(100.0, stats.bandMeans[0], 1e-9)
        assertEquals(250.0, stats.bandMeans[1], 1e-9)
        assertEquals(550.0, stats.bandMeans[2], 1e-9)
        assertEquals(850.0, stats.bandMeans[3], 1e-9)
        assertEquals(1100.0, stats.bandMeans[4], 1e-9)
    }

    @Test
    fun `single point lands in one band only`() {
        val state = host().resolve(model(650.0))
        val stats = readyStats(state)
        assertEquals(1, stats.total)
        assertEquals(0, stats.crossBandCount)
        assertEquals(2, stats.dominant)
        assertEquals(1, stats.runCount)
    }

    @Test
    fun `on boundary predicate matches exact boundary`() {
        assertTrue(host().isOnBoundary(200.0))
        assertFalse(host().isOnBoundary(201.0))
        assertEquals("还原", host().segmentLabelOfTemp(550.0))
        assertTrue(host().isValidBand(3))
        assertFalse(host().isValidBand(5))
    }

    @Test
    fun `absolute zero boundary stays preheat and ready`() {
        val state = host().resolve(model(LoomStepStats.MIN_TEMP, 50.0))
        assertTrue(state is LoomStepState.Ready)
        assertEquals(2, readyStats(state).counts[0])
    }

    @Test
    fun `extremes and mean reflect sampled sequence`() {
        val stats = readyStats(host().resolve(model(100.0, 300.0, 600.0, 900.0, 1200.0)))
        assertEquals(100.0, stats.minTemp, 1e-9)
        assertEquals(1200.0, stats.maxTemp, 1e-9)
        assertEquals(620.0, stats.meanTemp, 1e-9)
    }

    @Test
    fun `band max echoes highest temperature inside each band`() {
        val stats = readyStats(host().resolve(model(100.0, 300.0, 600.0, 900.0, 1200.0)))
        assertEquals(100.0, stats.bandMaxes[0], 1e-9)
        assertEquals(300.0, stats.bandMaxes[1], 1e-9)
        assertEquals(600.0, stats.bandMaxes[2], 1e-9)
        assertEquals(900.0, stats.bandMaxes[3], 1e-9)
        assertEquals(1200.0, stats.bandMaxes[4], 1e-9)
    }

    @Test
    fun `single point records missed bands`() {
        val stats = readyStats(host().resolve(model(650.0)))
        assertEquals(listOf(0, 1, 3, 4), stats.missedBands)
        assertEquals(listOf("还原"), stats.coveredLabels)
    }

    @Test
    fun `band spans follow fixed boundaries`() {
        val h = host()
        assertEquals(200.0 - LoomStepStats.MIN_TEMP, h.spanOf(0), 1e-9)
        assertEquals(300.0, h.spanOf(1), 1e-9)
        assertEquals(300.0, h.spanOf(2), 1e-9)
        assertEquals(200.0, h.spanOf(3), 1e-9)
        assertEquals(800.0, h.spanOf(4), 1e-9)
    }

    @Test
    fun `label lookup falls back and label list copied`() {
        val h = host()
        assertEquals("冷却", h.labelOf(9))
        assertEquals(5, h.allLabels().size)
        assertEquals(4, h.boundaryCount())
    }

    @Test
    fun `descending sequence flags descending not ascending`() {
        val stats = readyStats(host().resolve(model(1200.0, 900.0, 600.0, 300.0, 100.0)))
        assertFalse(stats.ascending)
        assertTrue(stats.descending)
    }

    @Test
    fun `longest run recorded by band and length`() {
        val stats = readyStats(host().resolve(model(100.0, 300.0, 600.0, 900.0, 1200.0)))
        assertEquals(1, stats.longestRunLength)
        assertEquals(0, stats.longestRunBand)
    }
}
