package io.legado.app.core.host.plainwareblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * blank 包测试：六种边界输入各落确定分支、无 null、无异常、幂等与空态统计。
 */
class PlainWareBlankHostTest {

    private val host = PlainWareBlankHost()

    @Test
    fun noArg_emptyForm_returnsEmptyCase() {
        val model = host.resolve()
        assertEquals(CASE_EMPTY, model.caseTag)
    }

    @Test
    fun zeroMouth_returnsZeroMouthCase() {
        val model = host.resolve(100.0, 0.0, 2)
        assertEquals(CASE_ZERO_MOUTH, model.caseTag)
    }

    @Test
    fun negativeEars_returnsNegEarsCase() {
        val model = host.resolve(100.0, 80.0, -3)
        assertEquals(CASE_NEG_EARS, model.caseTag)
    }

    @Test
    fun allNaN_returnsAllNanCase() {
        val model = host.resolve(Double.NaN, Double.NaN, 2)
        assertEquals(CASE_ALL_NAN, model.caseTag)
    }

    @Test
    fun hugeHeight_returnsHugeCase() {
        val model = host.resolve(BLANK_MAX_HEIGHT_MM + 1.0, 80.0, 2)
        assertEquals(CASE_HUGE, model.caseTag)
    }

    @Test
    fun tinyHeight_returnsTinyCase() {
        val model = host.resolve(BLANK_MIN_HEIGHT_MM / 2.0, 80.0, 2)
        assertEquals(CASE_TINY, model.caseTag)
    }

    @Test
    fun fallbackFields_areFiniteAndDeterministic() {
        val model = host.resolve(Double.NaN, Double.NaN, 2)
        assertTrue(model.volumeMm3.isFinite())
        assertTrue(model.centerGravityMm.isFinite())
        assertTrue(model.loadMarginKg.isFinite())
    }

    @Test
    fun validInput_returnsValidCase() {
        val model = host.resolve(180.0, 150.0, 2)
        assertEquals(CASE_VALID, model.caseTag)
        assertTrue(model.isValid)
    }

    @Test
    fun idempotent_repeatedResolveEqual() {
        val first = host.resolve(180.0, 150.0, 2)
        val second = host.resolve(180.0, 150.0, 2)
        assertEquals(first, second)
    }

    @Test
    fun stats_emptyList_isEmptyStats() {
        val stats = summarizeBlank(emptyList())
        assertEquals(0, stats.total)
        assertTrue(stats.caseCounts.isEmpty())
    }

    @Test
    fun stats_countsEachFallbackCase() {
        val models = host.resolveAll(
            listOf(
                Triple(180.0, 150.0, 2),
                Triple(100.0, 0.0, 2),
                Triple(100.0, 80.0, -1),
                Triple(Double.NaN, Double.NaN, 2),
                Triple(BLANK_MAX_HEIGHT_MM + 5.0, 80.0, 2),
                Triple(BLANK_MIN_HEIGHT_MM / 2.0, 80.0, 2),
            ),
        )
        val stats = summarizeBlank(models)
        assertEquals(6, stats.total)
        assertEquals(1, stats.validCount)
        assertEquals(5, stats.fallbackCount)
        assertEquals(1, stats.caseCounts[CASE_ZERO_MOUTH])
    }

    @Test
    fun negativeMouth_fallsIntoZeroMouthCase() {
        val model = host.resolve(100.0, -20.0, 2)
        assertEquals(CASE_ZERO_MOUTH, model.caseTag)
    }

    @Test
    fun infiniteHeight_fallsIntoAllNanCase() {
        val model = host.resolve(Double.POSITIVE_INFINITY, 80.0, 2)
        assertEquals(CASE_ALL_NAN, model.caseTag)
    }

    @Test
    fun validRate_emptyListIsZero() {
        assertEquals(0.0, validRate(emptyList()), 1e-9)
    }

    @Test
    fun validRate_mixedListComputesCorrectly() {
        val models = host.resolveAll(
            listOf(
                Triple(180.0, 150.0, 2),
                Triple(100.0, 0.0, 2),
            ),
        )
        assertEquals(0.5, validRate(models), 1e-9)
    }

    @Test
    fun byCase_filtersRequestedTag() {
        val models = host.resolveAll(
            listOf(
                Triple(100.0, 0.0, 2),
                Triple(180.0, 150.0, 2),
            ),
        )
        assertEquals(1, byCase(models, CASE_ZERO_MOUTH).size)
        assertTrue(byCase(models, CASE_HUGE).isEmpty())
    }
}
