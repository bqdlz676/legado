package io.legado.app.core.a2.pattern2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pattern2 三包件（Motif / Tile / PatternStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四型按阶数递归格点；阶数 ≤0 判 invalid 取 1；
 * 首尾不闭合标 open；接缝越界钳标 clamped；铺贴非整数标 partial 记余量；
 * 统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Pattern2Test {

    /** 正常：回纹成闭环，非非法阶数，格点非空。 */
    @Test
    fun meanderNormalClosed() {
        val grid = Motif.generate(MotifType.MEANDER, 2)
        assertFalse(grid.invalid)
        assertFalse(grid.open)
        assertTrue(grid.points.isNotEmpty())
        assertEquals(2, grid.order)
    }

    /** 正常：云纹弧卷成闭环。 */
    @Test
    fun cloudNormalClosed() {
        val grid = Motif.generate(MotifType.CLOUD, 2)
        assertFalse(grid.invalid)
        assertFalse(grid.open)
        assertTrue(grid.points.isNotEmpty())
    }

    /** 正常：雷纹折角折线两端不相接，标 open。 */
    @Test
    fun thunderIsOpen() {
        val grid = Motif.generate(MotifType.THUNDER, 2)
        assertTrue(grid.open)
        assertTrue(grid.points.isNotEmpty())
    }

    /** 正常：水波纹各行独立起收，标 open。 */
    @Test
    fun waterIsOpen() {
        val grid = Motif.generate(MotifType.WATER, 2)
        assertTrue(grid.open)
        assertTrue(grid.points.isNotEmpty())
    }

    /** 非法输入：阶数 0 判 invalid，回落阶数 1，不抛异常。 */
    @Test
    fun zeroOrderInvalidFallsBackToOne() {
        val grid = Motif.generate(MotifType.MEANDER, 0)
        assertTrue(grid.invalid)
        assertEquals(1, grid.order)
        assertTrue(grid.points.isNotEmpty())
    }

    /** 非法输入：负阶数同样判 invalid。 */
    @Test
    fun negativeOrderInvalid() {
        val grid = Motif.generate(MotifType.CLOUD, -3)
        assertTrue(grid.invalid)
        assertEquals(1, grid.order)
    }

    /** 正常：阶数加深，递归出的格点数随之增长。 */
    @Test
    fun deeperOrderYieldsMorePoints() {
        val shallow = Motif.generate(MotifType.MEANDER, 1)
        val deep = Motif.generate(MotifType.MEANDER, 3)
        assertTrue(deep.points.size > shallow.points.size)
    }

    /** 正常：整行整列铺贴，接缝合法，不截断、不留零头。 */
    @Test
    fun wholeTilePlacement() {
        val p = Tile.place(rowCount = 3.0, colCount = 2.0, seam = 0.2)
        assertFalse(p.clamped)
        assertFalse(p.partial)
        assertEquals(3, p.rows)
        assertEquals(2, p.cols)
        assertEquals(6, p.placed)
        assertEquals(0.0, p.remainder, 1e-9)
    }

    /** 边界：铺贴数含零头标 partial，余量为行零头加列零头。 */
    @Test
    fun fractionalTilePartialWithRemainder() {
        val p = Tile.place(rowCount = 2.5, colCount = 2.0, seam = 0.3)
        assertTrue(p.partial)
        assertEquals(2, p.rows)
        assertEquals(2, p.cols)
        assertEquals(4, p.placed)
        assertEquals(0.5, p.remainder, 1e-9)
    }

    /** 边界·非法：接缝宽度 >1 被钳到 1.0 并标 clamped。 */
    @Test
    fun seamAboveMaxClamped() {
        val p = Tile.place(2.0, 2.0, seam = 1.5)
        assertTrue(p.clamped)
        assertEquals(1.0, p.seam, 1e-9)
    }

    /** 边界·非法：负接缝宽度被钳到 0.0 并标 clamped。 */
    @Test
    fun negativeSeamClamped() {
        val p = Tile.place(2.0, 2.0, seam = -0.2)
        assertTrue(p.clamped)
        assertEquals(0.0, p.seam, 1e-9)
    }

    /** 边界：零铺贴数落位 0，不产出负格位。 */
    @Test
    fun zeroCountPlacesNothing() {
        val p = Tile.place(0.0, 0.0, seam = 0.1)
        assertEquals(0, p.placed)
        assertFalse(p.partial)
    }

    /** 对账：open / invalid / clamped / partial 支路标记逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = PatternStatsRecorder()
        recorder.recordMotif(Motif.generate(MotifType.THUNDER, 2)) // open
        recorder.recordMotif(Motif.generate(MotifType.MEANDER, 0)) // invalid
        recorder.recordTile(Tile.place(2.5, 2.0, 1.5)) // clamped + partial
        val stats = recorder.snapshot()
        assertEquals(2L, stats.motifCount)
        assertEquals(1L, stats.open)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.partial)
    }

    /** 对账：两次母题的平均阶数与总格点数和实报一致。 */
    @Test
    fun recorderAverageOrderAndPoints() {
        val recorder = PatternStatsRecorder()
        val first = Motif.generate(MotifType.CLOUD, 2)
        val second = Motif.generate(MotifType.WATER, 1)
        recorder.recordMotif(first)
        recorder.recordMotif(second)
        val stats = recorder.snapshot()
        assertEquals(1.5, stats.averageOrder, 1e-9)
        assertEquals(first.points.size + second.points.size, stats.totalGridPoints)
    }

    /** 边界：空快照各项归零，平均阶数 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, PatternStats.Empty.motifCount)
        assertEquals(0L, PatternStats.Empty.open)
        assertEquals(0L, PatternStats.Empty.clamped)
        assertEquals(0L, PatternStats.Empty.partial)
        assertEquals(0L, PatternStats.Empty.invalid)
        assertEquals(0.0, PatternStats.Empty.averageOrder, 1e-9)
        assertEquals(0, PatternStats.Empty.totalGridPoints)
    }
}
