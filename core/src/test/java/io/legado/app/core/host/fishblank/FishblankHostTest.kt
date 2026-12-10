package io.legado.app.core.host.fishblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鱼纹压印·空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FishblankHostTest {

    private fun host() = FishblankHost()

    private fun check(h: FishblankHost, count: Int, body: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Check(fishCount = count, bodyLength = body, boardWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `filled inputs resolve ready`() {
        val h = host()
        check(h, 4, 20, 40)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("fishblank-ready", h.state.messageKey)
        assertEquals("fishblank-advice-none", h.state.adviceKey)
        assertEquals(0, h.state.emptyKind)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero fish reports no fish empty key`() {
        val h = host()
        check(h, 0, 20, 40)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.NO_FISH, h.state.reason)
        assertEquals("fishblank-no-fish", h.state.messageKey)
        assertEquals("fishblank-advice-add-fish", h.state.adviceKey)
        assertEquals(1, h.state.emptyKind)
        assertEquals(BlankMark.NO_FISH, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero body length reports body illegal empty key`() {
        val h = host()
        check(h, 4, 0, 40)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BODY_ILLEGAL, h.state.reason)
        assertEquals("fishblank-body-illegal", h.state.messageKey)
        assertEquals("fishblank-advice-set-body", h.state.adviceKey)
        assertEquals(2, h.state.emptyKind)
        assertEquals(BlankMark.BODY_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero board width reports no board empty key`() {
        val h = host()
        check(h, 4, 20, 0)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.NO_BOARD, h.state.reason)
        assertEquals("fishblank-no-board", h.state.messageKey)
        assertEquals("fishblank-advice-set-board", h.state.adviceKey)
        assertEquals(3, h.state.emptyKind)
        assertEquals(BlankMark.NO_BOARD, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `body longer than board degrades overflow`() {
        val h = host()
        check(h, 4, 50, 40)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.BODY_OVERFLOW, h.state.reason)
        assertEquals("fishblank-body-overflow", h.state.messageKey)
        assertEquals("fishblank-advice-shorten-body", h.state.adviceKey)
        assertEquals(0, h.state.emptyKind)
        assertEquals(BlankMark.BODY_OVERFLOW, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `negative fish count fails`() {
        val h = host()
        check(h, -1, 20, 40)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("fishblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative body length fails`() {
        val h = host()
        check(h, 4, -1, 40)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative board width fails`() {
        val h = host()
        check(h, 4, 20, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        check(h, 4, 20, 40)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        check(h, 4, 20, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["blankKindCount"])
        assertEquals(0, snap["overflowCount"])
    }

    @Test
    fun `empty kind counters accumulate across checks`() {
        val h = host()
        check(h, 0, 20, 40)
        check(h, 4, 0, 40)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(2, h.stats.blankKindCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed check keeps previous valid resolution`() {
        val h = host()
        check(h, 4, 20, 40)
        check(h, -2, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.fishCount)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        check(h, 4, 20, 40)
        check(h, 0, 20, 40)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `zero fish takes priority over illegal body`() {
        val h = host()
        check(h, 0, 0, 40)
        assertEquals(BlankReason.NO_FISH, h.state.reason)
        assertEquals(1, h.state.emptyKind)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `illegal body takes priority over zero board`() {
        val h = host()
        check(h, 4, 0, 0)
        assertEquals(BlankReason.BODY_ILLEGAL, h.state.reason)
        assertEquals(2, h.state.emptyKind)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `身长本宽相等不降级综合批次七计数与快照键`() {
        val h = host()
        check(h, 4, 30, 30)
        assertTrue(h.state.resolved)
        assertEquals(BlankStage.Ready, h.stage)

        check(h, 0, 20, 40)
        check(h, 4, 50, 40)
        check(h, -1, 20, 40)
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.blankKindCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.overflowCount)
        assertEquals(1, s.invalidCount)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("blankKindCount"))
        assertTrue(snap.containsKey("overflowCount"))
    }

    @Test
    fun `复位保留累计统计失败事件不冲抵前态计数`() {
        val h = host()
        check(h, 4, 20, 40)
        h.dispatch(BlankEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(0, h.stats.emptyCount)
        assertEquals("", h.lastHint)

        val h2 = host()
        check(h2, 4, 20, 40)
        check(h2, -2, 1, 1)
        assertEquals(1, h2.stats.readyCount)
        assertEquals(1, h2.stats.invalidCount)
        assertEquals(2, h2.stats.eventTotal)
    }
}
