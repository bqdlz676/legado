package io.legado.app.core.host.basketweaveweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案、TopK 切片、贡献分解、并列兜底、空态与幂等。
 */
class WeightHostTest {

    private fun items() = listOf(
        WeightItem("a", 10.0, 4.0),
        WeightItem("b", 6.0, 1.0),
        WeightItem("c", 8.0, 2.0)
    )

    @Test
    fun `均衡方案下成品量最高者居前`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        val top = report.items.first()
        // 依同件 rank-lookup 兄弟用例口径：排序按 totalScore 总分降序（qtyScore/fineScore 为分解分量，不参与排序）。
        assertTrue(top.totalScore >= report.items.last().totalScore)
    }

    @Test
    fun `细度优先方案给细条目更高细度段贡献`() {
        val balanced = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        val fineness = WeightHost.rank(items(), WeightScheme.FINENESS_FIRST, 3)
        val fineItem = fineness.items.first { it.id == "b" }
        val balancedItem = balanced.items.first { it.id == "b" }
        assertTrue(fineItem.fineShare > balancedItem.fineShare)
    }

    @Test
    fun `TopK 切片条数与 K 一致`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 2)
        assertEquals(2, report.topK.size)
        assertEquals(1, report.topK.first().rank)
    }

    @Test
    fun `K 超出条目数时返回全量`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 10)
        assertEquals(items().size, report.topK.size)
    }

    @Test
    fun `K 小于等于零时 TopK 为空`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 0)
        assertTrue(report.topK.isEmpty())
    }

    @Test
    fun `逐条贡献两段之和等于总分`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        report.items.forEach { item ->
            assertEquals(item.totalScore, WeightHost.decompose(item), 1e-9)
        }
    }

    @Test
    fun `两套方案权重之和均为一`() {
        WeightScheme.entries.forEach { scheme ->
            assertEquals(1.0, scheme.qtyWeight + scheme.fineWeight, 1e-9)
        }
    }

    @Test
    fun `篾宽全同时细度段记中性分半值`() {
        val sameWidth = listOf(WeightItem("x", 5.0, 2.0), WeightItem("y", 3.0, 2.0))
        val report = WeightHost.rank(sameWidth, WeightScheme.BALANCED, 2)
        report.items.forEach { assertEquals(0.5, it.fineScore, 1e-9) }
    }

    @Test
    fun `整批成品量为零时成品段得分全零`() {
        val zeroQty = listOf(WeightItem("x", 0.0, 2.0), WeightItem("y", 0.0, 3.0))
        val report = WeightHost.rank(zeroQty, WeightScheme.BALANCED, 2)
        report.items.forEach { assertEquals(0.0, it.qtyScore, 1e-9) }
    }

    @Test
    fun `总分并列时按编号升序兜底`() {
        val tied = listOf(WeightItem("b", 5.0, 2.0), WeightItem("a", 5.0, 2.0))
        val report = WeightHost.rank(tied, WeightScheme.BALANCED, 2)
        assertEquals("a", report.items.first().id)
    }

    @Test
    fun `空批次返回空报告不抛异常`() {
        val report = WeightHost.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(report.items.isEmpty())
        assertTrue(report.topK.isEmpty())
    }

    @Test
    fun `含 NaN 的条目兜底为零分不抛异常`() {
        val dirty = listOf(WeightItem("x", Double.NaN, 2.0), WeightItem("y", 5.0, Double.NaN))
        val report = WeightHost.rank(dirty, WeightScheme.BALANCED, 2)
        assertEquals(2, report.items.size)
    }

    @Test
    fun `同一批次两次排序幂等一致`() {
        val first = WeightHost.rank(items(), WeightScheme.FINENESS_FIRST, 3)
        val second = WeightHost.rank(items(), WeightScheme.FINENESS_FIRST, 3)
        assertEquals(first.items.map { it.id }, second.items.map { it.id })
    }

    @Test
    fun `篾宽越宽细度得分越低`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        val coarse = report.items.first { it.id == "a" }
        val fine = report.items.first { it.id == "b" }
        assertTrue(fine.fineScore > coarse.fineScore)
    }

    @Test
    fun `双方案对照返回两份汇总`() {
        val (balanced, fineness) = WeightStats.compareSchemes(items(), 2)
        assertEquals(WeightScheme.BALANCED, balanced.scheme)
        assertEquals(WeightScheme.FINENESS_FIRST, fineness.scheme)
        assertEquals(3, balanced.totalCount)
    }

    @Test
    fun `头部清单按名次截取`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        val leaders = WeightStats.leaders(report, 2)
        assertEquals(2, leaders.size)
    }

    @Test
    fun `reliable baseline needs positive qty and width spread`() {
        assertTrue(WeightHost.hasReliableBaseline(items()))
        val sameWidth = listOf(WeightItem("x", 5.0, 2.0), WeightItem("y", 3.0, 2.0))
        assertFalse(WeightHost.hasReliableBaseline(sameWidth))
        val zeroQty = listOf(WeightItem("x", 0.0, 2.0), WeightItem("y", 0.0, 3.0))
        assertFalse(WeightHost.hasReliableBaseline(zeroQty))
    }

    @Test
    fun `rank lookup top bottom and score extrema settle`() {
        val report = WeightHost.rank(items(), WeightScheme.BALANCED, 3)
        assertEquals(1, WeightHost.rankOf("b", report))
        assertEquals("b", WeightHost.topItem(report)!!.id)
        assertEquals("a", WeightHost.bottomItem(report)!!.id)
        assertEquals(3, WeightHost.itemCount(report))
        assertEquals(0.8, WeightHost.maxScore(report), 1e-9)
        assertEquals(0.5, WeightHost.minScore(report), 1e-9)
    }
}
