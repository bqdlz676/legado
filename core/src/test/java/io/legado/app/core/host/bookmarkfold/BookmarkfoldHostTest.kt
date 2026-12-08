package io.legado.app.core.host.bookmarkfold

import io.legado.app.core.host.bookmarkfold.BookmarkfoldHost
import io.legado.app.core.host.bookmarkfold.FoldEvent
import io.legado.app.core.host.bookmarkfold.FoldMark
import io.legado.app.core.host.bookmarkfold.FoldStage
import io.legado.app.core.host.bookmarkfold.FoldVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签折叠单测：正例（同章近距并组）/ 边界（阈值相等、跨章）/ 非法（负偏移、负章节、空 id）三类齐，
 * 断言均为具体值——改坏行为即变红。
 */
class BookmarkfoldHostTest {

    private fun host() = BookmarkfoldHost()

    private fun mark(id: String, chapter: Int, offset: Int, note: String? = null) =
        FoldMark(id = id, chapterIndex = chapter, offset = offset, note = note)

    @Test
    fun `ready keeps single bookmark at its offset`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10))))
        assertEquals(FoldStage.Ready, h.stage)
        assertEquals(1, h.state.groups.size)
        assertEquals(10, h.state.groups.single().anchorOffset)
        assertEquals(1, h.state.groups.single().memberCount)
    }

    @Test
    fun `two within threshold fold and keep earliest offset`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 30), mark("b2", 0, 10))))
        assertEquals(FoldStage.Degraded, h.stage)
        assertEquals(1, h.state.groups.size)
        assertEquals(10, h.state.groups.single().anchorOffset)
        assertEquals(2, h.state.groups.single().memberCount)
        assertEquals(1, h.stats.absorbedCount)
        assertEquals(1, h.stats.foldedGroupCount)
    }

    @Test
    fun `distance equal threshold does not fold`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 0), mark("b2", 0, BookmarkfoldHost.DEFAULT_THRESHOLD))))
        assertEquals(FoldStage.Ready, h.stage)
        assertEquals(2, h.state.groups.size)
        assertEquals(0, h.stats.absorbedCount)
    }

    @Test
    fun `beyond threshold stays separate`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 0), mark("b2", 0, 200))))
        assertEquals(2, h.state.groups.size)
        assertEquals(0, h.state.groups[0].anchorOffset)
        assertEquals(200, h.state.groups[1].anchorOffset)
    }

    @Test
    fun `different chapters never fold`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10), mark("b2", 1, 10))))
        assertEquals(FoldStage.Ready, h.stage)
        assertEquals(2, h.state.groups.size)
    }

    @Test
    fun `invalid negative offset dropped counted invalid`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, -5))))
        assertEquals(FoldStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `invalid negative chapter dropped`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", -1, 10))))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `blank id dropped invalid`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("  ", 0, 10), mark("b2", 0, 10))))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.groups.size)
        assertEquals(FoldVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `folded group member ids sorted`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b", 0, 20), mark("a", 0, 10))))
        assertEquals(listOf("a", "b"), h.state.groups.single().memberIds)
    }

    @Test
    fun `empty input settles empty`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(emptyList()))
        assertEquals(FoldStage.Empty, h.stage)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(FoldEvent.DataMissing("bookmarks offline"))
        assertEquals(FoldStage.Failed, h.stage)
        assertEquals("bookmarks offline", h.reason)
        assertEquals(FoldVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears groups and restores default threshold`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10), mark("b2", 0, 30))))
        h.dispatch(FoldEvent.Reset)
        assertEquals(FoldStage.Empty, h.stage)
        assertTrue(h.state.groups.isEmpty())
        assertEquals(BookmarkfoldHost.DEFAULT_THRESHOLD, h.state.threshold)
    }

    @Test
    fun `anchor note kept on folded group`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 30, "晚到"), mark("b2", 0, 10, "最早注"))))
        assertEquals("最早注", h.state.groups.single().note)
    }

    @Test
    fun `greedy chain clusters three bookmarks around anchor`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("c", 0, 100), mark("a", 0, 5), mark("b", 0, 60))))
        assertEquals(1, h.state.groups.size)
        assertEquals(3, h.state.groups.single().memberCount)
        assertEquals(5, h.state.groups.single().anchorOffset)
    }

    @Test
    fun `groups sorted by chapter then anchor offset`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("c", 2, 40), mark("a", 0, 30), mark("b", 0, 10))))
        val order = h.state.groups.map { it.chapterIndex to it.anchorOffset }
        // threshold=120，章内 offset 差 20 < 120 并入同一组，锚点取最早 offset=10（Host:119-141, :163），故 (0,30) 为组成员、不独立成组
        assertEquals(listOf(0 to 10, 2 to 40), order)
    }

    @Test
    fun `blank note normalized to null`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10, "   "))))
        assertNull(h.state.groups.single().note)
    }

    @Test
    fun `clean ready counters except eventTotal are zero`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["foldedGroupCount"])
        assertEquals(0, snap["absorbedCount"])
        assertEquals(1, snap["groupCount"])
        assertEquals(FoldStage.Ready, h.stage)
    }

    @Test
    fun `missing state resets to empty and clears reason`() {
        val h = host()
        h.dispatch(FoldEvent.DataMissing("bookmarks offline"))
        h.dispatch(FoldEvent.Reset)
        assertEquals(FoldStage.Empty, h.stage)
        assertNull(h.reason)
        assertEquals(FoldVerdict.PLAIN, h.lastMark)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `reset retains accumulated counters`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(mark("b1", 0, 10), mark("b2", 0, 30))))
        h.dispatch(FoldEvent.Reset)
        assertTrue(h.state.groups.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.absorbedCount)
        assertEquals(1, h.stats.foldedGroupCount)
    }
}
