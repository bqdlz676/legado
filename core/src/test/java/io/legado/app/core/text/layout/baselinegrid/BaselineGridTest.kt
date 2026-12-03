package io.legado.app.core.text.layout.baselinegrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节律栅格内核单测：规格归一、最近吸附、整数倍补齐、跨页共栅格、统计记账逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class BaselineGridTest {

    private fun rhythm(basePx: Int = 24, gapPx: Int = 8, startPx: Int = 0): Rhythm =
        Rhythm.of(basePx, gapPx, startPx)

    /** ① basePx ≤0 判 invalid 回落默认基础行高，步长随默认值重算。 */
    @Test
    fun `non positive base falls back to default and flags invalid`() {
        val zero = Rhythm.of(0, 8, 0)
        val negative = Rhythm.of(-7, 8, 0)

        assertTrue(zero.flags.contains(Rhythm.Flag.INVALID))
        assertTrue(negative.flags.contains(Rhythm.Flag.INVALID))
        assertEquals(Rhythm.DEFAULT_BASE_PX, zero.basePx)
        assertEquals(Rhythm.DEFAULT_BASE_PX, negative.basePx)
        assertEquals(Rhythm.DEFAULT_BASE_PX + 8, zero.step)
    }

    /** ② gapPx 负值钳 0 标 clamped；原始步长为零抬到 1 标 raised。 */
    @Test
    fun `negative gap clamps to zero and zero step raises to one`() {
        val clamped = Rhythm.of(24, -6, 0)
        assertTrue(clamped.flags.contains(Rhythm.Flag.CLAMPED))
        assertEquals(0, clamped.gapPx)

        val raised = Rhythm.of(1, -1, 0)
        assertTrue(raised.flags.contains(Rhythm.Flag.RAISED))
        assertEquals(1, raised.step)
    }

    /** ③ 吸附到最近栅格线；偏移越过半步判 invalid 返原值；退化步长同样回落原值。 */
    @Test
    fun `snap goes to nearest line and invalid keeps original y`() {
        val r = rhythm()

        val nearUp = Snap.snap(r, 30)
        assertEquals(24, nearUp.y)
        assertEquals(-6, nearUp.offset)
        assertEquals(SnapResult.Flag.UP, nearUp.flag)

        assertTrue(Snap.beyondHalf(13, 24))
        assertFalse(Snap.beyondHalf(11, 24))

        val degenerate = Snap.decide(startPx = 0, step = 0, y = 5)
        assertEquals(5, degenerate.y)
        assertEquals(0, degenerate.offset)
        assertEquals(SnapResult.Flag.INVALID, degenerate.flag)
    }

    /** ④ 恰落线上标 onGrid；上下等距默认向下吸附标 down（规则写死）。 */
    @Test
    fun `on grid marked and tie breaks downward`() {
        val r = rhythm()

        val onGrid = Snap.snap(r, 24)
        assertEquals(24, onGrid.y)
        assertEquals(0, onGrid.offset)
        assertEquals(SnapResult.Flag.ON_GRID, onGrid.flag)

        val tie = Snap.snap(r, 12)
        assertEquals(24, tie.y)
        assertEquals(12, tie.offset)
        assertEquals(SnapResult.Flag.DOWN, tie.flag)
    }

    /** ⑤ integral 三种取整方向各自正确。 */
    @Test
    fun `integral honors ceil floor and nearest modes`() {
        val r = rhythm()

        val ceil = Integral.integral(r, 30, RoundMode.CEIL)
        assertEquals(48, ceil.heightPx)

        val floor = Integral.integral(r, 30, RoundMode.FLOOR)
        assertEquals(24, floor.heightPx)

        val nearestNear = Integral.integral(r, 30, RoundMode.NEAREST)
        assertEquals(24, nearestNear.heightPx)

        val nearestFar = Integral.integral(r, 36, RoundMode.NEAREST)
        assertEquals(48, nearestFar.heightPx)
    }

    /** ⑥ FLOOR 落到 0 时抬到一阶并标 raised。 */
    @Test
    fun `floor to zero is raised to one step`() {
        val r = rhythm()

        val raised = Integral.integral(r, 12, RoundMode.FLOOR)
        assertEquals(24, raised.heightPx)
        assertEquals(IntegralResult.Flag.RAISED, raised.flag)
    }

    /** ⑦ integral 结果恒为步长整数倍且 ≥0：覆盖三方向与多档输入。 */
    @Test
    fun `integral result stays non negative multiple of step`() {
        val r = rhythm()
        val heights = listOf(0, 1, 12, 23, 24, 25, 36, 100, -9)
        val modes = RoundMode.values()

        for (h in heights) {
            for (mode in modes) {
                val out = Integral.integral(r, h, mode).heightPx
                assertTrue(out >= 0)
                assertEquals(0, out % r.step)
            }
        }
    }

    /** ⑧ crossPage 每页行位都落在 start + k×step 上。 */
    @Test
    fun `cross page line ys stay on shared lattice`() {
        val r = rhythm(startPx = 0)
        val result = CrossPage.crossPage(r, listOf(100, 72))

        assertEquals(2, result.pages.size)
        for (page in result.pages) {
            for (y in page) {
                assertEquals(0, (y - r.startPx) % r.step)
                assertTrue(y <= 100)
            }
        }
        assertEquals(listOf(0, 24, 48, 72, 96), result.pages[0])
        assertEquals(listOf(0, 24, 48), result.pages[1])
    }

    /** ⑨ 页高不足一阶标 noLine，仍返空列表而不是抛。 */
    @Test
    fun `short page returns empty lines and flags no line`() {
        val r = rhythm()
        val result = CrossPage.crossPage(r, listOf(10, 100))

        assertTrue(result.pages[0].isEmpty())
        assertTrue(result.flags.contains(CrossPageResult.Flag.NO_LINE))
        assertEquals(1, result.pages.count { it.isEmpty() })
    }

    /** ⑩ 相邻页行数差超上限标 uneven；页高列表为空判 empty。 */
    @Test
    fun `uneven adjacent pages flagged and empty input flagged`() {
        val r = rhythm()

        val uneven = CrossPage.crossPage(r, listOf(100, 10))
        assertTrue(uneven.uneven)
        assertTrue(uneven.flags.contains(CrossPageResult.Flag.UNEVEN))

        val empty = CrossPage.crossPage(r, emptyList())
        assertTrue(empty.flags.contains(CrossPageResult.Flag.EMPTY))
        assertTrue(empty.pages.isEmpty())
    }

    /** ⑪ 统计快照与录入输入逐项一致：各标记次数、平均行数、行数极差、平均偏移。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val stats = GridStats()

        stats.recordRhythm(rhythm())
        stats.recordSnap(Snap.snap(rhythm(), 24))   // onGrid, offset 0
        stats.recordSnap(Snap.snap(rhythm(), 30))   // up, offset -6
        stats.recordSnap(Snap.snap(rhythm(), 12))  // down, offset 12
        stats.recordSnap(Snap.decide(0, 0, 5))      // invalid, offset 0
        stats.recordIntegral(Integral.integral(rhythm(), 12, RoundMode.CEIL))  // minOne
        stats.recordIntegral(Integral.integral(rhythm(), 12, RoundMode.FLOOR)) // raised
        stats.recordCrossPage(CrossPage.crossPage(rhythm(), listOf(100, 10)))

        val snap = stats.snapshot()
        assertEquals(2, snap.pageCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.raisedCount)
        assertEquals(1, snap.onGridCount)
        assertEquals(1, snap.upCount)
        assertEquals(1, snap.downCount)
        assertEquals(1, snap.minOneCount)
        assertEquals(1, snap.noLineCount)
        assertEquals(1, snap.unevenCount)
        assertEquals(0, snap.emptyCount)
        assertEquals(2.5, snap.avgLinesPerPage, 1e-9)
        assertEquals(5, snap.maxLineSpread)
        assertEquals(4.5, snap.avgSnapOffset, 1e-9)
    }
}
