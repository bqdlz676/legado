package io.legado.app.core.cache.budget.size

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SizeBudgetPlanner] 容量预算分配纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：权重比例、最大余数取整补偿、同余按 key 字典序兜底、
 * 总和恒等、上限 ≤0 全零不除零、下限保底、下限总和超上限拒绝、各非法输入走 Rejected、
 * 同输入两次逐序一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SizeBudgetTestLegacy {

    /** 造类别规格：键 / 权重 / 下限。 */
    private fun cat(key: String, weight: Int, floor: Long = 0L): SizeCategory =
        SizeCategory(key = key, weight = weight, floorBytes = floor)

    /** 取分配结果行；非 Allocated 分支直接断言失败。 */
    private fun rowsOf(limit: Long, vararg cats: SizeCategory): List<SizeRow> {
        val verdict = SizeBudgetPlanner.allocate(limit, cats.toList())
        assertTrue("应走 Allocated 分支", verdict is SizeVerdict.Allocated)
        return (verdict as SizeVerdict.Allocated).rows
    }

    @Test
    fun `等权两类平分且总和严格等于上限`() {
        // 红点：份额不按权重切，或取整后总和与上限差 1 字节。
        val rows = rowsOf(100L, cat("a", 1), cat("b", 1))
        assertEquals(100L, rows.sumOf { it.allocatedBytes })
        assertEquals(50L, rows[0].allocatedBytes)
        assertEquals(50L, rows[1].allocatedBytes)
    }

    @Test
    fun `权重两倍者分到两倍份额`() {
        // 红点：权重比被忽略，两类退回平分。
        val rows = rowsOf(99L, cat("a", 2), cat("b", 1))
        assertEquals(66L, rows[0].allocatedBytes)
        assertEquals(33L, rows[1].allocatedBytes)
    }

    @Test
    fun `取整补偿余数按字典序补给第一类`() {
        // 红点：补偿序改成哈希序或权重序，拿到余数的类别错位；remainderGranted 标记失真。
        val rows = rowsOf(10L, cat("a", 1), cat("b", 1), cat("c", 1))
        assertEquals(4L, rows[0].allocatedBytes)
        assertEquals(3L, rows[1].allocatedBytes)
        assertEquals(3L, rows[2].allocatedBytes)
        assertTrue(rows[0].remainderGranted)
        assertTrue(!rows[1].remainderGranted)
    }

    @Test
    fun `上限为 0 全零且不除零`() {
        // 红点：limit=0 时仍按权重做除法，出现除零或负份额。
        val rows = rowsOf(0L, cat("a", 1), cat("b", 2))
        assertEquals(0L, rows.sumOf { it.allocatedBytes })
        assertEquals(0L, rows[0].allocatedBytes)
    }

    @Test
    fun `上限为负同样全零`() {
        // 红点：负上限被当成正预算继续分配。
        val rows = rowsOf(-5L, cat("a", 1))
        assertEquals(0L, rows.sumOf { it.allocatedBytes })
    }

    @Test
    fun `下限保底计入份额且不被比例压低`() {
        // 红点：保底先行被跳过，下限类别只按权重拿份额。
        val rows = rowsOf(40L, cat("a", 1, floor = 20L), cat("b", 1))
        assertEquals(30L, rows[0].allocatedBytes)
        assertEquals(10L, rows[1].allocatedBytes)
    }

    @Test
    fun `下限总和超上限走拒绝分支`() {
        // 红点：保底无法满足时被静默压成某类下限，而不是拒绝受理。
        val verdict = SizeBudgetPlanner.allocate(
            100L,
            listOf(cat("a", 1, floor = 60L), cat("b", 1, floor = 60L)),
        )
        assertTrue(verdict is SizeVerdict.Rejected)
    }

    @Test
    fun `空类别清单走拒绝分支`() {
        // 红点：空清单被当成合法空规划返回 Allocated。
        val verdict = SizeBudgetPlanner.allocate(100L, emptyList())
        assertTrue(verdict is SizeVerdict.Rejected)
    }

    @Test
    fun `权重非正走拒绝分支`() {
        // 红点：0 权重被当作合法档位分到零份额。
        val verdict = SizeBudgetPlanner.allocate(100L, listOf(cat("a", 0)))
        assertTrue(verdict is SizeVerdict.Rejected)
    }

    @Test
    fun `下限为负走拒绝分支`() {
        // 红点：负下限被钳成 0 而不拒绝，占用口径失真。
        val verdict = SizeBudgetPlanner.allocate(100L, listOf(cat("a", 1, floor = -1L)))
        assertTrue(verdict is SizeVerdict.Rejected)
    }

    @Test
    fun `空白类别键走拒绝分支`() {
        // 红点：空白键进入分配，字典序兜底失去锚点。
        val verdict = SizeBudgetPlanner.allocate(100L, listOf(cat("  ", 1)))
        assertTrue(verdict is SizeVerdict.Rejected)
    }

    @Test
    fun `同输入两次分配逐序一致`() {
        // 红点：分配序依赖哈希表迭代序，两次运行结果错位。
        val first = rowsOf(13L, cat("b", 2), cat("a", 1), cat("c", 3))
        val second = rowsOf(13L, cat("b", 2), cat("a", 1), cat("c", 3))
        assertEquals(first.map { it.key to it.allocatedBytes }, second.map { it.key to it.allocatedBytes })
    }
}
