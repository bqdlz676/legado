package io.legado.app.core.host.cutblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切口空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CutblankHostTest {

    private fun host() = CutblankHost()

    private fun inspect(h: CutblankHost, pages: Int, tiers: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(pages = pages, tiers = tiers, width = width, nowMs = nowMs))
    }

    @Test
    fun `initial report is empty placeholder`() {
        val h = host()
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals("blank-empty", h.state.reasonKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `valid input reports ready`() {
        val h = host()
        inspect(h, 12, 3, 20)
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals("blank-ready", h.state.reasonKey)
        assertEquals("none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `zero pages reports no pages copy`() {
        val h = host()
        inspect(h, 0, 3, 20)
        assertEquals(BlankReason.NO_PAGES, h.state.reason)
        assertEquals("blank-no-pages", h.state.reasonKey)
        assertEquals("add-book-first", h.state.adviceKey)
        assertEquals(BlankMark.NO_PAGES, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.noPagesCount)
    }

    @Test
    fun `zero tiers reports no tiers copy`() {
        val h = host()
        inspect(h, 12, 0, 20)
        assertEquals(BlankReason.NO_TIERS, h.state.reason)
        assertEquals("blank-no-tiers", h.state.reasonKey)
        assertEquals("split-chapters", h.state.adviceKey)
        assertEquals(BlankMark.NO_TIERS, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.noTiersCount)
    }

    @Test
    fun `zero width reports bad width copy`() {
        val h = host()
        inspect(h, 12, 3, 0)
        assertEquals(BlankReason.BAD_WIDTH, h.state.reason)
        assertEquals("blank-bad-width", h.state.reasonKey)
        assertEquals("check-margin", h.state.adviceKey)
        assertEquals(BlankMark.BAD_WIDTH, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.badWidthCount)
    }

    @Test
    fun `narrow valid width degrades`() {
        val h = host()
        inspect(h, 12, 3, 5)
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals("blank-narrow-width", h.state.reasonKey)
        assertEquals("widen-margin", h.state.adviceKey)
        assertEquals(BlankMark.NARROW, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.narrowCount)
    }

    @Test
    fun `negative pages fails`() {
        val h = host()
        inspect(h, -1, 3, 20)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("blank-invalid", h.state.reasonKey)
        assertEquals("check-input", h.state.adviceKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative tiers fails`() {
        val h = host()
        inspect(h, 12, -1, 20)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 12, 3, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `pages zero outranks tiers zero`() {
        val h = host()
        inspect(h, 0, 0, 20)
        assertEquals(BlankReason.NO_PAGES, h.state.reason)
        assertEquals("blank-no-pages", h.state.reasonKey)
    }

    @Test
    fun `tiers zero outranks width zero`() {
        val h = host()
        inspect(h, 12, 0, 0)
        assertEquals(BlankReason.NO_TIERS, h.state.reason)
        assertEquals("blank-no-tiers", h.state.reasonKey)
    }

    @Test
    fun `reset restores empty placeholder`() {
        val h = host()
        inspect(h, 12, 3, 20)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankReason.NONE, h.state.reason)
        assertEquals("blank-empty", h.state.reasonKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        inspect(h, 12, 3, 20)
        inspect(h, 0, 3, 20)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["noPagesCount"])
        assertEquals(0, snap["noTiersCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `now ms echoes through report`() {
        val h = host()
        inspect(h, 12, 3, 20, nowMs = 1700000000000L)
        assertEquals(1700000000000L, h.state.nowMs)
    }

    @Test
    fun `width exactly eight is ready`() {
        val h = host()
        inspect(h, 12, 3, 8)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankReason.NONE, h.state.reason)
    }

    @Test
    fun `failed inspect keeps previous report`() {
        val h = host()
        inspect(h, 12, 3, 20)
        inspect(h, -3, 3, 20)
        // 非法分支按入参原值回显（CutblankHost:54-57），不保留上一条报告
        assertEquals(-3, h.state.pages)
        assertEquals(BlankStage.Failed, h.stage)
    }
}
