package io.legado.app.core.host.thumbblank

import io.legado.app.core.host.thumbblank.BlankEvent
import io.legado.app.core.host.thumbblank.BlankKind
import io.legado.app.core.host.thumbblank.BlankMark
import io.legado.app.core.host.thumbblank.BlankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度条空态判定纯 JVM 单测：三种空态的文案键、建议与四态逐条断言具体值。
 */
class ThumbblankHostTest {

    private fun host() = ThumbblankHost()

    private fun evaluate(h: ThumbblankHost, totalPages: Int, trackLength: Int, currentPage: Int) {
        h.dispatch(BlankEvent.Evaluate(totalPages = totalPages, trackLength = trackLength, currentPage = currentPage, nowMs = 0L))
    }

    @Test
    fun `initial state empty with default frame`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.OK, h.frame.kind)
    }

    @Test
    fun `normal book lands ready with normal copy key`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 3)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankKind.OK, h.frame.kind)
        assertEquals("slider.normal", h.frame.copyKey)
        assertEquals("", h.frame.suggestion)
    }

    @Test
    fun `zero pages reports no pages blank`() {
        val h = host()
        evaluate(h, totalPages = 0, trackLength = 1000, currentPage = 1)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NO_PAGES, h.frame.kind)
        assertEquals("blank.no-pages", h.frame.copyKey)
        assertEquals(BlankMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero track reports no track blank`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 0, currentPage = 3)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankKind.NO_TRACK, h.frame.kind)
        assertEquals("blank.no-track", h.frame.copyKey)
    }

    @Test
    fun `page below one reports out of range`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 0)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankKind.OUT_OF_RANGE, h.frame.kind)
        assertEquals("blank.page-out-of-range", h.frame.copyKey)
        assertEquals(BlankMark.OUT, h.lastMark)
    }

    @Test
    fun `page above total reports out of range`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 11)
        assertEquals(BlankKind.OUT_OF_RANGE, h.frame.kind)
        assertEquals(1, h.stats.outOfRangeCount)
    }

    @Test
    fun `negative total pages fails evaluation`() {
        val h = host()
        evaluate(h, totalPages = -3, trackLength = 1000, currentPage = 1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankKind.FAILED, h.frame.kind)
        assertEquals("blank.failed", h.frame.copyKey)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative track length fails evaluation`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = -1, currentPage = 3)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.FAILED, h.lastMark)
    }

    @Test
    fun `no pages suggestion carries chapter hint`() {
        val h = host()
        evaluate(h, totalPages = 0, trackLength = 1000, currentPage = 1)
        assertTrue(h.frame.suggestion.contains("章节"))
        assertTrue(h.frame.suggestion.isNotEmpty())
    }

    @Test
    fun `zero pages wins over zero track`() {
        val h = host()
        evaluate(h, totalPages = 0, trackLength = 0, currentPage = 1)
        assertEquals(BlankKind.NO_PAGES, h.frame.kind)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 3)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.frame.totalPages)
    }

    @Test
    fun `ready count accumulates on normal evaluations`() {
        val h = host()
        evaluate(h, 10, 1000, 1)
        evaluate(h, 10, 1000, 5)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `empty count accumulates across blank kinds`() {
        val h = host()
        evaluate(h, 0, 1000, 1)
        evaluate(h, 10, 0, 3)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `failed count accumulates on negative params`() {
        val h = host()
        evaluate(h, -1, 1000, 1)
        evaluate(h, 10, -2, 3)
        assertEquals(2, h.stats.failedCount)
    }

    @Test
    fun `first page boundary stays ready`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 1)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `last page boundary stays ready`() {
        val h = host()
        evaluate(h, totalPages = 10, trackLength = 1000, currentPage = 10)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes five stable keys`() {
        val h = host()
        evaluate(h, 10, 1000, 3)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["outOfRangeCount"])
    }
}
