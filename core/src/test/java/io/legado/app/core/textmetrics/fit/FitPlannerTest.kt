package io.legado.app.core.textmetrics.fit

import org.junit.Assert.assertEquals
import org.junit.Test

/** 装填子包验收：参数兜底、overflow 不丢、向上取整、代理对边界不切半。 */
class FitPlannerTest {

    @Test
    fun `空文本零页无溢出`() {
        val plan = FitPlanner.plan("", 5, 2)
        assertEquals(0, plan.pages)
        assertEquals("", plan.overflow)
    }

    @Test
    fun `非法参数兜底为一`() {
        assertEquals(1, FitPlanner.plan("abc", 0, 1).linesPerPage) // 行宽 <=0 兜底
        assertEquals(1, FitPlanner.plan("abc", 1, 0).linesPerPage) // 每页行数 <=0 兜底
    }

    @Test
    fun `切分前后拼回原文不丢字`() {
        val (first, rest) = PageTrimmer.trim("abcdef", 2, 1)
        assertEquals("abcdef", first + rest) // 本页加剩余必须完整还原原文
        assertEquals("ab", first)
        assertEquals("cdef", rest)
    }

    @Test
    fun `行数估算向上取整与整行模式`() {
        assertEquals(3, LineEstimator.lines(5, 2, breakAtWidth = false)) // 向上取整：半行占一行
        assertEquals(2, LineEstimator.lines(5, 2, breakAtWidth = true)) // 整行模式：余量不计
        assertEquals(2, LineEstimator.lines(4, 2, breakAtWidth = true)) // 整除仍为 2 行
        assertEquals(5, LineEstimator.lines(5, 0, breakAtWidth = false)) // 行宽非法兜底 1
        assertEquals(0, LineEstimator.lines(-3, 2, breakAtWidth = false)) // 负字符数回 0
    }

    @Test
    fun `短文本不足一页剩余为空`() {
        val (first, rest) = PageTrimmer.trim("ab", 5, 1)
        assertEquals("ab", first)
        assertEquals("", rest)
    }

    @Test
    fun `代理对边界不切半个字符`() {
        val (firstA, restA) = PageTrimmer.trim("😀ab", 2, 1)
        assertEquals("😀a", firstA) // 代理对整体留在首页
        assertEquals("b", restA)
        val (firstB, restB) = PageTrimmer.trim("ab😀", 2, 1)
        assertEquals("ab", firstB)
        assertEquals("😀", restB) // 落剩余段的代理对保持完整
        val (firstC, restC) = PageTrimmer.trim("😀😀ab", 2, 1)
        assertEquals("😀😀", firstC)
        assertEquals("ab", restC)
    }

    @Test
    fun `规划页数与溢出尾部`() {
        val plan = FitPlanner.plan("abcdefghij", 5, 1)
        assertEquals(2, plan.pages) // 10 字符 / 每页 5 字符 = 2 页
        val tail = FitPlanner.plan("abcdef", 2, 1)
        assertEquals("cdef", tail.overflow) // 尾部原文整体保留
    }
}
