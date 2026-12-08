package io.legado.app.core.host.readrestore

import io.legado.app.core.host.readrestore.ReadRestoreHost
import io.legado.app.core.host.readrestore.ReadRestoreStats
import io.legado.app.core.host.readrestore.RestoreEvent
import io.legado.app.core.host.readrestore.RestoreMark
import io.legado.app.core.host.readrestore.RestoreStage
import io.legado.app.core.host.readrestore.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 恢复 / 撤销状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏行为即变红。
 */
class ReadRestoreHostTest {

    private fun snap(book: String, chapter: Int, page: Int, ms: Long) =
        Snapshot(bookId = book, chapterIndex = chapter, pageInChapter = page, atMs = ms)

    @Test
    fun `save sets current with empty undo depth`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 3, 1000)))
        assertEquals("b1", h.state.current!!.bookId)
        assertEquals(0, h.state.undoDepth)
        assertEquals(RestoreStage.Ready, h.stage)
    }

    @Test
    fun `second save pushes previous onto undo stack`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 3, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 1, 2, 2000)))
        assertEquals(1, h.state.undoDepth)
        assertEquals(0, h.state.undoStack[0].chapterIndex)
    }

    @Test
    fun `undo pops previous snapshot back to current`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 3, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 1, 2, 2000)))
        h.dispatch(RestoreEvent.Undo)
        assertEquals(0, h.state.current!!.chapterIndex)
        assertEquals(3, h.state.current!!.pageInChapter)
        assertEquals(0, h.state.undoDepth)
    }

    @Test
    fun `undo on empty stack rejected without crash`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Undo)
        assertEquals(RestoreMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertNull(h.state.current)
    }

    @Test
    fun `stack beyond depth cap evicts oldest and degrades`() {
        val h = ReadRestoreHost()
        repeat(ReadRestoreHost.MAX_DEPTH + 2) { i ->
            h.dispatch(RestoreEvent.Save(snap("b1", i, 0, (i + 1).toLong())))
        }
        assertEquals(ReadRestoreHost.MAX_DEPTH, h.state.undoDepth)
        assertEquals(1, h.stats.evictedCount)
        assertEquals(RestoreStage.Degraded, h.stage)
        // 最旧的第 0 章已被逐出，栈底应是第 1 章。
        assertEquals(1, h.state.undoStack.first().chapterIndex)
        assertEquals(ReadRestoreHost.MAX_DEPTH + 1, h.state.current!!.chapterIndex)
    }

    @Test
    fun `consecutive same spot save dedupes and refreshes timestamp`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 2, 5, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 2, 5, 5000)))
        assertEquals(RestoreMark.DEDUPED, h.lastMark)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(0, h.state.undoDepth)
        assertEquals(5000L, h.state.current!!.atMs)
    }

    @Test
    fun `switch book clears undo stack and swaps current`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 1, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 1, 1, 2000)))
        h.dispatch(RestoreEvent.Save(snap("b2", 0, 0, 3000)))
        h.dispatch(RestoreEvent.SwitchBook("b2"))
        assertEquals(RestoreMark.CLEARED, h.lastMark)
        assertEquals(1, h.stats.clearedCount)
        assertEquals(0, h.state.undoDepth)
        assertEquals("b2", h.state.current!!.bookId)
    }

    @Test
    fun `restore known book recalls latest snapshot`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 1, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b2", 4, 2, 2000)))
        h.dispatch(RestoreEvent.Restore("b1"))
        assertEquals("b1", h.state.current!!.bookId)
        assertEquals(0, h.state.current!!.chapterIndex)
        assertEquals(RestoreStage.Ready, h.stage)
    }

    @Test
    fun `restore unknown book yields null current and empty`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 1, 1000)))
        h.dispatch(RestoreEvent.Restore("nope"))
        assertNull(h.state.current)
        assertEquals(RestoreStage.Empty, h.stage)
        assertEquals(RestoreMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `switch to unknown book clears stack and nulls current`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 1, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 2, 1, 2000)))
        h.dispatch(RestoreEvent.SwitchBook("ghost"))
        assertNull(h.state.current)
        assertEquals(0, h.state.undoDepth)
        assertEquals(1, h.stats.clearedCount)
        assertEquals(RestoreStage.Empty, h.stage)
    }

    @Test
    fun `four stages ready degraded empty failed`() {
        val ready = ReadRestoreHost()
        ready.dispatch(RestoreEvent.Save(snap("b1", 0, 0, 1L)))
        assertEquals(RestoreStage.Ready, ready.stage)

        val degraded = ReadRestoreHost()
        repeat(ReadRestoreHost.MAX_DEPTH + 2) { i ->
            degraded.dispatch(RestoreEvent.Save(snap("b1", i, 0, (i + 1).toLong())))
        }
        assertEquals(RestoreStage.Degraded, degraded.stage)

        val empty = ReadRestoreHost()
        assertEquals(RestoreStage.Empty, empty.stage)

        val failed = ReadRestoreHost()
        failed.dispatch(RestoreEvent.Save(snap("b1", 0, 0, 1L)))
        failed.dispatch(RestoreEvent.DataMissing("存档目录不可读"))
        assertEquals(RestoreStage.Failed, failed.stage)
        assertEquals("存档目录不可读", failed.reason)
    }

    @Test
    fun `data missing without record stays empty`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.DataMissing("存档没到"))
        assertEquals(RestoreStage.Empty, h.stage)
    }

    @Test
    fun `blank book id save rejected invalid`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("  ", 0, 0, 1L)))
        assertEquals(RestoreMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertNull(h.state.current)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 0, 1L)))
        h.dispatch(RestoreEvent.Undo)
        h.dispatch(RestoreEvent.Undo)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 首存 current 为空、不压栈，连续两次 Undo 栈空各被拒一次。
        assertEquals(2, snap["rejectedCount"])
        val empty = ReadRestoreStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `restore after switch cannot reach old book`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 3, 1, 1000)))
        h.dispatch(RestoreEvent.SwitchBook("b2"))
        h.dispatch(RestoreEvent.Restore("b1"))
        assertNull(h.state.current)
        assertEquals(RestoreStage.Empty, h.stage)
    }

    // 主路径：两次不同位置保存各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted saves`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 3, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b1", 1, 2, 2000)))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：取回栈内非当前册命中后从栈弹出，栈深减一，current 落回该书。
    @Test
    fun `restore from stack pops matched snapshot`() {
        val h = ReadRestoreHost()
        h.dispatch(RestoreEvent.Save(snap("b1", 0, 1, 1000)))
        h.dispatch(RestoreEvent.Save(snap("b2", 4, 2, 2000)))
        h.dispatch(RestoreEvent.Restore("b1"))
        assertEquals("b1", h.state.current!!.bookId)
        assertEquals(0, h.state.undoDepth)
        assertEquals(RestoreStage.Ready, h.stage)
    }
}
