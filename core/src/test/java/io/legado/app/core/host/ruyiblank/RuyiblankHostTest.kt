package io.legado.app.core.host.ruyiblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 如意云头空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RuyiblankHostTest {

    private fun host() = RuyiblankHost()

    private fun inspect(h: RuyiblankHost, headCount: Int, headWidth: Int, edgeWidth: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(headCount = headCount, headWidth = headWidth, edgeWidth = edgeWidth, nowMs = nowMs))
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
    fun `all valid inputs resolve ready`() {
        val h = host()
        inspect(h, 3, 12, 120)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("ruyiblank-ready", h.state.messageKey)
        assertEquals("ruyiblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero head count reports head zero key`() {
        val h = host()
        inspect(h, 0, 12, 120)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.HEAD_ZERO, h.state.reason)
        assertEquals("ruyiblank-head-zero", h.state.messageKey)
        assertEquals("ruyiblank-advice-add-head", h.state.adviceKey)
        assertEquals(0, h.state.headCount)
        assertEquals(BlankMark.HEAD_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero head width reports width invalid key`() {
        val h = host()
        inspect(h, 3, 0, 120)
        assertEquals(BlankReason.WIDTH_INVALID, h.state.reason)
        assertEquals("ruyiblank-width-invalid", h.state.messageKey)
        assertEquals("ruyiblank-advice-set-width", h.state.adviceKey)
        assertEquals(0, h.state.headWidth)
        assertEquals(BlankMark.WIDTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero edge width reports edge zero key`() {
        val h = host()
        inspect(h, 3, 12, 0)
        assertEquals(BlankReason.EDGE_ZERO, h.state.reason)
        assertEquals("ruyiblank-edge-zero", h.state.messageKey)
        assertEquals("ruyiblank-advice-set-edge", h.state.adviceKey)
        assertEquals(0, h.state.edgeWidth)
        assertEquals(BlankMark.EDGE_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `head zero beats width invalid on both zero`() {
        val h = host()
        inspect(h, 0, 0, 120)
        assertEquals(BlankReason.HEAD_ZERO, h.state.reason)
        assertEquals(BlankMark.HEAD_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `head zero beats edge zero on both zero`() {
        val h = host()
        inspect(h, 0, 12, 0)
        assertEquals(BlankReason.HEAD_ZERO, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `width invalid beats edge zero on both zero`() {
        val h = host()
        inspect(h, 3, 0, 0)
        assertEquals(BlankReason.WIDTH_INVALID, h.state.reason)
        assertEquals(BlankMark.WIDTH_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative head count fails with invalid code`() {
        val h = host()
        inspect(h, -1, 12, 120)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("ruyiblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative head width fails`() {
        val h = host()
        inspect(h, 3, -1, 120)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative edge width fails`() {
        val h = host()
        inspect(h, 3, 12, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 3, 12, 120)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 3, 12, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["headZeroCount"])
        assertEquals(0, snap["widthInvalidCount"])
        assertEquals(0, snap["edgeZeroCount"])
    }

    @Test
    fun `three empty states each increment their own counter`() {
        val h = host()
        inspect(h, 0, 12, 120)
        inspect(h, 3, 0, 120)
        inspect(h, 3, 12, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.headZeroCount)
        assertEquals(1, h.stats.widthInvalidCount)
        assertEquals(1, h.stats.edgeZeroCount)
        // 生产 Stats 无独立就绪桶；分支互斥穷尽，就绪条目数 = 事件总数 − 空态 − 非法。
        assertEquals(0, h.stats.eventTotal - h.stats.emptyCount - h.stats.invalidCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 3, 12, 120)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(120, h.state.edgeWidth)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 3, 12, 120)
        inspect(h, 0, 12, 120)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ready resolution echoes inputs`() {
        val h = host()
        inspect(h, 5, 18, 160)
        assertEquals(5, h.state.headCount)
        assertEquals(18, h.state.headWidth)
        assertEquals(160, h.state.edgeWidth)
        assertTrue(h.state.resolved)
    }
}
