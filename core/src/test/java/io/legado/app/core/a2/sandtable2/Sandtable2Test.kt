package io.legado.app.core.a2.sandtable2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sandtable2 三件（Grid / Relief / SandStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：格距 ≤0 兜底 10、比例分母 ≤0 兜底 1；坐标越界钳到边缘标
 * clamped；层厚 ≤0 兜底 1；同格多份样本叠压标 stacked 记 overlap；均值与覆盖率
 * 零记录返 0 不除零。每条用例标注「改坏哪条规则会让它红」。
 */
class Sandtable2Test {

    /** 正常：格距与比例分母均为正，原样采用，invalid 为 false。 */
    @Test
    fun validSpecKeepsInputs() {
        val spec = GridMapper.spec(cell = 12.0, scaleDenominator = 50000)
        assertFalse(spec.invalid)
        assertFalse(spec.cellInvalid)
        assertFalse(spec.scaleInvalid)
        assertEquals(12.0, spec.cell, 1e-9)
        assertEquals(50000, spec.scaleDenominator)
    }

    /** 非法输入：格距 0 判 cellInvalid，兜底取默认 10。 */
    @Test
    fun nonPositiveCellFallsBackToDefault() {
        val spec = GridMapper.spec(cell = 0.0, scaleDenominator = 1000)
        assertTrue(spec.invalid)
        assertTrue(spec.cellInvalid)
        assertFalse(spec.scaleInvalid)
        assertEquals(GridMapper.DEFAULT_CELL, spec.cell, 1e-9)
    }

    /** 非法输入：比例分母为负判 scaleInvalid，兜底取默认 1。 */
    @Test
    fun nonPositiveScaleFallsBackToOne() {
        val spec = GridMapper.spec(cell = 8.0, scaleDenominator = -3)
        assertTrue(spec.invalid)
        assertTrue(spec.scaleInvalid)
        assertEquals(GridMapper.DEFAULT_SCALE, spec.scaleDenominator)
    }

    /** 非法输入：格距与比例分母同时非法，两个分档标记都置位。 */
    @Test
    fun bothInvalidFlaggedSeparately() {
        val spec = GridMapper.spec(cell = -1.0, scaleDenominator = 0)
        assertTrue(spec.invalid)
        assertTrue(spec.cellInvalid)
        assertTrue(spec.scaleInvalid)
    }

    /** 正常：坐标落在沙盘界内，clamped 为 false，行列原样返回。 */
    @Test
    fun insideBoundsNotClamped() {
        val cell = GridMapper.toCell(x = 2, y = 3, cols = 5, rows = 6)
        assertFalse(cell.clamped)
        assertEquals(2, cell.col)
        assertEquals(3, cell.row)
    }

    /** 越界：列超界钳到末列，行超界钳到末行，标 clamped。 */
    @Test
    fun beyondBoundsClampedToEdge() {
        val cell = GridMapper.toCell(x = 9, y = 9, cols = 5, rows = 6)
        assertTrue(cell.clamped)
        assertEquals(4, cell.col)
        assertEquals(5, cell.row)
    }

    /** 越界：负坐标钳到首列首行，标 clamped。 */
    @Test
    fun negativeCoordinatesClampedToOrigin() {
        val cell = GridMapper.toCell(x = -4, y = -2, cols = 5, rows = 6)
        assertTrue(cell.clamped)
        assertEquals(0, cell.col)
        assertEquals(0, cell.row)
    }

    /** 边界：沙盘行列 ≤0 视为空盘，落点归 (0,0) 并标 clamped，不产生负坐标。 */
    @Test
    fun emptyBoundsStillReturnOrigin() {
        val cell = GridMapper.toCell(x = 2, y = 2, cols = 0, rows = 0)
        assertTrue(cell.clamped)
        assertEquals(0, cell.col)
        assertEquals(0, cell.row)
    }

    /** 正常：单份样本高度 3、层厚 1，阶梯沙层数为 3，不叠压。 */
    @Test
    fun singleSampleLayersByThickness() {
        val result = ReliefBuilder.stack(listOf(ReliefSample(1, 2, 3.0)), thickness = 1.0)
        assertFalse(result.invalid)
        assertEquals(1, result.cells.size)
        val cell = result.cells.first()
        assertEquals(3, cell.layerCount)
        assertEquals(3.0, cell.height, 1e-9)
        assertFalse(cell.stacked)
        assertEquals(1, cell.overlap)
    }

    /** 叠压：同格两份样本，高度累加，标 stacked 记 overlap 为 2。 */
    @Test
    fun sameCellSamplesStackedAndSummed() {
        val samples = listOf(ReliefSample(0, 0, 2.0), ReliefSample(0, 0, 1.5))
        val result = ReliefBuilder.stack(samples, thickness = 1.0)
        assertEquals(1, result.cells.size)
        val cell = result.cells.first()
        assertTrue(cell.stacked)
        assertEquals(2, cell.overlap)
        assertEquals(3.5, cell.height, 1e-9)
    }

    /** 非法输入：层厚 ≤0 判 invalid，兜底取 1，样本不剔除。 */
    @Test
    fun nonPositiveThicknessFallsBackToDefault() {
        val result = ReliefBuilder.stack(listOf(ReliefSample(0, 0, 2.0)), thickness = 0.0)
        assertTrue(result.invalid)
        assertEquals(ReliefBuilder.DEFAULT_LAYER_THICKNESS, result.layerThickness, 1e-9)
        assertEquals(1, result.cells.size)
    }

    /** 边界：空样本表返空单元表，不造空壳格。 */
    @Test
    fun emptySamplesReturnNoCells() {
        val result = ReliefBuilder.stack(emptyList(), thickness = 1.0)
        assertFalse(result.invalid)
        assertTrue(result.cells.isEmpty())
    }

    /** 边界：高度为 0 的格层数记 0，不计成一层。 */
    @Test
    fun zeroHeightHasZeroLayers() {
        val result = ReliefBuilder.stack(listOf(ReliefSample(1, 1, 0.0)), thickness = 2.0)
        assertEquals(1, result.cells.size)
        assertEquals(0, result.cells.first().layerCount)
    }

    /** 正常：统计累加格数、叠压、越界、非法计数，并按高度摊均值。 */
    @Test
    fun recorderAggregatesCountsAndAverage() {
        val recorder = SandStatsRecorder(capacity = 4)
        recorder.record(ReliefCell(0, 0, 2.0, 2, stacked = true, overlap = 2), clamped = true, invalid = false)
        recorder.record(ReliefCell(1, 0, 4.0, 4, stacked = false, overlap = 1), clamped = false, invalid = true)
        val stats = recorder.snapshot()
        assertEquals(2, stats.cellCount)
        assertEquals(1, stats.stackedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(3.0, stats.avgHeight, 1e-9)
        assertEquals(0.5, stats.coverage, 1e-9)
    }

    /** 边界：无记录快照归零，均值与覆盖率为 0，不除零。 */
    @Test
    fun emptyRecorderIsZeroBaseline() {
        val stats = SandStatsRecorder(capacity = 8).snapshot()
        assertEquals(0, stats.cellCount)
        assertEquals(0.0, stats.avgHeight, 1e-9)
        assertEquals(0.0, stats.coverage, 1e-9)
    }

    /** 边界：沙盘容量 ≤0 时覆盖率记 0，不拿负数做分母。 */
    @Test
    fun zeroCapacityCoverageStaysZero() {
        val recorder = SandStatsRecorder(capacity = 0)
        recorder.record(ReliefCell(0, 0, 1.0, 1, stacked = false, overlap = 1), clamped = false, invalid = false)
        assertEquals(0.0, recorder.snapshot().coverage, 1e-9)
    }
}
