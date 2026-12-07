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
}
