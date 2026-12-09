package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 多注本拼接注释条纯逻辑单测（Y-04）。
 *
 * 只断言顶层纯函数 [joinNotes] 的拼接口径：顺序、分隔符、前缀两态、空列表、
 * 空注本名退化、超长不截断、重复注本名不去重、空白条目跳过。不触 Android / Compose
 * 运行时；渲染层单行省略、展开全文、动效观感由组件侧承担，不在本测覆盖。
 */
class NoteFooterBarTest {

    private fun note(edition: String, text: String) = NoteEntry(edition, text)

    @Test
    fun `三条按列表顺序拼接，条目间用分隔符「·」`() {
        val notes = listOf(
            note("甲", "其一"),
            note("乙", "其二"),
            note("丙", "其三"),
        )
        assertEquals("其一·其二·其三", joinNotes(notes, showEditionPrefix = false))
    }

    @Test
    fun `前缀开启时每条前加〔注本名〕，书名与正文不串位`() {
        val notes = listOf(
            note("甲", "其一"),
            note("乙", "其二"),
            note("丙", "其三"),
        )
        assertEquals("〔甲〕其一·〔乙〕其二·〔丙〕其三", joinNotes(notes, showEditionPrefix = true))
    }

    @Test
    fun `前缀关闭时不输出书名括号，正文按原序拼接`() {
        val notes = listOf(
            note("甲", "其一"),
            note("乙", "其二"),
        )
        val joined = joinNotes(notes, showEditionPrefix = false)
        assertEquals("其一·其二", joined)
        assertFalse("关闭前缀后不得出现书名括号", joined.contains("〔") || joined.contains("〕"))
    }

    @Test
    fun `空列表无论前缀开关都返回空串`() {
        assertEquals("", joinNotes(emptyList(), showEditionPrefix = true))
        assertEquals("", joinNotes(emptyList(), showEditionPrefix = false))
    }

    @Test
    fun `注本名为空串时前缀省略，不出现空括号〔〕，正文保留`() {
        val joined = joinNotes(listOf(note("", "孤例")), showEditionPrefix = true)
        assertEquals("孤例", joined)
        assertFalse("空名不得退化为空括号", joined.contains("〔〕"))
    }

    @Test
    fun `注本名纯空白同样省略前缀；非空名 trim 后入括号`() {
        val notes = listOf(
            note("   ", "无定名"),
            note(" 郑笺 ", "郑氏曰"),
        )
        assertEquals("无定名·〔郑笺〕郑氏曰", joinNotes(notes, showEditionPrefix = true))
    }

    @Test
    fun `单条超长文本超过阈值仍原样保留，拼接层不截断不摘要`() {
        val longText = "文".repeat(NoteFooterTokens.LONG_TEXT_THRESHOLD + 50)
        val joined = joinNotes(listOf(note("甲", longText)), showEditionPrefix = true)
        val expected = "〔甲〕$longText"
        assertEquals(expected.length, joined.length)
        assertEquals(longText, joined.removePrefix("〔甲〕"))
        assertTrue("超长正文首段不得被截", joined.startsWith("〔甲〕${longText.take(8)}"))
        assertTrue("超长正文尾段不得被截", joined.endsWith(longText.takeLast(8)))
    }

    @Test
    fun `重复注本名不去重不合并，按原序逐条并列`() {
        val notes = listOf(
            note("甲", "前说"),
            note("甲", "后说"),
        )
        assertEquals("〔甲〕前说·〔甲〕后说", joinNotes(notes, showEditionPrefix = true))
    }

    @Test
    fun `无名又无正文的空白条目被跳过，不产生孤立分隔符`() {
        val notes = listOf(
            note("", ""),
            note("甲", "存"),
            note("   ", "   "),
        )
        val joined = joinNotes(notes, showEditionPrefix = true)
        assertEquals("〔甲〕存", joined)
        assertFalse("不得以分隔符开头", joined.startsWith(NoteFooterTokens.SEPARATOR))
        assertFalse("不得以分隔符结尾", joined.endsWith(NoteFooterTokens.SEPARATOR))
    }
}
