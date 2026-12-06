package io.legado.app.core.syncdeepen

import io.legado.app.core.syncdeepen.window.SyncWindow
import io.legado.app.core.syncdeepen.window.WindowClock
import io.legado.app.core.syncdeepen.window.WindowMerger
import io.legado.app.core.syncdeepen.window.WindowTraceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * syncdeepen/window 单测（纯 JVM，只用 org.junit）。
 * 覆盖：正常起算、上限钳制、临界不钳、时钟回拨安全窗口、回拨判定、参数拒绝、
 * 重叠合并、完全重复去重、首尾相接合并、不相交保留、合并留痕。
 */
class WindowTest {

    private fun window(start: Long, end: Long) =
        SyncWindow(startMs = start, endMs = end, backtracked = false, traces = emptyList())

    @Test
    fun `正常窗口按上次成功时刻起算`() {
        val w = WindowClock.compute(lastSuccessMs = 1_000, nowMs = 4_000, maxSpanMs = 10_000)
        assertEquals(1_000, w.startMs)
        assertEquals(4_000, w.endMs)
        assertEquals(3_000, w.spanMs)
        assertFalse(w.backtracked)
        assertEquals(WindowTraceKind.Normal, w.traces.first().kind)
    }

    @Test
    fun `跨度超上限钳制到上限宽度`() {
        val w = WindowClock.compute(lastSuccessMs = 0, nowMs = 5_000, maxSpanMs = 2_000)
        assertEquals(3_000, w.startMs)
        assertEquals(5_000, w.endMs)
        assertEquals(2_000, w.spanMs)
        assertTrue(w.traces.any { it.kind == WindowTraceKind.Clamped })
    }

    @Test
    fun `跨度恰等于上限不触发钳制`() {
        val w = WindowClock.compute(lastSuccessMs = 1_000, nowMs = 4_000, maxSpanMs = 3_000)
        assertEquals(1_000, w.startMs)
        assertFalse(w.traces.any { it.kind == WindowTraceKind.Clamped })
    }

    @Test
    fun `时钟回拨给半幅安全窗口并留痕`() {
        val w = WindowClock.compute(lastSuccessMs = 5_000, nowMs = 1_000, maxSpanMs = 4_000)
        assertTrue(w.backtracked)
        assertEquals(1_000, w.startMs)
        assertEquals(3_000, w.endMs)
        assertEquals(WindowTraceKind.Backtrack, w.traces.first().kind)
    }

    @Test
    fun `回拨判定当前时刻早于上次成功`() {
        assertTrue(WindowClock.isBacktrack(lastSuccessMs = 5_000, nowMs = 1_000))
        assertFalse(WindowClock.isBacktrack(lastSuccessMs = 1_000, nowMs = 5_000))
        assertFalse(WindowClock.isBacktrack(lastSuccessMs = 2_000, nowMs = 2_000))
    }

    @Test
    fun `负时间戳构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            WindowClock.compute(lastSuccessMs = -1, nowMs = 1_000, maxSpanMs = 1_000)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WindowClock.compute(lastSuccessMs = 1_000, nowMs = -1, maxSpanMs = 1_000)
        }
    }

    @Test
    fun `窗口上限非正拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            WindowClock.compute(lastSuccessMs = 1_000, nowMs = 2_000, maxSpanMs = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WindowClock.compute(lastSuccessMs = 1_000, nowMs = 2_000, maxSpanMs = -5)
        }
    }

    @Test
    fun `重叠窗口合并为最宽区间`() {
        val merged = WindowMerger.merge(listOf(window(0, 1_000), window(500, 1_500)))
        assertEquals(1, merged.size)
        assertEquals(0, merged.first().startMs)
        assertEquals(1_500, merged.first().endMs)
        assertTrue(merged.first().traces.any { it.kind == WindowTraceKind.Merged })
    }

    @Test
    fun `完全重复窗口去重只留一条`() {
        val merged = WindowMerger.merge(listOf(window(0, 1_000), window(0, 1_000)))
        assertEquals(1, merged.size)
    }

    @Test
    fun `首尾相接窗口合并为一段`() {
        val merged = WindowMerger.merge(listOf(window(0, 1_000), window(1_000, 2_000)))
        assertEquals(1, merged.size)
        assertEquals(2_000, merged.first().endMs)
    }

    @Test
    fun `互不相交窗口原样保留两条`() {
        val merged = WindowMerger.merge(listOf(window(0, 500), window(1_000, 2_000)))
        assertEquals(2, merged.size)
    }

    @Test
    fun `合并结果留痕条数随合并次数增长`() {
        val merged = WindowMerger.merge(listOf(window(0, 1_000), window(500, 1_500), window(1_200, 2_000)))
        assertEquals(1, merged.size)
        assertEquals(2, merged.first().traces.count { it.kind == WindowTraceKind.Merged })
    }
}
