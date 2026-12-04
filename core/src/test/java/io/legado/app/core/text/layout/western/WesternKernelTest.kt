package io.legado.app.core.text.layout.western

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 西文断词与中西混排边界单测：词元切分、连字符断点、断点取舍、混排间隙、统计汇总。
 *
 * 用例名即行为口径；每条注释标注改坏哪条生产规则会让它红。
 */
class WesternKernelTest {

    /** ① URL 与编号识别成不可断整串；纯数字串同样不可断。 */
    @Test
    fun `tokenize splits url and code as non breakable`() {
        val tokens = WordToken.tokenize("见 https://example.com/book 与 ISBN 978-7-111-12345-6")
        val url = tokens.single { it.kind == TokenKind.URL }
        val code = tokens.single { it.kind == TokenKind.CODE }
        assertFalse(url.isBreakable)
        assertFalse(code.isBreakable)

        val number = WordToken.tokenize("AD 1453").single { it.kind == TokenKind.NUMBER }
        assertFalse(number.isBreakable)
    }

    /** ② 显式连字符处优先断：连字符后的位置排在规则断点之前。 */
    @Test
    fun `explicit hyphen breaks before rule breaks`() {
        val candidates = Hyphenator.candidates("well-known")
        assertTrue(candidates.isNotEmpty())
        assertEquals(5, candidates.first())
    }

    /** ③ 规则断点两侧至少保留 2 字母；任何候选都不得把任一侧劈成残段。 */
    @Test
    fun `rule break keeps two letters on each side`() {
        val candidates = Hyphenator.candidates("historia")
        assertTrue(candidates.isNotEmpty())
        candidates.forEach { at ->
            assertTrue(at >= Hyphenator.MIN_SIDE)
            assertTrue("historia".length - at >= Hyphenator.MIN_SIDE)
        }
    }

    /** ④ 单字母词（及两字母短词）不产生断点。 */
    @Test
    fun `single letter word has no break`() {
        assertTrue(Hyphenator.candidates("a").isEmpty())
        assertTrue(Hyphenator.candidates("an").isEmpty())
    }

    /** ⑤ 挑断点让本行最满：放得下的候选里取前缀最宽者，不提前停在较早断点。 */
    @Test
    fun `chooser picks fullest fitting break`() {
        val choice = BreakChooser.choose(
            token = "abcdefghij",
            candidates = listOf(3, 5, 7),
            remainingWidth = 5.0f,
            lineWidth = 20.0f,
            prefixWidth = { it.length.toFloat() },
        )
        assertTrue(choice.isSplit)
        assertEquals(5, choice.at)
        assertEquals("fghij", choice.remainder)
    }

    /** ⑥ 无可用断点：候选都放不下剩余宽，整词下推，本行不拆。 */
    @Test
    fun `no usable break pushes whole word down`() {
        val choice = BreakChooser.choose(
            token = "abcdefghij",
            candidates = listOf(3, 5, 7),
            remainingWidth = 2.0f,
            lineWidth = 20.0f,
            prefixWidth = { it.length.toFloat() },
        )
        assertTrue(choice.isPushDown)
        assertEquals(-1, choice.at)
    }

    /** ⑦ 整串超整行宽：整串保留并标 overflow，不劈内部。 */
    @Test
    fun `overlong whole token kept and marked overflow`() {
        val choice = BreakChooser.choose(
            token = "supercalifragilisticexpialidocious",
            candidates = emptyList(),
            remainingWidth = 80.0f,
            lineWidth = 80.0f,
            prefixWidth = { 100.0f },
        )
        assertTrue(choice.isOverflow)
        assertEquals("supercalifragilisticexpialidocious", choice.remainder)
    }

    /** ⑧ 中文 ↔ 西文之间补 1/4 字宽窄隙；两个方向都算。 */
    @Test
    fun `cjk to latin adds quarter em gap`() {
        assertEquals(2.5f, CjkLatinSpacing.gap('中', 'A', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
        assertEquals(2.5f, CjkLatinSpacing.gap('A', '文', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
    }

    /** ⑨ 数字 + 单位不加隙；数字—数字、西文—西文之间同样为 0。 */
    @Test
    fun `digit and unit get no gap`() {
        assertEquals(0f, CjkLatinSpacing.gap('2', 'k', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
        assertEquals(0f, CjkLatinSpacing.gap('3', '5', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
        assertEquals(0f, CjkLatinSpacing.gap('a', 'b', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
    }

    /** ⑩ Policy 整体关掉后，中文 ↔ 西文之间也无间隙。 */
    @Test
    fun `policy disabled yields no gap`() {
        assertEquals(
            0f,
            CjkLatinSpacing.gap('中', 'A', 10.0f, CjkLatinSpacing.Policy.DISABLED),
            0.0f,
        )
    }

    /** ⑪ 统计与输入一致：词数、被断次数、溢出次数逐项对得上，清单只留前 N 条。 */
    @Test
    fun `stats match input`() {
        val builder = WesternStats.Builder(sampleLimit = 3)
        builder.addToken(WordToken("Aristotle", TokenKind.LATIN_WORD, isBreakable = true))
        builder.addToken(WordToken("Historiae", TokenKind.LATIN_WORD, isBreakable = true))
        builder.addToken(WordToken("1453", TokenKind.NUMBER, isBreakable = false))
        builder.addToken(WordToken("URL", TokenKind.URL, isBreakable = false))
        builder.addToken(WordToken("replica", TokenKind.LATIN_WORD, isBreakable = true))
        repeat(2) { builder.recordBreak() }
        listOf("overflow-one", "overflow-two", "overflow-three", "overflow-four", "overflow-five")
            .forEach { builder.recordOverflow(it) }

        val stats = builder.build()
        assertEquals(3, stats.wordCount)
        assertEquals(2, stats.hyphenBreakCount)
        assertEquals(5, stats.overflowCount)
        assertEquals(3, stats.overflowSamples.size)
        assertEquals("overflow-one", stats.overflowSamples.first())
    }

    /** 边界：中文与标点之间不加隙，标点随前字。 */
    @Test
    fun `cjk to punctuation gets no gap`() {
        assertEquals(0f, CjkLatinSpacing.gap('中', '，', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
        assertEquals(0f, CjkLatinSpacing.gap('「', '文', 10.0f, CjkLatinSpacing.Policy.ENABLED), 0.0f)
    }

    /** 边界：空行输入切出空序列；零统计快照可直接用。 */
    @Test
    fun `empty input tokenizes to empty and stats stay zero`() {
        assertTrue(WordToken.tokenize("").isEmpty())
        assertTrue(WordToken.tokenize("   ").all { it.kind == TokenKind.WHITESPACE })
        assertTrue(WesternStats.Empty.isEmpty)
    }
}
