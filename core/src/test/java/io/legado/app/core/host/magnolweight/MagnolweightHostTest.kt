package io.legado.app.core.host.magnolweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玉兰纹压深纸厚纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MagnolweightHostTest {

    private fun host() = MagnolweightHost()

    private fun inspect(h: MagnolweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `depth four on paper ten stays safe`() {
        val h = host()
        inspect(h, 4, 10)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(6, h.state.threshold)
        assertEquals(2, h.state.embossHeight)
        assertFalse(h.state.punctured)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("magnolweight-ready", h.state.messageKey)
        assertEquals("magnolweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(4, h.state.suggestedDepth)
    }

    @Test
    fun `depth seven on paper ten punctures and suggests six`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(6, h.state.threshold)
        assertEquals(5, h.state.embossHeight)
        assertTrue(h.state.punctured)
        assertEquals(WeightReason.PUNCTURED, h.state.reason)
        assertEquals("magnolweight-punctured", h.state.messageKey)
        assertEquals("magnolweight-advice-lower-depth", h.state.adviceKey)
        assertEquals(WeightMark.PUNCTURED, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `depth equal threshold does not puncture`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(6, h.state.threshold)
        assertEquals(4, h.state.embossHeight)
        assertFalse(h.state.punctured)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `paper five depth three safe`() {
        val h = host()
        inspect(h, 3, 5)
        assertEquals(3, h.state.threshold)
        assertEquals(2, h.state.embossHeight)
        assertFalse(h.state.punctured)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `paper five depth four punctures and suggests three`() {
        val h = host()
        inspect(h, 4, 5)
        assertEquals(3, h.state.threshold)
        assertEquals(3, h.state.embossHeight)
        assertTrue(h.state.punctured)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(3, h.state.suggestedDepth)
    }

    @Test
    fun `paper seven threshold four and depth five punctures`() {
        val h = host()
        inspect(h, 5, 7)
        assertEquals(4, h.state.threshold)
        assertEquals(4, h.state.embossHeight)
        assertTrue(h.state.punctured)
        assertEquals(4, h.state.suggestedDepth)
    }

    @Test
    fun `emboss height clamps to zero when crush exceeds depth`() {
        val h = host()
        inspect(h, 1, 10)
        assertEquals(0, h.state.embossHeight)
        assertFalse(h.state.punctured)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `shallow depth two on paper ten keeps zero emboss`() {
        val h = host()
        inspect(h, 2, 10)
        assertEquals(0, h.state.embossHeight)
        assertEquals(2, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth zero reports empty key`() {
        val h = host()
        inspect(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.DEPTH_ZERO, h.state.reason)
        assertEquals("magnolweight-depth-zero", h.state.messageKey)
        assertEquals("magnolweight-advice-set-depth", h.state.adviceKey)
        assertEquals(WeightMark.DEPTH_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.state.suggestedDepth)
    }

    @Test
    fun `paper zero reports empty key and keeps depth as emboss`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(WeightReason.PAPER_ZERO, h.state.reason)
        assertEquals("magnolweight-paper-zero", h.state.messageKey)
        assertEquals("magnolweight-advice-set-paper", h.state.adviceKey)
        assertEquals(WeightMark.PAPER_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(4, h.state.embossHeight)
        assertEquals(4, h.state.suggestedDepth)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("magnolweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative paper fails`() {
        val h = host()
        inspect(h, 4, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 4, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, 3, 5)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `puncture count accumulates`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 5, 7)
        assertEquals(2, h.stats.punctureCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 4, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["punctureCount"])
        assertEquals(0, snap["depthZeroCount"])
        assertEquals(0, snap["paperZeroCount"])
    }
}
