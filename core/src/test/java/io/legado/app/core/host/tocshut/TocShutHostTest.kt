package io.legado.app.core.host.tocshut

import io.legado.app.core.host.tocshut.ChapterNode
import io.legado.app.core.host.tocshut.ShutEvent
import io.legado.app.core.host.tocshut.ShutKind
import io.legado.app.core.host.tocshut.ShutMark
import io.legado.app.core.host.tocshut.ShutStage
import io.legado.app.core.host.tocshut.TocShutHost
import io.legado.app.core.host.tocshut.VolumeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录两级折叠状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TocShutHostTest {

    private fun host() = TocShutHost()

    private fun sample(): List<VolumeNode> = listOf(
        VolumeNode("卷一", listOf(ChapterNode("c0", "第一章"), ChapterNode("c1", "第二章"))),
        VolumeNode("卷二", listOf(ChapterNode("c2", "第三章"))),
    )

    @Test
    fun `set tree settles ready with every volume expanded`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample(), nowMs = 100L))
        assertEquals(ShutStage.Ready, h.stage)
        assertEquals(2, h.state.volumeCount)
        assertEquals(3, h.state.chapterCount)
        assertEquals(2, h.state.expandedVolumes.size)
        assertEquals(5, h.state.rows.size)
    }

    @Test
    fun `visible rows carry indent level and chapter offset`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        assertEquals(0, h.state.rows[0].indent)
        assertEquals(-1, h.state.rows[0].chapterOffset)
        assertEquals(ShutKind.VOLUME, h.state.rows[0].kind)
        assertEquals(1, h.state.rows[1].indent)
        assertEquals(0, h.state.rows[1].chapterOffset)
        assertEquals(1, h.state.rows[2].indent)
        assertEquals(1, h.state.rows[2].chapterOffset)
        assertEquals(1, h.state.rows[4].indent)
        assertEquals(0, h.state.rows[4].chapterOffset)
    }

    @Test
    fun `collapse volume hides its chapter rows`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.CollapseVolume(0))
        assertEquals(1, h.state.expandedVolumes.size)
        assertEquals(3, h.state.rows.size)
        assertEquals("vol-0", h.state.rows[0].rowId)
        assertEquals("vol-1", h.state.rows[1].rowId)
        assertEquals("c2", h.state.rows[2].rowId)
    }

    @Test
    fun `expand collapsed volume restores its chapter rows`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.CollapseVolume(0))
        h.dispatch(ShutEvent.ExpandVolume(0))
        assertEquals(2, h.state.expandedVolumes.size)
        assertEquals(5, h.state.rows.size)
    }

    @Test
    fun `locate chapter expands its own volume and marks current row`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.CollapseVolume(0))
        h.dispatch(ShutEvent.CollapseVolume(1))
        h.dispatch(ShutEvent.LocateChapter(2))
        assertTrue(h.state.expandedVolumes.contains(1))
        assertEquals("c2", h.state.currentRowId)
    }

    @Test
    fun `locate first chapter resolves volume index and offset`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.LocateChapter(0))
        assertEquals("c0", h.state.currentRowId)
        val row = h.state.rows.first { it.rowId == "c0" }
        assertEquals(0, row.volumeIndex)
        assertEquals(0, row.chapterOffset)
    }

    @Test
    fun `locate negative index invalid keeps prior current row`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.LocateChapter(1))
        h.dispatch(ShutEvent.LocateChapter(-1))
        assertEquals(ShutMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("c1", h.state.currentRowId)
    }

    @Test
    fun `locate over range index invalid`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.LocateChapter(99))
        assertEquals(ShutMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("", h.state.currentRowId)
    }

    @Test
    fun `expand out of range volume invalid`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.ExpandVolume(7))
        assertEquals(ShutMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `collapse out of range volume invalid`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(sample()))
        h.dispatch(ShutEvent.CollapseVolume(-2))
        assertEquals(ShutMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `duplicate chapter id degrades and keeps first occurrence`() {
        val h = host()
        val raw = listOf(
            VolumeNode("卷一", listOf(ChapterNode("dup", "旧标题"), ChapterNode("c1", "第二章"))),
            VolumeNode("卷二", listOf(ChapterNode("dup", "新标题"))),
        )
        h.dispatch(ShutEvent.SetTree(raw))
        assertEquals(ShutStage.Degraded, h.stage)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(2, h.state.chapterCount)
    }

    @Test
    fun `empty tree settles empty`() {
        val h = host()
        h.dispatch(ShutEvent.SetTree(emptyList()))
        assertEquals(ShutStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(ShutEvent.DataMissing("toc offline", nowMs = 7L))
        assertEquals(ShutStage.Failed, h.stage)
        assertEquals("toc offline", h.reason)
        assertEquals(ShutMark.INVALID, h.lastMark)
    }

    @Test
    fun `fresh host before any event is empty`() {
        val h = host()
        assertEquals(ShutStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
        assertEquals("", h.state.currentRowId)
    }
}
