package io.legado.app.core.a2.xmlfrag2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * xmlfrag2 三件（XmlFragParser2 / Entity2 / XmlFrag2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：标签栈平衡；属性成对引号抽取；命名实体与字符引用展开；
 * 自闭合不进栈；注释与处理指令跳过；未知实体字面保留；未闭合引号夹回；
 * 未闭合与非法嵌套记 INVALID；统计分项对账。
 */
class XmlFrag2Test {

    /** 正常：成对开闭标签平衡，文本段原样落位，PLAIN。 */
    @Test
    fun plainBalancedTags() {
        val frag = XmlFragParser2.parse("<a>文本</a>")
        assertEquals(2, frag.tags.size)
        assertEquals("a", frag.tags[0].name)
        assertFalse(frag.tags[0].selfClosed)
        assertEquals(listOf("文本"), frag.textSegments)
        assertTrue(frag.balanced)
        assertEquals(XmlFrag2Mark2.PLAIN, frag.mark)
    }

    /** 正常：双引号与单引号属性都被成对抽取，引号不进值。 */
    @Test
    fun attributesExtractedQuoted() {
        val frag = XmlFragParser2.parse("<a id=\"x\" cls='y'></a>")
        assertEquals(1, frag.tags.size)
        val attrs = frag.tags[0].attrs
        assertEquals(2, attrs.size)
        assertEquals("id", attrs[0].name)
        assertEquals("x", attrs[0].value)
        assertTrue(attrs[0].quoted)
        assertEquals("cls", attrs[1].name)
        assertEquals("y", attrs[1].value)
        assertTrue(attrs[1].quoted)
    }

    /** 正常：文本内命名实体 `&amp;` 展开为 `&`。 */
    @Test
    fun entityExpandedInText() {
        val frag = XmlFragParser2.parse("<a>A &amp; B</a>")
        assertEquals(listOf("A & B"), frag.textSegments)
        assertEquals(XmlFrag2Mark2.PLAIN, frag.mark)
    }

    /** 正常：属性值内 `&lt;` 展开为 `<`。 */
    @Test
    fun entityExpandedInAttribute() {
        val frag = XmlFragParser2.parse("<a t=\"a&lt;b\"></a>")
        assertEquals("a<b", frag.tags[0].attrs[0].value)
        assertTrue(frag.tags[0].attrs[0].quoted)
    }

    /** 正常：自闭合标签不进栈，单独成签且平衡。 */
    @Test
    fun selfClosedBalanced() {
        val frag = XmlFragParser2.parse("<br/>")
        assertEquals(1, frag.tags.size)
        assertTrue(frag.tags[0].selfClosed)
        assertTrue(frag.balanced)
        assertEquals(XmlFrag2Mark2.PLAIN, frag.mark)
    }

    /** 正常：注释与处理指令整体跳过，不产生标签与文本段。 */
    @Test
    fun commentAndProcessingInstructionSkipped() {
        val frag = XmlFragParser2.parse("<!-- 注释 --><a>x</a><?pi data?>")
        assertEquals(listOf("x"), frag.textSegments)
        assertEquals(2, frag.tags.size)
        assertTrue(frag.balanced)
    }

    /** 正常：十进制 `&#65;` 与十六进制 `&#x42;` 字符引用分别展开为 A、B。 */
    @Test
    fun charReferenceDecimalAndHex() {
        val (text, mark) = Entity2.expand("&#65;&#x42;")
        assertEquals("AB", text)
        assertEquals(XmlFrag2Mark2.PLAIN, mark)
    }

    /** 推定：未知实体名按原文字面保留，整体记 ASSUMED，栈仍平衡。 */
    @Test
    fun unknownEntityKeptLiteralAssumed() {
        val frag = XmlFragParser2.parse("<a>&foo;</a>")
        assertEquals(listOf("&foo;"), frag.textSegments)
        assertTrue(frag.balanced)
        assertEquals(XmlFrag2Mark2.ASSUMED, frag.mark)
    }

    /** 钳制：属性引号到标签尾未闭合，取值夹回标签边界，记 CLAMPED。 */
    @Test
    fun unterminatedQuoteClamped() {
        val frag = XmlFragParser2.parse("<a t=\"abc></a>")
        assertEquals("abc", frag.tags[0].attrs[0].value)
        assertEquals(XmlFrag2Mark2.CLAMPED, frag.tags[0].attrs[0].mark)
        assertEquals(XmlFrag2Mark2.CLAMPED, frag.mark)
    }

    /** 边界：无 `=` 的布尔属性落为空值，不补引号。 */
    @Test
    fun booleanAttributeEmptyValue() {
        val frag = XmlFragParser2.parse("<a flag></a>")
        val attr = frag.tags[0].attrs[0]
        assertEquals("flag", attr.name)
        assertEquals("", attr.value)
        assertFalse(attr.quoted)
        assertEquals(XmlFrag2Mark2.PLAIN, attr.mark)
    }

    /** 正常：两层嵌套标签全部对账命中，栈平衡。 */
    @Test
    fun nestedBalancedTags() {
        val frag = XmlFragParser2.parse("<a><b>x</b></a>")
        assertEquals(4, frag.tags.size)
        assertEquals(listOf("x"), frag.textSegments)
        assertTrue(frag.balanced)
    }

    /** 边界：标签两侧纯文本分别成段，不被合并。 */
    @Test
    fun textSegmentsSplitAtTagBoundary() {
        val frag = XmlFragParser2.parse("x<a/>y")
        assertEquals(listOf("x", "y"), frag.textSegments)
    }

    /** 非法：文末仍有未闭合标签，栈留痕，整体记 INVALID。 */
    @Test
    fun unclosedTagsInvalid() {
        val frag = XmlFragParser2.parse("<a><b>x")
        assertEquals(listOf("a", "b"), frag.unclosed)
        assertFalse(frag.balanced)
        assertEquals(XmlFrag2Mark2.INVALID, frag.mark)
    }

    /** 非法：交叉闭合先记夹层失配，余留 stray 闭合再记一条留痕。 */
    @Test
    fun illegalNestingCrossCloseInvalid() {
        val frag = XmlFragParser2.parse("<a><b></a></b>")
        assertEquals(2, frag.illegalNesting.size)
        assertEquals("open:b close:a", frag.illegalNesting[0])
        assertEquals("open:~ close:b", frag.illegalNesting[1])
        assertFalse(frag.balanced)
        assertEquals(XmlFrag2Mark2.INVALID, frag.mark)
    }

    /** 计数：累加器对账标签 / 属性 / 自闭合 / 文本段与三态分桶；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val frag = XmlFragParser2.parse("<a id=\"x\"><br/>y</a>")
        val recorder = XmlFrag2Stats2Recorder()
        recorder.recordResult(frag)
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(3, stats.tagCount)
        assertEquals(1, stats.attrCount)
        assertEquals(1, stats.selfClosedCount)
        assertEquals(1, stats.textSegmentCount)
        assertEquals(0, stats.unclosedCount)
        assertEquals(0, stats.illegalNestingCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(XmlFrag2Stats2.Empty, XmlFrag2Stats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
