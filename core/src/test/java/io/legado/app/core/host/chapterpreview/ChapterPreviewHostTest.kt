package io.legado.app.core.host.chapterpreview

import io.legado.app.core.host.chapterpreview.ChapterPreviewEvent
import io.legado.app.core.host.chapterpreview.ChapterPreviewHost
import io.legado.app.core.host.chapterpreview.ChapterPreviewMark
import io.legado.app.core.host.chapterpreview.ChapterPreviewStage
import io.legado.app.core.host.chapterpreview.PreviewEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节预览状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM 固定数据，不读系统时钟。
 */
class ChapterPreviewHostTest {

    private fun entry(index: Int, title: String = "第${index}章", snippet: String = "摘要$index"): PreviewEntry =
        PreviewEntry(index = index, title = title, snippet = snippet)

    @Test
    fun `fresh host starts empty`() {
        val h = ChapterPreviewHost()
        assertEquals(ChapterPreviewStage.Empty, h.stage)
        assertEquals(-1, h.state.currentIndex)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data ready sorts entries by index ascending`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(3), entry(1), entry(2))))
        assertEquals(listOf(1, 2, 3), h.state.entries.map { it.index })
        assertEquals(ChapterPreviewStage.Ready, h.stage)
    }

    @Test
    fun `duplicate index keeps first arrival and counts deduped`() {
        val h = ChapterPreviewHost()
        h.dispatch(
            ChapterPreviewEvent.DataReady(
                listOf(entry(2, "二章"), entry(2, "重复章"), entry(1, "一章")),
            ),
        )
        assertEquals(listOf(1, 2), h.state.entries.map { it.index })
        assertEquals("二章", h.state.entries.first { it.index == 2 }.title)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ChapterPreviewMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `blank title and snippet fall back without dropping entry`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1, title = "  ", snippet = ""))))
        assertEquals(1, h.state.entries.size)
        assertEquals("（无标题）", h.state.entries.first().title)
        assertEquals("（无摘要）", h.state.entries.first().snippet)
        assertEquals(1, h.stats.filledCount)
        assertEquals(ChapterPreviewStage.Degraded, h.stage)
    }

    @Test
    fun `current index initializes to first entry index`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(5), entry(7), entry(9))))
        assertEquals(5, h.state.currentIndex)
    }

    @Test
    fun `select valid index moves selection`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2), entry(3))))
        h.dispatch(ChapterPreviewEvent.Select(3))
        assertEquals(3, h.state.currentIndex)
    }

    @Test
    fun `select unknown index is rejected`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2))))
        h.dispatch(ChapterPreviewEvent.Select(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.state.currentIndex)
        assertEquals(ChapterPreviewMark.REJECTED, h.lastMark)
    }

    @Test
    fun `next advances to following entry`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2), entry(3))))
        h.dispatch(ChapterPreviewEvent.Next)
        assertEquals(2, h.state.currentIndex)
        h.dispatch(ChapterPreviewEvent.Next)
        assertEquals(3, h.state.currentIndex)
    }

    @Test
    fun `next at last entry is noop`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2))))
        h.dispatch(ChapterPreviewEvent.Next)
        h.dispatch(ChapterPreviewEvent.Next)
        assertEquals(2, h.state.currentIndex)
        assertEquals(1, h.stats.noopCount)
        assertEquals(ChapterPreviewMark.NOOP, h.lastMark)
    }

    @Test
    fun `prev moves back to previous entry`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2), entry(3))))
        h.dispatch(ChapterPreviewEvent.Select(3))
        h.dispatch(ChapterPreviewEvent.Prev)
        assertEquals(2, h.state.currentIndex)
    }

    @Test
    fun `prev at first entry is noop`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2))))
        h.dispatch(ChapterPreviewEvent.Prev)
        assertEquals(1, h.state.currentIndex)
        assertEquals(1, h.stats.noopCount)
    }

    @Test
    fun `select on empty list is rejected`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.Select(1))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(-1, h.state.currentIndex)
    }

    @Test
    fun `next on empty list is rejected`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.Next)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `prev on empty list is rejected`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.Prev)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `single entry next and prev are noop`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(4))))
        h.dispatch(ChapterPreviewEvent.Next)
        h.dispatch(ChapterPreviewEvent.Prev)
        assertEquals(4, h.state.currentIndex)
        assertEquals(2, h.stats.noopCount)
    }

    @Test
    fun `empty data ready leaves empty state`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(emptyList()))
        assertEquals(ChapterPreviewStage.Empty, h.stage)
        assertEquals(-1, h.state.currentIndex)
    }

    @Test
    fun `reset clears entries and selection`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1), entry(2))))
        h.dispatch(ChapterPreviewEvent.Reset)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(-1, h.state.currentIndex)
        assertEquals(ChapterPreviewStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ChapterPreviewHost()
        h.dispatch(ChapterPreviewEvent.DataReady(listOf(entry(1))))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["dedupedCount"])
        assertEquals(0, snap["filledCount"])
        assertEquals(0, snap["noopCount"])
        assertEquals(0, snap["rejectedCount"])
    }
}
