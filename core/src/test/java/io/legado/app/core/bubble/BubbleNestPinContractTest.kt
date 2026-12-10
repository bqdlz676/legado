package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleNestPlanner] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [BubbleNestPlanner] / [BubbleNestState] 既有公开入口的
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；缩进单位 / 层级上限 / 行数上限沿用
 * [NestBudget] 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（逐级分层、缩进量换算）、边界值（上限等值放行、非整数倍向下取整）、
 * 拒绝分支（空集 / 超行数 / 单位零 / 负缩进 / 跳层）、上限夹取留痕、同输入幂等与行序确定。
 */
class BubbleNestPinContractTest {

    private fun layered(state: BubbleNestState): BubbleNestState.Layered {
        assertTrue("应落 Layered，实得 $state", state is BubbleNestState.Layered)
        return state as BubbleNestState.Layered
    }

    private fun clamped(state: BubbleNestState): BubbleNestState.Clamped {
        assertTrue("应落 Clamped，实得 $state", state is BubbleNestState.Clamped)
        return state as BubbleNestState.Clamped
    }

    private fun rejected(state: BubbleNestState): BubbleNestState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is BubbleNestState.Rejected)
        return state as BubbleNestState.Rejected
    }

    private fun nestRow(spaces: Int, content: String = "词条") = BubbleNestRow(spaces, content)

    private fun nestRows(vararg spaces: Int) = spaces.map { nestRow(it) }

    // ---- 拒绝分支 ----

    /** 行集为空：无可判定对象，落 Rejected(EMPTY_ROWS)，不造默认层级。 */
    @Test
    fun pin_emptyRows_rejectedEmptyRows() {
        // BubbleNestPlanner.kt:33-39 rows.isEmpty() → Rejected(EMPTY_ROWS)
        val r = rejected(BubbleNestPlanner.plan(emptyList()))
        assertEquals(NestRejectReason.EMPTY_ROWS, r.reason)
        assertEquals(0, r.rowCount)
    }

    /** 行数超上限：落 Rejected(TOO_MANY_ROWS)，交上层分段，不在内核做长尾换算。 */
    @Test
    fun pin_tooManyRows_rejected() {
        // BubbleNestPlanner.kt:42-48 rows.size > MAX_ROWS → Rejected(TOO_MANY_ROWS)
        // BubbleNestState.kt:36 MAX_ROWS = 32（兜底，对齐 BubbleListNumberState.MAX_ROWS）
        val rows = List(NestBudget.MAX_ROWS + 1) { nestRow(0) }
        val r = rejected(BubbleNestPlanner.plan(rows))
        assertEquals(NestRejectReason.TOO_MANY_ROWS, r.reason)
        assertEquals(NestBudget.MAX_ROWS + 1, r.rowCount)
    }

    /** 缩进单位为 0：整除口径非法，落 Rejected(UNIT_ZERO)，不猜默认档位。 */
    @Test
    fun pin_unitZero_rejected() {
        // BubbleNestPlanner.kt:51-57 indentUnit == 0 → Rejected(UNIT_ZERO)
        val r = rejected(BubbleNestPlanner.plan(nestRows(0, 2), indentUnit = 0))
        assertEquals(NestRejectReason.UNIT_ZERO, r.reason)
        assertEquals(2, r.rowCount)
    }

    /** 任一行缩进为负：落 Rejected(NEGATIVE_INDENT)，先于逐行换算拦下。 */
    @Test
    fun pin_negativeIndent_rejected() {
        // BubbleNestPlanner.kt:60-68 rawIndentSpaces < 0 → Rejected(NEGATIVE_INDENT)
        val r = rejected(BubbleNestPlanner.plan(nestRows(-1, 0)))
        assertEquals(NestRejectReason.NEGATIVE_INDENT, r.reason)
        assertEquals(2, r.rowCount)
    }

    /** 相对上一行原始层级增超过 1：落 Rejected(JUMP_LEVEL)，须补中间层或拆段。 */
    @Test
    fun pin_jumpLevel_rejected() {
        // BubbleNestPlanner.kt:83-89 rawLevel - previous > 1 → Rejected(JUMP_LEVEL)
        val r = rejected(BubbleNestPlanner.plan(nestRows(0, 4)))
        assertEquals(NestRejectReason.JUMP_LEVEL, r.reason)
        assertEquals(2, r.rowCount)
    }

    // ---- 正常路径 ----

    /** 逐级加深：层级按缩进整除单位换算，缩进量 = 生效层级 × 单位。 */
    @Test
    fun pin_layeredNormal_levelsAndIndentSpaces() {
        // BubbleNestPlanner.kt:77 rawLevel = rawIndentSpaces / indentUnit（向下取整）
        // BubbleNestPlanner.kt:98 indentSpaces = effectiveLevel × indentUnit
        // BubbleNestPlanner.kt:106 Layered(records, maxLevel, rowCount)
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4)))
        assertEquals(listOf(0, 1, 2), state.records.map { it.level })
        assertEquals(listOf(0, 2, 4), state.records.map { it.indentSpaces })
        assertEquals(2, state.maxLevel)
        assertEquals(3, state.rowCount)
    }

    /** 非整数倍缩进：余量不计入层级，向下取整。 */
    @Test
    fun pin_floorDivisionNonMultiple_floorRemainderDropped() {
        // BubbleNestPlanner.kt:77 非负整数除法即向下取整，非整数倍余量不计入层级
        // 单位 2：空格 3 → 层级 1（余 1），空格 5 → 层级 2（余 1）
        val state = layered(BubbleNestPlanner.plan(nestRows(3, 5)))
        assertEquals(listOf(1, 2), state.records.map { it.level })
        assertEquals(listOf(2, 4), state.records.map { it.indentSpaces })
    }

    // ---- 上限夹取 ----

    /** 原始层级超上限：生效层级封顶到 MAX_LEVEL，原层级 / 夹取标记逐行留痕。 */
    @Test
    fun pin_clampedAboveMaxLevel_keepsOriginalAndEffective() {
        // BubbleNestPlanner.kt:78-79 clamped = rawLevel > MAX_LEVEL；effectiveLevel 封顶
        // BubbleNestPlanner.kt:92 夹取行计入 clampedCount
        // BubbleNestPlanner.kt:108-113 Clamped(records, maxLevel, rowCount, clampedCount)
        val state = clamped(BubbleNestPlanner.plan(nestRows(0, 2, 4, 6, 8)))
        assertEquals(1, state.clampedCount)
        assertEquals(3, state.maxLevel)
        val last = state.records.last()
        assertEquals(4, last.originalLevel)
        assertEquals(3, last.level)
        assertEquals(6, last.indentSpaces)
        assertTrue(last.clamped)
    }

    /** 上限等值放行：原始层级等于 MAX_LEVEL 不夹取。 */
    @Test
    fun pin_maxLevelBoundary_equalAllowedNotClamped() {
        // BubbleNestPlanner.kt:78 clamped 判定为 rawLevel > MAX_LEVEL（等值不触发）
        // BubbleNestState.kt:29 MAX_LEVEL = 3（兜底，对齐 IndentHierarchy / InterlinearNote 先例）
        val state = layered(BubbleNestPlanner.plan(nestRows(0, 2, 4, 6)))
        assertEquals(NestBudget.MAX_LEVEL, state.maxLevel)
        assertTrue(state.records.none { it.clamped })
        assertFalse("原始层级 3 未超上限", state.records.last().clamped)
    }

    // ---- 幂等 / 确定序 ----

    /** 同输入两次结论逐字段一致；记录按行序号升序稳定排列，不依赖集合 hash 序。 */
    @Test
    fun pin_idempotent_deterministicRowOrder() {
        // BubbleNestPlanner.kt:15-16 纯函数、同输入两次结论逐字段一致（幂等）
        // BubbleNestPlanner.kt:94-101 records 按 forEachIndexed 行序追加
        val rows = nestRows(0, 2, 4, 2, 0, 2)
        assertEquals(BubbleNestPlanner.plan(rows), BubbleNestPlanner.plan(rows))
        val state = layered(BubbleNestPlanner.plan(rows))
        val rowIndexes = state.records.map { it.rowIndex }
        assertEquals((0 until 6).toList(), rowIndexes)
        assertEquals(rowIndexes, rowIndexes.sorted())
    }

    // ---- 冻结常量 ----

    /** 三项默认阈值沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_defaultBudgetConstants_frozen() {
        // BubbleNestState.kt:20 INDENT_UNIT = 2（兜底：对齐 IndentHierarchy.kt:35）
        assertEquals(2, NestBudget.INDENT_UNIT)
        // BubbleNestState.kt:29 MAX_LEVEL = 3（兜底：对齐 IndentHierarchy.kt:38 等先例）
        assertEquals(3, NestBudget.MAX_LEVEL)
        // BubbleNestState.kt:36 MAX_ROWS = 32（兜底：对齐 BubbleListNumberState.kt:21）
        assertEquals(32, NestBudget.MAX_ROWS)
    }
}
