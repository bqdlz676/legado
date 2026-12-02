package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteWindowResult.FullText
import io.legado.app.core.quote.QuoteWindowResult.Rejected
import io.legado.app.core.quote.QuoteWindowResult.TooLong
import io.legado.app.core.quote.QuoteWindowResult.Window
import io.legado.app.core.quote.WindowReason.EMPTY_INTERVAL
import io.legado.app.core.quote.WindowReason.INVALID_CAP
import io.legado.app.core.quote.WindowReason.INVERTED_BOUNDS
import io.legado.app.core.quote.WindowReason.OUT_OF_RANGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteWindowCutter] 引文窗口截取单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：命中区间居中展开到窗口上限；句读 / 段末优先、词中向内回退并
 * 记录非负回退量；触全文边界不加省略号，中间截断按侧加省略号；空区间 / 起止倒挂 / 上限
 * 非法 / 越界 / 超长各有封闭分支；同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteWindowCutterTest {

    /** 夹具快捷截取；上限默认 [QuoteWindowCutter.DEFAULT_WINDOW_CHARS]。 */
    private fun cut(
        text: String,
        hitStart: Int,
        hitEnd: Int,
        maxChars: Int = QuoteWindowCutter.DEFAULT_WINDOW_CHARS,
    ): QuoteWindowResult = QuoteWindowCutter.cut(text, hitStart, hitEnd, maxChars)

    @Test
    fun `短文本全文可容不带省略号`() {
        // 红点：短文被裁成窗口并补省略号，或区间 / 省略标志断言会红。
        val text = "君子曰：颍考叔纯孝"
        val result = cut(text, hitStart = 2, hitEnd = 4) as FullText
        assertEquals(0, result.model.start)
        assertEquals(text.length, result.model.end)
        assertFalse(result.model.leadingEllipsis)
        assertFalse(result.model.trailingEllipsis)
        assertEquals(0, result.model.fallbackChars)
    }

    @Test
    fun `长文本居中窗口前后双省略`() {
        // 红点：窗口未居中、单侧漏标省略号，或长度超上限，起止 / 省略 / 长度断言会红。
        val text = "文".repeat(300)
        val result = cut(text, hitStart = 150, hitEnd = 151) as Window
        assertTrue(result.model.leadingEllipsis)
        assertTrue(result.model.trailingEllipsis)
        assertEquals(91, result.model.start)
        assertEquals(211, result.model.end)
        assertEquals(QuoteWindowCutter.DEFAULT_WINDOW_CHARS, result.model.length)
    }

    @Test
    fun `命中贴近段尾只补前置省略`() {
        // 红点：贴尾窗口被误补后置省略号，或终点未收到全文末，省略 / 终点断言会红。
        val text = "文".repeat(300)
        val result = cut(text, hitStart = 280, hitEnd = 290) as Window
        assertTrue(result.model.leadingEllipsis)
        assertFalse(result.model.trailingEllipsis)
        assertEquals(300, result.model.end)
    }

    @Test
    fun `命中贴近段首只补后置省略`() {
        // 红点：贴首窗口被误补前置省略号，或起点未收到全文首，省略 / 起点断言会红。
        val text = "文".repeat(300)
        val result = cut(text, hitStart = 5, hitEnd = 15) as Window
        assertFalse(result.model.leadingEllipsis)
        assertTrue(result.model.trailingEllipsis)
        assertEquals(0, result.model.start)
    }

    @Test
    fun `句读边界优先在逗号之后落刀`() {
        // 红点：左边界切进词中、未退到逗号之后，起点 / 回退量断言会红。
        val text = "丁".repeat(30) + "，" + "丙".repeat(200)
        val result = cut(text, hitStart = 40, hitEnd = 41, maxChars = 30) as Window
        assertEquals(31, result.model.start)
        assertEquals('，', text[30])
        assertTrue(result.model.fallbackChars > 0)
    }

    @Test
    fun `词中回退到空白并记录非负回退量`() {
        // 红点：边界切在词内、或回退量未记录 / 记成负值，起点 / 回退量断言会红。
        val text = "aa bb cc dd ee ff gg hh ii jj"
        val result = cut(text, hitStart = 18, hitEnd = 19, maxChars = 10) as Window
        assertEquals(15, result.model.start)
        assertEquals(' ', text[14])
        assertEquals(1, result.model.fallbackChars)
        assertTrue(result.model.fallbackChars >= 0)
    }

    @Test
    fun `起止倒挂落拒绝几何非法`() {
        // 红点：逆序命中被当越界或空区间摘取，原因码断言会红。
        val result = cut("逆序命中正文", hitStart = 8, hitEnd = 2)
        val rejected = result as Rejected
        assertEquals(INVERTED_BOUNDS, rejected.reasonCode)
    }

    @Test
    fun `空区间落拒绝`() {
        // 红点：起点等于终点被摘成空窗口进入成功态，结果类型 / 原因码断言会红。
        val result = cut("任意正文", hitStart = 5, hitEnd = 5)
        val rejected = result as Rejected
        assertEquals(EMPTY_INTERVAL, rejected.reasonCode)
    }

    @Test
    fun `窗口上限为零落拒绝`() {
        // 红点：非正上限被静默兜底成默认值，原因码断言会红。
        val result = cut("任意正文", hitStart = 2, hitEnd = 4, maxChars = 0)
        val rejected = result as Rejected
        assertEquals(INVALID_CAP, rejected.reasonCode)
    }

    @Test
    fun `窗口上限超硬守卫落拒绝`() {
        // 红点：超 2000 上限被照常裁剪，原因码断言会红。
        val result = cut("任意正文", hitStart = 2, hitEnd = 4, maxChars = 2001)
        val rejected = result as Rejected
        assertEquals(INVALID_CAP, rejected.reasonCode)
    }

    @Test
    fun `正文不超上限覆盖全文无省略`() {
        // 红点：恰好等于上限被误标窗口省略，或长度被裁，结果类型 / 长度断言会红。
        val text = "文".repeat(QuoteWindowCutter.DEFAULT_WINDOW_CHARS)
        val result = cut(text, hitStart = 40, hitEnd = 60) as FullText
        assertEquals(text.length, result.model.length)
        assertFalse(result.model.leadingEllipsis)
        assertFalse(result.model.trailingEllipsis)
    }

    @Test
    fun `同一输入两次截取逐字段一致`() {
        // 红点：截取依赖可变状态或遍历次序不确定，两次窗口区间 / 省略断言会红。
        val text = "确定性第一句，确定性第二句；确定性第三句。" + "甲".repeat(120)
        val first = cut(text, hitStart = 30, hitEnd = 32) as Window
        val second = cut(text, hitStart = 30, hitEnd = 32) as Window
        assertEquals(first.model.start, second.model.start)
        assertEquals(first.model.end, second.model.end)
        assertEquals(first.model.leadingEllipsis, second.model.leadingEllipsis)
        assertEquals(first.model.trailingEllipsis, second.model.trailingEllipsis)
        assertEquals(first.model.fallbackChars, second.model.fallbackChars)
    }

    @Test
    fun `命中首段起点贴全文无前置省略`() {
        // 红点：首段命中被补前置省略号，起点 / 省略断言会红。
        val text = "首段命中" + "乙".repeat(200)
        val result = cut(text, hitStart = 0, hitEnd = 4) as Window
        assertEquals(0, result.model.start)
        assertFalse(result.model.leadingEllipsis)
        assertTrue(result.model.trailingEllipsis)
    }

    @Test
    fun `命中末段终点贴全文无后置省略`() {
        // 红点：末段命中被补后置省略号，终点 / 省略断言会红。
        val text = "丙".repeat(200) + "末段命中"
        val result = cut(text, hitStart = 200, hitEnd = 204) as Window
        assertEquals(text.length, result.model.end)
        assertFalse(result.model.trailingEllipsis)
        assertTrue(result.model.leadingEllipsis)
    }

    @Test
    fun `无标点长串强制按窗口切不找边界`() {
        // 红点：长串无边界时误记回退量或强切超上限，回退量 / 长度断言会红。
        val text = "字".repeat(300)
        val result = cut(text, hitStart = 150, hitEnd = 151) as Window
        assertEquals(0, result.model.fallbackChars)
        assertEquals(QuoteWindowCutter.DEFAULT_WINDOW_CHARS, result.model.length)
    }

    @Test
    fun `命中区间超长落 TooLong 整段拒绝`() {
        // 红点：超大命中被软裁剪吞掉、不进 TooLong，结果类型 / 上限上下文断言会红。
        val text = "字".repeat(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 100)
        val result = cut(text, hitStart = 0, hitEnd = QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 1)
        val tooLong = result as TooLong
        assertEquals(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS + 1, tooLong.requested)
        assertEquals(QuoteWindowCutter.HARD_MAX_WINDOW_CHARS, tooLong.limit)
    }

    @Test
    fun `命中区间越界落拒绝`() {
        // 红点：越界命中被静默裁到章长以内，结果类型 / 原因码断言会红。
        val result = cut("十个字正文", hitStart = 300, hitEnd = 301)
        val rejected = result as Rejected
        assertEquals(OUT_OF_RANGE, rejected.reasonCode)
    }

    @Test
    fun `回退量在多夹具下均不为负`() {
        // 红点：回退量出现负值（方向记反），非负断言会红。
        val a = cut("甲".repeat(300), hitStart = 150, hitEnd = 151) as Window
        val b = cut("词一 词二 词三 词四 词五 词六", hitStart = 12, hitEnd = 14, maxChars = 10) as Window
        assertTrue(a.model.fallbackChars >= 0)
        assertTrue(b.model.fallbackChars >= 0)
    }
}
