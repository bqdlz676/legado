package io.legado.app.core.host.pillweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillweightHostTest {

    private fun item(name: String, taste: Int, dose: Double): PillItem =
        PillItem(name, taste, dose)

    private fun baseSpec(scheme: WeightScheme, topK: Int): PillweightSpec = PillweightSpec(
        items = listOf(
            item("甲", 3, 3.0),
            item("乙", 1, 1.0),
            item("丙", 2, 2.0),
        ),
        scheme = scheme,
        topK = topK,
    )

    @Test
    fun composeNormal_okAndCount() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 3))
        assertEquals(PillweightError.OK, result.error)
        assertEquals(3, result.state.itemCount)
    }

    @Test
    fun topK_truncatesCorrectly() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 2))
        assertEquals(2, result.state.ranking.size)
        assertEquals(1, result.state.ranking.first().rank)
    }

    @Test
    fun scoreDecomposition_presentAndBounded() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 3))
        for (entry in result.state.ranking) {
            assertTrue(entry.tasteScore in 0.0..1.0)
            assertTrue(entry.doseScore in 0.0..1.0)
            assertTrue(entry.totalScore in 0.0..1.0)
        }
    }

    @Test
    fun tasteDominant_prefersTaste() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("高味", 3, 1.0), item("高量", 1, 3.0)),
            scheme = WeightScheme.TASTE_DOMINANT,
            topK = 2,
        )
        val ranking = host.compose(spec).state.ranking
        assertEquals("高味", ranking.first().name)
    }

    @Test
    fun doseDominant_prefersDose() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("高味", 3, 1.0), item("高量", 1, 3.0)),
            scheme = WeightScheme.DOSE_DOMINANT,
            topK = 2,
        )
        val ranking = host.compose(spec).state.ranking
        assertEquals("高量", ranking.first().name)
    }

    @Test
    fun balanced_halfHalfWeights() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 3))
        val top = result.state.ranking.first()
        val expected = 0.5 * top.tasteScore + 0.5 * top.doseScore
        assertEquals(expected, top.totalScore, 1e-9)
    }

    @Test
    fun emptySequence_error() {
        val host = PillweightHost()
        val spec = PillweightSpec(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(PillweightError.EMPTY_SEQUENCE, host.compose(spec).error)
    }

    @Test
    fun negativeTaste_error() {
        val host = PillweightHost()
        val spec = PillweightSpec(listOf(item("甲", -1, 2.0)), WeightScheme.BALANCED, 2)
        assertEquals(PillweightError.NEGATIVE_TASTE, host.compose(spec).error)
    }

    @Test
    fun negativeDose_error() {
        val host = PillweightHost()
        val spec = PillweightSpec(listOf(item("甲", 2, -1.0)), WeightScheme.BALANCED, 2)
        assertEquals(PillweightError.NEGATIVE_DOSE, host.compose(spec).error)
    }

    @Test
    fun zeroTotalDose_error() {
        val host = PillweightHost()
        val spec = PillweightSpec(listOf(item("甲", 2, 0.0)), WeightScheme.BALANCED, 2)
        assertEquals(PillweightError.ZERO_TOTAL_DOSE, host.compose(spec).error)
    }

    @Test
    fun nanDose_nonFinite() {
        val host = PillweightHost()
        val spec = PillweightSpec(listOf(item("甲", 2, Double.NaN)), WeightScheme.BALANCED, 2)
        assertEquals(PillweightError.NON_FINITE_VALUE, host.compose(spec).error)
    }

    @Test
    fun topKZero_invalid() {
        val host = PillweightHost()
        val spec = PillweightSpec(listOf(item("甲", 2, 2.0)), WeightScheme.BALANCED, 0)
        assertEquals(PillweightError.INVALID_TOP_K, host.compose(spec).error)
    }

    @Test
    fun equalTaste_noDivideZero() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("甲", 2, 1.0), item("乙", 2, 3.0)),
            scheme = WeightScheme.BALANCED,
            topK = 2,
        )
        val result = host.compose(spec)
        assertEquals(PillweightError.OK, result.error)
        for (entry in result.state.ranking) {
            assertEquals(1.0, entry.tasteScore, 1e-9)
        }
    }

    @Test
    fun tieBreak_nameAscending() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("乙", 2, 2.0), item("甲", 2, 2.0)),
            scheme = WeightScheme.BALANCED,
            topK = 2,
        )
        val ranking = host.compose(spec).state.ranking
        assertEquals("甲", ranking.first().name)
    }

    @Test
    fun repeatedCompose_idempotent() {
        val host = PillweightHost()
        val spec = baseSpec(WeightScheme.BALANCED, 3)
        val first = host.compose(spec).state
        val second = host.compose(spec).state
        assertEquals(first.itemCount, second.itemCount)
        assertEquals(first.ranking.first().name, second.ranking.first().name)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = PillweightHost()
        host.compose(baseSpec(WeightScheme.BALANCED, 3))
        host.dispatch(PillweightAction.Reset)
        assertEquals(0, host.state().itemCount)
        assertFalse(host.stats().valid)
    }

    @Test
    fun hugeDose_finiteHandled() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("甲", 1, 1e12), item("乙", 1, 1.0)),
            scheme = WeightScheme.DOSE_DOMINANT,
            topK = 2,
        )
        assertEquals(PillweightError.OK, host.compose(spec).error)
    }

    @Test
    fun tinyDose_handled() {
        val host = PillweightHost()
        val spec = PillweightSpec(
            items = listOf(item("甲", 1, 1e-12), item("乙", 1, 2.0)),
            scheme = WeightScheme.DOSE_DOMINANT,
            topK = 2,
        )
        assertEquals(PillweightError.OK, host.compose(spec).error)
    }

    @Test
    fun topKLargerThanSize_noError() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 10))
        assertEquals(PillweightError.OK, result.error)
        assertEquals(3, result.state.ranking.size)
    }

    @Test
    fun `reports and invalid count`() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 3))
        assertEquals(3, result.state.reports.size)
        assertEquals(0, result.state.invalidCount)
        assertTrue(result.state.reports.all { it.valid })

        val bad = PillweightSpec(listOf(item("甲", -1, 2.0)), WeightScheme.BALANCED, 2)
        val badResult = host.compose(bad)
        assertEquals(PillweightError.NEGATIVE_TASTE, badResult.state.error)
    }

    @Test
    fun `shares means and coefficient`() {
        val host = PillweightHost()
        val result = host.compose(baseSpec(WeightScheme.BALANCED, 3))
        val state = result.state
        assertEquals(6.0, state.totalDose, 1e-9)
        assertEquals(6, state.tasteTotal)
        assertEquals(1.0 / 3.0, state.meanDoseShare, 1e-9)
        assertEquals(0.5, state.coefficient.tasteWeight, 1e-9)
        assertEquals(0.5, state.coefficient.doseWeight, 1e-9)

        val top = state.ranking.first()
        assertTrue(top.tasteShare in 0.0..1.0)
        assertTrue(top.doseShare in 0.0..1.0)
    }
}
