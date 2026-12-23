package io.legado.app.core.readingdeepen

import io.legado.app.core.readingdeepen.balance.BalancePlanner
import io.legado.app.core.readingdeepen.balance.BalanceTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingdeepen/balance 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空表基线、容量非法、顺序守恒、极端窄宽单字兜底、各行宽不超容量、方差非负、
 * 目标行数达成、方差不劣于贪心、文字短于目标行数留痕、时间戳回传、CJK 长串均衡。
 */
class BalanceTest {

    private fun greedyWidths(text: String, capacity: Int): List<Int> {
        val res = mutableListOf<Int>()
        var w = 0
        for (ch in text) {
            val cw = if (ch.code < 128) 1 else 2
            if (w + cw > capacity && w > 0) {
                res += w
                w = 0
            }
            w += cw
        }
        if (w > 0) res += w
        return res
    }

    private fun variance(ws: List<Int>): Double {
        val mean = ws.average()
        return ws.sumOf { (it - mean) * (it - mean) } / ws.size
    }

    @Test
    fun `空文本返回空回执基线`() {
        val plan = BalancePlanner.plan("", capacity = 4, nowMs = 100)
        assertTrue(plan.slots.isEmpty())
        assertFalse(plan.invalid)
        assertEquals(0, plan.totalChars)
        assertEquals(100, plan.recordedAtMs)
    }

    @Test
    fun `容量非正判 invalid 并留痕`() {
        val plan = BalancePlanner.plan("春", capacity = 0, nowMs = 200)
        assertTrue(plan.invalid)
        assertTrue(plan.traces.any { it is BalanceTrace.InvalidParameter })
    }

    @Test
    fun `均衡不改变阅读顺序且字数守恒`() {
        val text = "春夏秋冬"
        val plan = BalancePlanner.plan(text, capacity = 8, nowMs = 300)
        assertEquals(text, plan.joined)
        assertTrue(plan.orderPreserved)
        assertEquals(4, plan.totalChars)
    }

    @Test
    fun `极端窄宽退化为单字一行兜底`() {
        val text = "春夏秋冬"
        val plan = BalancePlanner.plan(text, capacity = 1, nowMs = 400)
        assertTrue(plan.fallback)
        assertEquals(4, plan.slots.size)
        assertTrue(plan.slots.all { it.text.length == 1 })
        val trace = plan.traces.filterIsInstance<BalanceTrace.NarrowFallback>().firstOrNull()
        assertTrue(trace != null && trace.charCount == 4)
    }

    @Test
    fun `非兜底各行宽不超容量`() {
        val plan = BalancePlanner.plan("abcdefgh", capacity = 4, nowMs = 500)
        assertTrue(plan.slots.all { it.width <= 4 })
        assertFalse(plan.fallback)
    }

    @Test
    fun `方差非负`() {
        val plan = BalancePlanner.plan("abcdefgh", capacity = 4, nowMs = 600)
        assertTrue(plan.variance >= 0.0)
    }

    @Test
    fun `目标行数达成且等宽方差为零`() {
        val plan = BalancePlanner.plan("abcdefgh", capacity = 4, nowMs = 700, targetLines = 2)
        assertEquals(2, plan.slots.size)
        assertEquals(0.0, plan.variance, 1e-9)
    }

    @Test
    fun `方差最小化结果不劣于顺序贪心`() {
        val text = "abcdefghij"
        val plan = BalancePlanner.plan(text, capacity = 4, nowMs = 800)
        val greedy = greedyWidths(text, 4)
        assertTrue(plan.variance <= variance(greedy) + 1e-9)
        assertTrue(plan.traces.any { it is BalanceTrace.VarianceChosen })
    }

    @Test
    fun `文字短于目标行数按实际行数落版并留痕`() {
        val plan = BalancePlanner.plan("ab", capacity = 4, nowMs = 900, targetLines = 5)
        assertEquals(2, plan.slots.size)
        val trace = plan.traces.filterIsInstance<BalanceTrace.InsufficientText>().firstOrNull()
        assertTrue(trace != null && trace.requestedLines == 5 && trace.actualLines == 2)
    }

    @Test
    fun `CJK 长串按容量均衡成两行`() {
        val plan = BalancePlanner.plan("春夏秋冬秋冬", capacity = 6, nowMs = 1000)
        assertEquals(2, plan.slots.size)
        assertTrue(plan.orderPreserved)
        assertEquals(1000, plan.recordedAtMs)
    }
}
