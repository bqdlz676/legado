package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脚注登记 / 开启关闭 / 标题派生纯状态机单测（D03b）。
 */
class InkFootnoteCoreTest {

    private fun entry(id: String, text: String) = FootnoteEntry(
        id = id,
        label = "[$id]",
        text = text,
    )

    @Test
    fun `登记同 id 覆盖空 id 不入表`() {
        val map = InkFootnoteCore.register(
            listOf(
                entry("a", "甲注"),
                entry("a", "甲注更新"),
                entry("", "空 id 条目"),
                entry("b", "乙注"),
            ),
        )
        assertEquals(2, map.size)
        assertEquals("甲注更新", map["a"]?.text)
        assertEquals("乙注", map["b"]?.text)
    }

    @Test
    fun `打开存在条目不存在回落隐藏关闭回隐藏`() {
        val map = InkFootnoteCore.register(listOf(entry("a", "甲注")))

        val opened = InkFootnoteCore.open(map, "a")
        assertTrue(opened is FootnoteState.Opened)
        assertEquals("甲注", (opened as FootnoteState.Opened).entry.text)

        assertTrue(InkFootnoteCore.open(map, "missing") is FootnoteState.Hidden)
        assertTrue(InkFootnoteCore.close() is FootnoteState.Hidden)
    }

    @Test
    fun `面板标题标号加首行空原文回落标号`() {
        val titled = InkFootnoteCore.panelTitle(entry("1", "注：古人以月寄怀。"))
        assertTrue(titled.startsWith("[1]"))

        val plain = InkFootnoteCore.panelTitle(entry("2", ""))
        assertEquals("[2]", plain)

        val long = InkFootnoteCore.panelTitle(entry("3", "一".repeat(30)))
        assertTrue(long.endsWith("…"))
    }
}
