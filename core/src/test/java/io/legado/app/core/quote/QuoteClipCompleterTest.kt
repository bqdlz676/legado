package io.legado.app.core.quote

import io.legado.app.core.quote.ClipRejectReason.EMPTY_CLIP
import io.legado.app.core.quote.ClipRejectReason.EMPTY_SOURCE
import io.legado.app.core.quote.ClipRejectReason.INVERTED_BOUNDS
import io.legado.app.core.quote.ClipRejectReason.OUT_OF_RANGE
import io.legado.app.core.quote.ClipRejectReason.SPAN_TOO_LONG
import io.legado.app.core.quote.QuoteClipResult.AlreadyAtBoundary
import io.legado.app.core.quote.QuoteClipResult.Completed
import io.legado.app.core.quote.QuoteClipResult.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteClipCompleter] 引文片段边界补全单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：词中起止向外扩到最近空白 / 标点边界，分隔符不纳入片段；两端已落
 * 边界不改；扩不动保持原样并记 blocked；越界 / 倒置 / 空原文 / 空片段 / 跨度超上限各有封闭
 * 分支；同输入幂等、确定、不依赖哈希序。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteClipCompleterTest {

    /** 夹具快捷补全；跨度上限默认 [QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS]。 */
    private fun complete(
        text: String,
        start: Int,
        end: Int,
        maxSpan: Int = QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS,
    ): QuoteClipResult = QuoteClipCompleter.complete(text, start, end, maxSpan)

    @Test
    fun `从词中间起向前补到空白边界`() {
        // 红点：左侧未扩到空格之后，或把空格纳入片段，起点 / 左侧留痕断言会红。
        val text = "the quick brown fox"
        val result = complete(text, start = 5, end = 9) as Completed
        assertEquals(4, result.model.start)
        assertEquals(9, result.model.end)
        assertTrue(result.model.leftExtended)
        assertFalse(result.model.rightExtended)
        assertFalse(result.model.leftBlocked)
        assertEquals("quick", text.substring(result.model.start, result.model.end))
    }

    @Test
    fun `从词中间止向后补到空白边界`() {
        // 红点：右侧未扩到空格之前，或终点越过边界，终点 / 右侧留痕断言会红。
        val text = "the quick brown fox"
        val result = complete(text, start = 4, end = 6) as Completed
        assertEquals(4, result.model.start)
        assertEquals(9, result.model.end)
        assertTrue(result.model.rightExtended)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.rightBlocked)
        assertEquals("quick", text.substring(result.model.start, result.model.end))
    }

    @Test
    fun `两端都在词中向两侧补全`() {
        // 红点：单侧漏扩、扩过边界或回退到词内，起止 / 模型子串断言会红。
        val text = "alpha beta gamma"
        val result = complete(text, start = 7, end = 9) as Completed
        assertEquals(6, result.model.start)
        assertEquals(10, result.model.end)
        assertTrue(result.model.leftExtended)
        assertTrue(result.model.rightExtended)
        assertFalse(result.model.leftBlocked)
        assertFalse(result.model.rightBlocked)
        assertEquals("beta", text.substring(result.model.start, result.model.end))
    }

    @Test
    fun `两端都在边界无需补全`() {
        // 红点：已在边界的片段被误扩或误记留痕，结果类型 / 起止 / 留痕断言会红。
        val text = "alpha beta gamma"
        val result = complete(text, start = 6, end = 10) as AlreadyAtBoundary
        assertEquals(6, result.model.start)
        assertEquals(10, result.model.end)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.rightExtended)
        assertFalse(result.model.leftBlocked)
        assertFalse(result.model.rightBlocked)
        assertTrue(result.model.leftAtBoundary)
        assertTrue(result.model.rightAtBoundary)
    }

    @Test
    fun `片段起止越界落拒绝`() {
        // 红点：越界区间被静默裁到正文长度以内，结果类型 / 原因码断言会红。
        val result = complete("十个字正文", start = 300, end = 301)
        val rejected = result as Rejected
        assertEquals(OUT_OF_RANGE, rejected.reasonCode)
    }

    @Test
    fun `起止倒置落拒绝`() {
        // 红点：逆序区间被当正常片段补全，原因码断言会红。
        val result = complete("逆序命中正文", start = 8, end = 2)
        val rejected = result as Rejected
        assertEquals(INVERTED_BOUNDS, rejected.reasonCode)
    }

    @Test
    fun `原文为空落拒绝`() {
        // 红点：空正文被兜底成空片段进入成功态，结果类型 / 原因码断言会红。
        val result = complete("", start = 0, end = 1)
        val rejected = result as Rejected
        assertEquals(EMPTY_SOURCE, rejected.reasonCode)
    }

    @Test
    fun `空片段起止重合落拒绝`() {
        // 红点：零宽片段被强行向两侧扩词，结果类型 / 原因码断言会红。
        val result = complete("任意正文片段", start = 3, end = 3)
        val rejected = result as Rejected
        assertEquals(EMPTY_CLIP, rejected.reasonCode)
    }

    @Test
    fun `补全跨度超上限落拒绝`() {
        // 红点：超长片段被软裁剪吞掉、不进跨度拒绝，结果类型 / 跨度上下文断言会红。
        val text = "字".repeat(150)
        val result = complete(text, start = 0, end = 121)
        val rejected = result as Rejected
        assertEquals(SPAN_TOO_LONG, rejected.reasonCode)
        assertEquals(121, rejected.requestedSpan)
        assertEquals(QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS, rejected.limit)
    }

    @Test
    fun `首字起不需向前补且无前置省略`() {
        // 红点：贴首片段被误补前置省略号或误记左侧留痕，起点 / 省略 / 留痕断言会红。
        val text = "君子曰颍考叔纯孝"
        val result = complete(text, start = 0, end = 2) as Completed
        assertEquals(0, result.model.start)
        assertFalse(result.model.leadingEllipsis)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.leftBlocked)
    }

    @Test
    fun `末字止不需向后补且无后置省略`() {
        // 红点：贴尾片段被误补后置省略号，终点 / 省略 / 右侧留痕断言会红。
        val text = "丙".repeat(200) + "末段命中"
        val result = complete(text, start = 200, end = text.length) as Completed
        assertEquals(text.length, result.model.end)
        assertFalse(result.model.trailingEllipsis)
        assertFalse(result.model.rightExtended)
        assertFalse(result.model.rightBlocked)
    }

    @Test
    fun `中文无空白按标点边界补全`() {
        // 红点：无空白串未落到最近标点之后 / 之前，或把标点纳入片段，起止 / 子串断言会红。
        val text = "第一句，第二句，第三句"
        val result = complete(text, start = 5, end = 6) as Completed
        assertEquals(4, result.model.start)
        assertEquals(7, result.model.end)
        assertEquals("第二句", text.substring(result.model.start, result.model.end))
        assertTrue(result.model.leftExtended)
        assertTrue(result.model.rightExtended)
    }

    @Test
    fun `扩不动保持原样并回报两侧卡住`() {
        // 红点：无边界长串被强推到 0 / 文末，或 blocked 留痕缺失，起止 / blocked 断言会红。
        val text = "abcdefgh"
        val result = complete(text, start = 3, end = 5) as Completed
        assertEquals(3, result.model.start)
        assertEquals(5, result.model.end)
        assertTrue(result.model.leftBlocked)
        assertTrue(result.model.rightBlocked)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.rightExtended)
    }

    @Test
    fun `补全结果二次调用幂等落无需补全`() {
        // 红点：二次调用再次扩边界或改动起止，幂等断言会红。
        val text = "alpha beta gamma"
        val first = complete(text, start = 7, end = 9) as Completed
        val second = complete(text, start = first.model.start, end = first.model.end)
        val secondModel = (second as AlreadyAtBoundary).model
        assertEquals(first.model.start, secondModel.start)
        assertEquals(first.model.end, secondModel.end)
        assertFalse(secondModel.leftExtended)
        assertFalse(secondModel.rightExtended)
    }

    @Test
    fun `单字片段扩成完整词`() {
        // 红点：单字落点未向两侧收拢成整词，起止 / 子串断言会红。
        val text = "one two three"
        val result = complete(text, start = 5, end = 6) as Completed
        assertEquals(4, result.model.start)
        assertEquals(7, result.model.end)
        assertEquals("two", text.substring(result.model.start, result.model.end))
        assertEquals(3, result.model.length)
    }

    @Test
    fun `连续标点落在标点边界且分隔符不入片段`() {
        // 红点：连续叹号被纳入片段，或左侧未落到最近叹号之后，起点 / 边界字符断言会红。
        val text = "第一！！第二句"
        val result = complete(text, start = 5, end = 6) as Completed
        assertEquals(4, result.model.start)
        assertEquals('！', text[3])
        assertTrue(result.model.leftExtended)
        assertFalse(result.model.leftBlocked)
    }

    @Test
    fun `同输入两次调用逐字段一致`() {
        // 红点：结果依赖可变状态或遍历次序不确定，两次模型字段断言会红。
        val text = "确定性第一句，确定性第二句；确定性第三句。" + "甲".repeat(120)
        val first = complete(text, start = 30, end = 32) as Completed
        val second = complete(text, start = 30, end = 32) as Completed
        assertEquals(first.model.start, second.model.start)
        assertEquals(first.model.end, second.model.end)
        assertEquals(first.model.leadingEllipsis, second.model.leadingEllipsis)
        assertEquals(first.model.trailingEllipsis, second.model.trailingEllipsis)
        assertEquals(first.model.leftExtended, second.model.leftExtended)
        assertEquals(first.model.rightExtended, second.model.rightExtended)
        assertEquals(first.model.leftBlocked, second.model.leftBlocked)
        assertEquals(first.model.rightBlocked, second.model.rightBlocked)
    }

    @Test
    fun `片段两侧仍有原文时按侧标省略号`() {
        // 红点：两侧未触全文边界却漏标省略号，或贴边一侧误标，省略标志断言会红。
        val text = "aaaa middle bbbb"
        val result = complete(text, start = 5, end = 11) as AlreadyAtBoundary
        assertTrue(result.model.leadingEllipsis)
        assertTrue(result.model.trailingEllipsis)
    }

    @Test
    fun `请求事件入口与直调结果一致`() {
        // 红点：事件入口另走一套校验 / 补全口径，两路结果起止不一致会红。
        val text = "alpha beta gamma"
        val direct = complete(text, start = 7, end = 9) as Completed
        val viaRequest = QuoteClipCompleter.complete(ClipRequest(text, start = 7, end = 9)) as Completed
        assertEquals(direct.model.start, viaRequest.model.start)
        assertEquals(direct.model.end, viaRequest.model.end)
        assertEquals(direct.model.leadingEllipsis, viaRequest.model.leadingEllipsis)
        assertEquals(direct.model.trailingEllipsis, viaRequest.model.trailingEllipsis)
    }
}
