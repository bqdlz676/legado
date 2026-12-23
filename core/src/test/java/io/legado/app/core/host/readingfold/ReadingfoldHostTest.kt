package io.legado.app.core.host.readingfold

import io.legado.app.core.host.readingfold.ReadingfoldEvent
import io.legado.app.core.host.readingfold.ReadingfoldHost
import io.legado.app.core.host.readingfold.ReadingfoldMark
import io.legado.app.core.host.readingfold.ReadingfoldStage
import io.legado.app.core.host.readingfold.ReadingfoldStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折页阅读状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingfoldHostTest {

    @Test
    fun `fresh host starts empty with one fold and zero lines`() {
        val h = ReadingfoldHost()
        assertEquals(ReadingfoldStage.Empty, h.stage)
        assertEquals(1, h.state.spec.folds)
        assertEquals(0, h.state.leftLines)
        assertEquals(0, h.state.rightLines)
    }

    @Test
    fun `set positive total lines becomes ready and columns sum to total`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(10))
        assertEquals(ReadingfoldStage.Ready, h.stage)
        assertEquals(10, h.state.leftLines + h.state.rightLines)
    }

    @Test
    fun `zero and negative total lines are rejected with empty columns`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(0))
        h.dispatch(ReadingfoldEvent.SetLines(-3))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ReadingfoldMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.leftLines)
        assertEquals(0, h.state.rightLines)
        assertEquals(ReadingfoldStage.Empty, h.stage)
    }

    @Test
    fun `folds below one and above four are clamped`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(8))
        h.dispatch(ReadingfoldEvent.SetFolds(0))
        assertEquals(1, h.state.spec.folds)
        h.dispatch(ReadingfoldEvent.SetFolds(9))
        assertEquals(4, h.state.spec.folds)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingfoldStage.Degraded, h.stage)
    }

    @Test
    fun `lines per fold rounds total up over folds`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(10))
        h.dispatch(ReadingfoldEvent.SetFolds(3))
        assertEquals(4, h.state.spec.linesPerFold)
    }

    @Test
    fun `flip swaps left and right columns`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(11))
        val beforeLeft = h.state.leftLines
        val beforeRight = h.state.rightLines
        h.dispatch(ReadingfoldEvent.Flip)
        assertEquals(beforeRight, h.state.leftLines)
        assertEquals(beforeLeft, h.state.rightLines)
        assertEquals(1, h.stats.flippedCount)
        assertEquals(ReadingfoldMark.FLIPPED, h.lastMark)
    }

    @Test
    fun `changing total remaps columns and degrades`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(10))
        h.dispatch(ReadingfoldEvent.SetLines(16))
        assertEquals(1, h.stats.remappedCount)
        assertEquals(ReadingfoldMark.REMAPPED, h.lastMark)
        assertEquals(ReadingfoldStage.Degraded, h.stage)
        assertEquals(16, h.state.leftLines + h.state.rightLines)
    }

    @Test
    fun `setting the same total does not remap`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(10))
        h.dispatch(ReadingfoldEvent.SetLines(10))
        assertEquals(0, h.stats.remappedCount)
        assertEquals(ReadingfoldMark.PLAIN, h.lastMark)
    }

    @Test
    fun `in range folds keep ready stage without clamp`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(12))
        h.dispatch(ReadingfoldEvent.SetFolds(2))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ReadingfoldStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty state`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(14))
        h.dispatch(ReadingfoldEvent.SetFolds(3))
        h.dispatch(ReadingfoldEvent.Reset)
        assertEquals(ReadingfoldStage.Empty, h.stage)
        assertEquals(1, h.state.spec.folds)
        assertEquals(0, h.state.leftLines)
        assertEquals(0, h.state.rightLines)
    }

    @Test
    fun `column sum stays invariant after folds and line changes`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(13))
        h.dispatch(ReadingfoldEvent.SetFolds(4))
        h.dispatch(ReadingfoldEvent.SetLines(21))
        assertEquals(21, h.state.leftLines + h.state.rightLines)
        h.dispatch(ReadingfoldEvent.Flip)
        assertEquals(21, h.state.leftLines + h.state.rightLines)
    }

    @Test
    fun `flip before lines set still counts flip with zero columns`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.Flip)
        assertEquals(1, h.stats.flippedCount)
        assertEquals(0, h.state.leftLines)
        assertEquals(0, h.state.rightLines)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingfoldHost()
        h.dispatch(ReadingfoldEvent.SetLines(10))
        h.dispatch(ReadingfoldEvent.Flip)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val emptySnap = ReadingfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
