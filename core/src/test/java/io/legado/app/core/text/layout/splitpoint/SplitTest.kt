package io.legado.app.core.text.layout.splitpoint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分卷切点计算单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑤切点恒为章边界；⑥字数模式取最接近等分点的章边界；⑦章数模式按章数均分；
 * ⑧parts 大于章数标 tooManyParts 压到章数不产空份；⑨全书字数 0 标 emptyBook 返空、
 * 切点数为 parts−1 标 cutCount。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SplitTest {

    @Test
    fun `切点恒为章边界且严格递增`() {
        // 改坏：切点落在章中间、重复或逆序，即红。
        val chapters = listOf(
            Chapter.of(0, 10), Chapter.of(1, 10), Chapter.of(2, 10),
            Chapter.of(3, 10), Chapter.of(4, 10), Chapter.of(5, 10),
            Chapter.of(6, 10),
        )
        val result = Split.split(chapters, Target.of(parts = 3, byChars = 0))

        var prev = 0
        for (cut in result.cuts) {
            assertTrue("切点须在 1..章数-1 边界内", cut in 1..chapters.size - 1)
            assertTrue("切点须严格递增", cut > prev)
            prev = cut
        }
        for (piece in result.pieces) {
            assertTrue("每份至少含一章", piece.firstChapter <= piece.lastChapter)
        }
    }

    @Test
    fun `字数模式取累计字数最接近等分点的章边界`() {
        // 改坏：切点偏离最近边界，或平局取了较晚边界，即红。
        // 累计字数：100 / 110 / 120 / 130 / 230；等分点 115，j=2(110) 与 j=3(120) 平局取早。
        val chapters = listOf(
            Chapter.of(0, 100), Chapter.of(1, 10), Chapter.of(2, 10),
            Chapter.of(3, 10), Chapter.of(4, 100),
        )
        val result = Split.split(chapters, Target.of(parts = 2, byChars = 1))
        assertEquals(listOf(2), result.cuts)
        assertEquals(listOf(110, 120), result.pieces.map { it.charCount })
    }

    @Test
    fun `章数模式按章数均分`() {
        // 改坏：章数模式按字数挑边界，或份内章数不均，即红。
        val chapters = (0 until 7).map { Chapter.of(it, 10) }
        val result = Split.split(chapters, Target.of(parts = 3, byChars = 0))
        assertEquals(listOf(2, 4), result.cuts)
        assertEquals(listOf(20, 20, 30), result.pieces.map { it.charCount })
        assertEquals(3, result.parts)
        assertEquals(2, result.cutCount)
    }

    @Test
    fun `申请份数超章数标 tooManyParts 压到章数不产空份`() {
        // 改坏：超章数不压份、产出空份，或漏标 tooManyParts，即红。
        val chapters = (0 until 3).map { Chapter.of(it, 10) }
        val result = Split.split(chapters, Target.of(parts = 5, byChars = 0))
        assertTrue(result.tooManyParts)
        assertEquals(3, result.parts)
        assertEquals(3, result.pieces.size)
        assertEquals(2, result.cutCount)
        for (piece in result.pieces) {
            assertTrue(piece.firstChapter <= piece.lastChapter)
        }
    }

    @Test
    fun `全书字数为 0 标 emptyBook 返空`() {
        // 改坏：空书仍出份 / 出切点，或漏标 emptyBook，即红。
        val chapters = listOf(Chapter.of(0, 0), Chapter.of(1, 0))
        val result = Split.split(chapters, Target.of(parts = 3, byChars = 1))
        assertTrue(result.emptyBook)
        assertTrue(result.pieces.isEmpty())
        assertTrue(result.cuts.isEmpty())
        assertEquals(0, result.cutCount)
        assertFalse(result.tooManyParts)
    }

    @Test
    fun `非法序号章跳过不计入有效章表`() {
        // 改坏：序号 <0 的章被切分层纳入区间，即红。
        val chapters = listOf(
            Chapter.of(0, 100), Chapter.of(-1, 50), Chapter.of(1, 100),
        )
        val result = Split.split(chapters, Target.of(parts = 2, byChars = 0))
        assertEquals(listOf(1), result.cuts)
        assertEquals(2, result.pieces.size)
    }
}
