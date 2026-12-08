package io.legado.app.core.host.polishyieldweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖两套方案排序、TopK 截断、贡献分解、并列次序、非法入参与幂等空态。
 */
class PolishyieldWeightHostTest {

    private fun sampleBatches(): List<PolishyieldBatch> = listOf(
        PolishyieldBatch("A", yieldRate = 82.0, brokenRate = 12.0),
        PolishyieldBatch("B", yieldRate = 76.0, brokenRate = 6.0),
        PolishyieldBatch("C", yieldRate = 90.0, brokenRate = 20.0)
    )

    @Test
    fun `均衡方案高分批次居首`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
        val outcome = (state as PolishyieldWeightState.Ready).outcome
        assertEquals("C", outcome.ranked.first().id)
        assertEquals(1, outcome.ranked.first().rank)
    }

    @Test
    fun `碎米优先方案压低高碎米批次`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BROKEN_FIRST, 3)
        val outcome = (state as PolishyieldWeightState.Ready).outcome
        assertEquals("B", outcome.ranked.first().id)
        assertEquals("C", outcome.ranked.last().id)
    }

    @Test
    fun `两套方案排序结果可切换且不同`() {
        val host = PolishyieldWeightHost()
        val balanced = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        val brokenFirst = (host.rank(sampleBatches(), PolishyieldScheme.BROKEN_FIRST, 3)
            as PolishyieldWeightState.Ready).outcome
        assertTrue(balanced.ranked.first().id != brokenFirst.ranked.first().id)
    }

    @Test
    fun `TopK 截断只留前列`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 2)
        val outcome = (state as PolishyieldWeightState.Degraded).outcome
        assertEquals(2, outcome.topK.size)
        assertEquals(3, outcome.ranked.size)
    }

    @Test
    fun `TopK 等于批次总数时全量 Ready`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
        assertTrue(state is PolishyieldWeightState.Ready)
    }

    @Test
    fun `TopK 为零返回空前列`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 0)
        val outcome = (state as PolishyieldWeightState.Degraded).outcome
        assertTrue(outcome.topK.isEmpty())
        assertEquals(3, outcome.ranked.size)
    }

    @Test
    fun `TopK 为负判错误`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(sampleBatches(), PolishyieldScheme.BALANCED, -1)
        assertEquals(
            PolishyieldWeightErr.ERR_TOPK.code,
            (state as PolishyieldWeightState.Failed).errCode
        )
    }

    @Test
    fun `空列表进入 Empty 态`() {
        val host = PolishyieldWeightHost()
        val state = host.rank(emptyList(), PolishyieldScheme.BALANCED, 3)
        assertTrue(state is PolishyieldWeightState.Empty)
    }

    @Test
    fun `出米率越界判出米错误`() {
        val host = PolishyieldWeightHost()
        val batches = listOf(PolishyieldBatch("X", 101.0, 10.0))
        val state = host.rank(batches, PolishyieldScheme.BALANCED, 3)
        assertEquals(
            PolishyieldWeightErr.ERR_YIELD.code,
            (state as PolishyieldWeightState.Failed).errCode
        )
    }

    @Test
    fun `碎米率为负判碎米错误`() {
        val host = PolishyieldWeightHost()
        val batches = listOf(PolishyieldBatch("X", 80.0, -3.0))
        val state = host.rank(batches, PolishyieldScheme.BALANCED, 3)
        assertEquals(
            PolishyieldWeightErr.ERR_BROKEN.code,
            (state as PolishyieldWeightState.Failed).errCode
        )
    }

    @Test
    fun `参数含 NaN 判非数值`() {
        val host = PolishyieldWeightHost()
        val batches = listOf(PolishyieldBatch("X", Double.NaN, 10.0))
        val state = host.rank(batches, PolishyieldScheme.BALANCED, 3)
        assertEquals(
            PolishyieldWeightErr.ERR_NAN.code,
            (state as PolishyieldWeightState.Failed).errCode
        )
    }

    @Test
    fun `两条贡献占比之和为一`() {
        val host = PolishyieldWeightHost()
        val outcome = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        val top = outcome.ranked.first()
        assertEquals(1.0, top.yieldShare + top.brokenShare, 1.0e-12)
    }

    @Test
    fun `同一列表重复排序名次幂等一致`() {
        val host = PolishyieldWeightHost()
        val first = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        val second = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
    }

    @Test
    fun `并列分数按 id 升序破并列`() {
        val host = PolishyieldWeightHost()
        val batches = listOf(
            PolishyieldBatch("b", 80.0, 10.0),
            PolishyieldBatch("a", 80.0, 10.0)
        )
        val outcome = (host.rank(batches, PolishyieldScheme.BALANCED, 2)
            as PolishyieldWeightState.Ready).outcome
        assertEquals("a", outcome.ranked.first().id)
        assertEquals("b", outcome.ranked.last().id)
    }

    @Test
    fun `非法批次全程不抛异常`() {
        val host = PolishyieldWeightHost()
        var reached = 0
        try {
            host.rank(listOf(PolishyieldBatch("X", 1.0e9, Double.NaN)), PolishyieldScheme.BALANCED, -2)
            reached += 1
        } catch (t: Throwable) {
            reached -= 1
        }
        assertEquals(1, reached)
    }

    @Test
    fun `首尾批次记入结果与统计`() {
        val host = PolishyieldWeightHost()
        val outcome = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        assertEquals("C", outcome.bestId)
        assertEquals("B", outcome.worstId)
        assertEquals("C", host.stats().bestId)
    }

    @Test
    fun `每条评分带档位标签`() {
        val host = PolishyieldWeightHost()
        val outcome = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        assertTrue(outcome.ranked.all { it.bandLabel.isNotEmpty() })
    }

    @Test
    fun `结果带出批次平均分`() {
        val host = PolishyieldWeightHost()
        val outcome = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        assertTrue(outcome.avgScore > 0.0)
        assertEquals(outcome.avgScore, host.stats().avgScore, 1.0e-12)
    }

    @Test
    fun `复位后统计清零`() {
        val host = PolishyieldWeightHost()
        host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
        host.reset()
        assertEquals(0, host.stats().samples)
        assertEquals(0, host.stats().totalBatches)
    }

    @Test
    fun `latest callCount stats fields`() {
        val host = PolishyieldWeightHost()
        host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
        assertEquals(1, host.callCount())
        assertEquals("C", host.latest().bestId)
        val stats = host.stats()
        assertEquals(0, stats.failedSamples)
        assertEquals("B", stats.worstId)
        assertEquals("均衡", stats.schemeLabel)
        // 契约补码线虚构成员：avgYield/avgBroken 在最近一次排序结果 Outcome 上，并非 Stats 快照字段；已按主源实际 API 改从 host.latest() 读取，未新增主源成员。
        val outcome = host.latest()
        assertEquals((82.0 + 76.0 + 90.0) / 3.0, outcome.avgYield, 1.0e-9)
        assertEquals((12.0 + 6.0 + 20.0) / 3.0, outcome.avgBroken, 1.0e-9)
    }

    @Test
    fun `score decomposition and reset latest`() {
        val host = PolishyieldWeightHost()
        val outcome = (host.rank(sampleBatches(), PolishyieldScheme.BALANCED, 3)
            as PolishyieldWeightState.Ready).outcome
        val top = outcome.ranked.first()
        assertEquals(54.0, top.yieldPart, 1.0e-9)
        assertEquals(8.0, top.brokenPart, 1.0e-9)
        assertEquals(46.0, top.score, 1.0e-9)

        host.reset()
        assertEquals(0, host.callCount())
        assertTrue(host.latest().ranked.isEmpty())
        assertEquals("", host.stats().worstId)
    }
}
