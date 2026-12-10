package io.legado.app.core.host.nebulaweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * nebulaweight 宿主测试。
 * 覆盖：两套权重排序、TopK 截取、贡献分解、非法入参（负值/NaN）、平权并列、幂等与统计。
 */
class NebulaWeightHostTest {

    private val host = NebulaWeightHost()
    private val stats = NebulaWeightStatsCalculator()

    private fun event(id: String, duration: Double, peak: Double) =
        NebulaEventRaw(id = id, durationSec = duration, peak = peak)

    private fun sampleBatch() = listOf(
        event("A", 10.0, 0.2),
        event("B", 2.0, 0.9),
        event("C", 6.0, 0.5)
    )

    @Test
    fun `空列表返回 EMPTY 错误码`() {
        val state = host.rank(emptyList(), NebulaScheme.DURATION_FIRST, 3)
        val ranked = state as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.EMPTY, ranked.errorCode)
        assertTrue(ranked.events.isEmpty())
    }

    @Test
    fun `时长优先方案排序为 A C B`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 3) as NebulaWeightState.Ranked
        val ids = ranked.events.map { it.id }
        assertEquals(listOf("A", "C", "B"), ids)
    }

    @Test
    fun `峰值优先方案排序为 B C A`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3) as NebulaWeightState.Ranked
        val ids = ranked.events.map { it.id }
        assertEquals(listOf("B", "C", "A"), ids)
    }

    @Test
    fun `TopK 截取只返回前 K 名且名次从一起`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 1) as NebulaWeightState.Ranked
        assertEquals(1, ranked.events.size)
        assertEquals("A", ranked.events.first().id)
        assertEquals(1, ranked.events.first().rank)
    }

    @Test
    fun `分项贡献之和等于总分`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 3) as NebulaWeightState.Ranked
        for (item in ranked.events) {
            assertEquals(item.totalScore, item.durationScore + item.peakScore, 1.0e-9)
        }
    }

    @Test
    fun `时长优先方案榜首时长贡献占主导`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 3) as NebulaWeightState.Ranked
        val top = ranked.events.first()
        assertEquals(0.7, top.durationScore, 1.0e-9)
        assertTrue(top.durationScore > top.peakScore)
    }

    @Test
    fun `峰值优先方案榜首峰值贡献占主导`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3) as NebulaWeightState.Ranked
        val top = ranked.events.first()
        assertEquals(0.7, top.peakScore, 1.0e-9)
        assertTrue(top.peakScore > top.durationScore)
    }

    @Test
    fun `负时长返回 ILLEGAL_VALUE`() {
        val batch = listOf(event("A", -1.0, 0.5), event("B", 2.0, 0.6))
        val ranked = host.rank(batch, NebulaScheme.DURATION_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.ILLEGAL_VALUE, ranked.errorCode)
    }

    @Test
    fun `负峰值返回 ILLEGAL_VALUE`() {
        val batch = listOf(event("A", 5.0, -0.3), event("B", 2.0, 0.6))
        val ranked = host.rank(batch, NebulaScheme.PEAK_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.ILLEGAL_VALUE, ranked.errorCode)
    }

    @Test
    fun `NaN 峰值返回 NON_FINITE`() {
        val batch = listOf(event("A", 5.0, Double.NaN), event("B", 2.0, 0.6))
        val ranked = host.rank(batch, NebulaScheme.DURATION_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.NON_FINITE, ranked.errorCode)
    }

    @Test
    fun `TopK 非正时返回全部排序结果`() {
        val ranked = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 0) as NebulaWeightState.Ranked
        assertEquals(3, ranked.events.size)
    }

    @Test
    fun `重复排序结果幂等`() {
        val first = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3) as NebulaWeightState.Ranked
        val second = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3) as NebulaWeightState.Ranked
        assertEquals(first.events.map { it.id }, second.events.map { it.id })
    }

    @Test
    fun `两轴全相等时归一化为零总分平权`() {
        val batch = listOf(event("A", 5.0, 0.5), event("B", 5.0, 0.5))
        val ranked = host.rank(batch, NebulaScheme.DURATION_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals(0.0, ranked.events.first().totalScore, 1.0e-9)
    }

    @Test
    fun `并列总分按 id 升序兜底`() {
        val batch = listOf(event("B", 5.0, 0.5), event("A", 5.0, 0.5))
        val ranked = host.rank(batch, NebulaScheme.DURATION_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals("A", ranked.events.first().id)
    }

    @Test
    fun `统计快照给出榜首与方案标签`() {
        val state = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3)
        val snapshot = stats.summarize(state)
        assertEquals("B", snapshot.topId)
        assertEquals("峰值优先", snapshot.schemeLabel)
        assertEquals(3, snapshot.eventCount)
    }

    @Test
    fun `榜首分项占比之和为一`() {
        val state = host.rank(sampleBatch(), NebulaScheme.DURATION_FIRST, 3)
        val snapshot = stats.summarize(state)
        assertEquals(1.0, snapshot.topDurationShare + snapshot.topPeakShare, 1.0e-9)
    }

    @Test
    fun `空态统计常量归零`() {
        assertEquals(0, NebulaWeightStats.Empty.eventCount)
        assertEquals("", NebulaWeightStats.Empty.topId)
    }

    @Test
    fun `成绩区间给出头名断层差`() {
        val range = host.scoreRange(sampleBatch(), NebulaScheme.DURATION_FIRST)
        assertEquals(3, range.eventCount)
        assertTrue(range.topGap > 0.0)
        assertTrue(range.maxScore >= range.minScore)
    }

    @Test
    fun `两方案对照记录名次翻转`() {
        val flips = host.compareSchemes(sampleBatch())
        val byId = flips.associate { it.id to it }
        assertEquals(2, byId.getValue("A").rankDelta)
        assertEquals(-2, byId.getValue("B").rankDelta)
        assertEquals(0, byId.getValue("C").rankDelta)
    }

    @Test
    fun `有效 TopK 收敛到批内条数`() {
        assertEquals(3, host.effectiveTopK(5, 3))
        assertEquals(3, host.effectiveTopK(0, 3))
        assertEquals(2, host.effectiveTopK(2, 3))
    }

    @Test
    fun `单事件预检识别负值与非有限值`() {
        assertTrue(host.isValidEvent(event("A", 5.0, 0.5)))
        assertFalse(host.isValidEvent(event("B", -1.0, 0.5)))
        assertFalse(host.isValidEvent(event("C", 5.0, Double.NaN)))
    }

    @Test
    fun `逐事件摘要分项占比之和为一`() {
        val summaries = host.summarizeEvents(sampleBatch(), NebulaScheme.DURATION_FIRST)
        for (item in summaries) {
            assertEquals(1.0, item.durationRatio + item.peakRatio, 1.0e-9)
        }
    }

    @Test
    fun `统计快照带入断层差与翻转计数`() {
        val range = host.scoreRange(sampleBatch(), NebulaScheme.PEAK_FIRST)
        val flips = host.compareSchemes(sampleBatch())
        val state = host.rank(sampleBatch(), NebulaScheme.PEAK_FIRST, 3)
        val snapshot = stats.summarize(state, range, flips)
        assertEquals(range.topGap, snapshot.topGap, 1.0e-9)
        assertEquals(2, snapshot.flipCount)
    }

    @Test
    fun `infinite peak returns non finite code`() {
        val batch = listOf(event("A", 5.0, Double.POSITIVE_INFINITY), event("B", 2.0, 0.6))
        val ranked = host.rank(batch, NebulaScheme.DURATION_FIRST, 2) as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.NON_FINITE, ranked.errorCode)
    }

    @Test
    fun `single event range has zero top gap`() {
        val range = host.scoreRange(listOf(event("A", 5.0, 0.5)), NebulaScheme.DURATION_FIRST)
        assertEquals(1, range.eventCount)
        assertEquals(0.0, range.topGap, 1.0e-9)
    }

    @Test
    fun `empty batch summaries and empty state snapshot`() {
        assertTrue(host.summarizeEvents(emptyList(), NebulaScheme.DURATION_FIRST).isEmpty())
        assertTrue(stats.summarize(NebulaWeightState.Empty).eventCount == 0)
    }

    @Test
    fun `zero duration and peak are valid`() {
        assertTrue(host.isValidEvent(event("A", 0.0, 0.0)))
        val ranked = host.rank(listOf(event("A", 0.0, 0.0)), NebulaScheme.DURATION_FIRST, 1) as NebulaWeightState.Ranked
        assertEquals(NebulaWeightErrors.OK, ranked.errorCode)
    }
}
