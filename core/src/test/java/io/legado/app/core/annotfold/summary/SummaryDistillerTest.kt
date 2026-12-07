package io.legado.app.core.annotfold.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SummaryDistiller] 折叠摘要提炼单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：自带摘要优先、空则回落首句、首句截到句读标点、超长截断
 * 补省略号、皆空空兜底不崩、时刻入参透传、同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SummaryDistillerTest {

    /** 夹具快捷提炼；源文 / 自带摘要 / 时刻 / 策略可覆写。 */
    private fun distill(
        sourceText: String = "",
        rawSummary: String = "",
        nowMs: Long = 1700000000000L,
        policy: SummaryPolicy = SummaryPolicy.defaultPolicy(),
    ) = SummaryDistiller.distill(sourceText, rawSummary, nowMs, policy)

    @Test
    fun `正文与自带摘要皆空回落空兜底不崩`() {
        // 红点：皆空走进首句分支抛异常，或 source 误判为 RAW。
        val outcome = distill()
        assertEquals(SummarySource.EMPTY_FALLBACK, outcome.summary.source)
        assertTrue(outcome.summary.text.isEmpty())
        assertEquals(1, outcome.report.emptyFallback)
    }

    @Test
    fun `自带摘要非空直接采用走 RAW`() {
        // 红点：有自带摘要仍回落首句，或 rawUsed 未计数。
        val outcome = distill(sourceText = "正文首句。", rawSummary = "批注要点")
        assertEquals(SummarySource.RAW, outcome.summary.source)
        assertEquals("批注要点", outcome.summary.text)
        assertEquals(1, outcome.report.rawUsed)
    }

    @Test
    fun `自带摘要空白回落正文首句`() {
        // 红点：blank 自带摘要没触发回落，或 fallbackSentence 未计数。
        val outcome = distill(sourceText = "首句内容。第二句。", rawSummary = "   ")
        assertEquals(SummarySource.FIRST_SENTENCE, outcome.summary.source)
        assertTrue(outcome.summary.text.startsWith("首句内容"))
        assertEquals(1, outcome.report.fallbackSentence)
    }

    @Test
    fun `首句截到首个句读标点为止`() {
        // 红点：首句切分越过首个标点，把第二句也带进摘要。
        val outcome = distill(sourceText = "第一句。第二句！第三句？")
        assertEquals("第一句。", outcome.summary.text)
    }

    @Test
    fun `超长摘要截断补省略号并标记截断`() {
        // 红点：超长不截，或截断后不带省略号、truncated 标记缺失。
        val policy = SummaryPolicy(maxChars = 10, ellipsis = "…", sentenceDelimiters = SummaryPolicy.DEFAULT_DELIMITERS)
        val outcome = distill(rawSummary = "一二三四五六七八九十一二三四五", policy = policy)
        assertTrue(outcome.summary.text.endsWith("…"))
        assertTrue(outcome.summary.truncated)
        assertEquals(1, outcome.report.truncatedCount)
    }

    @Test
    fun `未超长摘要保持原文不截断`() {
        // 红点：短文本被误标 truncated，或 truncatedCount 多计。
        val outcome = distill(rawSummary = "短摘要")
        assertFalse(outcome.summary.truncated)
        assertEquals(0, outcome.report.truncatedCount)
    }

    @Test
    fun `无标点正文整段作为首句`() {
        // 红点：无标点文本找不到边界返回空串，或被截成残段。
        val outcome = distill(sourceText = "  一段没有句读标点的正文  ")
        assertEquals("一段没有句读标点的正文", outcome.summary.text)
    }

    @Test
    fun `空白正文但自带摘要有效时走 RAW 不回落`() {
        // 红点：源文空白触发空兜底，覆盖了有效自带摘要。
        val outcome = distill(sourceText = "   ", rawSummary = "有效批注")
        assertEquals(SummarySource.RAW, outcome.summary.source)
        assertEquals("有效批注", outcome.summary.text)
    }

    @Test
    fun `提炼时刻由入参 nowMs 透传不读系统钟`() {
        // 红点：generatedAtMs 被换成系统钟或残留默认值，入参时刻没透传。
        val outcome = distill(rawSummary = "摘要", nowMs = 1733500800000L)
        assertEquals(1733500800000L, outcome.summary.generatedAtMs)
    }

    @Test
    fun `首句回落路径上长正文同样被截断`() {
        // 红点：回落首句分支绕过截断口径，长原文整段顶出。
        val policy = SummaryPolicy(maxChars = 10, ellipsis = "…", sentenceDelimiters = SummaryPolicy.DEFAULT_DELIMITERS)
        val outcome = distill(sourceText = "一二三四五六七八九十一二三四五六七八九", rawSummary = "", policy = policy)
        assertEquals(SummarySource.FIRST_SENTENCE, outcome.summary.source)
        assertTrue(outcome.summary.truncated)
        assertTrue(outcome.summary.text.endsWith("…"))
    }

    @Test
    fun `空兜底留痕非空可追溯`() {
        // 红点：皆空兜底不留痕，处置过程不可回显。
        val outcome = distill()
        assertEquals(1, outcome.report.traces.size)
    }

    @Test
    fun `同输入两次提炼结果逐字一致`() {
        // 红点：提炼含顺序不确定遍历，两次输出不等。
        val first = distill(sourceText = "正文首句。", rawSummary = "要点")
        val second = distill(sourceText = "正文首句。", rawSummary = "要点")
        assertEquals(first.summary, second.summary)
        assertEquals(first.report.traces, second.report.traces)
    }
}
