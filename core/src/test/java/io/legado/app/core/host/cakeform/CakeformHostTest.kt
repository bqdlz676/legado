package io.legado.app.core.host.cakeform

import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_DIAMETER
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_OK
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_PATTERN
import io.legado.app.core.host.cakeform.CakeformModel.Companion.CODE_THICKNESS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 饼形折算测试：覆盖正常几何、边界（0/负/NaN/超上限）、非法入参、幂等与空态。
 * 断言口径：几何值用 1e-6 容差比较；错误码按整数相等。
 */
class CakeformHostTest {

    private val host = CakeformHost()
    private val aggregator = CakeformStatsAggregator()

    @Test
    fun evaluate_valid_volumePositive() {
        val model = host.evaluate(100.0, 10.0, 20)
        assertEquals(CODE_OK, model.code)
        assertTrue(model.volume > 0.0)
    }

    @Test
    fun evaluate_valid_heatedAreaFormula() {
        val model = host.evaluate(100.0, 10.0, 20)
        val expected = model.topArea + model.topArea + model.sideArea
        assertEquals(expected, model.heatedArea, 1e-6)
    }

    @Test
    fun evaluate_valid_efficiencyInRange() {
        val model = host.evaluate(100.0, 10.0, 20)
        assertTrue(model.efficiency >= 0.0 && model.efficiency <= 1.0)
    }

    @Test
    fun diameterZero_rejects() {
        val model = host.evaluate(0.0, 10.0, 5)
        assertEquals(CODE_DIAMETER, model.code)
        assertTrue(model.volume == 0.0)
    }

    @Test
    fun diameterNegative_rejects() {
        val model = host.evaluate(-10.0, 10.0, 5)
        assertEquals(CODE_DIAMETER, model.code)
    }

    @Test
    fun diameterNaN_rejectsNoThrow() {
        val model = host.evaluate(Double.NaN, 10.0, 5)
        assertEquals(CODE_DIAMETER, model.code)
    }

    @Test
    fun diameterOversize_rejects() {
        val model = host.evaluate(600.0, 10.0, 5)
        assertEquals(CODE_DIAMETER, model.code)
    }

    @Test
    fun thicknessZero_rejects() {
        val model = host.evaluate(100.0, 0.0, 5)
        assertEquals(CODE_THICKNESS, model.code)
    }

    @Test
    fun thicknessNaN_rejects() {
        val model = host.evaluate(100.0, Double.NaN, 5)
        assertEquals(CODE_THICKNESS, model.code)
    }

    @Test
    fun patternNegative_rejects() {
        val model = host.evaluate(100.0, 10.0, -3)
        assertEquals(CODE_PATTERN, model.code)
    }

    @Test
    fun patternOversize_rejects() {
        val model = host.evaluate(100.0, 10.0, 5000)
        assertEquals(CODE_PATTERN, model.code)
    }

    @Test
    fun patternHuge_efficiencyClippedToOne() {
        val model = host.evaluate(100.0, 10.0, 1000)
        assertEquals(CODE_OK, model.code)
        assertTrue(model.efficiency <= 1.0)
    }

    @Test
    fun evaluate_idempotent() {
        val first = host.evaluate(80.0, 8.0, 12)
        val second = host.reevaluate(first)
        assertEquals(first.volume, second.volume, 1e-9)
        assertEquals(first.efficiency, second.efficiency, 1e-9)
    }

    @Test
    fun stats_emptyBatch_allZero() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.count)
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.avgVolume, 1e-9)
    }

    @Test
    fun stats_validBatch_averages() {
        val items = listOf(
            host.evaluate(100.0, 10.0, 20),
            host.evaluate(60.0, 6.0, 10)
        )
        val stats = aggregator.summarize(items)
        assertEquals(2, stats.validCount)
        assertTrue(stats.avgVolume > 0.0)
        assertTrue(stats.avgEfficiency >= 0.0)
    }

    @Test
    fun stats_rankByVolume_descending() {
        val items = listOf(
            host.evaluate(60.0, 6.0, 10),
            host.evaluate(100.0, 10.0, 20),
            host.evaluate(80.0, 8.0, 12)
        )
        val ranked = aggregator.rankByVolume(items)
        assertTrue(ranked.first().volume >= ranked.last().volume)
    }

    @Test
    fun stats_invalidExcludedFromValidCount() {
        val items = listOf(
            host.evaluate(100.0, 10.0, 20),
            host.evaluate(0.0, 10.0, 5),
            host.evaluate(100.0, 0.0, 5)
        )
        val stats = aggregator.summarize(items)
        assertEquals(3, stats.count)
        assertEquals(1, stats.validCount)
    }

    @Test
    fun host_dimensionCodes_collectsAllBad() {
        val codes = host.dimensionCodes(-1.0, 0.0, -2)
        assertTrue(codes.contains(CODE_DIAMETER))
        assertTrue(codes.contains(CODE_THICKNESS))
        assertTrue(codes.contains(CODE_PATTERN))
    }
}
