package io.legado.app.core.host.ringpitchweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ringpitchweight 宿主测试：覆盖排序、TopK、贡献分解、权重切换、无效样本剔除、边界与幂等。
 */
class RingpitchweightHostTest {

    private fun sample(id: String, pitch: Double, walls: List<Double>) =
        RingpitchSample(id = id, pitchHz = pitch, wallThicknessMm = walls)

    @Test
    fun `高分样本排在前列`() {
        val host = RingpitchweightHost()
        val good = sample("A", 2000.0, listOf(5.0, 5.0, 5.0))
        val poor = sample("B", 1000.0, listOf(4.0, 6.0, 8.0))
        val ranked = host.rank(listOf(poor, good), 2, WeightScheme.BALANCED)
            as RingpitchweightState.Ranked
        assertEquals("A", ranked.entries.first().sampleId)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val host = RingpitchweightHost()
        val samples = listOf(
            sample("A", 2000.0, listOf(5.0, 5.0)),
            sample("B", 1600.0, listOf(5.0, 5.0)),
            sample("C", 1200.0, listOf(5.0, 5.0))
        )
        val ranked = host.rank(samples, 2, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        assertEquals(2, ranked.entries.size)
    }

    @Test
    fun `均衡方案总分按各半权重合成`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(sample("A", 2400.0, listOf(5.0, 5.0))),
            1,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        val entry = ranked.entries.first()
        assertEquals(1.0, entry.pitchScore, 1e-12)
        assertEquals(1.0, entry.consistencyScore, 1e-12)
        assertEquals(1.0, entry.totalScore, 1e-9)
    }

    @Test
    fun `音色优先方案音高占七成`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(sample("A", 2400.0, listOf(5.0, 5.0))),
            1,
            WeightScheme.TIMBRE_FIRST
        ) as RingpitchweightState.Ranked
        val entry = ranked.entries.first()
        val expected = 0.7 * entry.pitchScore + 0.3 * entry.consistencyScore
        assertEquals(expected, entry.totalScore, 1e-9)
    }

    @Test
    fun `逐条贡献占比之和为一`() {
        val host = RingpitchweightHost()
        val samples = listOf(
            sample("A", 2000.0, listOf(5.0, 5.0)),
            sample("B", 1200.0, listOf(4.0, 6.0))
        )
        val ranked = host.rank(samples, 2, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        ranked.entries.forEach {
            assertEquals(1.0, it.pitchShare + it.consistencyShare, 1e-9)
        }
    }

    @Test
    fun `壁厚完全一致样本一致性分为满分`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(sample("A", 1600.0, listOf(5.0, 5.0, 5.0))),
            1,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals(1.0, ranked.entries.first().consistencyScore, 1e-9)
    }

    @Test
    fun `空壁厚列表样本被剔除不进排序`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(sample("A", 1600.0, emptyList()), sample("B", 1600.0, listOf(5.0, 5.0))),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals(1, ranked.entries.size)
        assertEquals("B", ranked.entries.first().sampleId)
    }

    @Test
    fun `NaN 音高样本被剔除且不崩溃`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(sample("A", Double.NaN, listOf(5.0, 5.0)), sample("B", 1600.0, listOf(5.0))),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals("B", ranked.entries.first().sampleId)
    }

    @Test
    fun `K 超过样本数时返回全部样本`() {
        val host = RingpitchweightHost()
        val samples = listOf(
            sample("A", 1600.0, listOf(5.0, 5.0)),
            sample("B", 1200.0, listOf(5.0, 5.0))
        )
        val ranked = host.rank(samples, 99, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        assertEquals(2, ranked.entries.size)
    }

    @Test
    fun `TopK 小于等于零判非法`() {
        val host = RingpitchweightHost()
        val state = host.rank(listOf(sample("A", 1600.0, listOf(5.0))), 0, WeightScheme.BALANCED)
        assertEquals(
            RingpitchweightErrorCode.INVALID_TOP_K,
            (state as RingpitchweightState.Invalid).code
        )
    }

    @Test
    fun `空样本列表判非法`() {
        val host = RingpitchweightHost()
        val state = host.rank(emptyList(), 3, WeightScheme.BALANCED)
        assertEquals(
            RingpitchweightErrorCode.EMPTY_SAMPLES,
            (state as RingpitchweightState.Invalid).code
        )
    }

    @Test
    fun `全部样本无效判无有效样本`() {
        val host = RingpitchweightHost()
        val state = host.rank(
            listOf(sample("A", Double.NaN, emptyList())),
            1,
            WeightScheme.BALANCED
        )
        assertEquals(
            RingpitchweightErrorCode.NO_VALID_SAMPLE,
            (state as RingpitchweightState.Invalid).code
        )
    }

    @Test
    fun `同一批样本重复排序次序幂等一致`() {
        val host = RingpitchweightHost()
        val samples = listOf(
            sample("A", 2000.0, listOf(5.0, 5.0)),
            sample("B", 1200.0, listOf(4.0, 6.0))
        )
        val first = host.rank(samples, 2, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        val second = host.rank(samples, 2, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        assertEquals(first.entries.map { it.sampleId }, second.entries.map { it.sampleId })
    }

    @Test
    fun `切换权重方案可改变先后次序`() {
        val host = RingpitchweightHost()
        val highPitchUneven = sample("A", 2400.0, listOf(0.5, 9.5))
        val lowPitchEven = sample("B", 1120.0, listOf(5.0, 5.0))
        val balanced = host.rank(
            listOf(highPitchUneven, lowPitchEven),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        val timbre = host.switchScheme(WeightScheme.TIMBRE_FIRST)
            as RingpitchweightState.Ranked
        assertEquals("B", balanced.entries.first().sampleId)
        assertEquals("A", timbre.entries.first().sampleId)
    }

    @Test
    fun `同分时按编号升序稳定排列`() {
        val host = RingpitchweightHost()
        val b = sample("b", 1600.0, listOf(5.0, 5.0))
        val a = sample("a", 1600.0, listOf(5.0, 5.0))
        val ranked = host.rank(listOf(b, a), 2, WeightScheme.BALANCED) as RingpitchweightState.Ranked
        assertEquals("a", ranked.entries.first().sampleId)
    }

    @Test
    fun `Reset 后回到空态`() {
        val host = RingpitchweightHost()
        host.rank(listOf(sample("A", 1600.0, listOf(5.0))), 1, WeightScheme.BALANCED)
        assertTrue(host.reset() is RingpitchweightState.Empty)
    }

    @Test
    fun `统计件记录剔除数量`() {
        val host = RingpitchweightHost()
        host.rank(
            listOf(
                sample("A", 1600.0, listOf(5.0, 5.0)),
                sample("B", Double.NaN, listOf(5.0))
            ),
            2,
            WeightScheme.BALANCED
        )
        val stats = host.stats()
        assertEquals(1, stats.rankedCount)
        assertEquals(1, stats.excludedCount)
    }

    @Test
    fun `infinite wall thickness sample is excluded`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(
                sample("A", 1600.0, listOf(Double.POSITIVE_INFINITY, 5.0)),
                sample("B", 1600.0, listOf(5.0, 5.0))
            ),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals("B", ranked.entries.first().sampleId)
        assertEquals(1, host.stats().excludedCount)
    }

    @Test
    fun `negative wall thickness sample is excluded`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(
                sample("A", 1600.0, listOf(-3.0, 5.0)),
                sample("B", 1600.0, listOf(5.0, 5.0))
            ),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals(1, ranked.entries.size)
        assertEquals("B", ranked.entries.first().sampleId)
        assertEquals(1, host.stats().excludedCount)
    }

    @Test
    fun `infinite pitch sample is excluded`() {
        val host = RingpitchweightHost()
        val ranked = host.rank(
            listOf(
                sample("A", Double.POSITIVE_INFINITY, listOf(5.0, 5.0)),
                sample("B", 1600.0, listOf(5.0, 5.0))
            ),
            2,
            WeightScheme.BALANCED
        ) as RingpitchweightState.Ranked
        assertEquals("B", ranked.entries.first().sampleId)
        assertEquals(1, host.stats().excludedCount)
    }
}
