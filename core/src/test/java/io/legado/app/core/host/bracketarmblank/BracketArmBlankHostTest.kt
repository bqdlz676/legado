package io.legado.app.core.host.bracketarmblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** blank 包测试：覆盖六种异常兜底、正常直通、钳制区间、幂等与空态。 */
class BracketArmBlankHostTest {

    private val host = BracketArmBlankHost()

    @Test
    fun emptyArch_zeroBays_returnsEmptyCase() {
        val fallback = host.resolve(0, 3.0, 0.30)
        assertEquals(BlankCase.EMPTY_ARCH, fallback.case)
        assertTrue(fallback.recovered)
        assertEquals(BlankDefaults.DEFAULT_BAYS, fallback.bays)
    }

    @Test
    fun zeroDiameter_returnsZeroDiameterCase() {
        val fallback = host.resolve(3, 3.0, 0.0)
        assertEquals(BlankCase.ZERO_DIAMETER, fallback.case)
        assertEquals(BlankDefaults.DEFAULT_DIAMETER, fallback.columnDiameter, 1e-9)
    }

    @Test
    fun negativeHeight_returnsNegativeHeightCase() {
        val fallback = host.resolve(3, -2.0, 0.30)
        assertEquals(BlankCase.NEGATIVE_HEIGHT, fallback.case)
        assertEquals(BlankDefaults.DEFAULT_HEIGHT, fallback.eaveHeight, 1e-9)
    }

    @Test
    fun allNaN_returnsAllNanCase() {
        val fallback = host.resolve(3, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, fallback.case)
        assertEquals(BlankDefaults.DEFAULT_HEIGHT, fallback.eaveHeight, 1e-9)
        assertEquals(BlankDefaults.DEFAULT_DIAMETER, fallback.columnDiameter, 1e-9)
    }

    @Test
    fun oversize_input_isClampedToUpperBound() {
        val fallback = host.resolve(99, 99.0, 9.0)
        assertEquals(BlankCase.OVERSIZE, fallback.case)
        assertEquals(BlankDefaults.MAX_BAYS, fallback.bays)
        assertEquals(BlankDefaults.MAX_HEIGHT, fallback.eaveHeight, 1e-9)
        assertEquals(BlankDefaults.MAX_DIAMETER, fallback.columnDiameter, 1e-9)
    }

    @Test
    fun undersize_input_isClampedToLowerBound() {
        val fallback = host.resolve(3, 0.01, 0.01)
        assertEquals(BlankCase.UNDERSIZE, fallback.case)
        assertEquals(BlankDefaults.MIN_HEIGHT, fallback.eaveHeight, 1e-9)
        assertEquals(BlankDefaults.MIN_DIAMETER, fallback.columnDiameter, 1e-9)
    }

    @Test
    fun everyCase_returnsNonNull() {
        val inputs = listOf(
            host.resolve(0, 3.0, 0.30),
            host.resolve(3, 3.0, 0.0),
            host.resolve(3, -1.0, 0.30),
            host.resolve(3, Double.NaN, Double.NaN),
            host.resolve(99, 99.0, 9.0),
            host.resolve(3, 0.01, 0.01)
        )
        for (fallback in inputs) {
            assertTrue(fallback != null)
        }
    }

    @Test
    fun zeroDiameter_doesNotProduceZeroColumn() {
        val fallback = host.resolve(3, 3.0, 0.0)
        assertTrue(fallback.columnDiameter > 0.0)
    }

    @Test
    fun nanValue_isReplacedWithDefault() {
        val fallback = host.resolve(3, Double.NaN, 0.30)
        assertTrue(!fallback.eaveHeight.isNaN())
        assertEquals(BlankDefaults.DEFAULT_HEIGHT, fallback.eaveHeight, 1e-9)
    }

    @Test
    fun sameInput_twice_resultsEqual() {
        assertEquals(host.resolve(99, 99.0, 9.0), host.resolve(99, 99.0, 9.0))
    }

    @Test
    fun clampedValues_stayWithinBounds() {
        val fallback = host.resolve(99, 99.0, 9.0)
        assertTrue(fallback.bays in BlankDefaults.MIN_BAYS..BlankDefaults.MAX_BAYS)
        assertTrue(fallback.eaveHeight >= BlankDefaults.MIN_HEIGHT)
        assertTrue(fallback.columnDiameter >= BlankDefaults.MIN_DIAMETER)
    }

    @Test
    fun normalInput_passesThroughWithoutRecovery() {
        val fallback = host.resolve(3, 3.0, 0.30)
        assertEquals(BlankCase.NORMAL, fallback.case)
        assertTrue(!fallback.recovered)
        assertEquals(3, fallback.bays)
    }

    @Test
    fun singleNaN_isRecovered() {
        val fallback = host.resolve(5, 4.0, Double.NaN)
        assertTrue(fallback.recovered)
        assertTrue(!fallback.columnDiameter.isNaN())
    }

    @Test
    fun wildInput_doesNotThrow() {
        val fallback = host.resolve(Int.MIN_VALUE, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)
        assertTrue(fallback.case != null)
        // 檐高与柱径均非有限（±Inf），先命中“双非有限”回填分支：间数回填缺省，檐高/柱径回填缺省值。
        assertEquals(BlankCase.ALL_NAN, fallback.case)
        assertEquals(RecoveryAction.FILL_DEFAULT, fallback.action)
        assertEquals(BlankDefaults.DEFAULT_BAYS, fallback.bays)
        assertEquals(BlankDefaults.DEFAULT_HEIGHT, fallback.eaveHeight, 1e-9)
        assertEquals(BlankDefaults.DEFAULT_DIAMETER, fallback.columnDiameter, 1e-9)
        assertTrue(fallback.recovered)
        assertFalse(fallback.eaveHeight.isInfinite())
        assertFalse(fallback.columnDiameter.isInfinite())
    }

    @Test
    fun infiniteHeight_isReplacedWithDefault() {
        val fallback = host.resolve(3, Double.POSITIVE_INFINITY, 0.30)
        assertTrue(fallback.recovered)
        assertFalse(fallback.eaveHeight.isInfinite())
        assertEquals(BlankDefaults.DEFAULT_HEIGHT, fallback.eaveHeight, 1e-9)
    }

    @Test
    fun infiniteDiameter_isReplacedWithDefault() {
        val fallback = host.resolve(3, 3.0, Double.POSITIVE_INFINITY)
        assertTrue(fallback.recovered)
        assertFalse(fallback.columnDiameter.isInfinite())
        assertEquals(BlankDefaults.DEFAULT_DIAMETER, fallback.columnDiameter, 1e-9)
    }

    @Test
    fun stats_reportsRecoveryRate() {
        val results = listOf(
            host.resolve(0, 3.0, 0.30),
            host.resolve(3, 3.0, 0.30)
        )
        val summary = BracketArmBlankStats().summarize(results)
        assertEquals(2, summary.total)
        assertEquals(1, summary.recovered)
        assertEquals(0.5, summary.recoveryRate, 1e-9)
    }

    @Test
    fun stats_emptyList_returnsZeroRate() {
        val summary = BracketArmBlankStats().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.recoveryRate, 1e-9)
    }

    @Test
    fun checkBoundaryNormalReportsAllInRange() {
        val check = host.checkBoundary(3, 3.0, 0.30)
        assertFalse(check.baysOutOfRange)
        assertFalse(check.heightOutOfRange)
        assertFalse(check.diameterOutOfRange)
        assertFalse(check.anyOutOfRange)
    }

    @Test
    fun checkBoundaryFlagsOutOfRange() {
        val check = host.checkBoundary(0, 40.0, 3.0)
        assertTrue(check.baysOutOfRange)
        assertTrue(check.heightOutOfRange)
        assertTrue(check.diameterOutOfRange)
        assertTrue(check.anyOutOfRange)
    }

    @Test
    fun checkBoundaryDoesNotCountNaNAsOutOfRange() {
        val check = host.checkBoundary(3, Double.NaN, Double.NaN)
        assertFalse(check.heightOutOfRange)
        assertFalse(check.diameterOutOfRange)
    }

    @Test
    fun checkBoundaryFlagsInfiniteAsOutOfRange() {
        val check = host.checkBoundary(3, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        assertTrue(check.heightOutOfRange)
        assertTrue(check.diameterOutOfRange)
    }

    @Test
    fun resolveAllKeepsLengthAndMixesRecovery() {
        val inputs = listOf(
            BlankInput(0, 3.0, 0.30),
            BlankInput(3, 3.0, 0.30)
        )
        val results = host.resolveAll(inputs)
        assertEquals(2, results.size)
        assertEquals(1, results.count { it.recovered })
        assertEquals(1, results.count { !it.recovered })
    }

    @Test
    fun summaryBucketsCaseAndAction() {
        val results = listOf(
            host.resolve(0, 3.0, 0.30),
            host.resolve(3, 3.0, 0.30)
        )
        val summary = BracketArmBlankStats().summarize(results)
        assertEquals(1, summary.caseCounts[BlankCase.EMPTY_ARCH])
        assertEquals(1, summary.fillDefaultCount)
        assertEquals(0, summary.clampCount)
    }
}
