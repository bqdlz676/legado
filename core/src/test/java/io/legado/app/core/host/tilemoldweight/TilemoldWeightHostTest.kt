package io.legado.app.core.host.tilemoldweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窑位双权重排序单测：覆盖两套方案、TopK 截断、贡献分解、非法剔除、幂等与空态统计。
 */
class TilemoldWeightHostTest {

    private val host = TilemoldWeightHost()

    @Test
    fun `均衡方案成品率高者靠前`() {
        // A 层数高且成品率高；B 两项均低，均衡方案下 A 应居首。
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", 5, 0.5))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        assertEquals("A", r.topK.first().id)
    }

    @Test
    fun `重产量方案层数高者靠前`() {
        // A 层数高、成品率低；B 层数低、成品率高；重产量方案七层权重下 A 居首。
        val slots = listOf(KilnSlot("A", 10, 0.2), KilnSlot("B", 3, 0.9))
        val r = host.rank(slots, WeightScheme.OUTPUT_FIRST, 10)
        assertEquals("A", r.topK.first().id)
    }

    @Test
    fun `TopK 截断到指定名次`() {
        val slots = listOf(
            KilnSlot("A", 10, 0.9),
            KilnSlot("B", 8, 0.8),
            KilnSlot("C", 6, 0.7)
        )
        val r = host.rank(slots, WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.all.size)
    }

    @Test
    fun `贡献两段之和等于总分`() {
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", 5, 0.5))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        for (score in r.all) {
            assertEquals(score.total, score.tierSegment + score.yieldSegment, 1e-9)
        }
    }

    @Test
    fun `两套方案可切换且榜首可不同`() {
        // 翻转例：A 层数高、成品率低；B 层数低、成品率高。取 yield=0.1/1.0 避免均衡下两路抵消并列，
        // 均衡(0.5,0.5) 下 B=0.65>A=0.55 靠前，重产量(0.7,0.3) 下 A=0.73>B=0.51 靠前。
        val slots = listOf(KilnSlot("A", 10, 0.1), KilnSlot("B", 3, 1.0))
        val balanced = host.rank(slots, WeightScheme.BALANCED, 10)
        val output = host.rank(slots, WeightScheme.OUTPUT_FIRST, 10)
        assertTrue(balanced.topK.first().id != output.topK.first().id)
    }

    @Test
    fun `负层数候选被剔除并计数`() {
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", -2, 0.8))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        assertEquals(1, r.excluded)
        assertEquals(1, r.all.size)
    }

    @Test
    fun `成品率 NaN 候选被剔除`() {
        val slots = listOf(KilnSlot("A", 10, Double.NaN), KilnSlot("B", 5, 0.5))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        assertEquals(1, r.excluded)
        assertEquals("B", r.all.first().id)
    }

    @Test
    fun `成品率大于一被剔除`() {
        val slots = listOf(KilnSlot("A", 10, 1.2))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        assertEquals(1, r.excluded)
        assertTrue(r.all.isEmpty())
    }

    @Test
    fun `空数据集返回确定空榜`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertTrue(r.topK.isEmpty())
        assertTrue(r.all.isEmpty())
        assertEquals(0, r.excluded)
    }

    @Test
    fun `同一入参两次排序幂等相等`() {
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", 5, 0.5))
        assertEquals(host.rank(slots, WeightScheme.BALANCED, 10),
            host.rank(slots, WeightScheme.BALANCED, 10))
    }

    @Test
    fun `并列时按 id 升序稳定排序`() {
        // 两件总分相同：归一化层数与成品率均一致，并列时 id 小者在前。
        val slots = listOf(KilnSlot("B", 5, 0.5), KilnSlot("A", 5, 0.5))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        assertEquals("A", r.all[0].id)
        assertEquals("B", r.all[1].id)
    }

    @Test
    fun `层数按本批最大值归一`() {
        // 最大层数 10：A 归一为 1，B 层数 5 归一为 0.5。
        val slots = listOf(KilnSlot("A", 10, 0.5), KilnSlot("B", 5, 0.5))
        val r = host.rank(slots, WeightScheme.BALANCED, 10)
        val a = r.all.first { it.id == "A" }
        val b = r.all.first { it.id == "B" }
        assertEquals(0.5, a.tierSegment, 1e-9)
        assertEquals(0.25, b.tierSegment, 1e-9)
    }

    @Test
    fun `各贡献段非负`() {
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", 0, 0.0))
        val r = host.rank(slots, WeightScheme.OUTPUT_FIRST, 10)
        for (score in r.all) {
            assertTrue(score.tierSegment >= 0.0)
            assertTrue(score.yieldSegment >= 0.0)
        }
    }

    @Test
    fun `K 为非正时 TopK 为空`() {
        val slots = listOf(KilnSlot("A", 10, 0.9))
        val r = host.rank(slots, WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(1, r.all.size)
    }

    @Test
    fun `方案 code 查不到兜底均衡方案`() {
        val slots = listOf(KilnSlot("A", 10, 0.9))
        val r = host.rank(slots, "unknown", 10)
        assertEquals(WeightScheme.BALANCED.code, r.scheme)
    }

    @Test
    fun `统计空数据集 winner 记 none`() {
        val cmp = TilemoldWeightStatsCalculator().compare(emptyList())
        assertEquals("none", cmp.winner)
        assertEquals(0.0, cmp.balancedAvg, 1e-9)
    }

    @Test
    fun `统计两套方案均分与榜首`() {
        val slots = listOf(KilnSlot("A", 10, 0.9), KilnSlot("B", 5, 0.5))
        val cmp = TilemoldWeightStatsCalculator().compare(slots)
        assertTrue(cmp.balancedAvg > 0.0)
        assertTrue(cmp.outputAvg > 0.0)
        assertEquals("A", cmp.balancedTop)
    }
}
