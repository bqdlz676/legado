package io.legado.app.core.text.layout.whitespace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 留白呼吸：密度评分 / 扩收预算 / 守恒分配 / 统计单测（纯 JVM，只用 org.junit + Kotlin 标准库）。
 *
 * 覆盖口径：①capacity ≤0 判 invalid ②density 钳到 0..1 标 clamped ③密度越低分越高
 * ④calmLimit 越界钳制标 clamped ⑤空表返空标 empty ⑥总扩量不超容量冗余
 * ⑦每单元保留最小行数 ⑧总收不足缩扩标 shortfall ⑨扩总量等于收总量（守恒）
 * ⑩舍入余量归分最高单元标 remainderMoved ⑪统计与输入一致。断言全部针对真实数值，
 * 不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class BreathWhitespaceTest {

    private companion object {
        const val LINE_HEIGHT: Double = 24.0
        const val MIN_KEEP: Int = 2
    }

    private val units = listOf(
        BreathUnit(0, 2, 10), // 0.20 疏
        BreathUnit(1, 8, 10), // 0.80 密
        BreathUnit(2, 3, 10), // 0.30 疏
        BreathUnit(3, 9, 10), // 0.90 密
    )

    // —— ① capacity ≤0 判 invalid ——

    @Test
    fun `capacity non positive flags invalid`() {
        val zero = BreathUnit(0, 2, 0)
        val neg = BreathUnit(1, 2, -3)
        assertTrue(zero.invalid)
        assertTrue(neg.invalid)
        assertEquals(0.0, zero.density, 1e-9)
        assertFalse(units[0].invalid)
    }

    // —— ② density 钳到 0..1 标 clamped ——

    @Test
    fun `density outside zero one clamps and flagged`() {
        val overfull = BreathUnit(0, 12, 10) // 1.2
        val negative = BreathUnit(1, -2, 10) // -0.2
        assertTrue(overfull.clamped)
        assertTrue(negative.clamped)
        assertEquals(1.0, overfull.density, 1e-9)
        assertEquals(0.0, negative.density, 1e-9)
        assertFalse(units[0].clamped)
    }

    // —— ③ 密度越低分越高 ——

    @Test
    fun `score decreases as density rises`() {
        val result = BreathScore.score(units, calmLimit = 0.5)
        val byIndex = result.scores.associateBy { it.index }
        // 疏侧：0.20 的分高于 0.30
        assertTrue(byIndex.getValue(0).score > byIndex.getValue(2).score)
        // 密侧：0.80 的分高于 0.90（两者皆负，−sqrt(0.8) > −sqrt(0.9)）
        assertTrue(byIndex.getValue(1).score > byIndex.getValue(3).score)
        assertEquals(sqrt(0.8), byIndex.getValue(0).score, 1e-9)
        assertEquals(-sqrt(0.9), byIndex.getValue(3).score, 1e-9)
    }

    // —— ④ calmLimit 越界钳制标 clamped ——

    @Test
    fun `calmLimit out of range clamps and flagged`() {
        val low = BreathScore.score(units, calmLimit = -0.3)
        val high = BreathScore.score(units, calmLimit = 1.7)
        assertTrue(low.clamped)
        assertTrue(high.clamped)
        assertEquals(0.5, low.calmLimit, 1e-9)
        assertEquals(0.5, high.calmLimit, 1e-9)
        assertFalse(BreathScore.score(units).clamped)
    }

    // —— ⑤ 空表返空标 empty ——

    @Test
    fun `empty unit list returns empty result flagged`() {
        val result = BreathScore.score(emptyList())
        assertTrue(result.empty)
        assertTrue(result.scores.isEmpty())
        val budget = Budget.budget(emptyList(), 100.0, LINE_HEIGHT, MIN_KEEP)
        val allocated = Allocate.allocate(emptyList(), result.scores, budget)
        assertTrue(allocated.allocations.isEmpty())
        assertEquals(0.0, allocated.totalExpandPx, 1e-9)
    }

    // —— ⑥ 总扩量不超容量冗余 ——

    @Test
    fun `total expansion within redundant cap per unit and total`() {
        val score = BreathScore.score(units)
        val budget = Budget.budget(units, 200.0, LINE_HEIGHT, MIN_KEEP)
        val result = Allocate.allocate(units, score.scores, budget)

        assertTrue(result.totalExpandPx <= budget.expandCapPx + 1e-9)
        val caps = budget.items.associateBy { it.index }
        result.allocations.forEach { a ->
            assertTrue(a.expandPx <= (caps.getValue(a.index).redundantPx) + 1e-9)
        }
    }

    // —— ⑦ 每单元保留最小行数 ——

    @Test
    fun `compressed unit keeps at least minimum lines`() {
        val score = BreathScore.score(units)
        val budget = Budget.budget(units, 200.0, LINE_HEIGHT, MIN_KEEP)
        val result = Allocate.allocate(units, score.scores, budget)
        val items = budget.items.associateBy { it.index }

        result.allocations.forEach { a ->
            val item = items.getValue(a.index)
            assertTrue(a.compressPx <= item.compressiblePx + 1e-9)
            // 未被压缩的单元（可压缩量为 0）保持原空位，最小保留行约束只套到实际被压的单元。
            if (a.compressPx <= 1e-9) return@forEach
            val keptLines = item.spareLines - (a.compressPx / LINE_HEIGHT).toInt()
            assertTrue(keptLines >= MIN_KEEP)
        }
    }

    // —— ⑧ 总收不足时缩扩标 shortfall ——

    @Test
    fun `insufficient compression scales expansion down flagged shortfall`() {
        // u0 空位 3，可压缩仅 1 行（24px）；请求 500px 远超可收池。
        val sparsePoor = listOf(
            BreathUnit(0, 1, 4),
            BreathUnit(1, 8, 10),
            BreathUnit(2, 9, 10),
        )
        val score = BreathScore.score(sparsePoor)
        val budget = Budget.budget(sparsePoor, 500.0, LINE_HEIGHT, MIN_KEEP)

        assertTrue(budget.shortfall)
        assertTrue(budget.targetExpandPx <= budget.compressCapPx + 1e-9)
        assertEquals(1.0 * LINE_HEIGHT, budget.compressCapPx, 1e-9)

        val result = Allocate.allocate(sparsePoor, score.scores, budget)
        assertTrue(result.totalExpandPx <= budget.compressCapPx + 1e-9)
    }

    // —— ⑨ 扩总量等于收总量（守恒） ——

    @Test
    fun `total expansion equals total compression`() {
        val score = BreathScore.score(units)
        val budget = Budget.budget(units, 200.0, LINE_HEIGHT, MIN_KEEP)
        val result = Allocate.allocate(units, score.scores, budget)

        assertEquals(result.totalCompressPx, result.totalExpandPx, 1e-9)
        assertEquals(0.0, result.balanceResidualPx, 1e-9)
        assertFalse(result.unbalanced)
    }

    // —— ⑩ 舍入余量归分最高单元标 remainderMoved ——

    @Test
    fun `rounding remainder goes to highest score unit flagged`() {
        val score = BreathScore.score(units)
        // 30px 不足两行，密侧权重 u3(0.90) > u1(0.80)；舍入余量归集到 u3。
        val budget = Budget.budget(units, 30.0, LINE_HEIGHT, MIN_KEEP)
        val result = Allocate.allocate(units, score.scores, budget)

        assertTrue(result.remainderMoved)
        val moved = result.allocations.filter { it.remainderMoved }.map { it.index }.toSet()
        assertEquals(setOf(3), moved)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats match inputs`() {
        val score = BreathScore.score(units)
        val budget = Budget.budget(units, 200.0, LINE_HEIGHT, MIN_KEEP)
        val result = Allocate.allocate(units, score.scores, budget)
        val stats = BreathStats.summarize(units, score, budget, result)

        assertEquals(4, stats.unitCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(0, stats.shortfallCount)
        assertEquals(0, stats.unbalancedCount)
        assertEquals(result.totalExpandPx, stats.totalExpandPx, 1e-9)
        assertEquals(result.totalCompressPx, stats.totalCompressPx, 1e-9)
        assertEquals(result.balanceResidualPx, stats.balanceResidualPx, 1e-9)

        val expectedMax = result.allocations.maxOf { max(it.expandPx, it.compressPx) }
        assertEquals(expectedMax, stats.maxAdjustPx, 1e-9)
        assertEquals(
            result.allocations.count { it.remainderMoved },
            stats.remainderMovedCount,
        )
        assertTrue(stats.maxAdjustPx >= 0.0)
        assertTrue(abs(stats.totalExpandPx - stats.totalCompressPx) <= 1e-9)
    }
}
