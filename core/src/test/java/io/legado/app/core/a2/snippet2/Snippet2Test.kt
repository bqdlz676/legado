package io.legado.app.core.a2.snippet2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 片段窗口 / 区间合并 / 裁剪 / 分组切片单测：锁定对称开窗、重叠相邻合并、窗口裁剪、
 * 边界钳制、空与非法输入兜底、统计快照。纯 JVM，仅 junit 与同包类型。
 */
class Snippet2Test {

    private fun range(start: Int, end: Int, mark: Mark2 = Mark2.PLAIN) = HitRange(start, end, mark)

    // —— 正例 ——

    @Test
    fun `window expands symmetrically around origin`() {
        // 断言①：半径 4、原点 10、长度 30，半开区间 [6, 15)（含 origin±4 共 9 字符）。
        val window = SnippetCutter.windowAround(origin = 10, textLen = 30, radius = 4)
        assertEquals(6, window.first)
        // 依同件零半径兄弟用例口径：end = origin + radius + 1。
        assertEquals(15, window.last + 1)
    }

    @Test
    fun `overlapping ranges merge into one`() {
        // 断言②：[2,5) 与 [4,8) 重叠，合并为 [2,8)。
        val merged = SnippetCutter.mergeOverlapping(listOf(range(2, 5), range(4, 8)))
        assertEquals(1, merged.size)
        assertEquals(2, merged[0].start)
        assertEquals(8, merged[0].end)
    }

    @Test
    fun `adjacent ranges merge into one`() {
        // 断言③：[2,5) 与 [5,8) 首尾相接，合并为 [2,8)。
        val merged = SnippetCutter.mergeOverlapping(listOf(range(2, 5), range(5, 8)))
        assertEquals(1, merged.size)
        assertEquals(8, merged[0].end)
    }

    @Test
    fun `range clipped to window bounds`() {
        // 断言④：区间 [1,9) 裁到窗口 [3,7) 内，得 [3,7)。
        val clipped = SnippetCutter.clipToWindow(listOf(range(1, 9)), window = 3 until 7)
        assertEquals(1, clipped.size)
        assertEquals(3, clipped[0].start)
        assertEquals(7, clipped[0].end)
        assertEquals(Mark2.CLAMPED, clipped[0].mark)
    }

    @Test
    fun `distant hits split into separate windows`() {
        // 断言⑤：相距很远的两个命中分为两个片段窗口。
        val result = SnippetCutter.buildWindows(
            textLen = 30,
            hits = listOf(range(2, 3), range(25, 26)),
            radius = 4,
            maxWindows = 10,
        )
        assertFalse(result.invalid)
        assertEquals(2, result.windows.size)
    }

    @Test
    fun `merged ranges stay ordered by start`() {
        // 断言⑥：乱序输入的三段区间合并后仍按起点升序输出。
        val merged = SnippetCutter.mergeOverlapping(
            listOf(range(8, 10), range(2, 4), range(5, 7)),
        )
        assertEquals(2, merged[0].start)
        assertEquals(5, merged[1].start)
        assertEquals(8, merged[2].start)
    }

    @Test
    fun `range entirely outside window is dropped`() {
        // 断言⑦：完全落在窗口外的区间裁剪后剔除，不留空段。
        val clipped = SnippetCutter.clipToWindow(listOf(range(1, 2)), window = 5 until 7)
        assertTrue(clipped.isEmpty())
    }

    // —— 边界 ——

    @Test
    fun `window near head clamps start to zero`() {
        // 断言⑧：原点距头部不足一个半径，起点钳到 0，窗口判 clamped。
        val window = SnippetCutter.windowAround(origin = 2, textLen = 30, radius = 5)
        assertEquals(0, window.first)
        assertTrue(SnippetCutter.windowClamped(origin = 2, textLen = 30, radius = 5))
    }

    @Test
    fun `window near tail clamps end to length`() {
        // 断言⑨：原点距尾部不足一个半径，终点钳到文本长度，窗口判 clamped。
        val window = SnippetCutter.windowAround(origin = 28, textLen = 30, radius = 5)
        assertEquals(30, window.last + 1)
        assertTrue(SnippetCutter.windowClamped(origin = 28, textLen = 30, radius = 5))
    }

    @Test
    fun `empty hit list yields empty valid result`() {
        // 断言⑩：无命中时回执为空，输入合法，invalid 为 false；空记录器快照等于 Empty 基线。
        val result = SnippetCutter.buildWindows(textLen = 30, hits = emptyList(), radius = 4, maxWindows = 10)
        assertTrue(result.windows.isEmpty())
        assertFalse(result.invalid)
        val recorder = SnippetStats2Recorder()
        assertEquals(SnippetStats2.Empty, recorder.snapshot())
    }

    @Test
    fun `zero radius window holds origin only`() {
        // 断言⑪：半径 0 时窗口只覆盖命中本身 [10,11)。
        val window = SnippetCutter.windowAround(origin = 10, textLen = 30, radius = 0)
        assertEquals(10, window.first)
        assertEquals(11, window.last + 1)
    }

    @Test
    fun `max windows truncation counts dropped groups`() {
        // 断言⑫：三个远距离分组上限 1，保留 1、丢弃 2。
        val result = SnippetCutter.buildWindows(
            textLen = 30,
            hits = listOf(range(2, 3), range(12, 13), range(22, 23)),
            radius = 4,
            maxWindows = 1,
        )
        assertEquals(1, result.windows.size)
        assertEquals(2, result.dropped)
    }

    @Test
    fun `reversed range is discarded`() {
        // 断言⑬：起点大于终点的反转区间不进入任何窗口。
        val result = SnippetCutter.buildWindows(
            textLen = 30,
            hits = listOf(range(5, 2)),
            radius = 4,
            maxWindows = 10,
        )
        assertTrue(result.windows.isEmpty())
    }

    // —— 非法 / 兜底 ——

    @Test
    fun `non positive text length is invalid`() {
        // 断言⑭：文本长度非正判非法，窗口为空。
        val result = SnippetCutter.buildWindows(
            textLen = 0,
            hits = listOf(range(2, 3)),
            radius = 4,
            maxWindows = 10,
        )
        assertTrue(result.invalid)
        assertTrue(result.windows.isEmpty())
    }

    @Test
    fun `negative start clipped to zero and marked clamped`() {
        // 断言⑮：起点越界为负的区间裁到窗口起点 0，标记 CLAMPED。
        val clipped = SnippetCutter.clipToWindow(listOf(range(-5, 3)), window = 0 until 10)
        assertEquals(1, clipped.size)
        assertEquals(0, clipped[0].start)
        assertEquals(3, clipped[0].end)
        assertEquals(Mark2.CLAMPED, clipped[0].mark)
    }
}
