package io.legado.app.core.host.reflectblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态防护 Host 测试。
 * 覆盖：六种坏输入各返回确定对象、钳制区间、有限性、幂等、类别区分、空态统计。
 */
class BlankGuardHostTest {

    private val host = BlankGuardHost()

    @Test
    fun emptySize_returnsDeterminate() {
        val model = host.guard(0.0, 1000.0, 8.0)
        assertEquals(BlankKind.EMPTY_SIZE, model.kind)
        assertTrue(model.recovered)
    }

    @Test
    fun zeroCurvature_returnsDeterminate() {
        val model = host.guard(200.0, 0.0, 8.0)
        assertEquals(BlankKind.ZERO_CURVATURE, model.kind)
    }

    @Test
    fun negativeThickness_returnsDeterminate() {
        val model = host.guard(200.0, 1000.0, -2.0)
        assertEquals(BlankKind.NEGATIVE_THICKNESS, model.kind)
    }

    @Test
    fun allNaN_returnsDeterminate() {
        val model = host.guard(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, model.kind)
    }

    @Test
    fun extremeLarge_clampedToMax() {
        val model = host.guard(6000.0, 1000.0, 8.0)
        assertEquals(BlankKind.EXTREME_LARGE, model.kind)
        assertEquals(BlankGuardBounds.MAX_DIAMETER, model.safeDiameter, 1e-9)
    }

    @Test
    fun extremeSmall_clampedToMin() {
        val model = host.guard(0.01, 1000.0, 8.0)
        assertEquals(BlankKind.EXTREME_SMALL, model.kind)
        assertEquals(BlankGuardBounds.MIN_DIAMETER, model.safeDiameter, 1e-9)
    }

    @Test
    fun normalInput_statusOk() {
        val model = host.guard(200.0, 1000.0, 8.0)
        assertEquals(BlankKind.OK, model.kind)
        assertTrue(!model.recovered)
    }

    @Test
    fun fallbackValues_notNaN() {
        val model = host.guard(Double.NaN, Double.NaN, Double.NaN)
        assertTrue(!model.safeDiameter.isNaN())
        assertTrue(!model.safeRadius.isNaN())
        assertTrue(!model.safeThickness.isNaN())
    }

    @Test
    fun result_notNull() {
        val model = host.guard(0.0, 0.0, -1.0)
        assertNotNull(model)
        assertNotNull(model.note)
    }

    @Test
    fun guard_isIdempotent() {
        val first = host.guard(6000.0, 0.0, -3.0)
        val second = host.guard(6000.0, 0.0, -3.0)
        assertEquals(first, second)
    }

    @Test
    fun sixKinds_haveDistinctCodes() {
        val codes = BlankKind.values().map { it.code }
        assertEquals(codes.size, codes.distinct().size)
    }

    @Test
    fun clampedValues_withinBounds() {
        val model = host.guard(99999.0, 0.001, -5.0)
        assertTrue(model.safeDiameter >= BlankGuardBounds.MIN_DIAMETER)
        assertTrue(model.safeDiameter <= BlankGuardBounds.MAX_DIAMETER)
        assertTrue(model.safeRadius >= BlankGuardBounds.MIN_RADIUS)
        assertTrue(model.safeRadius <= BlankGuardBounds.MAX_RADIUS)
        assertTrue(model.safeThickness >= BlankGuardBounds.MIN_THICKNESS)
        assertTrue(model.safeThickness <= BlankGuardBounds.MAX_THICKNESS)
    }

    @Test
    fun negativeThickness_recoveredPositive() {
        val model = host.guard(200.0, 1000.0, -2.0)
        assertTrue(model.safeThickness > 0.0)
    }

    @Test
    fun extremeLarge_safeValuesFinite() {
        val model = host.guard(Double.POSITIVE_INFINITY, 1000.0, 8.0)
        assertTrue(model.safeAllFinite())
    }

    @Test
    fun stats_talliesKind() {
        val models = host.guardAll(
            listOf(
                Triple(0.0, 1000.0, 8.0),
                Triple(200.0, 0.0, 8.0),
                Triple(200.0, 1000.0, 8.0)
            )
        )
        val stats = BlankGuardStatsAggregator().summarize(models)
        assertEquals(3, stats.total)
        assertEquals(1, stats.okCount)
        assertEquals(2, stats.recoveredCount)
    }

    @Test
    fun emptyBatch_returnsZeroStats() {
        val stats = BlankGuardStatsAggregator().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.recoveryRate, 1e-9)
    }
}
