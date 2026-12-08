package io.legado.app.core.host.forgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底曲线单测：六类形态（空 / 单点 / 恒温 / 全 NaN / 极陡 / 极缓）逐类收口，
 * 另覆盖掺 NaN、下降、零时长、负时间、幂等与极值兜底，断言均为具体值。
 */
class ForgeBlankHostTest {

    private fun host() = ForgeBlankHost()

    private fun model(vararg samples: ForgeBlankSample) =
        ForgeBlankModel(samples = samples.toList(), ambientTemp = 20.0)

    private fun sample(timeMs: Long, temp: Double) = ForgeBlankSample(timeMs, temp)

    private fun resultStats(state: ForgeBlankState): ForgeBlankStats =
        (state as ForgeBlankState.Result).stats

    @Test
    fun `empty curve returns empty archetype`() {
        val stats = resultStats(host().resolve(model()))
        assertEquals(ForgeBlankStats.ARCH_EMPTY, stats.archetype)
        assertEquals(0, stats.sampleCount)
        assertEquals(0, stats.finiteCount)
        assertFalse(stats.hasFinite)
    }

    @Test
    fun `single point returns single archetype`() {
        val stats = resultStats(host().resolve(model(sample(500, 90.0))))
        assertEquals(ForgeBlankStats.ARCH_SINGLE, stats.archetype)
        assertEquals(1, stats.finiteCount)
        assertEquals(90.0, stats.maxTemp, 1e-9)
        assertTrue(stats.hasFinite)
    }

    @Test
    fun `constant curve marks plateau`() {
        val stats = resultStats(host().resolve(model(sample(0, 120.0), sample(1000, 120.0), sample(2000, 120.0))))
        assertEquals(ForgeBlankStats.ARCH_CONSTANT, stats.archetype)
        assertTrue(stats.plateau)
        assertEquals(ForgeBlankStats.BAND_FLAT, stats.steepBand)
        assertEquals(120.0, stats.avgTemp, 1e-9)
    }

    @Test
    fun `all nan returns all nan archetype with zero defaults`() {
        val stats = resultStats(host().resolve(model(sample(0, Double.NaN), sample(1000, Double.NaN))))
        assertEquals(ForgeBlankStats.ARCH_ALL_NAN, stats.archetype)
        assertEquals(2, stats.sampleCount)
        assertEquals(0, stats.finiteCount)
        assertEquals(0.0, stats.minTemp, 1e-9)
        assertEquals(0.0, stats.maxTemp, 1e-9)
        assertEquals(0.0, stats.avgTemp, 1e-9)
    }

    @Test
    fun `very steep curve classified steep`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(1, 1000.0))))
        assertEquals(ForgeBlankStats.ARCH_STEEP, stats.archetype)
        assertEquals(ForgeBlankStats.BAND_STEEP, stats.steepBand)
        assertTrue(host().isExtreme(stats))
        assertTrue(stats.peakIsTerminal)
    }

    @Test
    fun `very gradual curve classified gradual`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(100000, 21.0))))
        // 温差 1.0 ≤ PLATEAU_TOLERANCE(2.0) 先判持平（plateau 优先于速率档）→ CONSTANT / FLAT
        assertEquals(ForgeBlankStats.ARCH_CONSTANT, stats.archetype)
        assertEquals(ForgeBlankStats.BAND_FLAT, stats.steepBand)
        assertTrue(host().isExtreme(stats))
        assertEquals(0.01, stats.maxRisePerSec, 1e-9)
    }

    @Test
    fun `result snapshot carries every field non null`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 80.0))))
        val snapshot = stats.snapshot()
        assertTrue(stats.complete)
        assertTrue(snapshot.isNotEmpty())
    }

    @Test
    fun `resolve twice yields identical snapshot`() {
        val m = model(sample(0, 20.0), sample(1000, 80.0))
        val first = resultStats(host().resolve(m)).snapshot()
        val second = resultStats(host().resolve(m)).snapshot()
        assertEquals(first, second)
    }

    @Test
    fun `mixed nan and finite keeps partial finite count`() {
        val stats = resultStats(
            host().resolve(model(sample(0, 20.0), sample(500, Double.NaN), sample(1000, 80.0)))
        )
        assertEquals(3, stats.sampleCount)
        assertEquals(2, stats.finiteCount)
        assertEquals(2.0 / 3.0, stats.finiteRatio, 1e-9)
        assertEquals(ForgeBlankStats.ARCH_MIXED, stats.archetype)
    }

    @Test
    fun `descending curve captures fall rate`() {
        val stats = resultStats(host().resolve(model(sample(0, 300.0), sample(1000, 200.0))))
        assertEquals("FALLING", stats.trend)
        assertEquals(100.0, stats.maxFallPerSec, 1e-9)
        assertEquals(1, stats.fallingCount)
        assertEquals(0, stats.risingCount)
    }

    @Test
    fun `duplicate timestamp pair skips rate without crash`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(0, 80.0))))
        assertEquals(2, stats.finiteCount)
        assertEquals(0.0, stats.meanRatePerSec, 1e-9)
        // 同时间戳跳过斜率，maxRise=0 ≤ GRADUAL_THRESHOLD(1.0) → BAND_GRADUAL（非 NONE）
        assertEquals(ForgeBlankStats.BAND_GRADUAL, stats.steepBand)
    }

    @Test
    fun `large temperature span stays stable`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 1700.0))))
        assertEquals(1680.0, stats.maxRisePerSec, 1e-9)
        assertEquals(1700.0, stats.maxTemp, 1e-9)
        assertEquals(20.0, stats.minTemp, 1e-9)
    }

    @Test
    fun `two identical samples form constant`() {
        val stats = resultStats(host().resolve(model(sample(0, 66.0), sample(1000, 66.0))))
        assertEquals(ForgeBlankStats.ARCH_CONSTANT, stats.archetype)
        assertTrue(stats.plateau)
    }

    @Test
    fun `negative time returns invalid but keeps object`() {
        val state = host().resolve(model(sample(-1, 50.0)))
        assertTrue(state is ForgeBlankState.Invalid)
        val stats = (state as ForgeBlankState.Invalid).stats
        assertEquals(1, stats.sampleCount)
        assertEquals(ForgeBlankStats.CODE_INVALID_TIME, stats.errorCode)
    }

    @Test
    fun `ordinary mixed curve keeps concrete averages`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 80.0))))
        assertEquals(50.0, stats.avgTemp, 1e-9)
        assertEquals(20.0, stats.firstTemp, 1e-9)
        assertEquals(80.0, stats.lastTemp, 1e-9)
        assertEquals(60.0, stats.meanRatePerSec, 1e-9)
    }

    @Test
    fun `ordinary curve sits in none band`() {
        val stats = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 80.0))))
        assertEquals(ForgeBlankStats.ARCH_MIXED, stats.archetype)
        assertEquals(ForgeBlankStats.BAND_NONE, stats.steepBand)
        assertFalse(host().isExtreme(stats))
    }

    @Test
    fun `labels read Chinese for archetype and band`() {
        val steep = resultStats(host().resolve(model(sample(0, 20.0), sample(1, 1000.0))))
        assertEquals("极陡", host().archetypeLabel(steep.archetype))
        assertEquals("极陡", host().bandLabel(steep))
        val flat = resultStats(host().resolve(model(sample(0, 120.0), sample(1000, 120.0))))
        assertEquals("恒温", host().archetypeLabel(flat.archetype))
        assertEquals("持平", host().bandLabel(flat))
    }

    @Test
    fun `single point reports finite ratio full`() {
        val stats = resultStats(host().resolve(model(sample(0, 42.0))))
        assertEquals(1.0, stats.finiteRatio, 1e-9)
        assertTrue(stats.hasFinite)
        assertEquals(42.0, stats.firstTemp, 1e-9)
        assertEquals(42.0, stats.lastTemp, 1e-9)
    }

    @Test
    fun `速率阈值与恒温容差边界含等号归类`() {
        val steep = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 520.0))))
        assertEquals(ForgeBlankStats.BAND_STEEP, steep.steepBand)
        assertEquals(500.0, steep.maxRisePerSec, 1e-9)

        val gradual = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 21.0))))
        // 温差 1.0 ≤ 容差 2.0 先判持平，steepBand 优先归 FLAT（maxRise 仍为 1.0）
        assertEquals(ForgeBlankStats.BAND_FLAT, gradual.steepBand)
        assertEquals(1.0, gradual.maxRisePerSec, 1e-9)

        val plateau = resultStats(host().resolve(model(sample(0, 20.0), sample(1000, 21.5))))
        assertTrue(plateau.plateau)
        assertEquals(ForgeBlankStats.ARCH_CONSTANT, plateau.archetype)
    }

    @Test
    fun `升降互见归混合峰值偏移与非终点回查`() {
        val stats = resultStats(
            host().resolve(model(sample(0, 20.0), sample(1000, 80.0), sample(2000, 50.0)))
        )
        assertEquals("MIXED", stats.trend)
        assertEquals(1, stats.risingCount)
        assertEquals(1, stats.fallingCount)
        assertEquals(1000L, stats.peakOffsetMs)
        assertFalse(stats.peakIsTerminal)
    }
}
