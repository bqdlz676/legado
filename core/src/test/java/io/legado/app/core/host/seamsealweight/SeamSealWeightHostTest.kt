package io.legado.app.core.host.seamsealweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 用板量—双权重排序 Host 单测（JUnit4）。
 * 覆盖：两套方案排序、TopK 截断、占比闭合、零总量兜底、无效条目、幂等、同分次序、汇总口径。
 */
class SeamSealWeightHostTest {

    private fun item(name: String, volume: Double, board: Double) =
        SeamSealWeightItem(name, volume, board)

    @Test
    fun `均衡方案耗板相同时大容积靠前`() {
        val items = listOf(item("甲", 100.0, 5.0), item("乙", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals("甲", entries.first().name)
        assertEquals(1, entries.first().rank)
    }

    @Test
    fun `省板优先方案容积相同时低耗板靠前`() {
        val items = listOf(item("甲", 50.0, 10.0), item("乙", 50.0, 2.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BOARD_SAVING, 10)
        assertEquals("乙", entries.first().name)
    }

    @Test
    fun `TopK 截断只返回前两名`() {
        val items = listOf(
            item("甲", 100.0, 5.0),
            item("乙", 80.0, 5.0),
            item("丙", 60.0, 5.0)
        )
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 2)
        assertEquals(2, entries.size)
        assertEquals("甲", entries[0].name)
        assertEquals("乙", entries[1].name)
    }

    @Test
    fun `容积段占比合计趋近一`() {
        val items = listOf(item("甲", 100.0, 5.0), item("乙", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals(1.0, SeamSealWeightStats.volumeShareSum(entries), 1e-9)
    }

    @Test
    fun `耗板段占比合计趋近一`() {
        val items = listOf(item("甲", 100.0, 10.0), item("乙", 50.0, 2.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals(1.0, SeamSealWeightStats.boardShareSum(entries), 1e-9)
    }

    @Test
    fun `容积总量为零时占比记零不抛异常`() {
        val items = listOf(item("甲", 0.0, 5.0), item("乙", 0.0, 3.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals(2, entries.size)
        assertTrue(entries.all { it.volumeShare == 0.0 })
    }

    @Test
    fun `耗板总量为零时省板得分记一`() {
        val items = listOf(item("甲", 10.0, 0.0), item("乙", 20.0, 0.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BOARD_SAVING, 10)
        assertTrue(entries.all { it.savingShare == 1.0 })
    }

    @Test
    fun `NaN 条目判无效不进排名`() {
        val items = listOf(item("甲", Double.NaN, 5.0), item("乙", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals(1, entries.size)
        assertEquals("乙", entries.first().name)
    }

    @Test
    fun `同一清单两次排名结果一致幂等`() {
        val items = listOf(item("甲", 100.0, 5.0), item("乙", 50.0, 5.0))
        val first = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        val second = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals(first, second)
    }

    @Test
    fun `同分按名称升序排列`() {
        val items = listOf(item("b", 50.0, 5.0), item("a", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        assertEquals("a", entries.first().name)
        assertEquals("b", entries.last().name)
    }

    @Test
    fun `单条目容积与耗板占比均为一`() {
        val entries = SeamSealWeightHost.rank(listOf(item("甲", 40.0, 6.0)), SeamSealWeightScheme.BALANCED, 10)
        assertEquals(1.0, entries.first().volumeShare, 1e-9)
        assertEquals(1.0, entries.first().boardShare, 1e-9)
    }

    @Test
    fun `两套方案权重可切换且口径不同`() {
        val balanced = SeamSealWeightHost.weightPair(SeamSealWeightScheme.BALANCED)
        val saving = SeamSealWeightHost.weightPair(SeamSealWeightScheme.BOARD_SAVING)
        assertEquals(0.5, balanced.first, 1e-9)
        assertEquals(0.5, balanced.second, 1e-9)
        assertEquals(0.3, saving.first, 1e-9)
        assertEquals(0.7, saving.second, 1e-9)
        assertTrue(SeamSealWeightHost.prefersSaving(SeamSealWeightScheme.BOARD_SAVING))
    }

    @Test
    fun `TopK 小于等于零返回空列表`() {
        val items = listOf(item("甲", 100.0, 5.0))
        assertTrue(SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 0).isEmpty())
        assertTrue(SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, -3).isEmpty())
    }

    @Test
    fun `汇总最佳条目与平均得分正确`() {
        val items = listOf(item("甲", 100.0, 5.0), item("乙", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        val summary = SeamSealWeightStats.summarize(items, entries, SeamSealWeightScheme.BALANCED)
        assertEquals("甲", summary.bestName)
        assertEquals(2, summary.validCount)
        assertEquals(0, summary.invalidCount)
        assertTrue(summary.avgScore > 0.0)
    }

    @Test
    fun `逐条贡献分解与总分闭合`() {
        val items = listOf(item("甲", 100.0, 10.0), item("乙", 50.0, 2.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BOARD_SAVING, 10)
        assertTrue(entries.all { SeamSealWeightStats.decompositionClosed(it) })
    }

    @Test
    fun `负耗板条目判无效并计入汇总`() {
        val items = listOf(item("甲", 50.0, -2.0), item("乙", 50.0, 5.0))
        val entries = SeamSealWeightHost.rank(items, SeamSealWeightScheme.BALANCED, 10)
        val summary = SeamSealWeightStats.summarize(items, entries, SeamSealWeightScheme.BALANCED)
        assertEquals(1, entries.size)
        assertEquals(1, summary.invalidCount)
    }

    // 主路径：0.80 落优选档，0.20 落待汰换档。
    @Test
    fun `score band maps high to preferred and low to discard`() {
        assertEquals("优选", SeamSealWeightHost.scoreBand(0.80))
        assertEquals("待汰换", SeamSealWeightHost.scoreBand(0.20))
    }

    // 边界：两套方案容积权重加省板权重之和恒为 1。
    @Test
    fun `scheme weight sum is one`() {
        assertEquals(1.0, SeamSealWeightHost.weightSum(SeamSealWeightScheme.BALANCED), 1e-9)
        assertEquals(1.0, SeamSealWeightHost.weightSum(SeamSealWeightScheme.BOARD_SAVING), 1e-9)
    }
}
