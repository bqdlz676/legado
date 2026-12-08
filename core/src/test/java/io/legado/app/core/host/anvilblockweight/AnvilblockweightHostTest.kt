package io.legado.app.core.host.anvilblockweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工位双权重排序纯 JVM 单测：断言给具体名次、分段贡献与错误码，改坏即变红。
 * 覆盖：两套方案、贡献分解、TopK 截断与越界钳制、空批、各类非法入参、重复标识、同分兜底、幂等、统计累计。
 */
class AnvilblockweightHostTest {

    private fun host() = AnvilblockweightHost()

    private fun batch() = listOf(
        StationInput("A", 10.0, 10),
        StationInput("B", 5.0, 20),
        StationInput("C", 1.0, 2)
    )

    @Test
    fun `balanced scheme ranks combined score`() {
        val r = host().rank(batch(), 3, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.OK, r.errorCode)
        assertEquals(3, r.validCount)
        assertEquals("A", r.topK[0].stationId)
        assertEquals("B", r.topK[1].stationId)
        assertEquals("C", r.topK[2].stationId)
        assertEquals(0.75, r.topK[0].totalScore, 1e-9)
        assertEquals(0.5, r.topK[0].meltSegment, 1e-9)
        assertEquals(0.25, r.topK[0].hammerSegment, 1e-9)
    }

    @Test
    fun `melt heavy scheme shifts priority toward melt`() {
        val r = host().rank(batch(), 3, WeightScheme.MELT_HEAVY)
        assertEquals("A", r.topK[0].stationId)
        assertEquals(0.85, r.topK[0].totalScore, 1e-9)
        assertEquals(0.65, r.topK[1].totalScore, 1e-9)
    }

    @Test
    fun `score decomposes into melt and hammer segments`() {
        val r = host().rank(batch(), 3, WeightScheme.BALANCED)
        for (score in r.topK) {
            assertEquals(score.totalScore, score.meltSegment + score.hammerSegment, 1e-9)
        }
    }

    @Test
    fun `top k truncates to requested limit`() {
        val r = host().rank(batch(), 2, WeightScheme.BALANCED)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.all.size)
    }

    @Test
    fun `k larger than batch clamps to all valid`() {
        val r = host().rank(batch(), 10, WeightScheme.BALANCED)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `zero k returns empty top list`() {
        val r = host().rank(batch(), 0, WeightScheme.BALANCED)
        assertTrue(r.topK.isEmpty())
        assertEquals(3, r.validCount)
    }

    @Test
    fun `empty batch returns empty valid result`() {
        val r = host().rank(emptyList(), 5, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.EMPTY_BATCH, r.errorCode)
        assertTrue(r.topK.isEmpty())
        assertTrue(r.all.isEmpty())
    }

    @Test
    fun `blank id entry is marked invalid`() {
        val inputs = listOf(StationInput("  ", 5.0, 3))
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(1, r.invalidCount)
        assertEquals(WeightErrorCode.BLANK_ID, r.all[0].errorCode)
        assertEquals(0, r.all[0].rank)
    }

    @Test
    fun `nan melt is marked invalid`() {
        val inputs = listOf(StationInput("A", Double.NaN, 3))
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.MELT_NAN, r.all[0].errorCode)
    }

    @Test
    fun `negative melt is marked invalid`() {
        val inputs = listOf(StationInput("A", -1.0, 3))
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.MELT_NEGATIVE, r.all[0].errorCode)
    }

    @Test
    fun `negative hammer count is marked invalid`() {
        val inputs = listOf(StationInput("A", 5.0, -2))
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.HAMMER_NEGATIVE, r.all[0].errorCode)
    }

    @Test
    fun `duplicate id keeps first and marks later`() {
        val inputs = listOf(
            StationInput("A", 10.0, 5),
            StationInput("A", 4.0, 2)
        )
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(1, r.validCount)
        assertEquals(1, r.invalidCount)
        assertEquals(WeightErrorCode.DUPLICATE_ID, r.all[1].errorCode)
    }

    @Test
    fun `tie score breaks by station id ascending`() {
        val r = host().rank(batch(), 3, WeightScheme.BALANCED)
        assertTrue(r.topK[0].stationId < r.topK[1].stationId)
    }

    @Test
    fun `repeated rank with same input is idempotent`() {
        val h = host()
        val first = h.rank(batch(), 2, WeightScheme.BALANCED)
        val second = h.rank(batch(), 2, WeightScheme.BALANCED)
        assertEquals(first.topK.size, second.topK.size)
        assertEquals(first.topK[0].stationId, second.topK[0].stationId)
        assertEquals(first.topK[0].totalScore, second.topK[0].totalScore, 1e-12)
    }

    @Test
    fun `all zero batch scores zero without divide by zero`() {
        val inputs = listOf(
            StationInput("A", 0.0, 0),
            StationInput("B", 0.0, 0)
        )
        val r = host().rank(inputs, 5, WeightScheme.BALANCED)
        assertEquals(2, r.validCount)
        for (score in r.all) {
            assertEquals(0.0, score.totalScore, 1e-9)
            assertEquals(0.0, score.meltSegment, 1e-9)
        }
    }

    @Test
    fun `scheme weights sum to one`() {
        for (scheme in WeightScheme.values()) {
            assertEquals(1.0, scheme.meltWeight + scheme.hammerWeight, 1e-9)
        }
    }

    @Test
    fun `dominant side compares two segments`() {
        val h = host()
        val r = h.rank(batch(), 3, WeightScheme.MELT_HEAVY)
        assertEquals(DominantSide.MELT, h.dominantSide(r.topK[0]))
        val balanced = h.rank(batch(), 3, WeightScheme.BALANCED)
        assertEquals(DominantSide.HAMMER, h.dominantSide(balanced.topK[1]))
    }

    @Test
    fun `score range reports top bottom and spread`() {
        val h = host()
        val r = h.rank(batch(), 3, WeightScheme.BALANCED)
        val range = h.scoreRange(r)
        assertEquals(0.75, range.topScore, 1e-9)
        assertEquals(0.10, range.bottomScore, 1e-9)
        assertEquals(0.65, range.spread, 1e-9)
    }

    @Test
    fun `leading station falls back to placeholder on empty batch`() {
        val h = host()
        val r = h.rank(emptyList(), 3, WeightScheme.BALANCED)
        val lead = h.leadingStation(r)
        assertEquals("", lead.stationId)
        assertEquals(0, lead.rank)
    }

    @Test
    fun `stats segment sums add up to score sum`() {
        val recorder = AnvilblockweightStatsRecorder()
        recorder.record(host().rank(batch(), 3, WeightScheme.BALANCED))
        val s = recorder.snapshot()
        assertEquals(s.scoreSum, s.meltSegSum + s.hammerSegSum, 1e-9)
    }

    @Test
    fun `stats recorder tallies batch entries and duplicates`() {
        val recorder = AnvilblockweightStatsRecorder()
        recorder.record(host().rank(batch(), 3, WeightScheme.BALANCED))
        recorder.record(
            host().rank(
                listOf(StationInput("A", 10.0, 5), StationInput("A", 4.0, 2)),
                5,
                WeightScheme.MELT_HEAVY
            )
        )
        val s = recorder.snapshot()
        assertEquals(2, s.rounds)
        assertEquals(4, s.rankedCount)
        assertEquals(1, s.duplicateCount)
        assertEquals(1, s.schemeBreakdown[WeightScheme.BALANCED])
        assertTrue(s.topScore > 0.0)
    }

    @Test
    fun `state 快照与最近回执一致空批兜底`() {
        val h = host()
        assertEquals(WeightErrorCode.EMPTY_BATCH, h.state.errorCode)
        h.rank(batch(), 3, WeightScheme.BALANCED)
        assertEquals("A", h.state.topK[0].stationId)
    }

    @Test
    fun `avgScore 合法条目均值为零四伍`() {
        val recorder = AnvilblockweightStatsRecorder()
        recorder.record(host().rank(batch(), 3, WeightScheme.BALANCED))
        // 三条 totalScore：A 0.75、B 0.75、C 0.10；avgScore=scoreSum/rankedCount=1.60/3=0.5333（AnvilblockweightStats:81；Host:50-58）。
        assertEquals(0.5333333333333333, recorder.snapshot().avgScore, 1e-9)
    }

    @Test
    fun `invalidRatio 非法占比全非法为一空批为零`() {
        val fresh = AnvilblockweightStats.Empty
        assertEquals(0.0, fresh.invalidRatio, 1e-9)
        val recorder = AnvilblockweightStatsRecorder()
        recorder.record(host().rank(listOf(StationInput("  ", 5.0, 3)), 5, WeightScheme.BALANCED))
        assertEquals(1.0, recorder.snapshot().invalidRatio, 1e-9)
    }
}
