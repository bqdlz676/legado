package io.legado.app.core.quote

import io.legado.app.core.quote.ExcerptResult.Excerpted
import io.legado.app.core.quote.ExcerptResult.EmptySelection
import io.legado.app.core.quote.ExcerptResult.OutOfRange
import io.legado.app.core.quote.ExcerptResult.Rejected
import io.legado.app.core.quote.ExcerptResult.TooLong
import io.legado.app.core.quote.ReasonCode.INVALID_BOUNDS
import io.legado.app.core.quote.ReasonCode.SOURCE_INCOMPLETE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteExcerptor] 引文摘取单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：字符半开偏移；跨段保留分段不合并；首尾空白 / 包裹标点剥离、
 * 内部空白归一；软上限截断标 truncated；硬守卫上限整段拒绝；空选区 / 越界 / 几何非法 /
 * 出处缺失各有封闭分支；同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteExcerptorTest {

    /** 夹具：默认出处；书名非空即可通过身份闸，章标题 / 序号供回源核对。 */
    private fun source(bookTitle: String = "左传", locator: String = ""): QuoteSourceInfo =
        QuoteSourceInfo(
            bookTitle = bookTitle,
            chapterTitle = "隐公元年",
            chapterIndex = 0,
            locator = locator,
        )

    /** 夹具快捷摘取；选区默认覆盖全文。 */
    private fun excerpt(
        text: String,
        start: Int = 0,
        end: Int = text.length,
        source: QuoteSourceInfo = source(),
        maxChars: Int = QuoteExcerptor.MAX_EXCERPT_CHARS,
    ): ExcerptResult = QuoteExcerptor.excerpt(text, start, end, source, maxChars)

    @Test
    fun `单段摘取保留原文与起止偏移`() {
        // 红点：单段被拆成多段、偏移错位、或片段被改写，段数 / 文本 / 偏移断言会红。
        val text = "君子曰：颍考叔纯孝"
        val result = excerpt(text) as Excerpted
        assertEquals(1, result.excerpt.segments.size)
        assertEquals(text, result.excerpt.plainText)
        assertEquals(0, result.excerpt.selectionStart)
        assertEquals(text.length, result.excerpt.selectionEnd)
        assertFalse(result.excerpt.crossParagraph)
        assertFalse(result.excerpt.truncated)
        assertEquals(0, result.excerpt.segments[0].start)
        assertEquals(text.length, result.excerpt.segments[0].end)
    }

    @Test
    fun `跨段摘取保留分段且不合并`() {
        // 红点：跨段被并成一段、或段序颠倒，段数 / 直文本换行 / 第二段偏移断言会红。
        val text = "第一段落内容\n第二段落内容"
        val result = excerpt(text) as Excerpted
        assertTrue(result.excerpt.crossParagraph)
        assertEquals(2, result.excerpt.segments.size)
        assertEquals("第一段落内容\n第二段落内容", result.excerpt.plainText)
        assertTrue(result.excerpt.segments[1].start > "第一段落内容".length)
        assertEquals("第一段落内容", result.excerpt.segments[0].text)
        assertEquals("第二段落内容", result.excerpt.segments[1].text)
    }

    @Test
    fun `段首空白被剥离不进引文`() {
        // 红点：首空格 / 全角空格被保留进首段，首段文本起始断言会红。
        val text = "   开头留白正文"
        val result = excerpt(text) as Excerpted
        assertEquals("开头留白正文", result.excerpt.plainText)
    }

    @Test
    fun `段尾空白被剥离不进引文`() {
        // 红点：尾空格被保留，直文本末尾空白断言会红。
        val text = "正文收尾　  \t"
        val result = excerpt(text) as Excerpted
        assertEquals("正文收尾", result.excerpt.plainText)
    }

    @Test
    fun `首尾包裹引号与句读标点被剥离`() {
        // 红点：包裹引号 / 末尾句号残留，剥离后文本断言会红。
        val text = "「引文。」"
        val result = excerpt(text) as Excerpted
        assertEquals("引文", result.excerpt.plainText)
    }

    @Test
    fun `全角句内标点原样保留只剥两端`() {
        // 红点：句内逗号 / 分号被误剥，或末尾句号未剥，文本断言会红。
        val text = "人之生也，直；罔之生也，幸而免。"
        val result = excerpt(text) as Excerpted
        assertEquals("人之生也，直；罔之生也，幸而免", result.excerpt.plainText)
    }

    @Test
    fun `回车换行与回车换行组合均识别为段界`() {
        // 红点：\r 或 \r\n 未切段，跨段标记 / 段数断言会红。
        val crlf = excerpt("甲\r\n乙") as Excerpted
        assertTrue(crlf.excerpt.crossParagraph)
        assertEquals(2, crlf.excerpt.segments.size)
        val cr = excerpt("甲\r乙") as Excerpted
        assertTrue(cr.excerpt.crossParagraph)
        assertEquals(2, cr.excerpt.segments.size)
    }

    @Test
    fun `恰好等于上限不截断`() {
        // 红点：上限长度被误标截断或裁字，截断标记 / 字数断言会红。
        val text = "文".repeat(QuoteExcerptor.MAX_EXCERPT_CHARS)
        val result = excerpt(text) as Excerpted
        assertFalse(result.excerpt.truncated)
        assertEquals(QuoteExcerptor.MAX_EXCERPT_CHARS, result.excerpt.plainText.length)
    }

    @Test
    fun `上限加一字截断并显式标注`() {
        // 红点：超长被静默裁掉却不标 truncated，或截断后字数超上限，标记 / 字数断言会红。
        val text = "文".repeat(QuoteExcerptor.MAX_EXCERPT_CHARS + 1)
        val result = excerpt(text) as Excerpted
        assertTrue(result.excerpt.truncated)
        assertEquals(QuoteExcerptor.MAX_EXCERPT_CHARS, result.excerpt.plainText.length)
    }

    @Test
    fun `空选区起点等于终点落 EmptySelection`() {
        // 红点：空选区被摘成空白段或抛异常，结果类型断言会红。
        val result = excerpt("任意正文", start = 5, end = 5)
        assertTrue(result is EmptySelection)
    }

    @Test
    fun `选区终点超出正文长度落 OutOfRange`() {
        // 红点：越界被静默裁到章长以内，结果类型 / 越界上下文断言会红。
        val text = "十个字的正文".substring(0, 10)
        val result = excerpt(text, start = 0, end = 11)
        val out = result as OutOfRange
        assertEquals(0, out.start)
        assertEquals(11, out.end)
        assertEquals(10, out.textLength)
    }

    @Test
    fun `选区起点超出正文长度落 OutOfRange`() {
        // 红点：起点越界被当作空选区或非法边界吞掉，结果类型断言会红。
        val result = excerpt("短文", start = 20, end = 21)
        assertTrue(result is OutOfRange)
    }

    @Test
    fun `终点早于起点落 Rejected 几何非法`() {
        // 红点：逆序选区被当成越界或空选区，原因码断言会红。
        val result = excerpt("逆序选区正文", start = 8, end = 2)
        val rejected = result as Rejected
        assertEquals(INVALID_BOUNDS, rejected.reasonCode)
    }

    @Test
    fun `负偏移落 Rejected 几何非法`() {
        // 红点：负偏移被静默归零摘取，原因码断言会红。
        val result = excerpt("负偏移正文", start = -1, end = 5)
        val rejected = result as Rejected
        assertEquals(INVALID_BOUNDS, rejected.reasonCode)
    }

    @Test
    fun `出处书名为空落 Rejected 身份缺失`() {
        // 红点：缺身份出处被照常摘取，原因码断言会红。
        val result = excerpt("缺书名正文", source = source(bookTitle = "   "))
        val rejected = result as Rejected
        assertEquals(SOURCE_INCOMPLETE, rejected.reasonCode)
    }

    @Test
    fun `纯空白与标点选区落 EmptySelection`() {
        // 红点：纯标点被摘成空串片段进入成功态，结果类型断言会红。
        val result = excerpt("   。。「」  ")
        assertTrue(result is EmptySelection)
    }

    @Test
    fun `超过硬守卫上限落 TooLong 整段拒绝`() {
        // 红点：超大选区被软截断吞掉、不进 TooLong，结果类型 / 上限上下文断言会红。
        val text = "字".repeat(QuoteExcerptor.HARD_MAX_SELECTION_CHARS + 1)
        val result = excerpt(text)
        val tooLong = result as TooLong
        assertEquals(QuoteExcerptor.HARD_MAX_SELECTION_CHARS + 1, tooLong.requested)
        assertEquals(QuoteExcerptor.HARD_MAX_SELECTION_CHARS, tooLong.limit)
    }

    @Test
    fun `跨段超长截断保留已取分段并标注`() {
        // 红点：跨段超长被并段截断、或不标 truncated，段数 / 标记 / 字数断言会红。
        val text = "甲".repeat(70) + "\n" + "乙".repeat(70)
        val result = excerpt(text) as Excerpted
        assertTrue(result.excerpt.truncated)
        assertTrue(result.excerpt.segments.size >= 1)
        assertTrue(result.excerpt.plainText.length <= QuoteExcerptor.MAX_EXCERPT_CHARS)
        assertEquals(70, result.excerpt.segments[0].text.length)
    }

    @Test
    fun `段内连续空白归一为单个半角空格`() {
        // 红点：多空格 / 全角空格 / 制表被原样保留或压成零，归一后文本断言会红。
        val text = "一句   中间\t多空格　　收尾"
        val result = excerpt(text) as Excerpted
        assertEquals("一句 中间 多空格 收尾", result.excerpt.plainText)
    }

    @Test
    fun `出处信息随成功结果原样回带`() {
        // 红点：出处字段被改写或丢弃，回带断言会红。
        val src = source(bookTitle = "春秋", locator = "段三")
        val result = excerpt("回带出处正文", source = src) as Excerpted
        assertEquals("春秋", result.excerpt.source.bookTitle)
        assertEquals("段三", result.excerpt.source.locator)
        assertEquals(0, result.excerpt.source.chapterIndex)
    }

    @Test
    fun `嵌套包裹引号逐层剥离到引文本体`() {
        // 红点：嵌套引号残留外层壳，或中间层被整段跳过，剥离后文本断言会红。
        val result = excerpt("「『引文本体』」") as Excerpted
        assertEquals("引文本体", result.excerpt.plainText)
    }

    @Test
    fun `选区仅一个标点符号落 EmptySelection`() {
        // 红点：单标点被摘成成功态空串片段，结果类型断言会红。
        val result = excerpt("。")
        assertTrue(result is EmptySelection)
    }

    @Test
    fun `同一输入两次摘取结果逐字段一致`() {
        // 红点：摘取依赖可变状态或遍历次序不确定，两次直文本 / 段数断言会红。
        val text = "确定性第一句\n确定性第二句"
        val first = excerpt(text) as Excerpted
        val second = excerpt(text) as Excerpted
        assertEquals(first.excerpt.plainText, second.excerpt.plainText)
        assertEquals(first.excerpt.segments.size, second.excerpt.segments.size)
        assertEquals(first.excerpt.crossParagraph, second.excerpt.crossParagraph)
    }
}
