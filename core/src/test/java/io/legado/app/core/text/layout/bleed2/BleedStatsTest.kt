package io.legado.app.core.text.layout.bleed2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 墨洇统计单测：次数透传、平均 / 最大半径、平均长短轴比与输入逐项对账；空采样不除零。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class BleedStatsTest {

    // ⑪ 统计与输入一致：计数逐项透传，半径均值 / 最大值、轴比按采样复算。
    @Test
    fun `stats match input samples`() {
        val samples = listOf(
            BleedSample(radiusPx = 4.0, longAxisPx = 4.0, shortAxisPx = 2.4),
            BleedSample(radiusPx = 6.0, longAxisPx = 6.0, shortAxisPx = 3.6),
        )
        val stats = BleedStats.of(
            samples = samples,
            invalidCount = 1,
            clampedCount = 2,
            cappedCount = 1,
            invisibleCount = 1,
            normalizedCount = 2,
            assumedCount = 1,
            smearCount = 1,
            cleanCount = 2,
        )

        assertEquals(2, stats.totalCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.cappedCount)
        assertEquals(1, stats.invisibleCount)
        assertEquals(2, stats.normalizedCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.smearCount)
        assertEquals(2, stats.cleanCount)
        assertEquals(5.0, stats.averageRadiusPx, 1e-9)
        assertEquals(6.0, stats.maxRadiusPx, 1e-9)
        assertEquals(1.0 / 0.6, stats.averageAxisRatio, 1e-9)
    }

    // 空采样：均值与最大值记 0，不除零；计数仍透传。
    @Test
    fun `empty sample set records zeros without divide by zero`() {
        val stats = BleedStats.of(
            samples = emptyList(),
            invalidCount = 0,
            clampedCount = 0,
            cappedCount = 0,
            invisibleCount = 0,
            normalizedCount = 0,
            assumedCount = 0,
            smearCount = 0,
            cleanCount = 0,
        )
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.averageRadiusPx, 1e-9)
        assertEquals(0.0, stats.maxRadiusPx, 1e-9)
        assertEquals(0.0, stats.averageAxisRatio, 1e-9)
    }
}
