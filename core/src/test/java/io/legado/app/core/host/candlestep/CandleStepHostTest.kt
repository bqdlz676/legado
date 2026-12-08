package io.legado.app.core.host.candlestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛焰分阶宿主测试：覆盖五阶内部、四个等值边界归属、边界（0/极大/NaN）、非法入参与幂等。
 * 口径：等值归属写死为归上阶，断言以阶名与序号双核对。
 */
class CandleStepHostTest {

    private val host = CandleStepHost()

    @Test
    fun spurBelowFirstBoundary() {
        val model = host.classify(0.3)
        assertTrue(model.isValid)
        assertEquals(0, model.levelIndex)
        assertEquals("穗", model.levelName)
    }

    @Test
    fun boundaryOneBelongsCore() {
        val model = host.classify(1.0)
        assertTrue(model.isValid)
        assertEquals(1, model.levelIndex)
        assertEquals("芯", model.levelName)
    }

    @Test
    fun boundaryTwoPointFiveBelongsSeedling() {
        val model = host.classify(2.5)
        assertTrue(model.isValid)
        assertEquals(2, model.levelIndex)
        assertEquals("苗", model.levelName)
    }

    @Test
    fun boundaryFourBelongsFlame() {
        val model = host.classify(4.0)
        assertTrue(model.isValid)
        assertEquals(3, model.levelIndex)
        assertEquals("焰", model.levelName)
    }

    @Test
    fun boundarySixBelongsTorch() {
        val model = host.classify(6.0)
        assertTrue(model.isValid)
        assertEquals(4, model.levelIndex)
        assertEquals("炬", model.levelName)
    }

    @Test
    fun coreInteriorStaysCore() {
        val model = host.classify(1.7)
        assertEquals(1, model.levelIndex)
        assertEquals("芯", model.levelName)
    }

    @Test
    fun seedlingInteriorStaysSeedling() {
        val model = host.classify(3.2)
        assertEquals(2, model.levelIndex)
        assertEquals("苗", model.levelName)
    }

    @Test
    fun flameInteriorStaysFlame() {
        val model = host.classify(5.0)
        assertEquals(3, model.levelIndex)
        assertEquals("焰", model.levelName)
    }

    @Test
    fun torchInteriorStaysTorch() {
        val model = host.classify(8.0)
        assertEquals(4, model.levelIndex)
        assertEquals("炬", model.levelName)
    }

    @Test
    fun negativeHeightRejected() {
        val model = host.classify(-0.5)
        assertFalse(model.isValid)
        assertEquals(CandleStepModel.ERR_NEGATIVE, model.errorCode)
    }

    @Test
    fun nanHeightRejected() {
        val model = host.classify(Double.NaN)
        assertFalse(model.isValid)
        assertEquals(CandleStepModel.ERR_NAN, model.errorCode)
    }

    @Test
    fun hugeHeightRejected() {
        val model = host.classify(3.0e6)
        assertFalse(model.isValid)
        assertEquals(CandleStepModel.ERR_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun boundaryTableNamesMatch() {
        val boundaries = host.boundaries()
        assertEquals(5, boundaries.size)
        assertEquals("穗", boundaries[0].first)
        assertEquals("炬", boundaries[4].first)
    }

    @Test
    fun classifyIsIdempotent() {
        val first = host.classify(3.2)
        val second = host.classify(3.2)
        assertEquals(first.levelIndex, second.levelIndex)
        assertEquals(first.levelName, second.levelName)
    }

    @Test
    fun invalidSnapshotHasMinusOneIndex() {
        val model = host.classify(-1.0)
        assertFalse(model.isValid)
        assertEquals(-1, model.levelIndex)
        assertTrue(model.levelName.isEmpty())
    }

    @Test
    fun batchSizeConserved() {
        val batch = host.classifyAll(listOf(0.3, 2.5, -1.0, 6.0))
        assertEquals(4, batch.size)
        assertTrue(batch[0].isValid)
        assertTrue(batch[1].isValid)
        assertFalse(batch[2].isValid)
        assertTrue(batch[3].isValid)
    }

    @Test
    fun sameLevelDetectsSharedLevel() {
        val a = host.classify(1.2)
        val b = host.classify(2.0)
        val c = host.classify(3.0)
        assertTrue(host.sameLevel(a, b))
        assertFalse(host.sameLevel(a, c))
    }

    @Test
    fun nearestBoundaryClampsToRails() {
        assertEquals(1.0, host.nearestBoundary(0.0), 1.0e-9)
        assertEquals(6.0, host.nearestBoundary(9.0), 1.0e-9)
        assertEquals(2.5, host.nearestBoundary(2.4), 1.0e-9)
    }

    @Test
    fun `compareLevel higher above invalid lowest`() {
        val spur = host.classify(0.3)
        val torch = host.classify(8.0)
        val bad = host.classify(-1.0)
        assertTrue(host.compareLevel(torch, spur) > 0)
        assertTrue(host.compareLevel(spur, bad) > 0)
    }

    @Test
    fun `boundary hit only on rails`() {
        assertTrue(host.isBoundary(1.0))
        assertFalse(host.isBoundary(1.7))
    }

    @Test
    fun `level name at index fallback empty`() {
        assertEquals("炬", host.levelNameAt(4))
        assertEquals("", host.levelNameAt(9))
    }

    @Test
    fun `group by level keeps five buckets excludes invalid`() {
        val batch = host.classifyAll(listOf(0.3, 1.7, 2.5, -1.0))
        val groups = host.groupByLevel(batch)
        assertEquals(5, groups.size)
        assertEquals(1, groups[2]!!.size)
        assertTrue(batch.filter { !it.isValid }.all { groups[it.levelIndex]?.isEmpty() ?: true })
    }

    @Test
    fun `advanced detects upward and invalid false`() {
        val spur = host.classify(0.3)
        val torch = host.classify(8.0)
        val bad = host.classify(-1.0)
        assertTrue(host.advanced(spur, torch))
        assertFalse(host.advanced(torch, bad))
    }

    @Test
    fun `height error code mirrors main entry`() {
        assertEquals(0, host.heightErrorCode(3.2))
        assertEquals(CandleStepModel.ERR_NEGATIVE, host.heightErrorCode(-0.5))
        assertEquals(CandleStepModel.ERR_NAN, host.heightErrorCode(Double.NaN))
        assertEquals(CandleStepModel.ERR_OUT_OF_RANGE, host.heightErrorCode(3.0e6))
    }

    @Test
    fun `dominant level ties take lower index empty minus one`() {
        val models = host.classifyAll(listOf(0.3, 1.7, 2.5))
        // 三阶各 1 条并列，并列取序号较小者 → 0（CandleStepHost:125/:133-137）
        assertEquals(0, host.dominantLevel(models))
        assertEquals(-1, host.dominantLevel(emptyList()))
    }

    @Test
    fun `level gap invalid pair zero`() {
        val spur = host.classify(0.3)
        val torch = host.classify(8.0)
        val bad = host.classify(-1.0)
        assertEquals(4, host.levelGap(spur, torch))
        assertEquals(0, host.levelGap(spur, bad))
    }

    @Test
    fun `boundary count and valid invalid complement`() {
        val batch = host.classifyAll(listOf(0.3, 2.5, -1.0, 6.0))
        assertEquals(4, host.boundaryCount())
        assertEquals(1, host.invalidHeights(listOf(0.3, 2.5, -1.0, 6.0)))
        assertEquals(3, host.validHeights(listOf(0.3, 2.5, -1.0, 6.0)))
    }

    @Test
    fun `level index validity range`() {
        assertTrue(host.isValidLevelIndex(0))
        assertFalse(host.isValidLevelIndex(5))
    }

    @Test
    fun `average valid height all invalid nan`() {
        assertEquals(1.0, host.averageValidHeight(listOf(0.3, 1.7)), 1.0e-9)
        assertTrue(host.averageValidHeight(listOf(-1.0)).isNaN())
    }

    @Test
    fun `stats tally dominant and shares`() {
        val stats = CandleStepStats()
        val batch = host.classifyAll(listOf(0.3, 1.7, 2.5, -1.0))
        batch.forEach { stats.record(it) }
        assertEquals(1, stats.levelCount(0))
        assertEquals(1, stats.invalidCount())
        // 三阶各 1 条并列，并列取序号较小者 → 0（CandleStepStats:31-37）
        assertEquals(0, stats.dominantLevelIndex())
        assertEquals(1, stats.levelsAbove(1))
        assertEquals(0.0, stats.highLevelShare(), 1.0e-9)
        assertEquals(0.25, stats.invalidRate(), 1.0e-9)
        val snap = stats.snapshot()
        assertEquals(3, snap.valid)
        assertEquals(1, snap.invalid)
    }
}
