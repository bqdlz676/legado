package io.legado.app.core.a11y.deepen

import io.legado.app.core.a11y.deepen.speak.SpeakAssembler
import io.legado.app.core.a11y.deepen.speak.SpeakSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读文本拼装单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：三段按序拼装、缺项跳过不留空字、停顿标点补气口、
 * 超长按句截断、单句超长硬截字、留痕可回查。每条用例标注「改坏哪条规则会让它红」。
 */
class SpeakTextTest {

    /** 取就绪分支；非 Ready 直接失败，避免后续断言空指针。 */
    private fun ready(outcome: SpeakAssembler.SpeakOutcome): SpeakAssembler.SpeakOutcome.Ready =
        when (outcome) {
            is SpeakAssembler.SpeakOutcome.Ready -> outcome
            is SpeakAssembler.SpeakOutcome.EmptyInput -> error("期望 Ready，实际 EmptyInput")
        }

    @Test
    fun `三段全空返回空输入态`() {
        // 红点：全空落 Ready 或抛异常，本用例红。
        val outcome = SpeakAssembler.assemble(null, "  ", "", 100, 1L)
        assertTrue(outcome is SpeakAssembler.SpeakOutcome.EmptyInput)
    }

    @Test
    fun `标题正文状态三段按序保留`() {
        // 红点：段位顺序颠倒或缺段占位，本用例红。
        val result = ready(
            SpeakAssembler.assemble("第一章", "花开见佛。", "第 3 页", 100, 2L),
        )
        assertEquals(
            listOf(SpeakSection.TITLE, SpeakSection.BODY, SpeakSection.STATUS),
            result.piece.parts.map { it.section },
        )
    }

    @Test
    fun `缺标题跳过不留空段`() {
        // 红点：缺项仍占位或合成文本开头留空字，本用例红。
        val result = ready(
            SpeakAssembler.assemble("  ", "正文。", "状态", 100, 3L),
        )
        assertEquals(listOf(SpeakSection.BODY, SpeakSection.STATUS), result.piece.parts.map { it.section })
        assertFalse(result.piece.assembledText.startsWith(" "))
    }

    @Test
    fun `缺状态跳过`() {
        // 红点：状态缺项残留空段，本用例红。
        val result = ready(
            SpeakAssembler.assemble("标题", "正文。", null, 100, 4L),
        )
        assertEquals(2, result.piece.parts.size)
    }

    @Test
    fun `停顿标点后补气口并计数`() {
        // 红点：逗号后未补气口，或气口计数虚报，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "风过林梢，月照窗台，人归。", null, 100, 5L),
        )
        assertEquals(2, result.piece.breathCount)
    }

    @Test
    fun `无停顿标点气口为零`() {
        // 红点：无停顿标点也补了气口，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "静夜思。", null, 100, 6L),
        )
        assertEquals(0, result.piece.breathCount)
    }

    @Test
    fun `超长按句截断舍弃尾句`() {
        // 红点：截断切在句中，或尾句未被舍弃，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "第一句。第二句。第三句。", null, 6, 7L),
        )
        assertTrue(result.piece.truncated)
        assertTrue(result.piece.omittedTail)
        assertEquals("第一句。", result.piece.parts.single().text)
    }

    @Test
    fun `单句超长硬截字并挂省略号`() {
        // 红点：首句超预算未硬截字，或收尾无省略号，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "一二三四五六七八九十", null, 4, 8L),
        )
        assertTrue(result.piece.truncated)
        assertTrue(result.piece.assembledText.endsWith("…"))
    }

    @Test
    fun `未超限时截断标记全假`() {
        // 红点：未超限也标截断 / 舍弃，本用例红。
        val result = ready(
            SpeakAssembler.assemble("题", "短句。", "态", 100, 9L),
        )
        assertFalse(result.piece.truncated)
        assertFalse(result.piece.omittedTail)
    }

    @Test
    fun `截断命中句序号进留痕`() {
        // 红点：截断句序号未留痕或记错位置，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "第一句。第二句。第三句。", null, 6, 10L),
        )
        assertEquals(0, result.trace.truncatedAtSentence)
    }

    @Test
    fun `未截断句序号记负一`() {
        // 红点：未截断留痕句序号非 -1，本用例红。
        val result = ready(
            SpeakAssembler.assemble("题", "短句。", null, 100, 11L),
        )
        assertEquals(-1, result.trace.truncatedAtSentence)
    }

    @Test
    fun `合成文本含标题正文状态原文`() {
        // 红点：成文漏掉任一段落原文，本用例红。
        val result = ready(
            SpeakAssembler.assemble("山河记", "正文一段。", "第 5 页", 100, 12L),
        )
        assertTrue(result.piece.assembledText.contains("山河记"))
        assertTrue(result.piece.assembledText.contains("正文一段。"))
        assertTrue(result.piece.assembledText.contains("第 5 页"))
    }

    @Test
    fun `字数上限非法返回空输入态`() {
        // 红点：上限 ≤ 0 时静默放宽，本用例红。
        val outcome = SpeakAssembler.assemble("题", "正文。", null, 0, 13L)
        assertTrue(outcome is SpeakAssembler.SpeakOutcome.EmptyInput)
    }

    @Test
    fun `缺项段位进跳过留痕`() {
        // 红点：跳过段位未留痕，对账无法回查，本用例红。
        val result = ready(
            SpeakAssembler.assemble(null, "正文。", null, 100, 14L),
        )
        assertEquals(listOf(SpeakSection.TITLE, SpeakSection.STATUS), result.trace.skippedSections)
    }

    @Test
    fun `两次拼装结果逐字一致`() {
        // 红点：同输入两次成文不一致（非纯函数），本用例红。
        val first = ready(SpeakAssembler.assemble("题", "风过，林梢。", "态", 50, 15L))
        val second = ready(SpeakAssembler.assemble("题", "风过，林梢。", "态", 50, 15L))
        assertEquals(first.piece.assembledText, second.piece.assembledText)
        assertEquals(first.piece.breathCount, second.piece.breathCount)
    }

    @Test
    fun `正文缺项时标题状态仍拼装`() {
        // 红点：正文缺项连累标题 / 状态被丢弃，本用例红。
        val result = ready(
            SpeakAssembler.assemble("标题", null, "状态", 100, 16L),
        )
        assertEquals(2, result.piece.parts.size)
        assertTrue(result.piece.assembledText.contains("标题"))
    }
}
