package io.legado.app.core.host.windfanform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindfanformHostTest {

    private fun spec(diameter: Double, speed: Double, area: Double) =
        FanSpec(diameterM = diameter, speedRpm = speed, ductAreaM2 = area)

    @Test
    fun normalSpec_reportValid() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 240.0, 0.25))
        assertTrue(result.valid)
        assertEquals(FormError.OK, result.error)
    }

    @Test
    fun tipSpeed_matchesFormula() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 240.0, 0.25))
        val expected = Math.PI * 0.6 * 240.0 / 60.0
        assertEquals(expected, result.tipSpeed, 1e-9)
    }

    @Test
    fun airflow_equalsWindTimesArea() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 240.0, 0.25))
        assertEquals(result.windSpeed * 0.25, result.airflowM3s, 1e-9)
    }

    @Test
    fun liftCapacity_positiveForValid() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 240.0, 0.25))
        assertTrue(result.liftCapacityKgS > 0.0)
    }

    @Test
    fun zeroSpeed_rejectedAsSpeedOutOfRange() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 0.0, 0.25))
        assertFalse(result.valid)
        assertEquals(FormError.SPEED_OUT_OF_RANGE, result.error)
    }

    @Test
    fun zeroDiameter_rejected() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.0, 240.0, 0.25))
        assertEquals(FormError.DIAMETER_OUT_OF_RANGE, result.error)
    }

    @Test
    fun zeroArea_rejected() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 240.0, 0.0))
        assertEquals(FormError.AREA_OUT_OF_RANGE, result.error)
    }

    @Test
    fun negativeDiameter_rejected() {
        val host = WindfanformHost()
        val result = host.inspect(spec(-0.3, 240.0, 0.25))
        assertEquals(FormError.DIAMETER_OUT_OF_RANGE, result.error)
    }

    @Test
    fun nanDiameter_rejectedNonFinite() {
        val host = WindfanformHost()
        val result = host.inspect(spec(Double.NaN, 240.0, 0.25))
        assertEquals(FormError.NON_FINITE, result.error)
    }

    @Test
    fun infiniteSpeed_rejectedNonFinite() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, Double.POSITIVE_INFINITY, 0.25))
        assertEquals(FormError.NON_FINITE, result.error)
    }

    @Test
    fun hugeDiameter_rejectedOutOfRange() {
        val host = WindfanformHost()
        val result = host.inspect(spec(99.0, 240.0, 0.25))
        assertEquals(FormError.DIAMETER_OUT_OF_RANGE, result.error)
    }

    @Test
    fun tinyDiameter_belowMin_rejected() {
        val host = WindfanformHost()
        val result = host.inspect(spec(1e-6, 240.0, 0.25))
        assertEquals(FormError.DIAMETER_OUT_OF_RANGE, result.error)
    }

    @Test
    fun hugeSpeed_rejectedOutOfRange() {
        val host = WindfanformHost()
        val result = host.inspect(spec(0.6, 99999.0, 0.25))
        assertEquals(FormError.SPEED_OUT_OF_RANGE, result.error)
    }

    @Test
    fun resultNeverNull() {
        val host = WindfanformHost()
        val result = host.inspect(spec(Double.NaN, -1.0, 0.0))
        assertNotNull(result)
        assertNotNull(result.error)
    }

    @Test
    fun repeatedInspect_idempotent() {
        val host = WindfanformHost()
        val spec = spec(0.6, 240.0, 0.25)
        val first = host.inspect(spec)
        val second = host.inspect(spec)
        assertEquals(first.tipSpeed, second.tipSpeed, 1e-9)
        assertEquals(first.airflowM3s, second.airflowM3s, 1e-9)
        assertEquals(first.error, second.error)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = WindfanformHost()
        host.inspect(spec(0.6, 240.0, 0.25))
        host.dispatch(WindfanformAction.Reset)
        assertEquals(0, host.stats().inspectCount)
        assertFalse(host.report().valid)
    }

    @Test
    fun stats_recordsValidAndInvalidCounts() {
        val host = WindfanformHost()
        host.inspect(spec(0.6, 240.0, 0.25))
        host.inspect(spec(0.0, 240.0, 0.25))
        val stats = host.stats()
        assertEquals(2, stats.inspectCount)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.capacityTotal > 0.0)
    }

    // 主路径：直径 0.05、转速 1.0、截面 0.001 压下限等号，合法入算。
    @Test
    fun lowerBoundEqualSpecValid() {
        val host = WindfanformHost()
        val result = host.inspect(spec(
            WindfanformHost.DIAMETER_MIN,
            WindfanformHost.SPEED_MIN,
            WindfanformHost.AREA_MIN
        ))
        assertTrue(result.valid)
        assertEquals(FormError.OK, result.error)
    }

    // 边界：直径 5.0、转速 3000、截面 2.0 压上限等号，不判越界，合法入算。
    @Test
    fun upperBoundEqualSpecValid() {
        val host = WindfanformHost()
        val result = host.inspect(spec(
            WindfanformHost.DIAMETER_MAX,
            WindfanformHost.SPEED_MAX,
            WindfanformHost.AREA_MAX
        ))
        assertTrue(result.valid)
        assertEquals(FormError.OK, result.error)
    }
}
