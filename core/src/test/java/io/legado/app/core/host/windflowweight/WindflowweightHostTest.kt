package io.legado.app.core.host.windflowweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 权重包测试：两套方案排序、份额分解、TopK 截段、非法剔除、空态、幂等与并列回退。
class WindflowweightHostTest {

    private val host = WindflowweightHost()

    private fun sample(): List<FanEntry> {
        return listOf(
            FanEntry("A", 200.0, 2.0),
            FanEntry("B", 100.0, 6.0),
            FanEntry("C", 150.0, 4.0)
        )
    }

    @Test
    fun `均衡方案按双份额排序`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(listOf("B", "C", "A"), model.entries.map { it.id })
    }

    @Test
    fun `招风优先方案抬面积权重`() {
        val model = host.rank(sample(), WeightScheme.WIND_FIRST, 3)
        assertEquals(listOf("A", "C", "B"), model.entries.map { it.id })
    }

    @Test
    fun `面积份额批量合计归一`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 3)
        val sum = model.entries.sumOf { it.areaShare }
        assertEquals(1.0, sum, 1e-6)
    }

    @Test
    fun `工时份额批量合计归一`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 3)
        val sum = model.entries.sumOf { it.laborShare }
        assertEquals(1.0, sum, 1e-6)
    }

    @Test
    fun `得分按双权重分解`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 3)
        val a = model.entries.first { it.id == "A" }
        val expected = 0.5 * a.areaShare + 0.5 * a.laborShare
        assertEquals(expected, a.score, 1e-9)
    }

    @Test
    fun `TopK 截回前两条`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, model.entries.size)
        assertEquals("B", model.entries[0].id)
    }

    @Test
    fun `K 超过条目数回全部`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 10)
        assertEquals(3, model.entries.size)
    }

    @Test
    fun `K 为零回全部`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 0)
        assertEquals(3, model.entries.size)
    }

    @Test
    fun `负面积条目被剔除`() {
        val items = listOf(FanEntry("X", -10.0, 2.0), FanEntry("Y", 100.0, 2.0))
        val model = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, model.invalidCount)
        assertEquals("Y", model.topId())
    }

    @Test
    fun `NaN 工时条目被剔除`() {
        val items = listOf(FanEntry("X", 100.0, Double.NaN), FanEntry("Y", 100.0, 2.0))
        val model = host.rank(items, WeightScheme.BALANCED, 5)
        assertEquals(1, model.invalidCount)
    }

    @Test
    fun `空批量不除零`() {
        val model = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(model.entries.isEmpty())
        assertEquals(0.0, model.topScore(), 1e-9)
    }

    @Test
    fun `重复排序幂等一致`() {
        val first = host.rank(sample(), WeightScheme.WIND_FIRST, 3)
        val second = host.rank(sample(), WeightScheme.WIND_FIRST, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `并列得分按 id 升序回退`() {
        val items = listOf(FanEntry("b", 100.0, 2.0), FanEntry("a", 100.0, 2.0))
        val model = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(listOf("a", "b"), model.entries.map { it.id })
    }

    @Test
    fun `两套权重和均为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
        assertEquals(1.0, WeightScheme.WIND_FIRST.weightSum(), 1e-9)
    }

    @Test
    fun `统计头名与得分`() {
        val model = host.rank(sample(), WeightScheme.BALANCED, 3)
        val stats = WindflowweightStatsCollector().tally(model)
        assertEquals("B", stats.topId)
        assertTrue(stats.topScore > 0.0)
    }

    @Test
    fun `单条目份额为一`() {
        val model = host.rank(listOf(FanEntry("Z", 80.0, 3.0)), WeightScheme.BALANCED, 1)
        assertEquals(1.0, model.entries[0].areaShare, 1e-9)
        assertEquals(1.0, model.entries[0].laborShare, 1e-9)
    }

    @Test
    fun `得分落在零一区间`() {
        val model = host.rank(sample(), WeightScheme.WIND_FIRST, 3)
        for (entry in model.entries) {
            assertTrue(entry.score >= 0.0 && entry.score <= 1.0)
        }
    }

    // 主路径：面积 0.0、工时 0.0 压非负下限等号，合法入榜，不判负值。
    @Test
    fun `zero area labor accepted lower bound`() {
        val entry = FanEntry("Z", 0.0, 0.0)
        assertTrue(entry.isUsable())
        val model = host.rank(listOf(entry), WeightScheme.BALANCED, 1)
        assertEquals(1, model.entries.size)
    }

    // 边界：批量面积合计为零，面积份额回落零，不除零出 NaN。
    @Test
    fun `zero total area share falls zero`() {
        val items = listOf(FanEntry("X", 0.0, 2.0), FanEntry("Y", 0.0, 2.0))
        val model = host.rank(items, WeightScheme.BALANCED, 2)
        for (entry in model.entries) {
            assertEquals(0.0, entry.areaShare, 1e-9)
        }
    }
}
