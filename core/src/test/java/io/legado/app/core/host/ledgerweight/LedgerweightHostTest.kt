package io.legado.app.core.host.ledgerweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 验收：覆盖两套权重切换、TopK 截断、贡献分解、非法入参与空态。
 * 为什么分解值逐条核对：总分对不上贡献减惩罚，说明归一化或加权口径已漂移。
 */
class LedgerweightHostTest {

    private val host = LedgerweightHost()

    @Test
    fun `周转高者在周转方案下排前`() {
        val records = listOf(
            WeightRecord("B", 4.0, 0.1),
            WeightRecord("A", 10.0, 0.1)
        )
        val result = host.rank(records, WeightScheme.TURNOVER_FIRST)
        assertEquals("A", result.entries.first().granaryId)
        assertEquals(WeightErrorCode.OK, result.errorCode)
    }

    @Test
    fun `损耗低者排名靠前`() {
        val records = listOf(
            WeightRecord("A", 5.0, 0.5),
            WeightRecord("B", 5.0, 0.1)
        )
        val result = host.rank(records)
        assertEquals("B", result.entries.first().granaryId)
    }

    @Test
    fun `切换权重方案会翻转排序`() {
        val records = listOf(
            WeightRecord("X", 10.0, 0.5),
            WeightRecord("Y", 4.0, 0.05)
        )
        val turnFirst = host.rank(records, WeightScheme.TURNOVER_FIRST)
        val lossFirst = host.rank(records, WeightScheme.LOSS_FIRST)
        assertEquals("X", turnFirst.entries.first().granaryId)
        assertEquals("Y", lossFirst.entries.first().granaryId)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 7.0, 0.2),
            WeightRecord("C", 5.0, 0.3),
            WeightRecord("D", 3.0, 0.4)
        )
        val result = host.rank(records, topK = 2)
        assertEquals(2, result.topK.size)
        assertEquals(4, result.recordCount)
    }

    @Test
    fun `空批次判为无样本`() {
        val result = host.rank(emptyList())
        assertEquals(WeightErrorCode.EMPTY, result.errorCode)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `周转为 NaN 判为非有限`() {
        val records = listOf(WeightRecord("A", Double.NaN, 0.1))
        val result = host.rank(records)
        assertEquals(WeightErrorCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `负损耗率判为损耗越界`() {
        val records = listOf(WeightRecord("A", 5.0, -0.1))
        val result = host.rank(records)
        assertEquals(WeightErrorCode.BAD_LOSS, result.errorCode)
    }

    @Test
    fun `损耗率超一判为损耗越界`() {
        val records = listOf(WeightRecord("A", 5.0, 1.2))
        val result = host.rank(records)
        assertEquals(WeightErrorCode.BAD_LOSS, result.errorCode)
    }

    @Test
    fun `周转零区间不崩且归一化为零`() {
        val records = listOf(
            WeightRecord("A", 5.0, 0.2),
            WeightRecord("B", 5.0, 0.1)
        )
        val result = host.rank(records)
        assertEquals(WeightErrorCode.OK, result.errorCode)
        assertTrue(result.entries.all { it.normalizedTurnover == 0.0 })
    }

    @Test
    fun `并列得分按仓号升序破并列`() {
        val records = listOf(
            WeightRecord("b", 5.0, 0.2),
            WeightRecord("a", 5.0, 0.2)
        )
        val result = host.rank(records)
        assertEquals("a", result.entries.first().granaryId)
    }

    @Test
    fun `得分等于周转贡献减损耗惩罚`() {
        val records = listOf(
            WeightRecord("A", 8.0, 0.2),
            WeightRecord("B", 4.0, 0.4)
        )
        val result = host.rank(records)
        for (e in result.entries) {
            assertEquals(e.turnoverContrib - e.lossPenalty, e.rawScore, 1e-9)
        }
    }

    @Test
    fun `同一批次两次排序一致即幂等`() {
        val records = listOf(
            WeightRecord("A", 8.0, 0.2),
            WeightRecord("B", 6.0, 0.3),
            WeightRecord("C", 4.0, 0.1)
        )
        val first = host.rank(records)
        val second = host.rank(records)
        assertEquals(
            first.entries.map { it.granaryId },
            second.entries.map { it.granaryId }
        )
    }

    @Test
    fun `三仓名次与得分降序一致`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 6.0, 0.2),
            WeightRecord("C", 3.0, 0.3)
        )
        val result = host.rank(records)
        assertEquals("A", result.entries[0].granaryId)
        assertEquals("B", result.entries[1].granaryId)
        assertEquals("C", result.entries[2].granaryId)
        assertTrue(result.entries[0].rawScore > result.entries[1].rawScore)
    }

    @Test
    fun `损耗主导方案下低损耗仓占优`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.5),
            WeightRecord("B", 5.0, 0.05)
        )
        val lossFirst = host.rank(records, WeightScheme.LOSS_FIRST)
        assertEquals("B", lossFirst.entries.first().granaryId)
    }

    @Test
    fun `汇总给出均分与头名条目`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 5.0, 0.3)
        )
        val result = host.rank(records)
        val stats = LedgerweightStats().summarize(result.entries, result.scheme)
        assertEquals(2, stats.recordCount)
        assertEquals("A", stats.bestEntry?.granaryId)
        assertTrue(stats.avgScore <= result.entries[0].rawScore)
    }

    @Test
    fun `TopK 大于样本数时取全量`() {
        val records = listOf(WeightRecord("A", 5.0, 0.2))
        val result = host.rank(records, topK = 10)
        assertEquals(1, result.topK.size)
    }

    @Test
    fun `头名条目归入 A 层`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 6.0, 0.2),
            WeightRecord("C", 3.0, 0.3)
        )
        val result = host.rank(records)
        assertEquals(WeightTier.A, result.entries.first().tier)
    }

    @Test
    fun `权重画像系数与方案对应`() {
        val turn = host.profileOf(WeightScheme.TURNOVER_FIRST)
        val loss = host.profileOf(WeightScheme.LOSS_FIRST)
        assertTrue(turn.turnWeight > turn.lossWeight)
        assertTrue(loss.lossWeight > loss.turnWeight)
    }

    @Test
    fun `贡献占比落在零一之间`() {
        val records = listOf(
            WeightRecord("A", 8.0, 0.2),
            WeightRecord("B", 4.0, 0.4)
        )
        val result = host.rank(records)
        for (e in result.entries) {
            assertTrue(e.contribShare >= 0.0)
            assertTrue(e.contribShare <= 1.0)
        }
    }

    @Test
    fun `诊断收集损耗越界原因`() {
        val diagnosis = host.diagnose(WeightRecord("A", 5.0, 1.2))
        assertFalse(diagnosis.valid)
        assertTrue(diagnosis.reasons.isNotEmpty())
    }

    @Test
    fun `诊断合法记录无原因清单`() {
        val diagnosis = host.diagnose(WeightRecord("A", 5.0, 0.2))
        assertTrue(diagnosis.valid)
        assertTrue(diagnosis.reasons.isEmpty())
    }

    @Test
    fun `周转贡献最高条目可定位`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 4.0, 0.2)
        )
        val result = host.rank(records)
        val top = host.topContributor(result.entries)
        assertEquals("A", top?.granaryId)
    }

    @Test
    fun `单条中位数等于自身得分`() {
        val result = host.rank(listOf(WeightRecord("A", 5.0, 0.2)))
        assertEquals(result.entries.first().rawScore, host.medianScore(result.entries), 1e-9)
    }

    @Test
    fun `空条目得分极差回零`() {
        assertEquals(0.0, host.scoreSpread(emptyList()), 1e-9)
    }

    @Test
    fun `合法条数按诊断通过项统计`() {
        val records = listOf(
            WeightRecord("A", 5.0, 0.2),
            WeightRecord("B", 5.0, -0.1)
        )
        assertEquals(1, host.validCount(records))
    }

    @Test
    fun `空批次规模回零`() {
        assertEquals(0, host.batchSize(emptyList()))
    }

    @Test
    fun `汇总末位条目为最差条目`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 4.0, 0.2)
        )
        val result = host.rank(records)
        val stats = LedgerweightStats().summarize(result.entries, result.scheme)
        assertEquals("B", stats.worstEntry?.granaryId)
    }

    @Test
    fun `空汇总无头名且计数归零`() {
        val stats = LedgerweightStats().summarize(emptyList(), WeightScheme.TURNOVER_FIRST)
        assertEquals(0, stats.recordCount)
        assertNull(stats.bestEntry)
        assertNull(stats.topContribEntry)
    }

    @Test
    fun `blank granary id collected in reasons`() {
        val diagnosis = host.diagnose(WeightRecord("   ", 5.0, 0.2))
        assertFalse(diagnosis.valid)
        assertTrue(diagnosis.reasons.contains("仓号空白"))
    }

    @Test
    fun `stats tier counts and spread`() {
        val records = listOf(
            WeightRecord("A", 9.0, 0.1),
            WeightRecord("B", 4.0, 0.2),
        )
        val result = host.rank(records)
        val stats = LedgerweightStats().summarize(result.entries, result.scheme)
        assertTrue(stats.tierCounts.containsKey(WeightTier.A))
        assertTrue(stats.scoreSpread > 0.0)
    }

    @Test
    fun `zero both segments split share evenly`() {
        val records = listOf(
            WeightRecord("A", 5.0, 0.2),
            WeightRecord("B", 5.0, 0.2),
        )
        val result = host.rank(records)
        assertEquals(0.5, result.entries.first().contribShare, 1e-9)
    }

    @Test
    fun `median of two scores is midpoint`() {
        val records = listOf(
            WeightRecord("A", 8.0, 0.2),
            WeightRecord("B", 4.0, 0.4),
        )
        val result = host.rank(records)
        val scores = result.entries.map { it.rawScore }.sorted()
        assertEquals((scores[0] + scores[1]) / 2.0, host.medianScore(result.entries), 1e-9)
    }
}
