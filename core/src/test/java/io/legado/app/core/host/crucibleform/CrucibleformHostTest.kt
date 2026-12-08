package io.legado.app.core.host.crucibleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 熔铸配比纯 JVM 单测：逐条对照派单判据，断言给具体值或区间，改坏行为即变红。
 * 覆盖：正常配比、零值边界、极大值、NaN、非法负值、幂等、空态、统计累计。
 */
class CrucibleformHostTest {

    private fun host() = CrucibleformHost()

    private fun compute(volume: Double, airflow: Double, anvil: Double) =
        host().compute(FormInput(volumeLiters = volume, airflow = airflow, anvilArea = anvil))

    @Test
    fun `valid input computes mass temperature and deformation`() {
        val r = compute(10.0, 20.0, 6.0)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertEquals(64.512, r.copperMassKg, 1e-9)
        assertEquals(1092.0, r.peakTempC, 1e-9)
        assertEquals(0.0209, r.deformationPerBlow, 1e-9)
        assertEquals(0.72, r.fillRate, 1e-9)
    }

    @Test
    fun `zero volume yields zero mass but still valid`() {
        val r = compute(0.0, 20.0, 6.0)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertEquals(0.0, r.copperMassKg, 1e-9)
        assertTrue(r.peakTempC > 0.0)
        assertTrue(r.deformationPerBlow > 0.0)
    }

    @Test
    fun `zero airflow leaves temperature at melting point`() {
        val r = compute(10.0, 0.0, 6.0)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertEquals(1083.0, r.peakTempC, 1e-9)
    }

    @Test
    fun `zero anvil area yields zero deformation without divide by zero`() {
        val r = compute(10.0, 20.0, 0.0)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertEquals(0.0, r.deformationPerBlow, 1e-9)
        assertTrue(r.copperMassKg > 0.0)
    }

    @Test
    fun `huge airflow caps peak temperature`() {
        val r = compute(10.0, 10000.0, 6.0)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertEquals(FormConstants.DEFAULT.tempCapC, r.peakTempC, 1e-9)
    }

    @Test
    fun `huge volume scales mass linearly`() {
        val r = compute(1000.0, 20.0, 6.0)
        assertEquals(1000.0 * 0.72 * 8.96, r.copperMassKg, 1e-6)
        assertTrue(r.copperMassKg > 0.0)
    }

    @Test
    fun `tiny near zero inputs stay finite`() {
        val r = compute(1e-12, 1e-12, 1e-12)
        assertEquals(FormErrorCode.OK, r.errorCode)
        assertTrue(r.copperMassKg.isFinite())
        assertTrue(r.peakTempC.isFinite())
        assertTrue(r.deformationPerBlow.isFinite())
    }

    @Test
    fun `volume NaN returns volume nan code and zeroed result`() {
        val r = compute(Double.NaN, 20.0, 6.0)
        assertEquals(FormErrorCode.VOLUME_NAN, r.errorCode)
        assertEquals(0.0, r.copperMassKg, 1e-9)
        assertEquals(0.0, r.peakTempC, 1e-9)
        assertEquals(0.0, r.deformationPerBlow, 1e-9)
    }

    @Test
    fun `infinite volume airflow anvil return nan code and zeroed result`() {
        val infVolume = compute(Double.POSITIVE_INFINITY, 20.0, 6.0)
        assertEquals(FormErrorCode.VOLUME_NAN, infVolume.errorCode)
        assertEquals(0.0, infVolume.copperMassKg, 1e-9)
        val infAirflow = compute(10.0, Double.POSITIVE_INFINITY, 6.0)
        assertEquals(FormErrorCode.AIRFLOW_NAN, infAirflow.errorCode)
        assertEquals(0.0, infAirflow.peakTempC, 1e-9)
        val infAnvil = compute(10.0, 20.0, Double.POSITIVE_INFINITY)
        assertEquals(FormErrorCode.ANVIL_NAN, infAnvil.errorCode)
        assertEquals(0.0, infAnvil.deformationPerBlow, 1e-9)
    }

    @Test
    fun `negative volume returns volume negative code`() {
        val r = compute(-1.0, 20.0, 6.0)
        assertEquals(FormErrorCode.VOLUME_NEGATIVE, r.errorCode)
        assertEquals(0.0, r.copperMassKg, 1e-9)
    }

    @Test
    fun `airflow NaN returns airflow nan code`() {
        val r = compute(10.0, Double.NaN, 6.0)
        assertEquals(FormErrorCode.AIRFLOW_NAN, r.errorCode)
        assertEquals(0.0, r.peakTempC, 1e-9)
    }

    @Test
    fun `negative airflow returns airflow negative code`() {
        val r = compute(10.0, -5.0, 6.0)
        assertEquals(FormErrorCode.AIRFLOW_NEGATIVE, r.errorCode)
    }

    @Test
    fun `anvil NaN returns anvil nan code`() {
        val r = compute(10.0, 20.0, Double.NaN)
        assertEquals(FormErrorCode.ANVIL_NAN, r.errorCode)
        assertEquals(0.0, r.deformationPerBlow, 1e-9)
    }

    @Test
    fun `negative anvil returns anvil negative code`() {
        val r = compute(10.0, 20.0, -3.0)
        assertEquals(FormErrorCode.ANVIL_NEGATIVE, r.errorCode)
    }

    @Test
    fun `repeated compute with same input is idempotent`() {
        val h = host()
        val first = h.compute(FormInput(10.0, 20.0, 6.0))
        val second = h.compute(FormInput(10.0, 20.0, 6.0))
        assertEquals(first.copperMassKg, second.copperMassKg, 1e-12)
        assertEquals(first.peakTempC, second.peakTempC, 1e-12)
        assertEquals(first.deformationPerBlow, second.deformationPerBlow, 1e-12)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun `initial state is empty zero snapshot`() {
        val h = host()
        assertTrue(h.state.copperMassKg == 0.0)
        assertTrue(h.state.peakTempC == 0.0)
        assertTrue(h.state.deformationPerBlow == 0.0)
        assertEquals("尚未计算", h.state.message)
    }

    @Test
    fun `stats recorder tallies valid invalid and sums`() {
        val recorder = CrucibleformStatsRecorder()
        recorder.record(FormResult(64.512, 1092.0, 0.0209, 0.72, FormErrorCode.OK, "ok"))
        recorder.record(FormResult(0.0, 0.0, 0.0, 0.0, FormErrorCode.VOLUME_NEGATIVE, "bad"))
        val s = recorder.snapshot()
        assertEquals(2, s.rounds)
        assertEquals(1, s.validRounds)
        assertEquals(1, s.invalidRounds)
        assertEquals(64.512, s.massSumKg, 1e-9)
        assertEquals(1, s.errorBreakdown[FormErrorCode.VOLUME_NEGATIVE])
        assertFalse(s.validRatio == 0.0)
    }

    @Test
    fun `temperature band classifies warm range`() {
        val h = host()
        val warm = h.compute(FormInput(10.0, 300.0, 6.0))
        assertEquals(FormTempBand.WARM, h.tempBand(warm))
        val hot = h.compute(FormInput(10.0, 1000.0, 6.0))
        assertEquals(FormTempBand.HOT, h.tempBand(hot))
    }

    @Test
    fun `inverse volume and airflow round trip`() {
        val h = host()
        val volume = h.volumeForMass(64.512)
        assertEquals(10.0, volume, 1e-9)
        val airflow = h.airflowForTemp(1092.0)
        assertEquals(20.0, airflow, 1e-9)
        assertEquals(0.0, h.airflowForTemp(900.0), 1e-9)
        assertEquals(0.0, h.volumeForMass(-1.0), 1e-9)
    }

    @Test
    fun `workable gate requires valid positive deform and warm temp`() {
        val h = host()
        val cold = h.compute(FormInput(10.0, 0.0, 6.0))
        assertFalse(h.isWorkable(cold))
        val ready = h.compute(FormInput(10.0, 300.0, 6.0))
        assertTrue(h.isWorkable(ready))
        val bad = h.compute(FormInput(-1.0, 20.0, 6.0))
        assertFalse(h.isWorkable(bad))
    }

    @Test
    fun `stats counts zero deform valid rounds`() {
        val recorder = CrucibleformStatsRecorder()
        recorder.record(FormResult(0.0, 1092.0, 0.0, 0.72, FormErrorCode.OK, "ok"))
        val s = recorder.snapshot()
        assertEquals(1, s.zeroDeformRounds)
    }

    @Test
    fun `larger anvil area reduces deformation`() {
        val small = compute(10.0, 20.0, 6.0)
        val large = compute(10.0, 20.0, 12.0)
        assertTrue(large.deformationPerBlow < small.deformationPerBlow)
        assertEquals(small.deformationPerBlow / 2.0, large.deformationPerBlow, 1e-9)
    }
}
