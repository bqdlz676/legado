package io.legado.app.core.sourcetpl

import io.legado.app.core.sourcetpl.tplparse.TplKind
import io.legado.app.core.sourcetpl.tplparse.TplParser
import io.legado.app.core.sourcetpl.tplparse.TplToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tplparse 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：空串兜底、纯字面、单层 / 点路径占位识别、位置区间、未闭合回落字面、
 * 非法键标注、嵌套括号标注、trim 口径、多占位顺序与重复保留。
 */
class TplParserTest {

    @Test
    fun `空串解析为空结果`() {
        val result = TplParser.parse("")
        assertEquals(0, result.placeholderCount)
        assertEquals(0, result.literalCount)
        assertFalse(result.hasUnclosed)
    }

    @Test
    fun `纯字面不出占位节点`() {
        val result = TplParser.parse("正文一段，没有占位")
        assertEquals(0, result.placeholderCount)
        assertEquals(1, result.literalCount)
        assertEquals("正文一段，没有占位", result.literals.first().text)
    }

    @Test
    fun `单层占位被识别为简单键`() {
        val result = TplParser.parse("{{book}} 正文")
        assertEquals(1, result.placeholderCount)
        val ph = result.placeholders.first()
        assertEquals("book", ph.key)
        assertEquals(TplKind.SIMPLE, ph.kind)
        assertEquals(1, ph.depth)
        assertTrue(ph.valid)
    }

    @Test
    fun `点路径占位标为嵌套形态`() {
        val result = TplParser.parse("{{book.title}}")
        val ph = result.placeholders.first()
        assertEquals(TplKind.NESTED, ph.kind)
        assertEquals("book.title", ph.key)
    }

    @Test
    fun `占位位置区间与原文片段一致`() {
        val result = TplParser.parse("前缀{{id}}后缀")
        val ph = result.placeholders.first()
        assertEquals(2, ph.start)
        assertEquals(6, ph.end)
        assertEquals("{{id}}", ph.raw)
    }

    @Test
    fun `多个占位按原文顺序排列`() {
        val result = TplParser.parse("{{a}}-{{b}}-{{c}}")
        assertEquals(3, result.placeholderCount)
        assertEquals("a", result.placeholders[0].key)
        assertEquals("b", result.placeholders[1].key)
        assertEquals("c", result.placeholders[2].key)
    }

    @Test
    fun `未闭合占位剩余原文回落字面不炸`() {
        val result = TplParser.parse("前缀{{book")
        assertTrue(result.hasUnclosed)
        assertEquals(0, result.placeholderCount)
        assertEquals(1, result.literalCount)
        assertEquals("前缀{{book", result.literals.first().text)
    }

    @Test
    fun `非法键占位仍记录并标无效`() {
        val result = TplParser.parse("{{a b}}")
        assertEquals(1, result.placeholderCount)
        assertFalse(result.placeholders.first().valid)
    }

    @Test
    fun `含嵌套括号的占位标二层深度`() {
        val result = TplParser.parse("{{outer {{inner}}}}")
        assertEquals(1, result.placeholderCount)
        assertEquals(2, result.placeholders.first().depth)
        assertFalse(result.placeholders.first().valid)
    }

    @Test
    fun `键片段首尾空白被 trim`() {
        val result = TplParser.parse("{{  book  }}")
        assertEquals("book", result.placeholders.first().key)
    }

    @Test
    fun `重复出现的占位各自保留`() {
        val result = TplParser.parse("{{x}}与{{x}}")
        assertEquals(2, result.placeholderCount)
        assertEquals("x", result.placeholders[0].key)
        assertEquals("x", result.placeholders[1].key)
    }

    @Test
    fun `字面与占位交替可拼回原文`() {
        val raw = "前{{a}}中{{b}}后"
        val result = TplParser.parse(raw)
        val rebuilt = buildString {
            result.tokens.forEach { t ->
                when (t) {
                    is TplToken.Literal -> append(t.text)
                    is TplToken.Placeholder -> append(t.raw)
                }
            }
        }
        assertEquals(raw, rebuilt)
        assertEquals(3, result.literalCount)
    }
}
