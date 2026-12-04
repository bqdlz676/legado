package io.legado.app.core.text.layout.tatter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 残卷统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计口径与输入回执一致：孔数、五类退化次数、内框宽高、破损面积。
 */
class TatterStatsTest {

    // ⑪ 计数 / 宽高 / 面积与输入一致：spec clamped 1 次 + 边 clamped 1 次；flat 1 条；
    // 内框走 degenerate 兜底，三档标记各 1 次。
    @Test
    fun `stats match inputs`() {
        val clampedSpec = WearSpec.of(
            holeCount = 3,
            holeRadiusPx = 10.0,
            tearDepthPx = 150.0,
            cornerCutPx = 20.0,
            pageW = 300.0,
            pageH = 480.0,
        )
        val flatSpec = WearSpec.of(
            holeCount = 0,
            holeRadiusPx = 0.0,
            tearDepthPx = 0.0,
            cornerCutPx = 0.0,
            pageW = 300.0,
            pageH = 480.0,
        )
        val field = HoleField.holes(clampedSpec, 300.0, 480.0, seed = 21L)
        val flatEdge = TearEdge.edge(flatSpec, TearSide.TOP, 300.0, samples = 5, seed = 22L)
        val clampedEdge = TearEdge.edge(clampedSpec, TearSide.LEFT, 480.0, samples = 1, seed = 23L)
        val box = SafeBox.safe(100.0, 120.0, field.holes, listOf(flatEdge, clampedEdge))

        val stats = TatterStats.of(clampedSpec, field, listOf(flatEdge, clampedEdge), box)

        assertEquals(3, stats.holeCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.flatCount)
        assertEquals(1, stats.collapsedCount)
        assertEquals(1, stats.relaxedCount)
        assertEquals(1, stats.degenerateCount)
        assertEquals(100.0, stats.safeWidthPx, 1e-9)
        assertEquals(120.0, stats.safeHeightPx, 1e-9)
        assertTrue(stats.damagedAreaPx2 > 0.0)
    }

    // 非法页孔位场：invalidCount 记 1，孔数为 0，面积不计孔。
    @Test
    fun `invalid field counted once with no holes`() {
        val spec = WearSpec.of(0, 0.0, 0.0, 0.0, 300.0, 480.0)
        val field = HoleField.holes(spec, 0.0, 480.0, seed = 1L)
        val box = SafeBox.safe(300.0, 480.0, emptyList(), emptyList())

        val stats = TatterStats.of(spec, field, emptyList(), box)

        assertEquals(0, stats.holeCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0.0, stats.damagedAreaPx2, 1e-9)
    }
}
