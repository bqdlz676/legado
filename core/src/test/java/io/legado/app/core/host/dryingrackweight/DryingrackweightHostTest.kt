package io.legado.app.core.host.dryingrackweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序测试：覆盖两套方案、TopK、贡献分解、非法批次、幂等与空态。 */
class DryingrackweightHostTest {

    private val host = DryingrackweightHost()
    private val stats = DryingrackweightStats()

    private val batches = listOf(
        WeightBatch("A", 100L, 20.0),
        WeightBatch("B", 50L, 80.0),
    )

    @Test
    fun `均衡方案记录方案编码与标签`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(WeightScheme.BALANCED.code, state.schemeCode)
        assertEquals(WeightScheme.BALANCED.label, state.schemeLabel)
    }

    @Test
    fun `均衡方案同分时按批次 id 升序兜底`() {
        // A 株数满分含水零分，B 株数零分含水满分；均衡权重下得分均为 0.5，同分比 id。
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(2, state.ranked.size)
        assertEquals("A", state.ranked[0].id)
        assertEquals("B", state.ranked[1].id)
    }

    @Test
    fun `含水优先方案把偏湿批次排到前面`() {
        val state = host.rank(batches, WeightScheme.MOISTURE_FIRST, 2)
        assertEquals("B", state.ranked[0].id)
        assertEquals("A", state.ranked[1].id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val state = host.rank(batches, WeightScheme.MOISTURE_FIRST, 1)
        assertEquals(1, state.topItems.size)
        assertEquals("B", state.topItems[0].id)
    }

    @Test
    fun `两段贡献值之和等于总分`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        state.ranked.forEach { item ->
            assertEquals(item.score, item.countShare + item.moistShare, 1e-9)
        }
    }

    @Test
    fun `两段占比之和为一`() {
        val state = host.rank(batches, WeightScheme.MOISTURE_FIRST, 2)
        state.ranked.forEach { item ->
            assertEquals(1.0, item.countSegmentRatio + item.moistSegmentRatio, 1e-9)
        }
    }

    @Test
    fun `负株数批次判非法并单列`() {
        val mixed = listOf(WeightBatch("C", -1L, 30.0), WeightBatch("D", 40L, 30.0))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(1, state.validCount)
        assertEquals(1, state.invalidCount)
        assertEquals("C", state.invalidIds[0])
    }

    @Test
    fun `零株数批次不判负纳入合法表`() {
        // 手算：判定式 plantCount < 0L 才判负株数，恰为 0 属非负；含水率 30.0 在 [0,100] 闭区间内，合法入账。
        val state = host.rank(listOf(WeightBatch("Z", 0L, 30.0)), WeightScheme.BALANCED, 1)
        assertEquals(1, state.validCount)
        assertEquals(0, state.invalidCount)
    }

    @Test
    fun `含水率为 NaN 批次判非法`() {
        val mixed = listOf(WeightBatch("E", 40L, Double.NaN))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertTrue(!state.ok)
        assertEquals(1, state.invalidCount)
    }

    @Test
    fun `空 id 批次判非法`() {
        val mixed = listOf(WeightBatch("  ", 40L, 30.0))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(1, state.invalidCount)
    }

    @Test
    fun `空批次输入回落空态且不抛异常`() {
        val state = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(!state.ok)
        assertTrue(state.ranked.isEmpty())
        assertTrue(state.topItems.isEmpty())
    }

    @Test
    fun `同一输入两次排序幂等一致`() {
        val first = host.rank(batches, WeightScheme.MOISTURE_FIRST, 2)
        val second = host.rank(batches, WeightScheme.MOISTURE_FIRST, 2)
        assertEquals(first, second)
    }

    @Test
    fun `单一批次两个维度归一化都回落中位`() {
        val state = host.rank(listOf(WeightBatch("S", 60L, 40.0)), WeightScheme.BALANCED, 1)
        val item = state.ranked[0]
        assertEquals(0.5, item.countNorm, 1e-9)
        assertEquals(0.5, item.moistNorm, 1e-9)
    }

    @Test
    fun `归一化分量落在零到一之间`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        state.ranked.forEach { item ->
            assertTrue(item.countNorm in 0.0..1.0)
            assertTrue(item.moistNorm in 0.0..1.0)
        }
    }

    @Test
    fun `统计均分与两段占比均值基于合法批次`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        val snapshot = stats.summarize(state)
        assertEquals(2, snapshot.sampleCount)
        assertEquals(2, snapshot.validCount)
        assertEquals(0, snapshot.invalidCount)
        assertTrue(snapshot.avgScore in 0.0..1.0)
        assertEquals(1.0, snapshot.avgCountSegment + snapshot.avgMoistSegment, 1e-9)
    }

    @Test
    fun `TopK 大于批次条数时返回全部`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 99)
        assertEquals(2, state.topItems.size)
    }

    @Test
    fun `TopK 为零时精选列表为空`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 0)
        assertTrue(state.topItems.isEmpty())
        assertEquals(2, state.ranked.size)
    }

    @Test
    fun `统计首条 id 取排名第一批次`() {
        val state = host.rank(batches, WeightScheme.MOISTURE_FIRST, 2)
        assertEquals("B", stats.topId(state))
    }

    @Test
    fun `非法含水率超百分之一百判非法`() {
        val mixed = listOf(WeightBatch("F", 40L, 120.0))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(1, state.invalidCount)
    }

    @Test
    fun `含水率上下限闭端零与一百合法入账`() {
        // 合法区间 [0,100] 闭端：0.0 与 100.0 都不越界，均进合法批次；株数相同，含水率高者居前。
        val mixed = listOf(WeightBatch("L", 10L, 0.0), WeightBatch("H", 10L, 100.0))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(2, state.validCount)
        assertEquals(0, state.invalidCount)
        assertEquals("H", state.ranked[0].id)
    }

    @Test
    fun `含水率低于零下界判非法`() {
        // 下界外第一值：-0.1 < 0.0，越出 [0,100] 闭区间，单列非法。
        val mixed = listOf(WeightBatch("N", 40L, -0.1))
        val state = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(1, state.invalidCount)
    }

    @Test
    fun `校验问题码权重快照名次表与极差`() {
        assertEquals(WeightErr.ERR_BLANK_ID, host.validate(WeightBatch(" ", 40L, 30.0))!!.code)
        assertEquals(WeightErr.ERR_NEGATIVE_COUNT, host.validate(WeightBatch("C", -1L, 30.0))!!.code)
        assertEquals(WeightErr.ERR_NAN_MOISTURE, host.validate(WeightBatch("E", 40L, Double.NaN))!!.code)
        assertEquals(WeightErr.ERR_MOISTURE_RANGE, host.validate(WeightBatch("F", 40L, 120.0))!!.code)
        assertEquals(0.5, host.weightsOf(WeightScheme.BALANCED).countWeight, 1e-9)
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(1, host.rankMap(state)["A"])
        assertEquals(0.0, host.scoreSpread(state), 1e-9)
    }

    @Test
    fun `复位动作精选标识满编与切片`() {
        val reset = host.apply(WeightAction.Reset)
        assertTrue(!reset.ok)
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals(listOf("A", "B"), host.topIds(state))
        assertTrue(host.isFullRanked(state))
        assertTrue(host.hasTop(state))
        assertEquals(1, host.sliceTop(state, 1).size)
    }

    @Test
    fun `末位 id 合法占比方案名精选占比与偏科度`() {
        val state = host.rank(batches, WeightScheme.BALANCED, 2)
        assertEquals("B", stats.lastId(state))
        assertEquals(1.0, stats.validRatio(state), 1e-9)
        assertEquals(0.0, stats.invalidRatio(state), 1e-9)
        assertEquals("均衡", stats.schemeName(state))
        assertEquals(1.0, stats.topRatio(state), 1e-9)
        assertTrue(stats.segmentGap(state) in 0.0..1.0)
    }
}
