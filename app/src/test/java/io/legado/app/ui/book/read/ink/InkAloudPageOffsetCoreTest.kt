package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 朗读字位口径一致性测试（对账「段尾 ±1 字」到底该不该修）。
 *
 * 参照实现逐行抄自引擎 `TextPage.upPageAloudSpan`（`page/entities/TextPage.kt:223-245`）：
 * 行步长 = `text.length + (段尾 ? 1 : 0)`，命中行从该列点亮到段尾。
 * 本测试只证明两件事：
 *  1. 章内起点 − 页内起点 这个减法与引擎的**含换行**坐标系一致；
 *  2. 若改用「按可见字数累加」的坐标（漏算段尾换行），跨段页会整体错 1 个字 —— 即现有实现
 *     已经是对的，不需要 ±1 校正。
 */
class InkAloudPageOffsetCoreTest {

    private data class Line(val text: String, val paragraphEnd: Boolean)

    /** 引擎行走：给定页内行与页内朗读起点，返回每行是否点亮。 */
    private fun engineMarked(lines: List<Line>, aloudSpanStart: Int): List<Boolean> {
        var lineStart = 0
        var inParagraph = false
        val marked = ArrayList<Boolean>(lines.size)
        for (line in lines) {
            val lineLength = line.text.length + if (line.paragraphEnd) 1 else 0
            val startsHere = aloudSpanStart >= lineStart && aloudSpanStart < lineStart + lineLength
            if (startsHere) inParagraph = true
            marked.add(inParagraph)
            if (line.paragraphEnd) inParagraph = false
            lineStart += lineLength
        }
        return marked
    }

    /** 章内行起点（含段尾换行）。 */
    private fun chapterStarts(lines: List<Line>): List<Int> {
        val starts = ArrayList<Int>(lines.size)
        var at = 0
        for (line in lines) {
            starts.add(at)
            at += line.text.length + if (line.paragraphEnd) 1 else 0
        }
        return starts
    }

    @Test
    fun 段尾换行计入章内偏移() {
        val lines = listOf(Line("第一段", true), Line("第二段", true))
        val starts = chapterStarts(lines)
        assertEquals(0, starts[0])
        assertEquals(4, starts[1])
    }

    @Test
    fun 页内起点等于页起点时整页点亮() {
        val lines = listOf(Line("第一段", true), Line("第二段", true))
        val pageStart = chapterStarts(lines)[0]
        val local = InkAloudPageOffsetCore.pageLocalStart(pageStart, pageStart)
        assertEquals(0, local)
        assertEquals(listOf(true, false), engineMarked(lines, local ?: -1))
    }

    @Test
    fun 页从段首开始时首行起点为零且整段点亮() {
        val lines = listOf(Line("第二段", true), Line("第三段", true))
        val pageStart = 4
        val local = InkAloudPageOffsetCore.pageLocalStart(pageStart, pageStart)
        assertEquals(0, local)
        assertEquals(listOf(true, false), engineMarked(lines, local ?: -1))
    }

    @Test
    fun 段尾换行符位置命中段尾行() {
        val lines = listOf(Line("第一段", true), Line("第二段", true))
        // 章内偏移 3 = 第一段段尾的换行符位置
        val local = InkAloudPageOffsetCore.pageLocalStart(3, 0)
        assertEquals(3, local)
        assertEquals(listOf(true, false), engineMarked(lines, local ?: -1))
    }

    @Test
    fun 改用不含换行的坐标会整体错一个字() {
        val lines = listOf(Line("第一段", true), Line("第二段", true))
        val pageStartWithNewline = chapterStarts(lines)[1]
        val pageStartWithoutNewline = lines[0].text.length
        assertEquals(4, pageStartWithNewline)
        assertEquals(3, pageStartWithoutNewline)
        // 同一章内起点（第二段首字 = 4）在两种坐标下算出的页内偏移不同：
        val right = InkAloudPageOffsetCore.pageLocalStart(4, pageStartWithNewline)
        val wrong = InkAloudPageOffsetCore.pageLocalStart(4, pageStartWithoutNewline)
        assertEquals(0, right)
        assertEquals(1, wrong)
        // 差值恰等于「页起点之前的段尾换行个数」= 这一页会整体错开的字数；含换行坐标下差值为 0。
        assertEquals(1, (wrong ?: 0) - (right ?: 0))
        // 行级判定都还是 true（引擎在段尾才收段），所以只有列级会看出错位 —— 这正是必须
        // 用同一坐标系而不是靠行级断言兜住的原因。
        assertEquals(listOf(true, false), engineMarked(lines, right ?: -1))
    }

    @Test
    fun 起点在本页之前返回空不点亮() {
        assertNull(InkAloudPageOffsetCore.pageLocalStart(1, 4))
    }

    @Test
    fun 负偏移不喂给引擎() {
        assertNull(InkAloudPageOffsetCore.pageLocalStart(-1, 0))
        assertNull(InkAloudPageOffsetCore.pageLocalStart(0, -5))
    }
}
