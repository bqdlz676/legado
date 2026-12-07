package io.legado.app.core.bookthumb

import io.legado.app.core.bookthumb.budget.BookthumbBudget
import io.legado.app.core.bookthumb.budget.BudgetResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookthumbBudget] 预算截断纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空原文落 EmptySource；负预算 / 预算 0 落 EmptyBudget；
 * 未超预算原样；超预算末位补单字符省略号；成品长度恒 ≤ 预算；同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class BudgetTest {

    /** 从 Fitted 结论取结果行；非 Fitted 分支直接断言失败。 */
    private fun fittedRow(result: BudgetResult) = (result as BudgetResult.Fitted).row

    /** 从 Ellipsized 结论取结果行；非 Ellipsized 分支直接断言失败。 */
    private fun ellipsizedRow(result: BudgetResult) = (result as BudgetResult.Ellipsized).row

    @Test
    fun `空原文返回 EmptySource 不出成品`() {
        // 红点：空串被当成正常截断出空成品，本用例类型断言会红。
        val result = BookthumbBudget.truncate("", 5)
        assertTrue(result is BudgetResult.EmptySource)
    }

    @Test
    fun `负预算返回 EmptyBudget 空态`() {
        // 红点：负预算被按零槽位截断或抛异常，本用例类型断言会红。
        val result = BookthumbBudget.truncate("一段长文", -3)
        assertTrue(result is BudgetResult.EmptyBudget)
    }

    @Test
    fun `预算为 0 返回 EmptyBudget 空态`() {
        // 红点：预算 0 仍产出可见缩略，本用例类型断言会红。
        val result = BookthumbBudget.truncate("一段长文", 0)
        assertTrue(result is BudgetResult.EmptyBudget)
    }

    @Test
    fun `未超预算原样返回不加省略号`() {
        // 红点：短文被误加省略号或截短，本用例成品与标记断言会红。
        val row = fittedRow(BookthumbBudget.truncate("短", 5))
        assertEquals("短", row.output)
        assertEquals(0, row.droppedCount)
        assertFalse(row.ellipsized)
    }

    @Test
    fun `超预算截断后末位补省略号`() {
        // 红点：正文槽位与省略号槽位算反，或省略号未追加，本用例成品断言会红。
        val source = "一二三四五六七八九十"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 5))
        assertEquals("一二三四…", row.output)
        assertTrue(row.ellipsized)
    }

    @Test
    fun `预算 1 时长文成品仅省略号`() {
        // 红点：budget=1 时正文槽位算出负值或崩，本用例成品断言会红。
        val source = "一二三四五六七八九十"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 1))
        assertEquals("…", row.output)
        assertEquals(source.length, row.droppedCount)
    }

    @Test
    fun `成品长度恒不超预算槽位`() {
        // 红点：省略号占槽未从正文槽位扣除，成品超长，本用例长度断言会红。
        val source = "一二三四五六七八九十"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 5))
        assertTrue(row.output.length <= 5)
    }

    @Test
    fun `被截字符数按正文槽位核算`() {
        // 红点：droppedCount 漏算省略号占用槽位，本用例计数断言会红。
        val source = "一二三四五六七八九十"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 5))
        assertEquals(6, row.droppedCount)
    }

    @Test
    fun `原文长度等于预算仍走 Fitted`() {
        // 红点：等长边界被误判为超预算加省略号，本用例类型断言会红。
        val result = BookthumbBudget.truncate("abcde", 5)
        assertTrue(result is BudgetResult.Fitted)
        assertEquals("abcde", fittedRow(result).output)
    }

    @Test
    fun `追加的省略号为单字符 U+2026 且成品不超槽位`() {
        // 红点：省略号写成三点 "..." 占三槽，本用例结尾字符与长度断言会红。
        val source = "一二三四五六七八九十"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 4))
        assertEquals('…', row.output.last())
        assertEquals(4, row.output.length)
    }

    @Test
    fun `结果行带回原文与预算槽位`() {
        // 红点：结果行原始入参丢失，回源核对缺字段，本用例字段断言会红。
        val source = "山河壮阔"
        val row = ellipsizedRow(BookthumbBudget.truncate(source, 3))
        assertEquals(source, row.original)
        assertEquals(3, row.budget)
    }

    @Test
    fun `同输入两次结果逐字段一致`() {
        // 红点：截断依赖不稳定源，两次结果不等，本用例相等断言会红。
        val first = BookthumbBudget.truncate("同输入长文需截断", 4)
        val second = BookthumbBudget.truncate("同输入长文需截断", 4)
        assertEquals((first as BudgetResult.Ellipsized).row, (second as BudgetResult.Ellipsized).row)
    }
}
