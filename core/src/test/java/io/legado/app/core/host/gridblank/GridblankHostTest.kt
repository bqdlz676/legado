package io.legado.app.core.host.gridblank

import io.legado.app.core.host.gridblank.GridblankHost
import io.legado.app.core.host.gridblank.GridblankInput
import io.legado.app.core.host.gridblank.GridblankResult
import io.legado.app.core.host.gridblank.GridblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 方格空态诊断单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GridblankHostTest {

    private fun input(side: Int, pageWidth: Int, pageHeight: Int, depth: Int): GridblankInput =
        GridblankInput(side, pageWidth, pageHeight, depth, nowMs = 1765123200000L)

    @Test
    fun `all positive inputs land ready with ok keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, 12, 15, 2))
        assertTrue(r is GridblankResult.Ready)
        assertEquals(GridblankHost.KEY_OK_TITLE, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_NONE, h.suggestionOf(r))
        assertFalse(h.hasAction(r))
    }

    @Test
    fun `side zero lands empty with side zero keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(0, 12, 15, 2))
        assertTrue(r is GridblankResult.Empty)
        assertEquals(GridblankHost.KEY_SIDE_ZERO, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_SIDE_ZERO, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `page width zero lands empty with page illegal keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, 0, 15, 2))
        assertTrue(r is GridblankResult.Empty)
        assertEquals(GridblankHost.KEY_PAGE_ILLEGAL, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_PAGE_ILLEGAL, h.suggestionOf(r))
    }

    @Test
    fun `page height zero lands empty with page illegal keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, 12, 0, 2))
        assertTrue(r is GridblankResult.Empty)
        assertEquals(GridblankHost.KEY_PAGE_ILLEGAL, h.reasonOf(r))
    }

    @Test
    fun `depth zero lands empty with depth zero keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, 12, 15, 0))
        assertTrue(r is GridblankResult.Empty)
        assertEquals(GridblankHost.KEY_DEPTH_ZERO, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_DEPTH_ZERO, h.suggestionOf(r))
    }

    @Test
    fun `negative side enters failed with code one`() {
        val h = GridblankHost()
        val r = h.diagnose(input(-1, 12, 15, 2))
        assertTrue(r is GridblankResult.Failed)
        assertEquals(GridblankHost.CODE_NEGATIVE, h.codeOf(r))
        assertEquals(GridblankHost.KEY_NEGATIVE, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_NEGATIVE, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `negative page width enters failed`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, -4, 15, 2))
        assertTrue(r is GridblankResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `negative depth enters failed`() {
        val h = GridblankHost()
        val r = h.diagnose(input(3, 12, 15, -2))
        assertTrue(r is GridblankResult.Failed)
        assertEquals(GridblankHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `side wider than page width degrades with oversize keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(20, 12, 15, 2))
        assertTrue(r is GridblankResult.Degraded)
        assertEquals(GridblankHost.KEY_OVERSIZE, h.reasonOf(r))
        assertEquals(GridblankHost.SUG_SHRINK, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `side taller than page height degrades with oversize keys`() {
        val h = GridblankHost()
        val r = h.diagnose(input(10, 12, 8, 2))
        assertTrue(r is GridblankResult.Degraded)
        assertEquals(GridblankHost.KEY_OVERSIZE, h.reasonOf(r))
    }

    @Test
    fun `reason of ready returns title key`() {
        val h = GridblankHost()
        val r = h.diagnose(input(4, 12, 12, 3))
        assertEquals(GridblankHost.KEY_OK_TITLE, h.reasonOf(r))
    }

    @Test
    fun `suggestion of ready carries none key`() {
        val h = GridblankHost()
        val r = h.diagnose(input(4, 12, 12, 3))
        assertEquals(GridblankHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp without clock`() {
        val h = GridblankHost()
        val r = h.diagnose(input(4, 12, 12, 3))
        assertEquals(1765123200000L, h.snapshotMs(r))
    }

    @Test
    fun `stats of maps ready and merge sums buckets`() {
        val h = GridblankHost()
        val ready = h.diagnose(input(4, 12, 12, 3))
        val empty = h.diagnose(input(0, 12, 12, 3))
        val a = GridblankStats.of(ready)
        val b = GridblankStats.of(empty)
        val merged = GridblankStats.merge(a, b)
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(2, merged.total)
    }

    @Test
    fun `three empty states carry distinct reason keys`() {
        val h = GridblankHost()
        val sideZero = h.reasonOf(h.diagnose(input(0, 12, 12, 3)))
        val pageIllegal = h.reasonOf(h.diagnose(input(3, 0, 12, 3)))
        val depthZero = h.reasonOf(h.diagnose(input(3, 12, 12, 0)))
        assertEquals(sideZero, GridblankHost.KEY_SIDE_ZERO)
        assertEquals(pageIllegal, GridblankHost.KEY_PAGE_ILLEGAL)
        assertEquals(depthZero, GridblankHost.KEY_DEPTH_ZERO)
        assertTrue(sideZero != pageIllegal)
        assertTrue(pageIllegal != depthZero)
    }

    @Test
    fun `state of matches sealed variant`() {
        val h = GridblankHost()
        val ready = h.diagnose(input(4, 12, 12, 3))
        val failed = h.diagnose(input(-1, 12, 12, 3))
        assertEquals(GridblankStats.STATE_READY, GridblankStats.stateOf(ready))
        assertEquals(GridblankStats.STATE_FAILED, GridblankStats.stateOf(failed))
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = GridblankStats().snapshot()
        assertTrue(snap.values.all { it == 0 })
        assertEquals(0, GridblankStats().total)
    }

    @Test
    fun `code of non failed variant is zero`() {
        val h = GridblankHost()
        val ready = h.diagnose(input(4, 12, 12, 3))
        val empty = h.diagnose(input(0, 12, 12, 3))
        assertEquals(0, h.codeOf(ready))
        assertEquals(0, h.codeOf(empty))
    }

    // 边界 · 格边长恰等于版心宽高不算超大。
    @Test
    fun `side equal to page bounds stays ready`() {
        val h = GridblankHost()
        val r = h.diagnose(input(12, 12, 12, 2))
        assertTrue(r is GridblankResult.Ready)
    }

    // 优先级 · 负值先挡，先于版心为零落空态。
    @Test
    fun `negative outranks page illegal empty`() {
        val h = GridblankHost()
        val r = h.diagnose(input(-1, 0, 12, 2))
        assertTrue(r is GridblankResult.Failed)
        assertEquals(GridblankHost.CODE_NEGATIVE, h.codeOf(r))
    }
}
