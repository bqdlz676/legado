package io.legado.app.core.host.fishweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鱼纹压印·压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FishweightHostTest {

    private fun host() = FishweightHost()

    private fun press(h: FishweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Press(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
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
    fun `safe depth resolves ready`() {
        val h = host()
        press(h, 6, 10)
        assertTrue(h.state.resolved)
        assertFalse(h.state.pierced)
        assertEquals(6, h.state.raisedHeight)
        assertEquals(4, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("fishweight-ready", h.state.messageKey)
        assertEquals("fishweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep depth pierces`() {
        val h = host()
        press(h, 7, 10)
        assertFalse(h.state.resolved)
        assertTrue(h.state.pierced)
        assertEquals(7, h.state.raisedHeight)
        // 余厚口径 max(纸厚−压深, 0)：压深 7 < 纸厚 10，压穿只改 pierced/降级，不清零余厚 → 10−7=3
        assertEquals(3, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("fishweight-pierce", h.state.messageKey)
        assertEquals("fishweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `shallow depth stays ready`() {
        val h = host()
        press(h, 3, 10)
        assertEquals(3, h.state.raisedHeight)
        assertEquals(7, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `full depth pierces with no remaining thickness`() {
        val h = host()
        press(h, 10, 10)
        assertTrue(h.state.pierced)
        assertEquals(10, h.state.raisedHeight)
        assertEquals(0, h.state.remainingThickness)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `boundary depth five three does not pierce`() {
        val h = host()
        press(h, 4, 8)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.raisedHeight)
        assertEquals(4, h.state.remainingThickness)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth just over boundary pierces`() {
        val h = host()
        press(h, 5, 8)
        assertTrue(h.state.pierced)
        assertEquals(5, h.state.raisedHeight)
        // 余厚口径 max(纸厚−压深, 0)：压深 5 < 纸厚 8，压穿不清零余厚 → 8−5=3
        assertEquals(3, h.state.remainingThickness)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero depth reports empty key`() {
        val h = host()
        press(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("fishweight-no-press", h.state.messageKey)
        assertEquals("fishweight-advice-set-depth", h.state.adviceKey)
        assertEquals(10, h.state.raisedHeight)
        assertEquals(10, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero paper thickness fails`() {
        val h = host()
        press(h, 6, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("fishweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        press(h, -1, 10)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative paper thickness fails`() {
        val h = host()
        press(h, 6, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        press(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        press(h, 3, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `pierce counters accumulate across presses`() {
        val h = host()
        press(h, 7, 10)
        press(h, 5, 8)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.pierceCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed press keeps previous valid resolution`() {
        val h = host()
        press(h, 6, 10)
        press(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        press(h, 6, 10)
        press(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `综合批次六计数与快照键集合`() {
        val h = host()
        press(h, 6, 10)
        press(h, 0, 10)
        press(h, 7, 10)
        press(h, 6, 0)
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.pierceCount)
        assertEquals(1, s.invalidCount)
        val snap = s.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("pierceCount"))
        assertTrue(snap.containsKey("degradedCount"))
    }

    @Test
    fun `复位保留累计统计失败事件不冲抵前态计数`() {
        val h = host()
        press(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.emptyCount)

        val h2 = host()
        press(h2, 6, 10)
        press(h2, -2, 1)
        assertEquals(1, h2.stats.readyCount)
        assertEquals(1, h2.stats.invalidCount)
        assertEquals(2, h2.stats.eventTotal)
    }
}
