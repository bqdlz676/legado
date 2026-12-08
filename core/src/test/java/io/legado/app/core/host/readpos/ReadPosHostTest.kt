package io.legado.app.core.host.readpos

import io.legado.app.core.host.readpos.PosEvent
import io.legado.app.core.host.readpos.PosMark
import io.legado.app.core.host.readpos.PosStage
import io.legado.app.core.host.readpos.PosState
import io.legado.app.core.host.readpos.ReadPosHost
import io.legado.app.core.host.readpos.ReadPosStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读位置状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class ReadPosHostTest {

    private fun hostWith(chapter: Int = 0, pageCount: Int = 5): ReadPosHost {
        val h = ReadPosHost()
        h.dispatch(PosEvent.SetChapter(chapter, pageCount))
        return h
    }

    @Test
    fun `set chapter lands ready at page zero`() {
        val h = hostWith(2, 5)
        assertEquals(PosStage.Ready, h.stage)
        assertEquals(2, h.pos.chapterIndex)
        assertEquals(0, h.pos.pageInChapter)
        assertEquals(5, h.pos.pageCount)
    }

    @Test
    fun `next page advances within chapter`() {
        val h = hostWith()
        h.dispatch(PosEvent.NextPage)
        assertEquals(1, h.pos.pageInChapter)
        assertEquals(PosMark.PLAIN, h.lastMark)
    }

    @Test
    fun `prev page decrements`() {
        val h = hostWith()
        h.dispatch(PosEvent.NextPage)
        h.dispatch(PosEvent.PrevPage)
        assertEquals(0, h.pos.pageInChapter)
    }

    @Test
    fun `jump page in range moves`() {
        val h = hostWith(0, 5)
        h.dispatch(PosEvent.JumpPage(3))
        assertEquals(3, h.pos.pageInChapter)
        assertEquals(PosMark.PLAIN, h.lastMark)
    }

    @Test
    fun `next page at chapter end flags end and keeps state unchanged`() {
        val h = hostWith(0, 3)
        h.dispatch(PosEvent.JumpPage(2))
        val before = h.pos
        h.dispatch(PosEvent.NextPage)
        assertTrue(h.atChapterEnd)
        assertFalse(h.atChapterStart)
        assertEquals(before.pageInChapter, h.pos.pageInChapter)
        assertEquals(before.chapterIndex, h.pos.chapterIndex)
        assertEquals(PosMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `prev page at chapter start flags start and keeps state unchanged`() {
        val h = hostWith(0, 3)
        val before = h.pos
        h.dispatch(PosEvent.PrevPage)
        assertTrue(h.atChapterStart)
        assertFalse(h.atChapterEnd)
        assertEquals(before.pageInChapter, h.pos.pageInChapter)
        assertEquals(PosMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `jump to negative page invalid and unchanged`() {
        val h = hostWith()
        val before = h.pos
        h.dispatch(PosEvent.JumpPage(-1))
        assertEquals(PosMark.INVALID, h.lastMark)
        assertEquals(before.pageInChapter, h.pos.pageInChapter)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `jump beyond last page invalid and unchanged`() {
        val h = hostWith(0, 3)
        val before = h.pos
        h.dispatch(PosEvent.JumpPage(3))
        assertEquals(PosMark.INVALID, h.lastMark)
        assertEquals(before.pageInChapter, h.pos.pageInChapter)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero page count fails with reason and never divides`() {
        val h = ReadPosHost()
        h.dispatch(PosEvent.SetChapter(0, 0))
        assertEquals(PosStage.Failed, h.stage)
        assertNotNull(h.reason)
        assertTrue(h.reason!!.contains("0"))
        assertEquals(PosMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative page count degrades as one page`() {
        val h = ReadPosHost()
        h.dispatch(PosEvent.SetChapter(1, -1))
        assertEquals(PosStage.Degraded, h.stage)
        assertEquals(1, h.pos.pageCount)
        assertEquals(0, h.pos.pageInChapter)
        // 退化单页：再翻即被章末挡住，不除零。
        h.dispatch(PosEvent.NextPage)
        assertTrue(h.atChapterEnd)
        assertEquals(0, h.pos.pageInChapter)
    }

    @Test
    fun `negative chapter index fails with reason`() {
        val h = ReadPosHost()
        h.dispatch(PosEvent.SetChapter(-3, 5))
        assertEquals(PosStage.Failed, h.stage)
        assertNotNull(h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `navigation before chapter set rejects invalid`() {
        val h = ReadPosHost()
        assertEquals(PosStage.Empty, h.stage)
        h.dispatch(PosEvent.NextPage)
        h.dispatch(PosEvent.JumpPage(1))
        assertEquals(PosMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `set chapter resets in chapter page to zero`() {
        val h = hostWith(0, 5)
        h.dispatch(PosEvent.JumpPage(4))
        h.dispatch(PosEvent.SetChapter(3, 7))
        assertEquals(3, h.pos.chapterIndex)
        assertEquals(0, h.pos.pageInChapter)
        assertEquals(7, h.pos.pageCount)
    }

    @Test
    fun `four stages empty ready degraded failed`() {
        val empty = ReadPosHost()
        assertEquals(PosStage.Empty, empty.stage)

        val ready = hostWith(0, 4)
        assertEquals(PosStage.Ready, ready.stage)

        val degraded = ReadPosHost()
        degraded.dispatch(PosEvent.SetChapter(0, -2))
        assertEquals(PosStage.Degraded, degraded.stage)

        val failed = hostWith(0, 4)
        failed.dispatch(PosEvent.DataMissing("排版源断了"))
        assertEquals(PosStage.Failed, failed.stage)
        assertEquals("排版源断了", failed.reason)
    }

    @Test
    fun `data missing without prior chapter stays empty`() {
        val h = ReadPosHost()
        h.dispatch(PosEvent.DataMissing("章节清单没到"))
        assertEquals(PosStage.Empty, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = hostWith(0, 2)
        h.dispatch(PosEvent.NextPage)
        h.dispatch(PosEvent.NextPage)
        h.dispatch(PosEvent.JumpPage(99))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["clampedCount"])
        val empty = ReadPosStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `initial state is sentinel empty position`() {
        val h = ReadPosHost()
        assertEquals(-1, h.pos.chapterIndex)
        assertEquals(-1, h.pos.pageInChapter)
        assertEquals(PosState(-1, -1, 0), h.pos)
    }

    // 主路径：设章 + 翻一页 + 跳页三处合规步进各计一次成功，successCount=3。
    @Test
    fun `success count accumulates on accepted navigation events`() {
        val h = hostWith(0, 5)
        h.dispatch(PosEvent.NextPage)
        h.dispatch(PosEvent.JumpPage(3))
        assertEquals(3, h.stats.successCount)
        assertEquals(3, h.pos.pageInChapter)
    }

    // 边界：跳到当前所在页不动作，mark 仍 PLAIN，不累计成功。
    @Test
    fun `jump to current page is plain without success increment`() {
        val h = hostWith(0, 5)
        h.dispatch(PosEvent.JumpPage(0))
        assertEquals(PosMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.pos.pageInChapter)
    }
}
