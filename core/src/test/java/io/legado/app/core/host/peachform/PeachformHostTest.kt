package io.legado.app.core.host.peachform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桃纹压印果形配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PeachformHostTest {

    private fun host() = PeachformHost()

    private fun inspect(h: PeachformHost, width: Int, height: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(fruitWidth = width, fruitHeight = height, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal ratio resolves ready`() {
        val h = host()
        inspect(h, 100, 100)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.fruitWidth)
        assertEquals(100, h.state.fruitHeight)
        assertEquals(1000, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(100, h.state.suggestedHeight)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("peachform-ready", h.state.messageKey)
        assertEquals("peachform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `ratio exactly eight hundred is not flat`() {
        val h = host()
        inspect(h, 100, 80)
        assertEquals(800, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(80, h.state.suggestedHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `ratio just under eight hundred is flat`() {
        val h = host()
        inspect(h, 100, 79)
        assertEquals(790, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `flat fruit suggests bound height`() {
        val h = host()
        inspect(h, 120, 60)
        assertEquals(500, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(96, h.state.suggestedHeight)
        assertEquals("peachform-flat", h.state.messageKey)
        assertEquals("peachform-advice-raise-height", h.state.adviceKey)
        assertEquals(FormMark.FLAT, h.lastMark)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 0, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.WIDTH_ZERO, h.state.reason)
        assertEquals("peachform-width-zero", h.state.messageKey)
        assertEquals("peachform-advice-set-width", h.state.adviceKey)
        assertEquals(FormMark.WIDTH_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `height zero reports empty key`() {
        val h = host()
        inspect(h, 100, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.HEIGHT_ZERO, h.state.reason)
        assertEquals("peachform-height-zero", h.state.messageKey)
        assertEquals("peachform-advice-set-height", h.state.adviceKey)
        assertEquals(80, h.state.suggestedHeight)
        assertEquals(FormMark.HEIGHT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, -1, 80)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("peachform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        inspect(h, 100, -5)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 100, 100)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 100, 100)
        inspect(h, 50, 50)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10)
        inspect(h, 10, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `ratio truncates to integer quotient`() {
        val h = host()
        inspect(h, 3, 2)
        assertEquals(666, h.state.ratioPerMille)
        assertTrue(h.state.flat)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `tall fruit resolves ready`() {
        val h = host()
        inspect(h, 50, 90)
        assertEquals(1800, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(90, h.state.suggestedHeight)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `large dimensions do not overflow`() {
        val h = host()
        inspect(h, 100000, 100000)
        assertEquals(1000, h.state.ratioPerMille)
        assertFalse(h.state.flat)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 100, 80)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["flatCount"])
        assertEquals(0, snap["widthZeroCount"])
        assertEquals(0, snap["heightZeroCount"])
    }
}
