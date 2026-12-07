package io.legado.app.core.host.combweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * combweight 测试：覆盖两套口径排序、TopK 截断、贡献分解、同分 id 升序、
 * 边界（空批 / 单条 / 极大归一）、非法入参、幂等、空态与统计画像。
 */
class CombweightHostTest {

    private val host = CombweightHost()

    private fun sample(): List<CombweightEntry> {
        // A 用量高、频次低；B 用量低、频次高，用于观察两套口径的名次反转
        return listOf(
            CombweightEntry("a", usage = 10.0, frequency = 1.0),
            CombweightEntry("b", usage = 1.0, frequency = 10.0)
        )
    }

    @Test
    fun `用量优先口径用量高者居首`() {
        val model = host.rank(sample(), CombScheme.UsageFirst, topK = 2)
        assertEquals(CombweightStage.Ready, model.stage)
        assertEquals("a", model.topItems.first().id)
    }

    @Test
    fun `频次优先口径频次高者反超居首`() {
        val model = host.rank(sample(), CombScheme.FreqFirst, topK = 2)
        assertEquals("b", model.topItems.first().id)
    }

    @Test
    fun `TopK 截断只保留前若干条`() {
        val entries = listOf(
            CombweightEntry("a", 3.0, 3.0),
            CombweightEntry("b", 2.0, 2.0),
            CombweightEntry("c", 1.0, 1.0)
        )
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 2)
        assertEquals(2, model.topItems.size)
        assertEquals(3, model.items.size)
    }

    @Test
    fun `单条贡献分解两路之和等于总分`() {
        val model = host.rank(sample(), CombScheme.UsageFirst, topK = 2)
        val item = model.items.first()
        assertEquals(item.score, item.usageContrib + item.freqContrib, 1e-9)
    }

    @Test
    fun `同一批两套口径分数不同`() {
        val usageFirst = host.rank(sample(), CombScheme.UsageFirst, topK = 2)
        val freqFirst = host.rank(sample(), CombScheme.FreqFirst, topK = 2)
        val aUsage = usageFirst.items.first { it.id == "a" }.score
        val aFreq = freqFirst.items.first { it.id == "a" }.score
        assertTrue(aUsage != aFreq)
    }

    @Test
    fun `同分按 id 升序排列`() {
        val entries = listOf(
            CombweightEntry("c", 2.0, 2.0),
            CombweightEntry("a", 2.0, 2.0),
            CombweightEntry("b", 2.0, 2.0)
        )
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 3)
        assertEquals(listOf("a", "b", "c"), model.items.map { it.id })
    }

    @Test
    fun `空批归因 EmptyInput 榜单留空`() {
        val model = host.rank(emptyList(), CombScheme.UsageFirst, topK = 3)
        assertEquals(CombweightCode.EmptyInput, model.code)
        assertTrue(model.items.isEmpty())
    }

    @Test
    fun `负用量归因 InvalidUsage`() {
        val entries = listOf(CombweightEntry("a", -1.0, 2.0))
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 1)
        assertEquals(CombweightCode.InvalidUsage, model.code)
    }

    @Test
    fun `负频次归因 InvalidFreq`() {
        val entries = listOf(CombweightEntry("a", 1.0, -2.0))
        val model = host.rank(entries, CombScheme.FreqFirst, topK = 1)
        assertEquals(CombweightCode.InvalidFreq, model.code)
    }

    @Test
    fun `NaN 数值归因 NonFinite`() {
        val entries = listOf(CombweightEntry("a", Double.NaN, 2.0))
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 1)
        assertEquals(CombweightCode.NonFinite, model.code)
    }

    @Test
    fun `TopK 非正归因 InvalidTopK`() {
        val model = host.rank(sample(), CombScheme.UsageFirst, topK = 0)
        assertEquals(CombweightCode.InvalidTopK, model.code)
    }

    @Test
    fun `单条目无区分度分数为零仍排第一`() {
        val entries = listOf(CombweightEntry("only", 5.0, 5.0))
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 1)
        assertEquals(1, model.topItems.size)
        assertEquals(1, model.topItems.first().rank)
        assertEquals(0.0, model.topItems.first().score, 1e-9)
    }

    @Test
    fun `批内最大值归一到一`() {
        val entries = listOf(
            CombweightEntry("a", 1.0, 1.0),
            CombweightEntry("b", 3.0, 3.0)
        )
        val model = host.rank(entries, CombScheme.UsageFirst, topK = 2)
        val maxItem = model.items.first { it.id == "b" }
        assertEquals(1.0, maxItem.normUsage, 1e-9)
        assertEquals(1.0, maxItem.normFreq, 1e-9)
    }

    @Test
    fun `同一入参两次排序幂等相等`() {
        val first = host.rank(sample(), CombScheme.FreqFirst, topK = 2)
        val second = host.rank(sample(), CombScheme.FreqFirst, topK = 2)
        assertEquals(first, second)
    }

    @Test
    fun `TopK 超过条目数取全量`() {
        val model = host.rank(sample(), CombScheme.UsageFirst, topK = 10)
        assertEquals(2, model.topItems.size)
    }

    @Test
    fun `用量路贡献占比落在零到一`() {
        val model = host.rank(sample(), CombScheme.UsageFirst, topK = 2)
        assertTrue(model.usageShare in 0.0..1.0)
    }

    @Test
    fun `空态占位可直接持有不崩`() {
        val empty = CombweightModel.Empty
        assertEquals(CombweightStage.Empty, empty.stage)
        assertTrue(empty.topItems.isEmpty())
    }

    @Test
    fun `统计画像汇总平均分与榜首`() {
        val ok = host.rank(sample(), CombScheme.UsageFirst, topK = 2)
        val bad = host.rank(emptyList(), CombScheme.UsageFirst, topK = 2)
        val stats = CombweightStats.snapshot(listOf(ok, bad))
        assertEquals(2, stats.total)
        assertEquals(1, stats.ready)
        assertEquals("a", stats.top1Id)
    }
}
