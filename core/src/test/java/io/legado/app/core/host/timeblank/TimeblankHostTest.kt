package io.legado.app.core.host.timeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 阅读时长空态纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class TimeblankHostTest {

    private fun render(kind: BlankKind, detail: String = ""): TimeblankHost {
        val h = TimeblankHost()
        h.dispatch(BlankEvent.Render(kind, detail, 1000L))
        return h
    }

    @Test
    fun `speed unknown renders fixed copy and suggestion keys`() {
        val h = render(BlankKind.SPEED_UNKNOWN)
        val out = h.state.outcome
        assertEquals("blank.speed.unknown", out.copyKey)
        assertEquals("suggest.speed.learn", out.suggestionKey)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `words unknown renders fixed copy and suggestion keys`() {
        val h = render(BlankKind.WORDS_UNKNOWN)
        val out = h.state.outcome
        assertEquals("blank.words.unknown", out.copyKey)
        assertEquals("suggest.words.wait", out.suggestionKey)
    }

    @Test
    fun `finished renders fixed copy and suggestion keys`() {
        val h = render(BlankKind.FINISHED)
        val out = h.state.outcome
        assertEquals("blank.book.finished", out.copyKey)
        assertEquals("suggest.book.new", out.suggestionKey)
    }

    @Test
    fun `built in suggest text matches kind`() {
        val h = render(BlankKind.FINISHED)
        assertEquals("挑选下一本开始阅读", h.state.outcome.suggest)
    }

    @Test
    fun `nonblank detail degrades with fallback mark`() {
        val h = render(BlankKind.SPEED_UNKNOWN, "临时兜底提示")
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.FALLBACK, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `overlong detail enters failed`() {
        val detail = "附注".repeat(17)
        val h = render(BlankKind.WORDS_UNKNOWN, detail)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `three kinds carry distinct copy keys`() {
        val speed = render(BlankKind.SPEED_UNKNOWN).state.outcome.copyKey
        val words = render(BlankKind.WORDS_UNKNOWN).state.outcome.copyKey
        val done = render(BlankKind.FINISHED).state.outcome.copyKey
        assertTrue(speed != words && words != done && speed != done)
    }

    @Test
    fun `fallback count accumulates degraded renders`() {
        val h = TimeblankHost()
        h.dispatch(BlankEvent.Render(BlankKind.SPEED_UNKNOWN, "附注一", 1000L))
        h.dispatch(BlankEvent.Render(BlankKind.WORDS_UNKNOWN, "附注二", 1000L))
        h.dispatch(BlankEvent.Render(BlankKind.FINISHED, "", 1000L))
        assertEquals(2, h.stats.fallbackCount)
        assertEquals(3, h.stats.shownCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = render(BlankKind.SPEED_UNKNOWN)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.state.outcome.copyKey)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = TimeblankHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.state.outcome.suggest)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = render(BlankKind.FINISHED)
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["shownCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `plain render records shown count`() {
        val h = render(BlankKind.WORDS_UNKNOWN)
        assertEquals(1, h.stats.shownCount)
        assertEquals(0, h.stats.fallbackCount)
    }

    // 主路径：时刻 0L 等号为非负下限，合法直出 Ready，快照时刻落零。
    @Test
    fun `zero now ms accepted lower bound`() {
        val h = TimeblankHost()
        h.dispatch(BlankEvent.Render(BlankKind.SPEED_UNKNOWN, "", 0L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(0L, h.state.nowMs)
    }

    // 边界：附注恰为最大长度 32 等号，不判超长，落降级而非失败。
    @Test
    fun `detail equal max length not failed`() {
        val detail = "注".repeat(MAX_DETAIL_LENGTH)
        val h = TimeblankHost()
        h.dispatch(BlankEvent.Render(BlankKind.WORDS_UNKNOWN, detail, 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertTrue(h.stage != BlankStage.Failed)
        assertEquals(0, h.stats.rejectedCount)
    }
}
