package io.legado.app.core.host.inkcudbear

import io.legado.app.core.host.inkcudbear.InkcudbearEvent
import io.legado.app.core.host.inkcudbear.InkcudbearHost
import io.legado.app.core.host.inkcudbear.InkcudbearMark
import io.legado.app.core.host.inkcudbear.InkcudbearStage
import io.legado.app.core.host.inkcudbear.InkcudbearStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 紫胶墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcudbearHostTest {

    @Test
    fun `fresh host starts empty with zero saturation and not greyed`() {
        val h = InkcudbearHost()
        assertEquals(InkcudbearStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertFalse(h.state.greyed)
    }

    @Test
    fun `half extract and two tenths alkali land ready without greying`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        // 0.5×0.7 + 0.2/0.4×0.3 = 0.35 + 0.15 = 0.5，不发灰。
        assertEquals(0.5f, h.state.saturation, 1e-4f)
        assertFalse(h.state.greyed)
        assertEquals(InkcudbearStage.Ready, h.stage)
    }

    @Test
    fun `extract below zero clamps to zero`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(-0.2f))
        assertEquals(0f, h.state.spec.extractRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcudbearMark.CLAMPED, h.lastMark)
        assertEquals(InkcudbearStage.Degraded, h.stage)
    }

    @Test
    fun `extract above one clamps to one`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(1.2f))
        assertEquals(1f, h.state.spec.extractRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alkali below zero clamps to zero`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(-0.1f))
        assertEquals(0f, h.state.spec.alkaliRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcudbearMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `alkali above four tenths clamps to four tenths`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.5f))
        assertEquals(0.4f, h.state.spec.alkaliRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.greyed)
    }

    @Test
    fun `alkali above three tenths triggers greyed and degrades`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.35f))
        assertTrue(h.state.greyed)
        assertEquals(1, h.stats.greyedCount)
        assertEquals(InkcudbearMark.GREYED, h.lastMark)
        assertEquals(InkcudbearStage.Degraded, h.stage)
    }

    @Test
    fun `alkali exactly three tenths is not greyed`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.3f))
        assertFalse(h.state.greyed)
        assertEquals(0, h.stats.greyedCount)
    }

    @Test
    fun `repeating same extract is idempotent`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcudbearMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeating same alkali is idempotent`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkcudbearMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `alkali before extract stays empty and rejected`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        assertEquals(InkcudbearStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcudbearMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite extract enters failed and later events are rejected`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(Float.NaN))
        assertEquals(InkcudbearStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcudbearMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite alkali enters failed`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(Float.POSITIVE_INFINITY))
        assertEquals(InkcudbearStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.2f))
        h.dispatch(InkcudbearEvent.Reset)
        assertEquals(InkcudbearStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `saturation saturates at one for pure extract and full alkali`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(1f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.4f))
        assertEquals(1f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(1.2f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.35f))
        h.dispatch(InkcudbearEvent.SetAlkali(0.35f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["greyedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcudbearStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names extract field`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(Float.NaN))
        assertTrue(h.reason!!.contains("浸取"))
    }

    @Test
    fun `failed reason names alkali field`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(0.5f))
        h.dispatch(InkcudbearEvent.SetAlkali(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("碱液"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcudbearHost()
        h.dispatch(InkcudbearEvent.SetExtract(Float.NEGATIVE_INFINITY))
        h.dispatch(InkcudbearEvent.Reset)
        assertEquals(InkcudbearStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcudbearMark.PLAIN, h.lastMark)
    }
}
