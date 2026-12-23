package io.legado.app.core.map3ddeepen

import io.legado.app.core.map3ddeepen.heightfield.HeightFieldGrid
import io.legado.app.core.map3ddeepen.heightfield.HeightFieldReport
import io.legado.app.core.map3ddeepen.heightfield.HeightFieldSampler
import io.legado.app.core.map3ddeepen.heightfield.HeightFieldTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3ddeepen/heightfield 纯计算单测（纯 JVM，只用 org.junit）。
 * 覆盖：双线性端点 / 中心插值、越界钳边、NaN / 无穷坐标给 0 留痕、行宽不齐取小者、
 * 非有限网格点置换留痕、退化网格回落、采样计数画像分类归集与空基线。
 */
class HeightFieldTest {

    private fun grid(raw: List<List<Double>>): HeightFieldGrid = HeightFieldGrid.create(raw)

    private fun sample(grid: HeightFieldGrid, u: Double, v: Double) =
        HeightFieldSampler.sample(grid, u, v)

    private fun twoByTwo(): HeightFieldGrid =
        grid(listOf(listOf(0.0, 10.0), listOf(10.0, 20.0)))

    @Test
    fun `bilinear endpoints match knots`() {
        val f = twoByTwo()
        assertEquals(0.0, sample(f, 0.0, 0.0).value, 1e-9)
        assertEquals(10.0, sample(f, 1.0, 0.0).value, 1e-9)
        assertEquals(10.0, sample(f, 0.0, 1.0).value, 1e-9)
        assertEquals(20.0, sample(f, 1.0, 1.0).value, 1e-9)
    }

    @Test
    fun `bilinear center interpolates`() {
        assertEquals(10.0, sample(twoByTwo(), 0.5, 0.5).value, 1e-9)
    }

    @Test
    fun `out of bounds clamps to edge`() {
        val f = twoByTwo()
        assertEquals(sample(f, 0.0, 0.5).value, sample(f, -0.2, 0.5).value, 1e-9)
        assertEquals(sample(f, 1.0, 0.5).value, sample(f, 1.5, 0.5).value, 1e-9)
        assertEquals(sample(f, 0.5, 0.0).value, sample(f, 0.5, -0.4).value, 1e-9)
        val leftTrace = sample(f, -0.2, 0.5).traces.filterIsInstance<HeightFieldTrace.ClampedToEdge>()
        assertEquals("LEFT", leftTrace.first().edge)
    }

    @Test
    fun `NaN coordinate gives zero and leaves trace`() {
        val result = sample(twoByTwo(), Double.NaN, 0.5)
        assertEquals(0.0, result.value, 1e-9)
        val trace = result.traces.filterIsInstance<HeightFieldTrace.CoordNonFinite>()
        assertEquals(1, trace.size)
        assertEquals("u", trace.first().axis)

        val vResult = sample(twoByTwo(), 0.5, Double.NaN)
        assertEquals(0.0, vResult.value, 1e-9)
        val vTrace = vResult.traces.filterIsInstance<HeightFieldTrace.CoordNonFinite>()
        assertEquals("v", vTrace.first().axis)
    }

    @Test
    fun `infinite coordinate also falls back to zero`() {
        val result = sample(twoByTwo(), Double.POSITIVE_INFINITY, 0.5)
        assertEquals(0.0, result.value, 1e-9)
        assertTrue(result.traces.first() is HeightFieldTrace.CoordNonFinite)
    }

    @Test
    fun `ragged rows take the smaller width`() {
        val f = grid(listOf(listOf(0.0, 10.0, 30.0), listOf(10.0, 20.0)))
        assertEquals(2, f.cols)
        assertEquals(2, f.rows)
        // 多出的第三列被裁剪，取不到 30.0
        assertEquals(10.0, sample(f, 1.0, 0.0).value, 1e-9)
        val trim = f.buildTraces.filterIsInstance<HeightFieldTrace.RaggedRowTrimmed>()
        assertEquals(1, trim.size)
        assertEquals(0, trim.first().row)
        assertEquals(2, trim.first().kept)
        assertEquals(1, trim.first().dropped)
    }

    @Test
    fun `non finite knot replaced with zero and traced`() {
        val f = grid(listOf(listOf(Double.NaN, 10.0), listOf(10.0, 20.0)))
        assertEquals(0.0, sample(f, 0.0, 0.0).value, 1e-9)
        assertEquals(10.0, sample(f, 1.0, 0.0).value, 1e-9)
        val replaced = f.buildTraces.filterIsInstance<HeightFieldTrace.KnotReplaced>()
        assertEquals(1, replaced.size)
        assertEquals(0, replaced.first().row)
        assertEquals(0, replaced.first().col)
    }

    @Test
    fun `empty grid degenerates to zero with trace`() {
        val f = grid(emptyList())
        assertTrue(f.isDegenerate)
        val result = sample(f, 0.5, 0.5)
        assertEquals(0.0, result.value, 1e-9)
        assertTrue(result.traces.first() is HeightFieldTrace.DegenerateGrid)
    }

    @Test
    fun `single row grid is degenerate`() {
        val f = grid(listOf(listOf(1.0, 2.0)))
        assertTrue(f.isDegenerate)
        assertEquals(0.0, sample(f, 0.5, 0.5).value, 1e-9)
    }

    @Test
    fun `report classifies sample traces`() {
        val f = twoByTwo()
        val normal = sample(f, 0.5, 0.5)
        val clamped = sample(f, -0.2, 0.5)
        val nonFinite = sample(f, Double.NaN, 0.5)

        val report = HeightFieldReport.empty(100L)
            .record(normal)
            .record(clamped)
            .record(nonFinite)

        assertEquals(3, report.sampled)
        assertEquals(1, report.fellBack)
        assertEquals(1, report.clampedEdges)
        assertEquals(1, report.nonFiniteCoords)
        assertEquals(100L, report.recordedAtMs)
    }

    @Test
    fun `empty report baseline stays zeroed`() {
        val report = HeightFieldReport.empty(7L)
        assertEquals(0, report.sampled)
        assertEquals(0, report.fellBack)
        assertEquals(0, report.clampedEdges)
        assertEquals(0, report.nonFiniteCoords)
        assertEquals(7L, report.recordedAtMs)
    }

    @Test
    fun `summarize batch aligns totals`() {
        val f = twoByTwo()
        val samples = listOf(sample(f, 0.5, 0.5), sample(f, 1.5, 0.5), sample(f, 0.5, Double.NaN))
        val report = HeightFieldReport.empty(0L).summarize(samples, 42L)
        assertEquals(3, report.sampled)
        assertEquals(1, report.fellBack)
        assertEquals(1, report.clampedEdges)
        assertEquals(42L, report.recordedAtMs)
    }
}
