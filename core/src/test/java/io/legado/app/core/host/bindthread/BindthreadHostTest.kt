package io.legado.app.core.host.bindthread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁线耗线契约：每帖线长、总耗线、锁线道数、档位与空态，逐项断言数值。
 */
class BindthreadHostTest {

    private val host = BindthreadHost()

    @Test
    fun zeroDiameterFails() {
        val r = host.resolve(BindthreadInput(4, 16, 0))
        assertTrue(r is BindthreadResult.Failed)
        assertEquals(1, (r as BindthreadResult.Failed).code)
        assertEquals("bind.thread.illegal_diameter", r.reasonKey)
    }

    @Test
    fun negativeDiameterFails() {
        val r = host.resolve(BindthreadInput(4, 16, -5))
        assertTrue(r is BindthreadResult.Failed)
        assertEquals(1, (r as BindthreadResult.Failed).code)
    }

    @Test
    fun negativePagesFails() {
        val r = host.resolve(BindthreadInput(4, -1, 20))
        assertTrue(r is BindthreadResult.Failed)
        assertEquals(2, (r as BindthreadResult.Failed).code)
    }

    @Test
    fun negativeQuireFails() {
        val r = host.resolve(BindthreadInput(-2, 16, 20))
        assertTrue(r is BindthreadResult.Failed)
        assertEquals(3, (r as BindthreadResult.Failed).code)
    }

    @Test
    fun zeroQuireIsEmptyState() {
        val r = host.resolve(BindthreadInput(0, 16, 20))
        assertTrue(r is BindthreadResult.Empty)
        assertEquals("bind.thread.no_quire", (r as BindthreadResult.Empty).reasonKey)
    }

    @Test
    fun zeroPageIsEmptyState() {
        val r = host.resolve(BindthreadInput(4, 0, 20))
        assertTrue(r is BindthreadResult.Empty)
        assertEquals("bind.thread.no_page", (r as BindthreadResult.Empty).reasonKey)
    }

    @Test
    fun thinSignatureIsDegraded() {
        val r = host.resolve(BindthreadInput(4, 2, 20))
        assertTrue(r is BindthreadResult.Degraded)
        val d = r as BindthreadResult.Degraded
        assertEquals("bind.thread.thin_sig", d.reasonKey)
        assertEquals(40, d.perSigThread)
        assertEquals(320, d.totalThread)
        assertEquals(1, d.lockPasses)
    }

    @Test
    fun readyGeometryGivesConcreteNumbers() {
        val r = host.resolve(BindthreadInput(4, 16, 20)) as BindthreadResult.Ready
        assertEquals(8, r.foldLayers)
        assertEquals(320, r.perSigThread)
        assertEquals(1440, r.totalThread)
        assertEquals(100, r.capacityPerPass)
        assertEquals(1, r.lockPasses)
    }

    @Test
    fun capacityDropsAsThreadGetsRough() {
        assertEquals(100, host.capacityPerPass(20))
        assertEquals(50, host.capacityPerPass(40))
        assertEquals(25, host.capacityPerPass(80))
        assertEquals(1, host.capacityPerPass(2000))
        assertEquals(0, host.capacityPerPass(0))
    }

    @Test
    fun lockPassesCeilsPerCapacity() {
        assertEquals(1, host.lockPasses(4, 20))
        assertEquals(3, host.lockPasses(250, 20))
        assertEquals(0, host.lockPasses(0, 20))
        assertEquals(0, host.lockPasses(4, 0))
    }

    @Test
    fun oddPagesLoseLastFoldLayer() {
        assertEquals(280, host.perSignatureLength(15, 20))
        assertEquals(7, host.foldLayers(15))
        assertEquals(0, host.perSignatureLength(0, 20))
    }

    @Test
    fun totalThreadGuardsIllegalInput() {
        assertEquals(0, host.totalThreadLength(0, 16, 20))
        assertEquals(0, host.totalThreadLength(4, 0, 20))
        assertEquals(0, host.totalThreadLength(4, 16, 0))
        assertEquals(1440, host.totalThreadLength(4, 16, 20))
    }

    @Test
    fun gaugeClassifiesDiameter() {
        assertEquals(BindthreadGauge.FINE, host.gaugeOf(20))
        assertEquals(BindthreadGauge.REGULAR, host.gaugeOf(30))
        assertEquals(BindthreadGauge.ROUGH, host.gaugeOf(60))
        assertEquals(BindthreadGauge.NONE, host.gaugeOf(0))
    }

    @Test
    fun tailAllowanceIsEightDiameters() {
        assertEquals(160, host.tailAllowance(20))
        assertEquals(0, host.tailAllowance(0))
    }

    @Test
    fun statsCountReadyAndAccumulateThread() {
        val r = host.resolve(BindthreadInput(4, 16, 20))
        val s = BindthreadStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(1440, s.threadTotal)
        assertEquals(1, s.passTotal)
        assertEquals("Ready", BindthreadStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsCounters() {
        val a = BindthreadStats(readyCount = 1, threadTotal = 100, passTotal = 2)
        val b = BindthreadStats(degradedCount = 1, threadTotal = 40, passTotal = 1)
        val m = BindthreadStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(140, m.threadTotal)
        assertEquals(3, m.passTotal)
        assertFalse(m.readyCount == 0)
    }
}
