package io.legado.app.core.host.hammerheadblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 病态兜底纯 JVM 单测：六类边界逐条断言净化值、派生量、回退级别与有限性，改坏即变红。
 * 覆盖：空坩埚、零风量、负砧面、全 NaN、极巨、极微，外加非法入参、幂等、空态、统计累计。
 */
class HammerheadblankHostTest {

    private fun host() = HammerheadblankHost()

    private fun resolve(scenario: BlankScenario) = host().resolve(host().caseFor(scenario))

    @Test
    fun `empty crucible yields zero mass`() {
        val r = resolve(BlankScenario.EMPTY_CRUCIBLE)
        assertEquals(BlankScenario.EMPTY_CRUCIBLE, r.scenario)
        assertEquals(0.0, r.copperMassKg, 1e-9)
        assertEquals(0.0, r.sanitizedVolume, 1e-9)
        assertTrue(r.deformationPerBlow > 0.0)
    }

    @Test
    fun `zero airflow leaves temperature at melting point`() {
        val r = resolve(BlankScenario.ZERO_AIRFLOW)
        assertEquals(1083.0, r.peakTempC, 1e-9)
        assertEquals(0.0, r.sanitizedAirflow, 1e-9)
        assertTrue(r.copperMassKg > 0.0)
    }

    @Test
    fun `negative anvil sanitized to zero with zero deformation`() {
        val r = resolve(BlankScenario.NEGATIVE_ANVIL)
        assertEquals(BlankErrorCode.ANVIL_NEGATIVE, r.errorCode)
        assertEquals(0.0, r.sanitizedAnvil, 1e-9)
        assertEquals(0.0, r.deformationPerBlow, 1e-9)
        assertEquals(1, r.fallbackLevel)
    }

    @Test
    fun `all nan sanitized to zero at full fallback level`() {
        val r = resolve(BlankScenario.ALL_NAN)
        assertEquals(2, r.fallbackLevel)
        assertEquals(0.0, r.sanitizedVolume, 1e-9)
        assertEquals(0.0, r.sanitizedAirflow, 1e-9)
        assertEquals(0.0, r.sanitizedAnvil, 1e-9)
        assertEquals(0.0, r.copperMassKg, 1e-9)
    }

    @Test
    fun `huge inputs are capped and stay finite`() {
        val r = resolve(BlankScenario.HUGE)
        assertEquals(BlankErrorCode.CLAMPED_HUGE, r.errorCode)
        assertEquals(1.0e9, r.sanitizedVolume, 1e-3)
        assertEquals(1.0e9, r.sanitizedAnvil, 1e-3)
        assertTrue(r.copperMassKg.isFinite())
        assertTrue(r.peakTempC.isFinite())
        assertTrue(r.deformationPerBlow.isFinite())
    }

    @Test
    fun `tiny inputs are floored and stay finite`() {
        val r = resolve(BlankScenario.TINY)
        assertEquals(BlankErrorCode.FLOORED_TINY, r.errorCode)
        assertEquals(1.0e-9, r.sanitizedVolume, 1e-12)
        assertTrue(r.copperMassKg.isFinite())
        assertTrue(r.peakTempC.isFinite())
    }

    @Test
    fun `resolve never returns null outcome`() {
        for (scenario in BlankScenario.values()) {
            val r = host().resolve(host().caseFor(scenario))
            assertTrue(r !== null)
            assertEquals(scenario, r.scenario)
        }
    }

    @Test
    fun `repeated resolve with same case is idempotent`() {
        val h = host()
        val case = h.caseFor(BlankScenario.ALL_NAN)
        val first = h.resolve(case)
        val second = h.resolve(case)
        assertEquals(first.copperMassKg, second.copperMassKg, 1e-12)
        assertEquals(first.peakTempC, second.peakTempC, 1e-12)
        assertEquals(first.deformationPerBlow, second.deformationPerBlow, 1e-12)
        assertEquals(first.fallbackLevel, second.fallbackLevel)
    }

    @Test
    fun `all six scenarios produce deterministic outcome`() {
        for (scenario in BlankScenario.values()) {
            val r = resolve(scenario)
            assertTrue(r.message.isNotEmpty())
            assertTrue(r.sanitizedVolume >= 0.0)
            assertTrue(r.sanitizedAirflow >= 0.0)
            assertTrue(r.sanitizedAnvil >= 0.0)
        }
    }

    @Test
    fun `negative volume is sanitized to zero`() {
        val h = host()
        val r = h.resolve(BlankCase(BlankScenario.NEGATIVE_ANVIL, -2.0, 20.0, 6.0))
        assertEquals(BlankErrorCode.VOLUME_NEGATIVE, r.errorCode)
        assertEquals(0.0, r.sanitizedVolume, 1e-9)
        assertEquals(0.0, r.copperMassKg, 1e-9)
    }

    @Test
    fun `negative airflow is sanitized to zero`() {
        val h = host()
        val r = h.resolve(BlankCase(BlankScenario.ZERO_AIRFLOW, 10.0, -4.0, 6.0))
        assertEquals(BlankErrorCode.AIRFLOW_NEGATIVE, r.errorCode)
        assertEquals(0.0, r.sanitizedAirflow, 1e-9)
    }

    @Test
    fun `huge cap equals configured maximum`() {
        val r = resolve(BlankScenario.HUGE)
        assertEquals(BlankConstants.DEFAULT.hugeCap, r.sanitizedAirflow, 1e-3)
    }

    @Test
    fun `tiny floor equals configured minimum`() {
        val r = resolve(BlankScenario.TINY)
        assertEquals(BlankConstants.DEFAULT.tinyFloor, r.sanitizedAirflow, 1e-12)
    }

    @Test
    fun `fallback level is zero for legal empty crucible`() {
        val r = resolve(BlankScenario.EMPTY_CRUCIBLE)
        assertEquals(0, r.fallbackLevel)
        assertEquals(BlankErrorCode.OK, r.errorCode)
    }

    @Test
    fun `stats recorder tallies scenarios finite and fallback`() {
        val recorder = HammerheadblankStatsRecorder()
        for (scenario in BlankScenario.values()) {
            recorder.record(host().resolve(host().caseFor(scenario)))
        }
        val s = recorder.snapshot()
        assertEquals(6, s.rounds)
        assertEquals(6, s.finiteOutcomes)
        assertEquals(4, s.fallbackRounds)
        assertEquals(1, s.fullFallbackRounds)
        assertEquals(1, s.countOf(BlankScenario.ALL_NAN))
        assertTrue(s.fallbackRatio > 0.0)
    }

    @Test
    fun `factory case matches scenario tag`() {
        val h = host()
        assertEquals(BlankScenario.HUGE, h.caseFor(BlankScenario.HUGE).scenario)
        assertEquals(BlankScenario.TINY, h.caseFor(BlankScenario.TINY).scenario)
    }

    @Test
    fun `all scenarios list covers six cases`() {
        val h = host()
        assertEquals(6, h.allScenarios().size)
        assertTrue(h.allScenarios().contains(BlankScenario.ALL_NAN))
    }

    @Test
    fun `finite check agrees with outcome fields`() {
        val h = host()
        val r = h.resolve(h.caseFor(BlankScenario.HUGE))
        assertTrue(h.isFinite(r))
    }

    @Test
    fun `fallback label maps level to chinese text`() {
        val h = host()
        val full = h.resolve(h.caseFor(BlankScenario.ALL_NAN))
        assertEquals("全参兜底", h.fallbackLabel(full))
        val normal = h.resolve(h.caseFor(BlankScenario.EMPTY_CRUCIBLE))
        assertEquals("正常", h.fallbackLabel(normal))
    }

    @Test
    fun `stats most frequent scenario tracks repeated case`() {
        val recorder = HammerheadblankStatsRecorder()
        repeat(3) { recorder.record(host().resolve(host().caseFor(BlankScenario.TINY))) }
        recorder.record(host().resolve(host().caseFor(BlankScenario.HUGE)))
        val s = recorder.snapshot()
        assertEquals(BlankScenario.TINY, s.mostFrequent)
    }

    @Test
    fun `initial state is zero placeholder`() {
        val h = host()
        assertEquals(0.0, h.state.copperMassKg, 1e-9)
        assertEquals("尚未兜底", h.state.message)
    }

    // 对账 · 熔铜量 = 净化容积 × 装填率 × 铜密度。
    @Test
    fun `copper mass recomputed from volume and constants`() {
        val r = resolve(BlankScenario.ZERO_AIRFLOW)
        assertEquals(64.512, r.copperMassKg, 1e-6)
    }

    // 边界 · 超大风量的炉温被封顶到温度上限。
    @Test
    fun `peak temp capped at temperature ceiling`() {
        val h = host()
        val r = h.resolve(BlankCase(BlankScenario.ZERO_AIRFLOW, 10.0, 1.0e15, 6.0))
        assertEquals(BlankConstants.DEFAULT.tempCapC, r.peakTempC, 1e-9)
    }
}
