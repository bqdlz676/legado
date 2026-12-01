package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 地形高程晕渲单测：平地均匀、南北坡向、西北光源东西朝向、山脊增强、山谷压暗、等高线
 * 间距、极值点保留、抽稀保极值、系数范围、空阵 / 等高距 0 / 行列不齐 / 方位角 / 坡度上限
 * 拒绝、确定性，逐条收口到 sealed 分型。
 */
class TerrainHillshadeTest {

    private fun constantGrid(value: Double, cols: Int = 4, rows: Int = 4): List<List<Double>> =
        List(rows) { List(cols) { value } }

    private fun shaded(result: HillshadeResult): HillshadeResult.Shaded {
        assertTrue("应 Shaded，实得 $result", result is HillshadeResult.Shaded)
        return result as HillshadeResult.Shaded
    }

    private fun insufficient(result: HillshadeResult): HillshadeResult.InsufficientData {
        assertTrue("应 InsufficientData，实得 $result", result is HillshadeResult.InsufficientData)
        return result as HillshadeResult.InsufficientData
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    private fun cellOf(result: HillshadeResult.Shaded, row: Int, col: Int): ShadeCell =
        result.cells[row][col]

    @Test
    fun `flat plane yields uniform mid coefficients and zero slope`() {
        val result = shaded(TerrainHillshade.shade(constantGrid(5.0)))
        val first = result.cells.first().first().coefficient
        assertTrue("平地系数应落在 [0,1]，实得 $first", first in 0.0..1.0)
        result.cells.flatten().forEach { cell ->
            assertNear(first, cell.coefficient, 1e-12)
            assertNear(0.0, cell.slopeRad, 1e-12)
        }
    }

    @Test
    fun `south facing slope darker than north facing slope`() {
        // 北向坡高程向南递增（gy>0，法线朝北）；南向坡反之。西北上光下面朝北更受光。
        val north = shaded(TerrainHillshade.shade(List(3) { row -> List(3) { row * 2.0 } }))
        val south = shaded(TerrainHillshade.shade(List(3) { row -> List(3) { -row * 2.0 } }))
        val northCoeff = cellOf(north, 1, 1).coefficient
        val southCoeff = cellOf(south, 1, 1).coefficient
        assertTrue("北向坡应亮于南向坡，实得 北=$northCoeff 南=$southCoeff", northCoeff > southCoeff)
    }

    @Test
    fun `north facing slope brighter than flat baseline`() {
        val slope = shaded(TerrainHillshade.shade(List(3) { row -> List(3) { row * 2.0 } }))
        val flat = shaded(TerrainHillshade.shade(constantGrid(5.0, cols = 3, rows = 3)))
        assertTrue(
            "朝光坡应亮于平地，实得 坡=${cellOf(slope, 1, 1).coefficient} 平=${cellOf(flat, 1, 1).coefficient}",
            cellOf(slope, 1, 1).coefficient > cellOf(flat, 1, 1).coefficient,
        )
    }

    @Test
    fun `west facing slope catches northwest light brighter than east facing`() {
        // 西向坡高程向东递增（gx>0，法线朝西）；东向坡反之。西北光下朝西更受光。
        val west = shaded(TerrainHillshade.shade(List(3) { _ -> List(3) { col -> col * 2.0 } }))
        val east = shaded(TerrainHillshade.shade(List(3) { _ -> List(3) { col -> -col * 2.0 } }))
        assertTrue(
            "西向坡应亮于东向坡，实得 西=${cellOf(west, 1, 1).coefficient} 东=${cellOf(east, 1, 1).coefficient}",
            cellOf(west, 1, 1).coefficient > cellOf(east, 1, 1).coefficient,
        )
    }

    @Test
    fun `ridge local maximum is brightened above its neighbors`() {
        // 5×5 单峰：中心 20 四周 0；中心为局部脊，提亮后系数应高于四邻均值。
        val grid = List(5) { row -> List(5) { col -> if (row == 2 && col == 2) 20.0 else 0.0 } }
        val result = shaded(TerrainHillshade.shade(grid))
        val center = cellOf(result, 2, 2).coefficient
        val neighbors = listOf(cellOf(result, 1, 2), cellOf(result, 3, 2), cellOf(result, 2, 1), cellOf(result, 2, 3))
            .map { it.coefficient }
        assertTrue("山脊中心应亮于邻格均值，实得 中心=$center 邻均值=${neighbors.average()}", center > neighbors.average())
    }

    @Test
    fun `valley local minimum is darkened below its neighbors`() {
        // 5×5 洼地：中心 0 四周 20；中心为局部谷，压暗后系数应低于四邻均值。
        val grid = List(5) { row -> List(5) { col -> if (row == 2 && col == 2) 0.0 else 20.0 } }
        val result = shaded(TerrainHillshade.shade(grid))
        val center = cellOf(result, 2, 2).coefficient
        val neighbors = listOf(cellOf(result, 1, 2), cellOf(result, 3, 2), cellOf(result, 2, 1), cellOf(result, 2, 3))
            .map { it.coefficient }
        assertTrue("山谷中心应暗于邻格均值，实得 中心=$center 邻均值=${neighbors.average()}", center < neighbors.average())
    }

    @Test
    fun `contour levels are spaced by the configured interval`() {
        // 纵向线性坡 h = row × 10，等高距 10；相邻跨线标高差应恒等于等高距。
        val interval = 10.0
        val grid = List(6) { row -> List(3) { row * interval } }
        val result = shaded(TerrainHillshade.shade(grid, HillshadeConfig(contourInterval = interval)))
        val levels = result.contours.map { it.level }.distinct().sorted()
        assertTrue("应检出多条等高线，实得 $levels", levels.size >= 2)
        for (i in 1 until levels.size) assertNear(interval, levels[i] - levels[i - 1], 1e-9)
    }

    @Test
    fun `extremum cell appears among contour samples before thinning`() {
        // 单峰中心为局部脊；其与邻格的高差边应被记为等高线采样位。
        val grid = List(5) { row -> List(5) { col -> if (row == 2 && col == 2) 20.0 else 0.0 } }
        val result = shaded(TerrainHillshade.shade(grid))
        val hasCenter = result.contours.any { it.row == 2 && it.col == 2 }
        assertTrue("极值格 (2,2) 应出现在等高线采样位，实得 ${result.contours}", hasCenter)
    }

    @Test
    fun `thinning keeps extremum cells that stride would drop`() {
        val grid = List(5) { row -> List(5) { col -> if (row == 2 && col == 2) 20.0 else 0.0 } }
        val result = TerrainHillshade.shade(grid, HillshadeConfig(maxContourSamples = 2))
        assertTrue("抽稀分支，实得 $result", result is HillshadeResult.Smoothed)
        val smoothed = result as HillshadeResult.Smoothed
        assertTrue("应有采样位被抽掉，dropped=${smoothed.dropped}", smoothed.dropped > 0)
        val hasCenter = smoothed.contours.any { it.row == 2 && it.col == 2 }
        assertTrue("抽稀后极值格 (2,2) 必须保留，实得 ${smoothed.contours}", hasCenter)
    }

    @Test
    fun `all shading coefficients stay within closed 0 to 1 range`() {
        // 含峰、谷与双向坡的混合网格；任何格系数都不得越出 [0,1]。
        val grid = List(6) { row -> List(6) { col ->
            (row - 3) * 4.0 + (col - 3) * 2.0 + if (row == 3 && col == 3) 30.0 else 0.0
        } }
        val result = shaded(TerrainHillshade.shade(grid))
        result.cells.flatten().forEach { cell ->
            assertTrue("系数应 ∈ [0,1]，实得 ${cell.coefficient} @(${cell.row},${cell.col})", cell.coefficient in 0.0..1.0)
        }
    }

    @Test
    fun `empty elevation grid is rejected as insufficient data`() {
        val rejected = insufficient(TerrainHillshade.shade(emptyList()))
        assertEquals(HillshadeInsufficientReason.NO_ELEVATION, rejected.reason)
    }

    @Test
    fun `zero contour interval is rejected`() {
        val rejected = insufficient(TerrainHillshade.shade(constantGrid(5.0), HillshadeConfig(contourInterval = 0.0)))
        assertEquals(HillshadeInsufficientReason.CONTOUR_INTERVAL_INVALID, rejected.reason)
    }

    @Test
    fun `mismatched row lengths are rejected`() {
        val grid = listOf(listOf(0.0, 1.0, 2.0), listOf(0.0, 1.0))
        val rejected = insufficient(TerrainHillshade.shade(grid))
        assertEquals(HillshadeInsufficientReason.ROW_MISMATCH, rejected.reason)
    }

    @Test
    fun `light azimuth out of range is rejected`() {
        val tooBig = TerrainHillshade.shade(constantGrid(5.0), HillshadeConfig(lightAzimuthDeg = 360.0))
        val tooSmall = TerrainHillshade.shade(constantGrid(5.0), HillshadeConfig(lightAzimuthDeg = -5.0))
        assertEquals(HillshadeInsufficientReason.AZIMUTH_OUT_OF_RANGE, insufficient(tooBig).reason)
        assertEquals(HillshadeInsufficientReason.AZIMUTH_OUT_OF_RANGE, insufficient(tooSmall).reason)
    }

    @Test
    fun `slope cap out of range is rejected`() {
        val zeroCap = TerrainHillshade.shade(constantGrid(5.0), HillshadeConfig(slopeCapRad = 0.0))
        val overCap = TerrainHillshade.shade(constantGrid(5.0), HillshadeConfig(slopeCapRad = Math.PI))
        assertEquals(HillshadeInsufficientReason.SLOPE_CAP_OUT_OF_RANGE, insufficient(zeroCap).reason)
        assertEquals(HillshadeInsufficientReason.SLOPE_CAP_OUT_OF_RANGE, insufficient(overCap).reason)
    }

    @Test
    fun `repeated calls are bitwise deterministic`() {
        val grid = List(5) { row -> List(5) { col ->
            (row * 3.0) - (col * 1.5) + if (row == 2 && col == 2) 12.0 else 0.0
        } }
        val first = shaded(TerrainHillshade.shade(grid))
        val second = shaded(TerrainHillshade.shade(grid))
        first.cells.flatten().zip(second.cells.flatten()).forEach { (a, b) ->
            assertNear(a.coefficient, b.coefficient, 1e-15)
            assertNear(a.slopeRad, b.slopeRad, 1e-15)
            assertNear(a.aspectRad, b.aspectRad, 1e-15)
        }
        assertEquals(first.contours.size, second.contours.size)
        first.contours.zip(second.contours).forEach { (a, b) ->
            assertEquals(a.row, b.row)
            assertEquals(a.col, b.col)
            assertNear(a.level, b.level, 1e-15)
        }
    }
}
