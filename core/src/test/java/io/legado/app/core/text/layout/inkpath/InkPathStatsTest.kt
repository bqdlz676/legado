package io.legado.app.core.text.layout.inkpath

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [InkPathStats] 统计收口单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖写码单 ⑪ 统计快照各口径与清洗 / 抽稀 / 拟合 / 笔宽四段输入一致。
 */
class InkPathStatsTest {

    /** 走完整条笔迹链路，快照逐项对齐各段结果；改坏记账口径会让某一计数与段输出脱节。 */
    @Test
    fun snapshotMatchesStageOutputs() {
        val raw = listOf(
            RawSample(0f, 0f, 0L, 0.5f),
            RawSample(5f, 0f, 10L, 0.5f),
            RawSample(10f, 0f, 20L, 1.5f),
            RawSample(15f, 0f, 15L, 0.5f),
        )
        val cleaned = Sample.clean(raw)
        val thinned = Thin.thin(cleaned.points, minDistPx = 1f)
        val spline = Spline.spline(thinned.points)
        val widths = Width.width(thinned.points)

        val stats = InkPathStats()
        stats.record(raw, cleaned, thinned, spline, widths)
        val snapshot = stats.snapshot()

        assertEquals(raw.size, snapshot.rawCount)
        assertEquals(thinned.points.size, snapshot.thinCount)
        assertEquals(cleaned.invalid + thinned.invalid + widths.invalid, snapshot.invalid)
        assertEquals(cleaned.timeFixed, snapshot.timeFixed)
        assertEquals(thinned.collinear, snapshot.collinear)
        assertEquals(spline.linear, snapshot.linear)
        assertEquals(widths.stalled, snapshot.stalled)
        assertEquals(widths.tapered, snapshot.tapered)
        assertEquals(widths.tapered, snapshot.taperSegments)
        assertEquals(cleaned.clamped + spline.clamped + widths.clamped, snapshot.clamped)

        val expectedAvg = widths.widths.average().toFloat()
        val avgWidth = requireNotNull(snapshot.avgWidth) { "平均笔宽应在场" }
        assertEquals(expectedAvg, avgWidth, 1e-6f)

        val anchors = thinned.points
        val expectedLengths = (0 until anchors.size - 1).map { i ->
            hypot(anchors[i + 1].x - anchors[i].x, anchors[i + 1].y - anchors[i].y)
        }
        val minLen = requireNotNull(expectedLengths.minOrNull()) { "最短段长应在场" }
        val maxLen = requireNotNull(expectedLengths.maxOrNull()) { "最长段长应在场" }
        val minSegment = requireNotNull(snapshot.minSegmentLen) { "快照最短段长应在场" }
        val maxSegment = requireNotNull(snapshot.maxSegmentLen) { "快照最长段长应在场" }
        assertEquals(minLen, minSegment, 1e-6f)
        assertEquals(maxLen, maxSegment, 1e-6f)
    }
}
