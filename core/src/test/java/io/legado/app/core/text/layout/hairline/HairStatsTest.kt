package io.legado.app.core.text.layout.hairline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发丝线统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计口径与输入一致：线数、八类留痕次数、平均吸附位移、最大线宽、虚线段总数。
 */
class HairStatsTest {

    private fun sampleStats(): HairStats {
        val builder = HairStats.Companion.Builder()

        // A：正常横线，宽 2px，相位位移 0.4px。
        val a = HairSnap.snap(HairSpec.of(1f, 2f, HairAxis.HORIZONTAL), 0f, 10.4f)
        builder.add(a)

        // B：非法规格回落默认。
        val b = HairSnap.snap(HairSpec.of(-1f, 0f, HairAxis.HORIZONTAL), 0f, 10f)
        builder.add(b)

        // C：零宽不画。
        val c = HairSnap.snap(HairSpec.of(0f, 2f, HairAxis.VERTICAL), 0f, 10f)
        builder.add(c)

        // D：亚像素抬到 1px。
        val d = HairSnap.snap(HairSpec.of(0.75f, 1f, HairAxis.HORIZONTAL), 0f, 10f)
        builder.add(d)

        // E：超两倍带宽钳回。
        val e = HairSnap.snap(HairSpec.of(0.4f, 1f, HairAxis.HORIZONTAL), 0f, 10f)
        builder.add(e)

        val dotted = DottedResult.dotted(lengthPx = 50f, dashPx = 4f, gapPx = 4f, phase = 12f)
        builder.add(dotted)

        val join = JoinResult.join(listOf(10.1f, 10.3f), listOf(20.0f), 1f)
        builder.add(join)

        return builder.build()
    }

    // ⑪ 各计数、平均位移、最大宽、段总数与喂入输入逐项吻合。
    @Test
    fun `统计快照与输入逐项一致`() {
        val stats = sampleStats()

        assertEquals(5, stats.lineCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.zeroWidthCount)
        assertEquals(2, stats.raisedCount)
        assertEquals(1, stats.fatCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(0, stats.looseCount)
        assertEquals(1, stats.dedupCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.maxWidthPx)

        val dotted = DottedResult.dotted(lengthPx = 50f, dashPx = 4f, gapPx = 4f, phase = 12f)
        assertEquals(dotted.segmentCount, stats.dashSegmentTotal)

        assertEquals(0.4f / 5f, stats.averagePhasePx, 1e-6f)
    }

    // 空累加器出全零快照；汇总两批时计数求和、最大宽取峰值。
    @Test
    fun `空统计全零且汇总计数求和`() {
        assertTrue(HairStats.Empty.lineCount == 0)
        assertTrue(HairStats.Empty.dashSegmentTotal == 0)

        val summary = HairStats.summarize(listOf(sampleStats(), sampleStats()))
        assertEquals(10, summary.lineCount)
        assertEquals(2, summary.dedupCount)
        assertEquals(2, summary.maxWidthPx)
    }
}
