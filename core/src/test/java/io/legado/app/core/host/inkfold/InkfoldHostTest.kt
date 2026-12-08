package io.legado.app.core.host.inkfold

import io.legado.app.core.host.inkfold.Fold
import io.legado.app.core.host.inkfold.InkfoldEvent
import io.legado.app.core.host.inkfold.InkfoldHost
import io.legado.app.core.host.inkfold.InkfoldMark
import io.legado.app.core.host.inkfold.InkfoldStage
import io.legado.app.core.host.inkfold.InkfoldStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨褶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfoldHostTest {

    private fun hostWithFolds(vararg folds: Fold): InkfoldHost {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.DataReady(folds.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with zero depth`() {
        val h = InkfoldHost()
        assertEquals(InkfoldStage.Empty, h.stage)
        assertEquals(0f, h.state.inkDepth, 1e-4f)
        assertTrue(h.state.folds.isEmpty())
    }

    @Test
    fun `two clean folds land ready and keep order`() {
        val h = hostWithFolds(Fold(0, 10f), Fold(1, 40f))
        assertEquals(InkfoldStage.Ready, h.stage)
        assertEquals(2, h.state.folds.size)
        assertEquals(0, h.state.folds[0].foldIndex)
    }

    @Test
    fun `depth averages per fold darkness`() {
        val h = hostWithFolds(Fold(0, 0f), Fold(1, 60f))
        assertEquals(0.3f, h.state.inkDepth, 1e-4f)
    }

    @Test
    fun `mid distance gives half darkness`() {
        val h = hostWithFolds(Fold(0, 30f))
        assertEquals(0.3f, h.state.inkDepth, 1e-4f)
    }

    @Test
    fun `duplicate index keeps first arrival and counts deduped`() {
        val h = hostWithFolds(Fold(0, 10f), Fold(0, 50f))
        assertEquals(1, h.state.folds.size)
        assertEquals(10f, h.state.folds[0].distanceMm, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(0.5f, h.state.inkDepth, 1e-4f)
        assertEquals(InkfoldMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `negative distance clamps to zero and counts clamped`() {
        val h = hostWithFolds(Fold(0, -5f))
        assertEquals(0f, h.state.folds[0].distanceMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfoldStage.Degraded, h.stage)
    }

    @Test
    fun `distance above sixty clamps to sixty and counts clamped`() {
        val h = hostWithFolds(Fold(0, 90f))
        assertEquals(60f, h.state.folds[0].distanceMm, 1e-4f)
        assertEquals(0f, h.state.inkDepth, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `empty fold list keeps depth zero and counts empty`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.DataReady(emptyList()))
        assertEquals(InkfoldStage.Empty, h.stage)
        assertEquals(0f, h.state.inkDepth, 1e-4f)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(InkfoldMark.EMPTY, h.lastMark)
    }

    @Test
    fun `set ink depth above max clamps to zero point six`() {
        val h = hostWithFolds(Fold(0, 30f))
        h.dispatch(InkfoldEvent.SetInkDepth(0.9f))
        assertEquals(0.6f, h.state.inkDepth, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfoldMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `set ink depth below min clamps to zero`() {
        val h = hostWithFolds(Fold(0, 30f))
        h.dispatch(InkfoldEvent.SetInkDepth(-0.2f))
        assertEquals(0f, h.state.inkDepth, 1e-4f)
        // DataReady 的 Fold(0,30) 未越界；仅 SetInkDepth(-0.2) 越界钳制一次 → clampedCount=1
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set ink depth allowed on empty host`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.SetInkDepth(0.42f))
        assertEquals(0.42f, h.state.inkDepth, 1e-4f)
        assertEquals(InkfoldStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithFolds(Fold(0, 10f), Fold(1, 40f))
        h.dispatch(InkfoldEvent.Reset)
        assertEquals(InkfoldStage.Empty, h.stage)
        assertTrue(h.state.folds.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite distance enters failed and later events are rejected`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.DataReady(listOf(Fold(0, Float.NaN))))
        assertEquals(InkfoldStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkfoldEvent.SetInkDepth(0.2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkfoldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite set depth enters failed`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.SetInkDepth(Float.POSITIVE_INFINITY))
        assertEquals(InkfoldStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithFolds(Fold(0, -5f), Fold(0, 20f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `second data ready replaces prior folds and depth`() {
        val h = hostWithFolds(Fold(0, 0f), Fold(1, 60f))
        assertEquals(0.3f, h.state.inkDepth, 1e-4f)
        h.dispatch(InkfoldEvent.DataReady(listOf(Fold(2, 30f))))
        assertEquals(1, h.state.folds.size)
        assertEquals(0.3f, h.state.inkDepth, 1e-4f)
    }

    @Test
    fun `failed reason names distance field`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.DataReady(listOf(Fold(0, Float.NaN))))
        assertTrue(h.reason!!.contains("距离"))
    }

    @Test
    fun `failed reason names depth field`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.SetInkDepth(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("积深"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfoldHost()
        h.dispatch(InkfoldEvent.DataReady(listOf(Fold(0, Float.NaN))))
        h.dispatch(InkfoldEvent.Reset)
        assertEquals(InkfoldStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkfoldMark.PLAIN, h.lastMark)
    }
}
