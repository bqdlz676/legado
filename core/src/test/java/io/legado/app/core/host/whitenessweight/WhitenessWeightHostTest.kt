package io.legado.app.core.host.whitenessweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试口径：JUnit4；覆盖正常排序、两套方案、贡献分解、TopK 截断、空批次、
// 非法记录、非法 K、幂等、同分兜底、空态与分账统计。

class WhitenessWeightHostTest {

    private fun newHost() = WhitenessWeightHost()

    private fun sampleRecords(): List<WhitenessWeightRecord> = listOf(
        WhitenessWeightRecord("A", 0.8, 2.0),
        WhitenessWeightRecord("B", 0.5, 4.0),
        WhitenessWeightRecord("C", 0.9, 3.0)
    )

    @Test
    fun `出灰高且耗煤低的窑次排第一`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED)
        )
        assertTrue(state is WhitenessWeightState.Ranked)
        val entries = (state as WhitenessWeightState.Ranked).entries
        assertEquals("A", entries.first().id)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        assertEquals(0.5, WeightScheme.BALANCED.yieldWeight, 1e-12)
        assertEquals(0.5, WeightScheme.BALANCED.coalWeight, 1e-12)
    }

    @Test
    fun `出灰优先方案抬高出灰段权重`() {
        assertEquals(0.7, WeightScheme.YIELD_FIRST.yieldWeight, 1e-12)
        assertEquals(0.3, WeightScheme.YIELD_FIRST.coalWeight, 1e-12)
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED)
        )
        val entries = (state as WhitenessWeightState.Ranked).entries
        for (entry in entries) {
            assertEquals(1.0, entry.yieldShare + entry.coalShare, 1e-9)
        }
    }

    @Test
    fun `TopK 截取到指定条数`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 1, WeightScheme.BALANCED)
        )
        val entries = (state as WhitenessWeightState.Ranked).entries
        assertEquals(1, entries.size)
        assertEquals(1, entries.first().rank)
    }

    @Test
    fun `K 超过批次大小时截到批次大小`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 10, WeightScheme.BALANCED)
        )
        val entries = (state as WhitenessWeightState.Ranked).entries
        assertEquals(3, entries.size)
    }

    @Test
    fun `空批次归入 EmptyRecords`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(emptyList(), 3, WeightScheme.BALANCED)
        )
        assertTrue(state is WhitenessWeightState.Failed)
        assertEquals(WhitenessWeightCode.EmptyRecords, (state as WhitenessWeightState.Failed).code)
    }

    @Test
    fun `出灰率为负归入 InvalidRecord`() {
        val host = newHost()
        val bad = listOf(WhitenessWeightRecord("X", -0.1, 2.0))
        val state = host.dispatch(WhitenessWeightEvent.Rank(bad, 1, WeightScheme.BALANCED))
        assertTrue(state is WhitenessWeightState.Failed)
        assertEquals(WhitenessWeightCode.InvalidRecord, (state as WhitenessWeightState.Failed).code)
    }

    @Test
    fun `耗煤为 NaN 归入 InvalidRecord`() {
        val host = newHost()
        val bad = listOf(WhitenessWeightRecord("X", 0.6, Double.NaN))
        val state = host.dispatch(WhitenessWeightEvent.Rank(bad, 1, WeightScheme.BALANCED))
        assertTrue(state is WhitenessWeightState.Failed)
        assertEquals(WhitenessWeightCode.InvalidRecord, (state as WhitenessWeightState.Failed).code)
    }

    @Test
    fun `K 为零归入 InvalidK`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 0, WeightScheme.BALANCED)
        )
        assertTrue(state is WhitenessWeightState.Failed)
        assertEquals(WhitenessWeightCode.InvalidK, (state as WhitenessWeightState.Failed).code)
    }

    @Test
    fun `同一批次重复排序名次一致（幂等）`() {
        val host = newHost()
        val first = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED)
        ) as WhitenessWeightState.Ranked
        val second = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED)
        ) as WhitenessWeightState.Ranked
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `同分按 id 升序兜底`() {
        val host = newHost()
        val tied = listOf(
            WhitenessWeightRecord("b", 0.6, 3.0),
            WhitenessWeightRecord("a", 0.6, 3.0)
        )
        val state = host.dispatch(WhitenessWeightEvent.Rank(tied, 2, WeightScheme.BALANCED))
        val entries = (state as WhitenessWeightState.Ranked).entries
        assertEquals("a", entries.first().id)
        assertEquals("b", entries[1].id)
    }

    @Test
    fun `全员同值时两段占比平权各半`() {
        val host = newHost()
        val same = listOf(
            WhitenessWeightRecord("a", 0.6, 3.0),
            WhitenessWeightRecord("b", 0.6, 3.0)
        )
        val state = host.dispatch(WhitenessWeightEvent.Rank(same, 2, WeightScheme.BALANCED))
        val entries = (state as WhitenessWeightState.Ranked).entries
        for (entry in entries) {
            assertEquals(0.5, entry.yieldShare, 1e-9)
            assertEquals(0.5, entry.coalShare, 1e-9)
        }
    }

    @Test
    fun `复位后回到 Idle 空态`() {
        val host = newHost()
        host.dispatch(WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED))
        val state = host.dispatch(WhitenessWeightEvent.Reset)
        assertTrue(state is WhitenessWeightState.Idle)
    }

    @Test
    fun `成功排序按方案分账`() {
        val host = newHost()
        host.dispatch(WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED))
        host.dispatch(WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.YIELD_FIRST))
        val snap = host.snapshot()
        assertEquals(2, snap.rankedCount)
        assertEquals(1, snap.schemeBalancedCount)
        assertEquals(1, snap.schemeYieldFirstCount)
    }

    @Test
    fun `失败计数按错误类型分账`() {
        val host = newHost()
        host.dispatch(WhitenessWeightEvent.Rank(emptyList(), 3, WeightScheme.BALANCED))
        host.dispatch(WhitenessWeightEvent.Rank(sampleRecords(), 0, WeightScheme.BALANCED))
        host.dispatch(
            WhitenessWeightEvent.Rank(
                listOf(WhitenessWeightRecord("X", Double.NaN, 1.0)),
                1,
                WeightScheme.BALANCED
            )
        )
        val snap = host.snapshot()
        assertEquals(3, snap.failedCount)
        assertEquals(1, snap.emptyRecordCount)
        assertEquals(1, snap.invalidKCount)
        assertEquals(1, snap.invalidRecordCount)
    }

    @Test
    fun `出灰优先方案下高产窑次占先`() {
        val host = newHost()
        val records = listOf(
            WhitenessWeightRecord("高产低耗", 0.95, 3.5),
            WhitenessWeightRecord("低产低耗", 0.40, 1.5)
        )
        val state = host.dispatch(WhitenessWeightEvent.Rank(records, 2, WeightScheme.YIELD_FIRST))
        val entries = (state as WhitenessWeightState.Ranked).entries
        assertEquals("高产低耗", entries.first().id)
    }

    @Test
    fun `批次汇总记录样本规模与平均出灰率`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED)
        )
        val ranked = state as WhitenessWeightState.Ranked
        assertEquals(3, ranked.summary.batchSize)
        val expectedAvg = (0.8 + 0.5 + 0.9) / 3.0
        assertEquals(expectedAvg, ranked.summary.averageYield, 1e-9)
    }

    @Test
    fun `百分制分等于原始分乘一百`() {
        val host = newHost()
        val state = host.dispatch(
            WhitenessWeightEvent.Rank(sampleRecords(), 1, WeightScheme.BALANCED)
        )
        val entry = (state as WhitenessWeightState.Ranked).entries.first()
        assertEquals(entry.score * 100.0, entry.score100, 1e-9)
    }

    @Test
    fun `复位后快照回到全零空态`() {
        val host = newHost()
        host.dispatch(WhitenessWeightEvent.Rank(sampleRecords(), 3, WeightScheme.BALANCED))
        host.dispatch(WhitenessWeightEvent.Reset)
        assertEquals(WhitenessWeightStats.Empty, host.snapshot())
    }
}
