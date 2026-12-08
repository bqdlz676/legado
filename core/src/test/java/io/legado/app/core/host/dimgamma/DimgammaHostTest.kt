package io.legado.app.core.host.dimgamma

import io.legado.app.core.host.dimgamma.DimgammaEvent
import io.legado.app.core.host.dimgamma.DimgammaHost
import io.legado.app.core.host.dimgamma.DimgammaMark
import io.legado.app.core.host.dimgamma.DimgammaStage
import io.legado.app.core.host.dimgamma.DimgammaStats
import io.legado.app.core.host.dimgamma.GammaGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 伽马查表单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 通道断言为整数；浮点伽马断言带 1e-4f 容差。
 */
class DimgammaHostTest {

    private val eps = 1e-4f

    private fun host() = DimgammaHost()

    @Test
    fun `initial state is empty sentinel with standard gain`() {
        val h = host()
        assertEquals(DimgammaStage.Empty, h.stage)
        assertEquals(GammaGrade.STANDARD, h.state.grade)
        assertEquals(0, h.state.bias)
        assertEquals(1.0f, h.state.gamma, eps)
        assertEquals(255, h.state.gain.r)
        assertEquals(255, h.state.gain.g)
        assertEquals(255, h.state.gain.b)
    }

    @Test
    fun `soft lookup table gives base channels`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        assertEquals(235, h.state.gain.r)
        assertEquals(238, h.state.gain.g)
        assertEquals(240, h.state.gain.b)
        assertEquals(DimgammaMark.TABLEHIT, h.lastMark)
    }

    @Test
    fun `vivid lookup table gives base channels`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.VIVID))
        assertEquals(250, h.state.gain.r)
        assertEquals(245, h.state.gain.g)
        assertEquals(238, h.state.gain.b)
    }

    @Test
    fun `warm bias lifts red presses blue`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(30))
        assertEquals(255, h.state.gain.r)
        assertEquals(255, h.state.gain.g)
        assertEquals(252, h.state.gain.b)
        assertEquals(DimgammaMark.SHIFTED, h.lastMark)
        assertEquals(1, h.stats.shiftedCount)
    }

    @Test
    fun `cool bias presses red lifts blue`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(-30))
        assertEquals(252, h.state.gain.r)
        assertEquals(255, h.state.gain.g)
        assertEquals(255, h.state.gain.b)
    }

    @Test
    fun `gamma two halves standard channels`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGamma(2.0f))
        assertEquals(128, h.state.gain.r)
        assertEquals(128, h.state.gain.g)
        assertEquals(128, h.state.gain.b)
    }

    @Test
    fun `all three channels stay within byte range`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        h.dispatch(DimgammaEvent.SetTempBias(100))
        h.dispatch(DimgammaEvent.SetGamma(2.6f))
        assertTrue(h.state.gain.r in 0..255)
        assertTrue(h.state.gain.g in 0..255)
        assertTrue(h.state.gain.b in 0..255)
    }

    @Test
    fun `soft grade keeps green under gamma two`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        h.dispatch(DimgammaEvent.SetGamma(2.0f))
        assertEquals(118, h.state.gain.r)
        assertEquals(119, h.state.gain.g)
        assertEquals(120, h.state.gain.b)
    }

    @Test
    fun `bias above upper bound clamps to hundred`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(130))
        assertEquals(100, h.state.bias)
        assertEquals(255, h.state.gain.r)
        assertEquals(245, h.state.gain.b)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DimgammaStage.Degraded, h.stage)
    }

    @Test
    fun `bias below lower bound clamps to minus hundred`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(-130))
        assertEquals(-100, h.state.bias)
        assertEquals(245, h.state.gain.r)
        assertEquals(255, h.state.gain.b)
    }

    @Test
    fun `gamma above upper bound clamps to max`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGamma(3.5f))
        assertEquals(2.6f, h.state.gamma, eps)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite gamma fails with reason`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGamma(Float.NaN))
        assertEquals(DimgammaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later events`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGamma(Float.POSITIVE_INFINITY))
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.VIVID))
        assertEquals(DimgammaStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        h.dispatch(DimgammaEvent.SetTempBias(40))
        h.dispatch(DimgammaEvent.SetGamma(1.8f))
        h.dispatch(DimgammaEvent.Reset)
        assertEquals(DimgammaStage.Empty, h.stage)
        assertEquals(GammaGrade.STANDARD, h.state.grade)
        assertEquals(0, h.state.bias)
        assertEquals(255, h.state.gain.r)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(130))
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.VIVID))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["shiftedCount"])
        val emptySnap = DimgammaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted grade increments success count`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `snapshot carries all six stat keys`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetGrade(GammaGrade.SOFT))
        val snap = h.stats.snapshot()
        assertEquals(
            setOf("eventTotal", "rejectedCount", "invalidCount", "clampedCount", "shiftedCount", "successCount"),
            snap.keys,
        )
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(DimgammaEvent.SetTempBias(130))
        h.dispatch(DimgammaEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
    }
}
