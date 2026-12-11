package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脚注锚点抽取单测（对账 L-2、E-1、E-7）。
 *
 * 覆盖：上标引用 + 脚注正文配对、空正文、未被引用的脚注段不入表、重复标号去重。
 */
class InkFootnoteAnchorTest {

    @Test
    fun `抽取上标引用与脚注正文配对`() {
        val text = buildString {
            appendLine("月色入户[1]，欣然起行，念无与为乐者[2]。")
            appendLine("【注1】古人以月寄怀，故借月写愁。")
            appendLine("【注2】欣然起行，言下有旷达之意。")
        }
        val entries = InkFootnoteAnchor.extract(text)

        assertEquals(2, entries.size)
        assertEquals("1", entries[0].id)
        assertEquals("[1]", entries[0].label)
        assertEquals("古人以月寄怀，故借月写愁。", entries[0].text)
        assertEquals("2", entries[1].id)
        assertEquals("欣然起行，言下有旷达之意。", entries[1].text)
    }

    @Test
    fun `空正文与空白文本 返回空列表`() {
        assertTrue(InkFootnoteAnchor.extract("").isEmpty())
        assertTrue(InkFootnoteAnchor.extract("   \n  ").isEmpty())
    }

    @Test
    fun `脚注段未在正文被引用 不入表`() {
        val text = buildString {
            appendLine("正文一段，没有任何上标。")
            appendLine("【注9】这条注释没有被引用。")
        }
        assertTrue(InkFootnoteAnchor.extract(text).isEmpty())
    }

    @Test
    fun `重复标号多次出现 去重为单条`() {
        val text = buildString {
            appendLine("首见[1]，再见[1]，三见[1]。")
            appendLine("【注1】重复出现的同一标号。")
        }
        val entries = InkFootnoteAnchor.extract(text)
        assertEquals(1, entries.size)
        assertEquals("1", entries[0].id)
        assertEquals("重复出现的同一标号。", entries[0].text)
    }

    @Test
    fun `直角括号上标与注前缀标号均可配对`() {
        val text = buildString {
            appendLine("其间〔3〕有星官连线。")
            appendLine("注3：星官连线取自天象图。")
        }
        val entries = InkFootnoteAnchor.extract(text)
        assertEquals(1, entries.size)
        assertEquals("3", entries[0].id)
        assertEquals("星官连线取自天象图。", entries[0].text)
    }
}
