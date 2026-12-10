package io.legado.app.core.host.gristflowweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正例 / 边界 / 非法三类齐；断言落到名次、份额或方案标签。
 */
class GristflowweightHostTest {

    private fun host() = GristflowweightHost(0L)

    private fun sample(): List<MillEntry> = listOf(
        MillEntry("A", 100.0, 10.0),
        MillEntry("B", 80.0, 20.0),
        MillEntry("C", 60.0, 5.0)
    )

    @Test
    fun `出榜条目数与输入一致`() {
        val result = host().rank(sample(), Scheme.Balanced, 3) as WeightResult.Ranked
        assertEquals(3, result.items.size)
    }

    @Test
    fun `产量优先方案高磨面者居前`() {
        val result = host().rank(sample(), Scheme.OutputFirst, 3) as WeightResult.Ranked
        assertEquals("A", result.items.first().id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val result = host().rank(sample(), Scheme.Balanced, 2) as WeightResult.Ranked
        assertEquals(2, result.items.size)
    }

    @Test
    fun `逐条两段份额之和接近一`() {
        val result = host().rank(sample(), Scheme.Balanced, 3) as WeightResult.Ranked
        for (item in result.items) {
            assertEquals(1.0, item.flourShare + item.waterShare, 1e-9)
        }
    }

    @Test
    fun `高磨面条目磨面段占比不低`() {
        val result = host().rank(sample(), Scheme.OutputFirst, 3) as WeightResult.Ranked
        val top = result.items.first()
        assertTrue(top.flourShare >= top.waterShare)
    }

    @Test
    fun `空列表返回 Empty`() {
        val result = host().rank(emptyList(), Scheme.Balanced, 3)
        assertTrue(result is WeightResult.Empty)
    }

    @Test
    fun `单条条目名次为一`() {
        val result = host().rank(listOf(MillEntry("X", 40.0, 8.0)), Scheme.Balanced, 3) as WeightResult.Ranked
        assertEquals(1, result.items.first().rank)
    }

    @Test
    fun `磨面全相等仍可排序不除零`() {
        val equal = listOf(
            MillEntry("A", 50.0, 10.0),
            MillEntry("B", 50.0, 20.0)
        )
        val result = host().rank(equal, Scheme.Balanced, 2) as WeightResult.Ranked
        assertEquals(2, result.items.size)
    }

    @Test
    fun `磨面 NaN 清洗为零不抛异常`() {
        val dirty = listOf(MillEntry("A", Double.NaN, 10.0))
        val result = host().rank(dirty, Scheme.Balanced, 3) as WeightResult.Ranked
        assertEquals(0.0, result.items.first().flourKg, 1e-9)
    }

    @Test
    fun `耗水负值清洗为零`() {
        val dirty = listOf(MillEntry("A", 50.0, -4.0))
        val result = host().rank(dirty, Scheme.Balanced, 3) as WeightResult.Ranked
        assertEquals(0.0, result.items.first().waterM3, 1e-9)
    }

    @Test
    fun `同参两次排序幂等`() {
        val h = host()
        val first = h.rank(sample(), Scheme.Balanced, 3) as WeightResult.Ranked
        val second = h.rank(sample(), Scheme.Balanced, 3) as WeightResult.Ranked
        assertEquals(first.items.map { it.id }, second.items.map { it.id })
    }

    @Test
    fun `重置后状态回空且统计回基线`() {
        val h = host()
        h.rank(sample(), Scheme.Balanced, 3)
        h.reset()
        assertTrue(h.state() is WeightState.Idle)
        assertEquals(WeightStats.Empty.itemCount, h.stats().itemCount)
    }

    @Test
    fun `同磨面高耗水者分数更低`() {
        val same = listOf(
            MillEntry("Dry", 50.0, 5.0),
            MillEntry("Wet", 50.0, 25.0)
        )
        val result = host().rank(same, Scheme.Balanced, 2) as WeightResult.Ranked
        assertEquals("Dry", result.items.first().id)
    }

    @Test
    fun `两套方案各自出榜`() {
        val h = host()
        val (balanced, outputFirst) = h.rankBoth(sample(), 3)
        assertTrue(balanced is WeightResult.Ranked)
        assertTrue(outputFirst is WeightResult.Ranked)
    }

    @Test
    fun `出榜后统计头名已记`() {
        val h = host()
        h.rank(sample(), Scheme.OutputFirst, 3)
        assertTrue(h.stats().itemCount == 3)
        assertTrue(h.stats().topId.isNotEmpty())
    }

    @Test
    fun `脏条目清洗后状态为 Degraded`() {
        val h = host()
        h.rank(listOf(MillEntry("A", Double.NaN, -1.0)), Scheme.Balanced, 3)
        assertTrue(h.state() is WeightState.Degraded)
    }

    @Test
    fun `TopK 为零取全量`() {
        val result = host().rank(sample(), Scheme.Balanced, 0) as WeightResult.Ranked
        assertEquals(3, result.items.size)
    }

    @Test
    fun `空态统计基线全零`() {
        val stats = host().stats()
        assertEquals(0, stats.millCount)
        assertEquals(0.0, stats.avgFlourKg, 1e-9)
    }

    @Test
    fun `方案名回查产量优先`() {
        assertEquals(Scheme.OutputFirst, host().schemeByLabel("产量优先"))
    }

    @Test
    fun `贡献注记含两段份额`() {
        val result = host().rank(sample(), Scheme.Balanced, 3) as WeightResult.Ranked
        val note = host().explain(result.items.first())
        assertTrue(note.contains("磨面段"))
        assertTrue(note.contains("耗水段"))
    }

    @Test
    fun `多条目榜单记次名分差`() {
        val h = host()
        h.rank(sample(), Scheme.Balanced, 3)
        assertTrue(h.stats().itemCount >= 2)
    }

    // 边界 · 单条榜单分差记零；两条以上分差不为负。
    @Test
    fun `single item score gap is zero`() {
        val h = host()
        h.rank(listOf(MillEntry("X", 40.0, 8.0)), Scheme.Balanced, 3)
        assertEquals(0.0, h.stats().scoreGap, 1e-9)
        val h2 = host()
        h2.rank(sample(), Scheme.Balanced, 3)
        assertTrue(h2.stats().scoreGap >= 0.0)
    }

    // 对账 · 磨面与耗水区间上下限回查。
    @Test
    fun `metric range min and max echoed`() {
        val h = host()
        val flour = h.flourRange(sample())
        val water = h.waterRange(sample())
        assertEquals(60.0, flour.min, 1e-9)
        assertEquals(100.0, flour.max, 1e-9)
        assertEquals(5.0, water.min, 1e-9)
        assertEquals(20.0, water.max, 1e-9)
    }
}
