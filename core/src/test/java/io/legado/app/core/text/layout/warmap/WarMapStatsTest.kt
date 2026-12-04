package io.legado.app.core.text.layout.warmap

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 军图要素统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪：统计口径与喂入输入逐项一致；附空快照全零。
 */
class WarMapStatsTest {

    /** ⑪ 曲线点数、箭头有效数、五类标记、顺移旗标数与最大顺移距离对账一致。 */
    @Test
    fun `统计与喂入输入一致`() {
        val stats = WarMapStats()

        val c1 = MarchCurve.sample(0.0, 0.0, 100.0, 0.0, bowPx = 0.0, maxStepPx = 8.0)
        val c2 = MarchCurve.sample(0.0, 0.0, 200.0, 0.0, bowPx = 30.0, maxStepPx = 4.0, maxPoints = 8)
        stats.recordCurve(c1)
        stats.recordCurve(c2)

        stats.recordArrow(ArrowHead.head(listOf(WarPoint(0.0, 0.0), WarPoint(10.0, 0.0)), 12.0))
        stats.recordArrow(ArrowHead.head(listOf(WarPoint(0.0, 0.0), WarPoint(1e-7, 0.0)), 12.0))
        stats.recordArrow(ArrowHead.head(listOf(WarPoint(0.0, 0.0), WarPoint(10.0, 0.0)), 0.0))

        val layoutMove = FlagLayout.layout(
            listOf(
                FlagBox(0.0, 0.0, 40.0, 20.0, 10),
                FlagBox(0.0, 5.0, 40.0, 20.0, 5),
            ),
            minGapPx = 0.0,
        )
        stats.recordLayout(layoutMove)

        val layoutPile = FlagLayout.layout(
            listOf(
                FlagBox(0.0, 0.0, 40.0, 100.0, 10),
                FlagBox(0.0, 0.0, 40.0, 20.0, 5),
            ),
            minGapPx = 0.0,
            maxRounds = 1,
        )
        stats.recordLayout(layoutPile)

        stats.recordContains(
            Territory.contains(listOf(WarPoint(0.0, 0.0), WarPoint(1.0, 1.0)), 0.5, 0.5),
        )

        val snap = stats.snapshot()
        assertEquals(c1.points.size + c2.points.size, snap.curvePoints)
        assertEquals(2, snap.arrowValid)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.thinnedCount)
        assertEquals(1, snap.piledCount)
        assertEquals(1, snap.degenerateCount)
        assertEquals(1, snap.shiftedFlags)
        assertEquals(20.0, snap.maxShiftDistance, 1e-9)
    }

    /** 附：空输入快照全零，最大顺移记 0。 */
    @Test
    fun `空快照全零`() {
        val snap = WarMapStats().snapshot()
        assertEquals(0, snap.curvePoints)
        assertEquals(0, snap.arrowValid)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.thinnedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.piledCount)
        assertEquals(0, snap.degenerateCount)
        assertEquals(0, snap.shiftedFlags)
        assertEquals(0.0, snap.maxShiftDistance, 1e-9)
    }
}
