package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkAnchorIndexCore] 纯 JVM 单测（B3 章内锚点：HTML 名索引 / 数字片段定位 / 统一裁决）。
 */
class InkAnchorIndexCoreTest {

    // ---------- indexFromHtml：命名锚点抽取 ----------

    @Test
    fun `a name 锚点记录标签前可见边界位`() {
        val html = """<a name="sec1">第一章</a>正文"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(mapOf("sec1" to 0), index)
    }

    @Test
    fun `span id 锚点累计标签外可见字符位`() {
        val html = """<p>前文</p><span id="mid">中段</span>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(2, index.getValue("mid"))
    }

    @Test
    fun `a 标签上的 id 也认作锚点`() {
        val html = """<a id="x" href="#y">link</a>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(0, index.getValue("x"))
    }

    @Test
    fun `同名锚点取文档序首个`() {
        val html = """<a name="d">一</a><a name="d">二</a>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(1, index.size)
        assertEquals(0, index.getValue("d"))
    }

    @Test
    fun `单引号与无引号名同样收录`() {
        val html = """<a name='q'>a</a><a name=r>b</a>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(0, index.getValue("q"))
        assertEquals(1, index.getValue("r"))
    }

    @Test
    fun `div 通用 id 收录而闭标签不登记`() {
        val html = """<div>首段</div><div id="tail">尾段</div></div>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(2, index.getValue("tail"))
        assertFalse(index.containsKey("/div"))
    }

    @Test
    fun `空白 HTML 或无锚点返回空表`() {
        assertTrue(InkAnchorIndexCore.indexFromHtml("").isEmpty())
        assertTrue(InkAnchorIndexCore.indexFromHtml("   ").isEmpty())
        assertTrue(InkAnchorIndexCore.indexFromHtml("<p>纯正文，没有锚点</p>").isEmpty())
    }

    @Test
    fun `nbsp 实体解码按一个可见字符计位`() {
        val html = """<p>a&nbsp;b</p><span id="e">c</span>"""
        val index = InkAnchorIndexCore.indexFromHtml(html)
        assertEquals(3, index.getValue("e"))
    }

    // ---------- positionOfDigitRef：数字片段对齐排版章文本 ----------

    @Test
    fun `数字片段按 0 基字符位定位并夹取末位`() {
        val text = "abcdef"
        assertEquals(0, InkAnchorIndexCore.positionOfDigitRef("0", text))
        assertEquals(3, InkAnchorIndexCore.positionOfDigitRef("3", text))
        assertEquals(5, InkAnchorIndexCore.positionOfDigitRef("12", text))
        assertEquals(5, InkAnchorIndexCore.positionOfDigitRef("999", text))
    }

    @Test
    fun `非数字片段或空文本返回 null`() {
        val text = "abcdef"
        assertNull(InkAnchorIndexCore.positionOfDigitRef("x", text))
        assertNull(InkAnchorIndexCore.positionOfDigitRef("1a", text))
        assertNull(InkAnchorIndexCore.positionOfDigitRef("", text))
        assertNull(InkAnchorIndexCore.positionOfDigitRef("3", ""))
        assertNull(InkAnchorIndexCore.positionOfDigitRef("99999999999999999999", text))
    }

    // ---------- positionOfName ----------

    @Test
    fun `名索引命中返回位，未命中或空白返回 null`() {
        val index = mapOf("mid" to 2, "bad" to -1)
        assertEquals(2, InkAnchorIndexCore.positionOfName(index, "mid"))
        assertNull(InkAnchorIndexCore.positionOfName(index, "nope"))
        assertNull(InkAnchorIndexCore.positionOfName(index, ""))
        assertNull(InkAnchorIndexCore.positionOfName(index, "bad"))
    }

    // ---------- resolve：统一裁决 ----------

    @Test
    fun `纯数字优先于名索引`() {
        val text = "abcdef"
        val index = mapOf("2" to 99)
        assertEquals(2, InkAnchorIndexCore.resolve("2", text, index))
    }

    @Test
    fun `非数字回落名索引，未知引用不给位`() {
        val text = "abcdef"
        val index = mapOf("mid" to 2)
        assertEquals(2, InkAnchorIndexCore.resolve("mid", text, index))
        assertNull(InkAnchorIndexCore.resolve("ghost", text, index))
        assertNull(InkAnchorIndexCore.resolve("", text, index))
    }
}
