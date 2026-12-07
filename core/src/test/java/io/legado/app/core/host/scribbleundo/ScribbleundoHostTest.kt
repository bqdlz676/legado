package io.legado.app.core.host.scribbleundo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撤销栈单测：逐条对照派单判据，断言均为具体值——改坏栈序、撤销 / 重做标志口径即变红。
 */
class ScribbleundoHostTest {

    private fun host() = ScribbleundoHost()

    @Test
    fun `push three strokes reports count and flags`() {
        val h = host()
        h.push(10, 3)
        h.push(11, 4)
        val r = h.push(12, 5)
        assertEquals(3, r.report.currentCount)
        assertTrue(r.report.undoable)
        assertFalse(r.report.redoable)
        assertEquals(-1, r.report.lastUndoneId)
        assertEquals(3, r.report.totalPushed)
        assertEquals(UndoStage.Ready, h.stage())
    }

    @Test
    fun `undo moves top to redo and records id`() {
        val h = host()
        h.push(10, 3)
        h.push(11, 4)
        h.push(12, 5)
        val r = h.undo()
        assertEquals(2, r.report.currentCount)
        assertTrue(r.report.redoable)
        assertEquals(12, r.report.lastUndoneId)
        assertEquals(UndoStage.Degraded, h.stage())
    }

    @Test
    fun `redo restores top and keeps undone id`() {
        val h = host()
        h.push(10, 3)
        h.push(11, 4)
        h.push(12, 5)
        h.undo()
        val r = h.redo()
        assertEquals(3, r.report.currentCount)
        assertFalse(r.report.redoable)
        assertEquals(12, r.report.lastUndoneId)
        assertEquals(UndoStage.Ready, h.stage())
    }

    @Test
    fun `push clears redo branch`() {
        val h = host()
        h.push(10, 3)
        h.push(11, 4)
        h.undo()
        val r = h.push(12, 5)
        assertEquals(2, r.report.currentCount)
        assertFalse(r.report.redoable)
        assertEquals(11, r.report.lastUndoneId)
    }

    @Test
    fun `undo on empty reports no undo`() {
        val h = host()
        val r = h.undo()
        assertEquals(UndoMark.NO_UNDO, r.mark)
        assertEquals(0, r.report.currentCount)
        assertFalse(r.report.undoable)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `redo on empty reports no redo`() {
        val h = host()
        val r = h.redo()
        assertEquals(UndoMark.NO_REDO, r.mark)
        assertFalse(r.report.redoable)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `negative stroke id fails`() {
        val h = host()
        val r = h.push(-1, 3)
        assertEquals(UndoMark.INVALID, r.mark)
        assertEquals(UndoStage.Failed, h.stage())
        assertEquals(0, h.state().report.currentCount)
    }

    @Test
    fun `negative point count fails`() {
        val h = host()
        val r = h.push(1, -1)
        assertEquals(UndoMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun ` undo redo preserves stroke order`() {
        val h = host()
        h.push(1, 2)
        h.push(2, 3)
        h.undo()
        val r = h.redo()
        assertEquals(2, r.report.currentCount)
        assertTrue(r.report.undoable)
    }

    @Test
    fun `multiple undos record latest undone id`() {
        val h = host()
        h.push(1, 2)
        h.push(2, 3)
        h.push(3, 4)
        h.undo()
        val r = h.undo()
        assertEquals(1, r.report.currentCount)
        assertEquals(2, r.report.lastUndoneId)
        assertTrue(r.report.redoable)
    }

    @Test
    fun `zero point count push allowed`() {
        val h = host()
        val r = h.push(7, 0)
        assertEquals(UndoMark.OK, r.mark)
        assertEquals(1, r.report.currentCount)
    }

    @Test
    fun `reset clears stacks`() {
        val h = host()
        h.push(1, 2)
        h.undo()
        h.accept(UndoEvent.Reset)
        assertEquals(UndoStage.Empty, h.stage())
        assertEquals(0, h.state().report.currentCount)
        assertEquals(-1, h.state().report.lastUndoneId)
    }

    @Test
    fun `stats record push undo redo no undo no redo invalid`() {
        val h = host()
        h.push(1, 1)
        h.push(2, 2)
        h.undo()
        h.redo()
        h.undo()
        h.undo()
        h.undo()
        h.redo()
        h.redo()
        h.redo()
        h.push(-1, 0)
        val snap = h.stats().snapshot()
        assertEquals(2, snap["pushes"])
        assertEquals(3, snap["undos"])
        assertEquals(3, snap["redos"])
        assertEquals(1, snap["noUndo"])
        assertEquals(1, snap["noRedo"])
        assertEquals(1, snap["invalid"])
    }
}
