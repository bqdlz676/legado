package io.legado.app.core.host.inkchromeoxide

import io.legado.app.core.host.inkchromeoxide.InkchromeoxideEvent
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideHost
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideMark
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideStage
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铬绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkchromeoxideHostTest {

    @Test
    fun `fresh host starts empty with zero vividness and not dull`() {
        val h = InkchromeoxideHost()
        assertEquals(InkchromeoxideStage.Empty, h.stage)
        assertEquals(0f, h.state.vividness, 1e-6f)
        assertFalse(h.state.dull)
    }

    @Test
    fun `full green and no alkali computes full vividness`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(14))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0f))
        assertEquals(1f, h.state.vividness, 1e-6f)
        assertFalse(h.state.dull)
        assertEquals(InkchromeoxideStage.Ready, h.stage)
    }

    @Test
    fun `zero green and full alkali computes zero vividness`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(0))
        h.dispatch(InkchromeoxideEvent.SetAlkali(1f))
        assertEquals(0f, h.state.vividness, 1e-6f)
    }

    @Test
    fun `mid values compute half vividness`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.5f))
        assertEquals(0.5f, h.state.vividness, 1e-4f)
    }

    @Test
    fun `alkali above threshold marks dull`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.75f))
        assertTrue(h.state.dull)
        assertEquals(1, h.stats.dullCount)
        assertEquals(InkchromeoxideMark.DULL, h.lastMark)
        assertEquals(InkchromeoxideStage.Degraded, h.stage)
    }

    @Test
    fun `alkali at seven stays not dull`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.7f))
        assertFalse(h.state.dull)
        assertEquals(0, h.stats.dullCount)
    }

    @Test
    fun `green below zero and above fourteen both clamp`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(-1))
        assertEquals(0, h.state.spec.greenParts)
        h.dispatch(InkchromeoxideEvent.SetGreen(15))
        assertEquals(14, h.state.spec.greenParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkchromeoxideStage.Degraded, h.stage)
    }

    @Test
    fun `alkali below zero and above one both clamp`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(-0.2f))
        assertEquals(0f, h.state.spec.alkaliRatio, 1e-6f)
        h.dispatch(InkchromeoxideEvent.SetAlkali(1.2f))
        assertEquals(1f, h.state.spec.alkaliRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `alkali before green is rejected and stays empty`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.5f))
        assertEquals(InkchromeoxideStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchromeoxideMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan alkali fails the host`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.NaN))
        assertEquals(InkchromeoxideStage.Failed, h.stage)
        assertEquals(InkchromeoxideMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `positive infinity alkali fails the host`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.POSITIVE_INFINITY))
        assertEquals(InkchromeoxideStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative infinity alkali fails the host`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.NEGATIVE_INFINITY))
        assertEquals(InkchromeoxideStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.NaN))
        h.dispatch(InkchromeoxideEvent.SetGreen(10))
        assertEquals(InkchromeoxideStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkchromeoxideMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same green and alkali are idempotent`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.5f))
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(7, h.state.spec.greenParts)
        assertEquals(0.5f, h.state.spec.alkaliRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(-1))
        h.dispatch(InkchromeoxideEvent.SetAlkali(1.2f))
        h.dispatch(InkchromeoxideEvent.Reset)
        assertEquals(InkchromeoxideStage.Empty, h.stage)
        assertEquals(0, h.state.spec.greenParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkchromeoxideStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names alkali field`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.NaN))
        assertTrue(h.reason!!.contains("碱比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkchromeoxideHost()
        h.dispatch(InkchromeoxideEvent.SetGreen(7))
        h.dispatch(InkchromeoxideEvent.SetAlkali(Float.POSITIVE_INFINITY))
        h.dispatch(InkchromeoxideEvent.Reset)
        assertEquals(InkchromeoxideStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkchromeoxideMark.PLAIN, h.lastMark)
    }
}
