package io.legado.app.core.host.midnightweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 加权排序单测：覆盖正常排序、TopK 边界、空态、非法光强、方案切换与幂等。
 */
class SolarWeightHostTest {

    private val host = SolarWeightHost()
    private val stats = SolarWeightStats()

    private fun window(segment: WeightSegment, start: Int, end: Int, intensity: Double) =
        SegmentWindow(segment, start, end, intensity)

    private fun typicalWindows() = listOf(
        window(WeightSegment.DAY, 420, 1020, 0.9),
        window(WeightSegment.DAWN_TWILIGHT, 360, 420, 0.3),
        window(WeightSegment.DUSK_TWILIGHT, 1020, 1080, 0.3),
        window(WeightSegment.NIGHT, 0, 360, 0.05)
    )

    @Test
    fun `正常排序昼段得分最高居首`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        assertEquals(WeightSegment.DAY, ranking.topK[0].segment)
        assertTrue(ranking.totalScore > 0.0)
    }

    @Test
    fun `TopK 等于 1 只返回一段`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 1)
        assertEquals(1, ranking.topK.size)
    }

    @Test
    fun `TopK 非法小于 1 取全量`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 0)
        assertEquals(4, ranking.topK.size)
    }

    @Test
    fun `TopK 超量取全量`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 99)
        assertEquals(4, ranking.topK.size)
    }

    @Test
    fun `空窗结果为空总得分零不崩溃`() {
        val ranking = host.rank(emptyList(), WeightScheme.LIGHT_FIRST, 3)
        assertTrue(ranking.contributions.isEmpty())
        assertEquals(0.0, ranking.totalScore, 1e-9)
    }

    @Test
    fun `NaN 光强兜底记零`() {
        val ranking = host.rank(
            listOf(window(WeightSegment.DAY, 0, 100, Double.NaN)),
            WeightScheme.LIGHT_FIRST,
            1
        )
        assertEquals(0.0, ranking.contributions[0].lightIntensity, 1e-9)
    }

    @Test
    fun `逆序段长钳为零`() {
        val ranking = host.rank(
            listOf(window(WeightSegment.NIGHT, 100, 0, 0.2)),
            WeightScheme.DURATION_FIRST,
            1
        )
        assertEquals(0, ranking.contributions[0].durationMinutes)
    }

    @Test
    fun `两套方案切换标签与结果确定`() {
        val a = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        val b = host.rank(typicalWindows(), WeightScheme.LIGHT_FIRST, 4)
        assertEquals(WeightScheme.DURATION_FIRST, a.scheme)
        assertEquals(WeightScheme.LIGHT_FIRST, b.scheme)
        assertEquals(a, host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4))
    }

    @Test
    fun `贡献占比之和约为一百`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        val sum = ranking.contributions.sumOf { it.sharePercent }
        assertEquals(100.0, sum, 1e-6)
    }

    @Test
    fun `重复排序幂等一致`() {
        val windows = typicalWindows()
        assertEquals(host.rank(windows, WeightScheme.LIGHT_FIRST, 2),
            host.rank(windows, WeightScheme.LIGHT_FIRST, 2))
    }

    @Test
    fun `等值得分按段枚举序排列`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        val dawn = ranking.contributions.indexOfFirst { it.segment == WeightSegment.DAWN_TWILIGHT }
        val dusk = ranking.contributions.indexOfFirst { it.segment == WeightSegment.DUSK_TWILIGHT }
        assertTrue(dawn >= 0 && dusk >= 0 && dawn < dusk)
    }

    @Test
    fun `全零窗各段占比记零`() {
        val ranking = host.rank(
            listOf(window(WeightSegment.NIGHT, 0, 60, 0.0), window(WeightSegment.DAY, 60, 120, 0.0)),
            WeightScheme.DURATION_FIRST,
            2
        )
        assertTrue(ranking.contributions.all { it.sharePercent == 0.0 })
    }

    @Test
    fun `超界光强钳到一`() {
        val ranking = host.rank(
            listOf(window(WeightSegment.DAY, 0, 100, 1.5)),
            WeightScheme.LIGHT_FIRST,
            1
        )
        assertEquals(1.0, ranking.contributions[0].lightIntensity, 1e-9)
    }

    @Test
    fun `统计主导段为昼段`() {
        val ranking = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        val summary = stats.summarize(ranking)
        assertEquals(WeightSegment.DAY, summary.dominantSegment)
        assertTrue(summary.totalDuration > 0)
    }

    @Test
    fun `方案差值计算不为 NaN`() {
        val a = host.rank(typicalWindows(), WeightScheme.DURATION_FIRST, 4)
        val b = host.rank(typicalWindows(), WeightScheme.LIGHT_FIRST, 4)
        assertTrue(!stats.schemeDelta(a, b).isNaN())
    }

    @Test
    fun `统计空列表返回确定默认值`() {
        val summary = stats.summarize(host.rank(emptyList(), WeightScheme.DURATION_FIRST, 1))
        assertEquals(0, summary.totalDuration)
        assertTrue(summary.meanIntensity.isNaN())
    }
}
