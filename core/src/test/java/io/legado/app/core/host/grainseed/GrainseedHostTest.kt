package io.legado.app.core.host.grainseed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 扰动布点单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 扰动取值 −50..50；平方均值 = 扰动平方和 整除 格数；同种子同网格可复现。
 */
class GrainseedHostTest {

    private fun host() = GrainseedHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.cellCount)
        assertEquals(0, h.state.squareMean)
        assertEquals(0, h.state.zeroCellCount)
        assertEquals(0, h.valueAt(0, 0))
        assertEquals(GrainseedStage.Empty, h.stage)
        assertEquals(GrainseedMark.PLAIN, h.lastMark)
    }

    @Test
    fun `same seed reproduces identical grid`() {
        val a = host()
        val b = host()
        a.seed(seed = 7L, cols = 3, rows = 3, nowMs = 0L)
        b.seed(seed = 7L, cols = 3, rows = 3, nowMs = 0L)
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                assertEquals(a.valueAt(c, r), b.valueAt(c, r))
            }
        }
        assertEquals(a.state.squareMean, b.state.squareMean)
        assertEquals(a.state.zeroCellCount, b.state.zeroCellCount)
    }

    @Test
    fun `every cell disturbance stays in range`() {
        val h = host()
        h.seed(seed = 11L, cols = 5, rows = 5, nowMs = 0L)
        for (r in 0 until 5) {
            for (c in 0 until 5) {
                val v = h.valueAt(c, r)
                assertTrue(v >= -50 && v <= 50)
            }
        }
    }

    @Test
    fun `square mean matches recomputed grid`() {
        val h = host()
        h.seed(seed = 21L, cols = 4, rows = 4, nowMs = 0L)
        var sumSq = 0L
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                val v = h.valueAt(c, r)
                sumSq += v.toLong() * v.toLong()
            }
        }
        assertEquals(16, h.state.cellCount)
        assertEquals((sumSq / 16L).toInt(), h.state.squareMean)
    }

    @Test
    fun `zero cell count matches recomputed grid`() {
        val h = host()
        h.seed(seed = 33L, cols = 4, rows = 4, nowMs = 0L)
        var zeros = 0
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                if (h.valueAt(c, r) == 0) zeros++
            }
        }
        assertEquals(zeros, h.state.zeroCellCount)
    }

    @Test
    fun `different seeds produce different grids`() {
        val a = host()
        val b = host()
        a.seed(seed = 1L, cols = 4, rows = 4, nowMs = 0L)
        b.seed(seed = 2L, cols = 4, rows = 4, nowMs = 0L)
        var differs = false
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                if (a.valueAt(c, r) != b.valueAt(c, r)) differs = true
            }
        }
        assertTrue(differs)
        assertNotEquals(a.state.squareMean, b.state.squareMean)
    }

    @Test
    fun `cell count equals cols times rows`() {
        val h = host()
        h.seed(seed = 5L, cols = 6, rows = 7, nowMs = 0L)
        assertEquals(42, h.state.cellCount)
        assertEquals(6, h.state.cols)
        assertEquals(7, h.state.rows)
    }

    @Test
    fun `zero cols fails invalid`() {
        val h = host()
        h.seed(seed = 5L, cols = 0, rows = 4, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GrainseedMark.INVALID, h.lastMark)
        assertEquals(GrainseedStage.Failed, h.stage)
    }

    @Test
    fun `zero rows fails invalid`() {
        val h = host()
        h.seed(seed = 5L, cols = 4, rows = 0, nowMs = 0L)
        assertEquals(GrainseedMark.INVALID, h.lastMark)
        assertEquals(GrainseedStage.Failed, h.stage)
    }

    @Test
    fun `cols above max dim fails invalid`() {
        val h = host()
        h.seed(seed = 5L, cols = 65, rows = 4, nowMs = 0L)
        assertEquals("dim-out-of-range", h.lastHint)
        assertEquals(GrainseedStage.Failed, h.stage)
    }

    @Test
    fun `rows above max dim fails invalid`() {
        val h = host()
        h.seed(seed = 5L, cols = 4, rows = 65, nowMs = 0L)
        assertEquals(GrainseedMark.INVALID, h.lastMark)
        assertEquals(GrainseedStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.seed(seed = 5L, cols = 4, rows = 4, nowMs = -1L)
        assertEquals(GrainseedMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(GrainseedStage.Failed, h.stage)
    }

    @Test
    fun `negative seed is accepted`() {
        val h = host()
        h.seed(seed = -7L, cols = 3, rows = 3, nowMs = 0L)
        assertEquals(-7L, h.state.seed)
        assertTrue(h.stage != GrainseedStage.Failed)
    }

    @Test
    fun `one by one grid mean equals squared single value`() {
        val h = host()
        h.seed(seed = 9L, cols = 1, rows = 1, nowMs = 0L)
        val v = h.valueAt(0, 0)
        assertEquals(1, h.state.cellCount)
        assertEquals(v * v, h.state.squareMean)
    }

    @Test
    fun `reorder flag follows integer rule`() {
        val h = host()
        h.seed(seed = 13L, cols = 5, rows = 5, nowMs = 0L)
        val bySpread = h.state.squareMean > 128
        val byZeros = h.state.zeroCellCount * 4 > h.state.cellCount
        assertEquals(bySpread || byZeros, h.state.reorderNeeded)
    }

    @Test
    fun `reset clears stored grid`() {
        val h = host()
        h.seed(seed = 9L, cols = 3, rows = 3, nowMs = 0L)
        h.dispatch(GrainseedEvent.Reset)
        assertEquals(0, h.valueAt(0, 0))
        assertEquals(0, h.state.cellCount)
        assertEquals(GrainseedStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.seed(seed = 5L, cols = 4, rows = 4, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；直接调 seed 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(h.state.reorderNeeded, snap["clampedCount"]!! > 0)
    }

    // 边界 · 列行恰为上界 64 仍合法布点。
    @Test
    fun `dimensions at upper bound sixty four accepted`() {
        val h = host()
        h.seed(seed = 5L, cols = 64, rows = 64, nowMs = 0L)
        assertEquals(4096, h.state.cellCount)
        assertTrue(h.stage != GrainseedStage.Failed)
    }

    // 边界 · 列行越界取值返回 0，不抛异常。
    @Test
    fun `out of range cell reads zero`() {
        val h = host()
        h.seed(seed = 5L, cols = 3, rows = 3, nowMs = 0L)
        assertEquals(0, h.valueAt(-1, 0))
        assertEquals(0, h.valueAt(3, 0))
        assertEquals(0, h.valueAt(0, 3))
    }
}
