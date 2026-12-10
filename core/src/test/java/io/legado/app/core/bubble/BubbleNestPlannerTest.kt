package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleNestPlanner] 气泡正文嵌套列表层级判定单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：单层、两层、三层、回退一层、超上限夹取、跳层拒绝、缩进单位 0 拒绝、缩进负拒绝、行集空
 * 拒绝、行数超上限拒绝、缩进非整数倍向下取整、幂等、混合升降序、最大层级边界、大样本抽样、确定序、
 * 缩进量换算、多行夹取留痕、首行非零层级、自定义缩进单位。每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleNestPlannerTest {

    /** 取已分层态；非 Layered 直接判红，便于取记录清单断言层级与缩进量。 */
    private fun layered(state: BubbleNestState): BubbleNestState.Layered {
        assertTrue("应为已分层态，实际 $state", state is BubbleNestState.Layered)
        return state as BubbleNestState.Layered
    }

    /** 取已夹取态；非 Clamped 直接判红，便于断言原层级 / 生效层级与夹取计数。 */
    private fun clamped(state: BubbleNestState): BubbleNestState.Clamped {
        assertTrue("应为已夹取态，实际 $state", state is BubbleNestState.Clamped)
        return state as BubbleNestState.Clamped
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: BubbleNestState): BubbleNestState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is BubbleNestState.Rejected)
        return state as BubbleNestState.Rejected
    }

    /** 构造一行：给定行首缩进空格数，正文占位。 */
    private fun nestRow(spaces: Int, content: String = "词条") = BubbleNestRow(spaces, content)

    /** 按空格数序列构造行清单；顺序即正文出现顺序。 */
    private fun nestRows(vararg spaces: Int) = spaces.map { nestRow(it) }

    @Test
    fun `单层 全部零缩进 归层级 0 缩进量 0`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 0, 0)))
        assertEquals(3, state.rowCount)
        assertEquals(listOf(0, 0, 0), state.records.map { it.level })
        assertEquals(listOf(0, 0, 0), state.records.map { it.indentSpaces })
        assertEquals(0, state.maxLevel)
    }

    @Test
    fun `两层 逐级加深 层级 0 1 缩进量按单位换算`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2)))
        assertEquals(listOf(0, 1), state.records.map { it.level })
        assertEquals(listOf(0, 2), state.records.map { it.indentSpaces })
        assertEquals(1, state.maxLevel)
    }

    @Test
    fun `三层 逐级加深 层级 0 1 2`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4)))
        assertEquals(listOf(0, 1, 2), state.records.map { it.level })
        assertEquals(2, state.maxLevel)
    }

    @Test
    fun `回退一层 层级 1 后落回 0 允许下降`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 0)))
        assertEquals(listOf(0, 1, 0), state.records.map { it.level })
        assertEquals(listOf(0, 2, 0), state.records.map { it.indentSpaces })
    }

    @Test
    fun `超上限夹取 原层级 4 生效 3 逐行留痕`() {
        val state = clamped(BubbleNestPlanner.plan(nestRows(0, 2, 4, 6, 8)))
        assertEquals(5, state.rowCount)
        assertEquals(1, state.clampedCount)
        val last = state.records.last()
        assertEquals(4, last.originalLevel)
        assertEquals(3, last.level)
        assertEquals(6, last.indentSpaces)
        assertTrue(last.clamped)
        assertEquals(3, state.maxLevel)
    }

    @Test
    fun `跳层拒绝 层级 0 直接到 2 JUMP_LEVEL`() {
        val r = rejected(BubbleNestPlanner.plan(nestRows(0, 4)))
        assertEquals(NestRejectReason.JUMP_LEVEL, r.reason)
        assertEquals(2, r.rowCount)
    }

    @Test
    fun `缩进单位 0 拒绝 UNIT_ZERO`() {
        val r = rejected(BubbleNestPlanner.plan(nestRows(0, 2), indentUnit = 0))
        assertEquals(NestRejectReason.UNIT_ZERO, r.reason)
        assertEquals(2, r.rowCount)
    }

    @Test
    fun `缩进为负 拒绝 NEGATIVE_INDENT`() {
        val r = rejected(BubbleNestPlanner.plan(nestRows(-1, 0)))
        assertEquals(NestRejectReason.NEGATIVE_INDENT, r.reason)
        assertEquals(2, r.rowCount)
    }

    @Test
    fun `行集为空 拒绝 EMPTY_ROWS`() {
        val r = rejected(BubbleNestPlanner.plan(emptyList()))
        assertEquals(NestRejectReason.EMPTY_ROWS, r.reason)
        assertEquals(0, r.rowCount)
    }

    @Test
    fun `行数超上限 拒绝 TOO_MANY_ROWS`() {
        val rows = List(NestBudget.MAX_ROWS + 1) { nestRow(0) }
        val r = rejected(BubbleNestPlanner.plan(rows))
        assertEquals(NestRejectReason.TOO_MANY_ROWS, r.reason)
        assertEquals(NestBudget.MAX_ROWS + 1, r.rowCount)
    }

    @Test
    fun `缩进非整数倍 向下取整 余量不计入层级`() {
        // 单位 2：空格 3 → 层级 1（余 1），空格 5 → 层级 2（余 1）。
        val state = layered(BubbleNestPlanner.plan(nestRows(3, 5)))
        assertEquals(listOf(1, 2), state.records.map { it.level })
        assertEquals(listOf(2, 4), state.records.map { it.indentSpaces })
    }

    @Test
    fun `幂等 同输入两次结论逐字段一致`() {
        val rows = nestRows(0, 2, 4, 2, 0)
        assertEquals(BubbleNestPlanner.plan(rows), BubbleNestPlanner.plan(rows))
    }

    @Test
    fun `混合升降序 层级序列按出现顺序稳定`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4, 2, 4, 0, 2)))
        assertEquals(listOf(0, 1, 2, 1, 2, 0, 1), state.records.map { it.level })
    }

    @Test
    fun `最大层级边界 等于上限放行 不夹取`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4, 6)))
        assertEquals(NestBudget.MAX_LEVEL, state.maxLevel)
        assertTrue(state.records.none { it.clamped })
    }

    @Test
    fun `大样本二十行交替 记录数与层级序列一致`() {
        val spaces = (0 until 20).flatMap { listOf(0, 2) }.take(20)
        val state = layered(BubbleNestPlanner.plan(spaces.map { nestRow(it) }))
        assertEquals(20, state.records.size)
        assertEquals((0 until 20).map { it % 2 }, state.records.map { it.level })
    }

    @Test
    fun `确定序 记录按行序号升序 不依赖 hash`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4, 2, 0, 2)))
        val rowIndexes = state.records.map { it.rowIndex }
        assertEquals(rowIndexes, rowIndexes.sorted())
        assertEquals((0 until 6).toList(), rowIndexes)
    }

    @Test
    fun `输出缩进量 等于生效层级乘单位`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4)))
        assertEquals(listOf(0, 2, 4), state.records.map { it.indentSpaces })
    }

    @Test
    fun `多行超上限夹取 夹取计数与留痕逐行回报`() {
        // 逐级加深到层级 4、5，两行均超上限 3；跳层口径为逐级 +1，不触发跳层拒绝。
        val state = clamped(BubbleNestPlanner.plan(nestRows(0, 2, 4, 6, 8, 10)))
        assertEquals(2, state.clampedCount)
        assertEquals(listOf(0, 1, 2, 3, 3, 3), state.records.map { it.level })
        assertEquals(listOf(0, 1, 2, 3, 4, 5), state.records.map { it.originalLevel })
        assertEquals(listOf(false, false, false, false, true, true), state.records.map { it.clamped })
    }

    @Test
    fun `首行非零层级 无上一层不判跳层`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(2, 4)))
        assertEquals(listOf(1, 2), state.records.map { it.level })
    }

    @Test
    fun `自定义缩进单位 按新档位整除换算`() {
        val state = layered(BubbleNestPlanner.plan(nestRows(4, 8), indentUnit = 4))
        assertEquals(listOf(1, 2), state.records.map { it.level })
        assertEquals(listOf(4, 8), state.records.map { it.indentSpaces })
    }
}
