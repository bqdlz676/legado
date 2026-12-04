package io.legado.app.core.text.layout.columnsweep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排列平移内核单测：坐标转置往返、列几何定位、整列平移、松手吸附、统计记账逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class ColumnSweepTest {

    private fun column(colW: Int = 100, gapCol: Int = 20, count: Int = 4): Column =
        Column.of(colW, gapCol, count)

    private val pageW: Int get() = 4 * 120

    /** ① 横竖两系转置往返逐位相等，误差 ≤ 可注入容差；竖排映射形为 (x,y)→(H−y, x)。 */
    @Test
    fun `roundtrip transpose keeps coordinates within tolerance`() {
        val points = listOf(Point(0.0, 0.0), Point(37.5, 210.0), Point(1023.0, 64.0), Point(12.0, 1000.0))
        for (p in points) {
            assertTrue(Axis.roundtripEqual(p, vertical = true, pageH = 1024.0, tolerance = 1e-9))
            assertTrue(Axis.roundtripEqual(p, vertical = false, pageH = 1024.0))
        }

        val screen = Axis.toScreen(Point(30.0, 80.0), vertical = true, pageH = 1024.0)
        assertTrue(screen.valid)
        assertEquals(Point(1024.0 - 80.0, 30.0), screen.point)

        val loose = Axis.roundtripEqual(Point(1.0, 2.0), vertical = true, tolerance = 1e-3)
        assertTrue(loose)
    }

    /** ② 坐标非有限（NaN / ±Inf）判 invalid 返原点；非有限页高同样不收。 */
    @Test
    fun `non finite coordinate falls back to origin and invalid`() {
        val nan = Axis.toScreen(Point(Double.NaN, 1.0), vertical = true)
        assertFalse(nan.valid)
        assertEquals(Point(0.0, 0.0), nan.point)

        val inf = Axis.toReading(Point(Double.POSITIVE_INFINITY, 1.0), vertical = false)
        assertFalse(inf.valid)
        assertEquals(Point(0.0, 0.0), inf.point)

        val negInf = Axis.toScreen(Point(1.0, Double.NEGATIVE_INFINITY), vertical = true)
        assertFalse(negInf.valid)

        val badPageH = Axis.toScreen(Point(1.0, 2.0), vertical = true, pageH = Double.NaN)
        assertFalse(badPageH.valid)
    }

    /** ③ colW ≤0 或 count ≤0 判 invalid 返空几何。 */
    @Test
    fun `non positive width or count falls back to empty geometry and invalid`() {
        val zero = column(colW = 0)
        val negative = column(colW = -7)
        val noCount = column(count = 0)

        for (c in listOf(zero, negative, noCount)) {
            assertTrue(c.flags.contains(Column.Flag.INVALID))
            assertEquals(0, c.colW)
            assertEquals(0, c.count)
            assertEquals(0, c.step)
        }

        val probe = column(colW = 0).colIndex(10, pageW)
        assertEquals(ColumnIndexResult.Flag.INVALID, probe.flag)
        assertEquals(0, probe.col)
    }

    /** ④ gapCol 负值钳 0 标 clamped；规格有效、步长只剩列宽。 */
    @Test
    fun `negative gap clamps to zero and flags clamped`() {
        val clamped = column(gapCol = -6)
        assertTrue(clamped.flags.contains(Column.Flag.CLAMPED))
        assertEquals(0, clamped.gapCol)
        assertEquals(100, clamped.step)
    }

    /** ⑤ colIndex 落缝中判 inGap，返最近列与到最近列沿的距离；等距归左列。 */
    @Test
    fun `index in gap returns nearest column`() {
        val c = column()

        val nearLeft = c.colIndex(105, pageW)
        assertEquals(ColumnIndexResult.Flag.IN_GAP, nearLeft.flag)
        assertEquals(0, nearLeft.col)
        assertEquals(5, nearLeft.offsetPx)

        val nearRight = c.colIndex(115, pageW)
        assertEquals(ColumnIndexResult.Flag.IN_GAP, nearRight.flag)
        assertEquals(1, nearRight.col)
        assertEquals(5, nearRight.offsetPx)

        val onEdge = c.colIndex(100, pageW)
        assertEquals(ColumnIndexResult.Flag.IN_GAP, onEdge.flag)
        assertEquals(0, onEdge.col)
        assertEquals(0, onEdge.offsetPx)
    }

    /** ⑥ x 越 pageW 钳末列、x < 0 钳首列，均标 clamped；列内落点标 valid。 */
    @Test
    fun `out of range x clamps to first or last column`() {
        val c = column()

        val before = c.colIndex(-1, pageW)
        assertEquals(ColumnIndexResult.Flag.CLAMPED, before.flag)
        assertEquals(0, before.col)

        val after = c.colIndex(pageW, pageW)
        assertEquals(ColumnIndexResult.Flag.CLAMPED, after.flag)
        assertEquals(3, after.col)

        val inside = c.colIndex(50, pageW)
        assertEquals(ColumnIndexResult.Flag.VALID, inside.flag)
        assertEquals(0, inside.col)
        assertEquals(50, inside.offsetPx)
    }

    /** ⑦ delta = 0 标 still，列号原地不动。 */
    @Test
    fun `zero delta stays still`() {
        val c = column()
        val result = Sweep.sweep(c, deltaPx = 0, cur = 1)
        assertEquals(SweepResult.Flag.STILL, result.flag)
        assertEquals(1, result.col)
        assertEquals(0, result.moved)
        assertEquals(0, result.deltaPx)
    }

    /** ⑧ 越首列钳 0 标 overStart；越末列钳末列标 overEnd。 */
    @Test
    fun `overshoot clamps to start or end column`() {
        val c = column()

        val overStart = Sweep.sweep(c, deltaPx = -200, cur = 0)
        assertEquals(SweepResult.Flag.OVER_START, overStart.flag)
        assertEquals(0, overStart.col)
        assertEquals(0, overStart.moved)

        val overEnd = Sweep.sweep(c, deltaPx = 300, cur = 3)
        assertEquals(SweepResult.Flag.OVER_END, overEnd.flag)
        assertEquals(3, overEnd.col)
        assertEquals(0, overEnd.moved)
    }

    /** ⑨ 平移量不足一列按一列算标 snapped，落点必为列边界；整列位移不抬档。 */
    @Test
    fun `partial column snaps up to one whole column`() {
        val c = column()

        val partial = Sweep.sweep(c, deltaPx = 50, cur = 1)
        assertEquals(SweepResult.Flag.SNAPPED, partial.flag)
        assertEquals(2, partial.col)
        assertEquals(1, partial.moved)
        assertEquals(120, partial.deltaPx)
        assertEquals(0, partial.deltaPx % c.step)

        val whole = Sweep.sweep(c, deltaPx = 120, cur = 1)
        assertEquals(SweepResult.Flag.NORMAL, whole.flag)
        assertEquals(2, whole.col)
        assertEquals(120, whole.deltaPx)
    }

    /** ⑩ 低速原地吸附 settleHere；高速按方向 forward / backward；阈值 ≤0 判 invalid；落点必在边界。 */
    @Test
    fun `settle snaps here or advances one column by velocity`() {
        val c = column()

        val here = Settle.settle(c, cur = 1, velocity = 0, threshold = 10)
        assertEquals(SettleResult.Flag.SETTLE_HERE, here.flag)
        assertEquals(1, here.col)
        assertTrue(Settle.onBoundary(c, here.col))

        val slow = Settle.settle(c, cur = 1, velocity = 9, threshold = 10)
        assertEquals(SettleResult.Flag.SETTLE_HERE, slow.flag)

        val forward = Settle.settle(c, cur = 1, velocity = 10, threshold = 10)
        assertEquals(SettleResult.Flag.FORWARD, forward.flag)
        assertEquals(2, forward.col)
        assertTrue(Settle.onBoundary(c, forward.col))

        val backward = Settle.settle(c, cur = 2, velocity = -20, threshold = 10)
        assertEquals(SettleResult.Flag.BACKWARD, backward.flag)
        assertEquals(1, backward.col)
        assertTrue(Settle.onBoundary(c, backward.col))

        val zeroThreshold = Settle.settle(c, cur = 1, velocity = 30, threshold = 0)
        assertEquals(SettleResult.Flag.INVALID, zeroThreshold.flag)

        val negativeThreshold = Settle.settle(c, cur = 1, velocity = -30, threshold = -3)
        assertEquals(SettleResult.Flag.INVALID, negativeThreshold.flag)
    }

    /** ⑪ 统计快照与录入输入逐项一致：各标记次数、平均平移列数、被吸附次数、最大列号。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val c = column()
        val stats = SweepStats()

        stats.recordPage()
        stats.recordPage()
        stats.recordIndex(c.colIndex(50, pageW))       // valid, col0
        stats.recordIndex(c.colIndex(-1, pageW))       // clamped, col0
        stats.recordIndex(c.colIndex(105, pageW))     // inGap, col0

        stats.recordSweep(Sweep.sweep(c, 0, 1))        // still, moved0
        stats.recordSweep(Sweep.sweep(c, 50, 1))       // snapped, moved1
        stats.recordSweep(Sweep.sweep(c, -200, 0))     // overStart, moved0
        stats.recordSweep(Sweep.sweep(c, 300, 3))      // overEnd, moved0

        stats.recordSettle(Settle.settle(c, 1, 0, 10))   // settleHere
        stats.recordSettle(Settle.settle(c, 1, 10, 10))  // forward
        stats.recordSettle(Settle.settle(c, 2, -20, 10))  // backward
        stats.recordSettle(Settle.settle(c, 0, 30, 0))   // invalid

        val snap = stats.snapshot()
        assertEquals(2, snap.pageCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.inGapCount)
        assertEquals(1, snap.stillCount)
        assertEquals(1, snap.overStartCount)
        assertEquals(1, snap.overEndCount)
        assertEquals(1, snap.snappedCount)
        assertEquals(1, snap.settleHereCount)
        assertEquals(1, snap.forwardCount)
        assertEquals(1, snap.backwardCount)
        assertEquals(0.25, snap.avgMovedCols, 1e-9)
        assertEquals(4, snap.settleCount)
        assertEquals(3, snap.maxCol)
    }
}
