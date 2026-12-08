package io.legado.app.core.glossary.card

import io.legado.app.core.glossary.match.MatchRange
import io.legado.app.core.glossary.term.TermEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片构造 / 排序 / 导出测试。
 * 覆盖：上下文边界夹紧、排序同分字典序、缺读音省略。
 */
class TermCardBuilderTest {

    private fun entry(id: String, word: String, reading: String = "") =
        TermEntry(id, word, reading, "定义", emptyList())

    @Test
    fun `context keeps radius before and after hit`() {
        val text = "一二三四五六七八九十"
        val range = MatchRange(4, 6, "1")
        val card = TermCardBuilder.build(entry("1", "五六"), range, text, windowRadius = 2)
        assertEquals("三四五六七八", card.context)
    }

    @Test
    fun `context clamped at left boundary`() {
        val text = "一二三四五"
        val range = MatchRange(0, 2, "1")
        val card = TermCardBuilder.build(entry("1", "一二"), range, text, windowRadius = 5)
        assertEquals("一二三四五", card.context)
    }

    @Test
    fun `context clamped at right boundary`() {
        val text = "一二三四五"
        val range = MatchRange(3, 5, "1")
        val card = TermCardBuilder.build(entry("1", "四五"), range, text, windowRadius = 5)
        assertEquals("一二三四五", card.context)
    }

    @Test
    fun `zero radius keeps hit substring only`() {
        val text = "甲乙丙丁"
        val range = MatchRange(1, 3, "1")
        val card = TermCardBuilder.build(entry("1", "乙丙"), range, text, windowRadius = 0)
        assertEquals("乙丙", card.context)
    }

    @Test
    fun `negative radius treated as zero`() {
        val text = "甲乙丙丁"
        val range = MatchRange(1, 3, "1")
        val card = TermCardBuilder.build(entry("1", "乙丙"), range, text, windowRadius = -2)
        assertEquals("乙丙", card.context)
    }

    @Test
    fun `card copies entry fields`() {
        val e = entry("9", "词条", "diao ci")
        val card = TermCardBuilder.build(e, MatchRange(0, 2, "9"), "词条文本", 2)
        assertEquals("9", card.termId)
        assertEquals("词条", card.word)
        assertEquals("diao ci", card.reading)
    }

    @Test
    fun `sort orders score descending`() {
        val low = TermCard("1", "a", "", "", 1)
        val high = TermCard("2", "b", "", "", 9)
        val sorted = TermCardSort.sort(listOf(low, high))
        assertEquals("2", sorted[0].termId)
    }

    @Test
    fun `same score ties broken by word dictionary order`() {
        val b = TermCard("1", "b", "", "", 5)
        val a = TermCard("2", "a", "", "", 5)
        val sorted = TermCardSort.sort(listOf(b, a))
        assertEquals("a", sorted[0].word)
        assertEquals("b", sorted[1].word)
    }

    @Test
    fun `sort stable for equal score and word`() {
        val first = TermCard("1", "same", "", "", 5)
        val second = TermCard("2", "same", "", "", 5)
        val sorted = TermCardSort.sort(listOf(first, second))
        assertEquals("1", sorted[0].termId)
        assertEquals("2", sorted[1].termId)
    }

    @Test
    fun `export renders word reading context`() {
        val card = TermCard("1", "词", "cí", "上下文片段", 0)
        val line = TermCardExport.render(listOf(card)).single()
        assertEquals("词 — cí — 上下文片段", line)
    }

    @Test
    fun `export omits blank reading segment`() {
        val card = TermCard("1", "词", "", "上下文片段", 0)
        val line = TermCardExport.render(listOf(card)).single()
        assertEquals("词 — 上下文片段", line)
    }

    @Test
    fun `export blank context still renders word`() {
        val card = TermCard("1", "词", "cí", "", 0)
        val line = TermCardExport.render(listOf(card)).single()
        assertEquals("词 — cí — ", line)
    }

    @Test
    fun `context never exceeds text length`() {
        val text = "短"
        val range = MatchRange(0, 1, "1")
        val card = TermCardBuilder.build(entry("1", "短"), range, text, windowRadius = 100)
        assertTrue(card.context.length <= text.length)
    }
}
