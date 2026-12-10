package io.legado.app.core.host.lampshadeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灯罩几何宿主测试：覆盖正常几何、边界（0/1/极大/NaN）、非法入参、幂等与批量隔离。
 * 口径：断言只依赖 Host 公开返回的 Model 字段，不读内部累加器。
 */
class LampshadeFormHostTest {

    private val host = LampshadeFormHost()

    @Test
    fun validGeometryProducesValidModel() {
        val model = host.evaluate(120.0, 80.0, 40.0)
        assertTrue(model.isValid)
        assertEquals(0, model.errorCode)
    }

    @Test
    fun shieldingAngleWithinZeroNinety() {
        val model = host.evaluate(120.0, 80.0, 40.0)
        assertTrue(model.shieldingAngleDeg >= 0.0)
        assertTrue(model.shieldingAngleDeg <= 90.0)
    }

    @Test
    fun attenuationWithinZeroOne() {
        val model = host.evaluate(120.0, 80.0, 40.0)
        assertTrue(model.attenuationRate >= 0.0)
        assertTrue(model.attenuationRate <= 1.0)
    }

    @Test
    fun uniformityWithinZeroOne() {
        val model = host.evaluate(120.0, 80.0, 40.0)
        assertTrue(model.uniformity >= 0.0)
        assertTrue(model.uniformity <= 1.0)
    }

    @Test
    fun zeroHeightRejected() {
        val model = host.evaluate(0.0, 80.0, 40.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_ZERO_HEIGHT, model.errorCode)
    }

    @Test
    fun zeroDiameterRejected() {
        val model = host.evaluate(120.0, 0.0, 0.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_ZERO_DIAMETER, model.errorCode)
    }

    @Test
    fun negativeSizeRejected() {
        val model = host.evaluate(-1.0, 80.0, 40.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_NEGATIVE, model.errorCode)
    }

    @Test
    fun apertureOverDiameterRejected() {
        val model = host.evaluate(120.0, 40.0, 80.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_APERTURE_OVER, model.errorCode)
    }

    @Test
    fun nanInputRejected() {
        val model = host.evaluate(Double.NaN, 80.0, 40.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_NAN, model.errorCode)
    }

    @Test
    fun infiniteInputRejected() {
        val model = host.evaluate(120.0, Double.POSITIVE_INFINITY, 40.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_NAN, model.errorCode)
    }

    @Test
    fun hugeSizeRejected() {
        val model = host.evaluate(2.0e6, 80.0, 40.0)
        assertFalse(model.isValid)
        assertEquals(LampshadeFormModel.ERR_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun sameRimAndApertureGivesZeroAngle() {
        val model = host.evaluate(120.0, 80.0, 80.0)
        assertTrue(model.isValid)
        assertEquals(0.0, model.shieldingAngleDeg, 1.0e-9)
    }

    @Test
    fun evaluateIsIdempotent() {
        val first = host.evaluate(120.0, 80.0, 40.0)
        val second = host.evaluate(120.0, 80.0, 40.0)
        assertEquals(first.shieldingAngleDeg, second.shieldingAngleDeg, 1.0e-12)
        assertEquals(first.attenuationRate, second.attenuationRate, 1.0e-12)
        assertEquals(first.uniformity, second.uniformity, 1.0e-12)
    }

    @Test
    fun batchIsolatesSingleFailure() {
        val batch = host.evaluateAll(
            listOf(
                Triple(120.0, 80.0, 40.0),
                Triple(-1.0, 80.0, 40.0),
                Triple(90.0, 60.0, 30.0)
            )
        )
        assertEquals(3, batch.size)
        assertTrue(batch[0].isValid)
        assertFalse(batch[1].isValid)
        assertTrue(batch[2].isValid)
    }

    @Test
    fun invalidModelCarriesNaNOutputs() {
        val model = host.evaluate(0.0, 0.0, 0.0)
        assertFalse(model.isValid)
        assertTrue(model.shieldingAngleDeg.isNaN())
        assertTrue(model.attenuationRate.isNaN())
        assertTrue(model.uniformity.isNaN())
    }

    @Test
    fun firstErrorCodeMatchesHost() {
        val code = host.firstErrorCode(120.0, 40.0, 80.0)
        assertEquals(LampshadeFormModel.ERR_APERTURE_OVER, code)
    }

    @Test
    fun compareByUniformityOrdersHigherFirst() {
        val a = host.evaluate(120.0, 80.0, 20.0)
        val b = host.evaluate(120.0, 80.0, 60.0)
        assertTrue(host.compareByUniformity(a, b) <= 0)
    }

    @Test
    fun statsSeparatesValidAndInvalidCounts() {
        val stats = LampshadeFormStats()
        host.evaluateAll(
            listOf(
                Triple(120.0, 80.0, 40.0),
                Triple(-1.0, 80.0, 40.0),
                Triple(90.0, 60.0, 30.0)
            )
        ).forEach { stats.record(it) }
        assertEquals(2, stats.validCount())
        assertEquals(1, stats.invalidCount())
    }

    @Test
    fun statsTalliesSpecificErrorCode() {
        val stats = LampshadeFormStats()
        stats.record(host.evaluate(-1.0, 80.0, 40.0))
        assertEquals(1, stats.errorCount(LampshadeFormModel.ERR_NEGATIVE))
    }

    @Test
    fun emptyAggregateSnapshotIsZero() {
        val snap = LampshadeFormStats.Snapshot.Empty
        assertEquals(0, snap.total)
        assertEquals(0.0, snap.successRate, 1.0e-9)
    }

    @Test
    fun slantDecayFiniteForValidModel() {
        val model = host.evaluate(120.0, 80.0, 40.0)
        assertTrue(host.slantDecay(model).isFinite())
    }

    @Test
    fun rangePrecheckAcceptsValidRejectsHuge() {
        assertTrue(host.isWithinRange(120.0, 80.0, 40.0))
        assertFalse(host.isWithinRange(2.0e6, 80.0, 40.0))
    }

    @Test
    fun averageUniformityFallsInvalidToZero() {
        val valid = host.evaluate(120.0, 80.0, 40.0)
        val invalid = host.evaluate(-1.0, 80.0, 40.0)
        assertEquals(valid.uniformity / 2.0, host.averageUniformity(valid, invalid), 1.0e-9)
    }
}
