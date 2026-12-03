package io.legado.app.core.quote

import io.legado.app.core.quote.NestingReason.EMPTY_TEXT
import io.legado.app.core.quote.NestingResult.Balanced
import io.legado.app.core.quote.NestingResult.Rejected
import io.legado.app.core.quote.NestingResult.Unbalanced
import io.legado.app.core.quote.QuoteFamily.CORNER
import io.legado.app.core.quote.QuoteFamily.SINGLE
import io.legado.app.core.quote.QuoteFamily.STRAIGHT_DOUBLE
import io.legado.app.core.quote.QuoteFamily.WHITE_CORNER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteNestingBalancer] 嵌套引号配对与层级度量单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：方向家族按栈顶家族配对，直双引号交替开闭；外层层级 1、
 * 逐层加深；超 [MAX_QUOTE_DEPTH] 封顶并置 depthCapped；未闭合 / 错配走 Unbalanced，
 * 空文本走 Rejected；同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteNestingBalancerTest {

    private fun run(text: String): NestingResult = QuoteNestingBalancer.analyze(text)

    @Test
    fun `无引号文本配平零层级`() {
        // 红点：无引号文本被记记号或误判不配平。
        val result = run("君子曰学不可以已") as Balanced
        assertTrue(result.spans.isEmpty())
        assertEquals(0, result.maxDepth)
        assertFalse(result.depthCapped)
    }

    @Test
    fun `单对直角引号层级为一`() {
        val result = run("他说「知行合一」便住口") as Balanced
        assertEquals(2, result.spans.size)
        assertEquals(CORNER, result.spans[0].family)
        assertEquals(1, result.spans[0].level)
        assertEquals(1, result.maxDepth)
    }

    @Test
    fun `两层嵌套层级递增`() {
        // 红点：内层层级未在第一层之上加深，或闭引号层级错位。
        val result = run("「前人有言『知足不辱』，记下来」") as Balanced
        assertEquals(4, result.spans.size)
        assertEquals(1, result.spans[0].level)
        assertEquals(2, result.spans[1].level)
        assertEquals(2, result.spans[2].level)
        assertEquals(1, result.spans[3].level)
        assertEquals(2, result.maxDepth)
    }

    @Test
    fun `多家族混合各自配对`() {
        val result = run("「外层『内层“再内层”』收尾」") as Balanced
        assertEquals(6, result.spans.size)
        assertEquals(3, result.maxDepth)
        assertFalse(result.depthCapped)
    }

    @Test
    fun `未闭合开引号走不配平出口`() {
        // 红点：未闭合引号被静默当配平，或崩溃出空态。
        val result = run("「前言不搭后语") as Unbalanced
        assertEquals(1, result.openUnclosed)
        assertEquals(0, result.closeUnmatched)
    }

    @Test
    fun `无匹配闭引号走不配平出口`() {
        val result = run("」单独一个闭引号") as Unbalanced
        assertEquals(0, result.openUnclosed)
        assertEquals(1, result.closeUnmatched)
    }

    @Test
    fun `直双引号按次序交替配对`() {
        val result = run("他说\"适可而止\"便回身") as Balanced
        assertEquals(2, result.spans.size)
        assertEquals(STRAIGHT_DOUBLE, result.spans[0].family)
        assertEquals(STRAIGHT_DOUBLE, result.spans[1].family)
    }

    @Test
    fun `超三层嵌套封顶并置标志`() {
        // 红点：层级无限加深不封顶，或封顶后 depthCapped 未置位。
        val deep = "「『“‘’”』」"
        val result = run(deep) as Balanced
        assertTrue(result.depthCapped)
        assertEquals(MAX_QUOTE_DEPTH, result.spans.maxOf { it.level })
        assertTrue(result.maxDepth > MAX_QUOTE_DEPTH)
    }

    @Test
    fun `空文本拒绝`() {
        val result = run("") as Rejected
        assertEquals(EMPTY_TEXT, result.reasonCode)
    }

    @Test
    fun `纯空白文本拒绝`() {
        val result = run(" 　\t") as Rejected
        assertEquals(EMPTY_TEXT, result.reasonCode)
    }

    @Test
    fun `记号偏移与字符位置对齐`() {
        val result = run("开头「中段」收尾") as Balanced
        assertEquals(2, result.spans[0].start)
        assertEquals(3, result.spans[0].end)
        assertEquals(CORNER, result.spans[1].family)
    }

    @Test
    fun `同输入两次分析结果一致`() {
        // 红点：配对依赖可变栈序之外的全局状态，两次结论不一致。
        val first = run("「一『二』三」")
        val second = run("「一『二』三」")
        assertEquals(first, second)
    }

    @Test
    fun `错配家族闭引号记为无匹配`() {
        // 红点：直角闭引号误配白直角开引号，栈状态串栈。
        val result = run("『内层」") as Unbalanced
        assertEquals(1, result.openUnclosed)
        assertEquals(1, result.closeUnmatched)
    }

    @Test
    fun `弯单引号成对识别`() {
        val result = run("‘曲则全’一句") as Balanced
        assertEquals(2, result.spans.size)
        assertEquals(SINGLE, result.spans[0].family)
    }
}
