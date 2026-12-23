package io.legado.app.core.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 地形高度采样单测：格心取值、格间双线性、四角、边缘钳位、LOD2/4/8 块平均、
 * LOD 过小拒绝、分块极差与边缘不满块、网格非法三型、坐标 NaN/Inf、LOD 参数非法、
 * 块大小非法、高度 NaN 下标、单列退化、确定性，逐条收口到 sealed 分型。
 * 断言一律用 delta 容差；每条断言都能在实现改错时失败，禁恒真断言式空过。
 */
class TerrainHeightSamplerTest {

    /** 2×2 基准网格：西北 0、东北 1、西南 2、东南 3（行优先）。 */
    private val base2x2 = floatArrayOf(0f, 1f, 2f, 3f)

    private fun gridOf(width: Int, height: Int, vararg values: Float): TerrainGrid =
        TerrainGrid(width, height, values)

    private fun sampleOk(result: SampleResult): SampleResult.Ok {
        assertTrue("应 SampleResult.Ok，实得 $result", result is SampleResult.Ok)
        return result as SampleResult.Ok
    }

    private fun lodOk(result: LodResult): LodResult.Ok {
        assertTrue("应 LodResult.Ok，实得 $result", result is LodResult.Ok)
        return result as LodResult.Ok
    }

    private fun tileOk(result: TilingResult): TilingResult.Ok {
        assertTrue("应 TilingResult.Ok，实得 $result", result is TilingResult.Ok)
        return result as TilingResult.Ok
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-6) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `grid point at corner returns exact cell height without clamp`() {
        val grid = gridOf(2, 2, *base2x2)
        val sample = sampleOk(TerrainHeightSampler.sample(grid, u = 0.0, v = 0.0))

        assertNear(0.0, sample.height)
        assertEquals(false, sample.clamped)
    }

    @Test
    fun `bilinear midpoint averages four neighbors by distance`() {
        val grid = gridOf(2, 2, *base2x2)
        val sample = sampleOk(TerrainHeightSampler.sample(grid, u = 0.5, v = 0.5))

        // 中点双线性 = (0+1+2+3)/4 = 1.5。
        assertNear(1.5, sample.height)
    }

    @Test
    fun `four corners map to respective corner heights`() {
        val grid = gridOf(2, 2, *base2x2)

        assertNear(1.0, sampleOk(TerrainHeightSampler.sample(grid, 1.0, 0.0)).height)
        assertNear(2.0, sampleOk(TerrainHeightSampler.sample(grid, 0.0, 1.0)).height)
        assertNear(3.0, sampleOk(TerrainHeightSampler.sample(grid, 1.0, 1.0)).height)
    }

    @Test
    fun `out of range coordinate clamps to edge and flags clamped`() {
        val grid = gridOf(2, 2, *base2x2)
        val sample = sampleOk(TerrainHeightSampler.sample(grid, u = 2.0, v = 0.0))

        // u 越界钳到东边缘列；v 贴北行，取东北格 1.0。
        assertNear(1.0, sample.height)
        assertEquals(true, sample.clamped)
    }

    @Test
    fun `inside coordinate reports not clamped`() {
        val grid = gridOf(2, 2, *base2x2)
        val sample = sampleOk(TerrainHeightSampler.sample(grid, u = 0.3, v = 0.7))

        // tx=0.3、ty=0.7：top=0.3、bottom=2.3，内插 0.3+(2.3-0.3)*0.7=1.7。
        assertNear(1.7, sample.height)
        assertEquals(false, sample.clamped)
    }

    @Test
    fun `lod factor 2 averages each 2x2 block`() {
        val grid = gridOf(4, 4, *FloatArray(16) { it.toFloat() })

        val result = lodOk(TerrainHeightSampler.downsample(grid, factor = 2))
        assertEquals(2, result.grid.width)
        assertEquals(2, result.grid.height)

        // 四块均值：左上 (0+1+4+5)/4=2.5，右上 (2+3+6+7)/4=4.5，
        // 左下 (8+9+12+13)/4=10.5，右下 (10+11+14+15)/4=12.5。
        val h = result.grid.heights
        assertNear(2.5, h[0].toDouble())
        assertNear(4.5, h[1].toDouble())
        assertNear(10.5, h[2].toDouble())
        assertNear(12.5, h[3].toDouble())
    }

    @Test
    fun `lod factor 4 averages each 4x4 block`() {
        val grid = gridOf(8, 8, *FloatArray(64) { it.toFloat() })

        val result = lodOk(TerrainHeightSampler.downsample(grid, factor = 4))
        assertEquals(2, result.grid.width)
        assertEquals(2, result.grid.height)

        // 空间 4×4 方阵分块：左上 (0..3,0..3) 均值 13.5，右上 (0..3,4..7) 均值 17.5，
        // 左下 (4..7,0..3) 均值 45.5，右下 (4..7,4..7) 均值 49.5。
        val h = result.grid.heights
        assertNear(13.5, h[0].toDouble())
        assertNear(17.5, h[1].toDouble())
        assertNear(45.5, h[2].toDouble())
        assertNear(49.5, h[3].toDouble())
    }

    @Test
    fun `lod factor 8 averages each 8x8 block`() {
        val grid = gridOf(16, 16, *FloatArray(256) { it.toFloat() })

        val result = lodOk(TerrainHeightSampler.downsample(grid, factor = 8))
        assertEquals(2, result.grid.width)
        assertEquals(2, result.grid.height)

        // 空间 8×8 方阵分块：左上 (0..7,0..7) 均值 59.5，右上 (0..7,8..15) 均值 67.5，
        // 左下 (8..15,0..7) 均值 187.5，右下 (8..15,8..15) 均值 195.5。
        val h = result.grid.heights
        assertNear(59.5, h[0].toDouble())
        assertNear(67.5, h[1].toDouble())
        assertNear(187.5, h[2].toDouble())
        assertNear(195.5, h[3].toDouble())
    }

    @Test
    fun `lod rejected when downsampled width or height falls below two`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = TerrainHeightSampler.downsample(grid, factor = 2)
        assertTrue("应 RejectedTooSmall，实得 $result", result is LodResult.RejectedTooSmall)
        assertEquals(
            TerrainHeightSampler.REASON_LOD_TOO_SMALL,
            (result as LodResult.RejectedTooSmall).reason,
        )
    }

    @Test
    fun `tile per-cell blocks report zero range and one cell`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = tileOk(TerrainHeightSampler.tile(grid, blockSize = 1))
        assertEquals(2, result.blockCols)
        assertEquals(2, result.blockRows)
        assertEquals(4, result.blocks.size)

        for (tile in result.blocks) {
            assertNear(0.0, tile.range)
            assertEquals(1, tile.cellCount)
        }
        assertEquals(0, result.blocks[0].col)
        assertEquals(0, result.blocks[0].row)
    }

    @Test
    fun `whole-grid single block reports min max and range`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = tileOk(TerrainHeightSampler.tile(grid, blockSize = 2))
        assertEquals(1, result.blocks.size)
        val tile = result.blocks[0]
        assertNear(0.0, tile.minHeight)
        assertNear(3.0, tile.maxHeight)
        assertNear(3.0, tile.range)
        assertEquals(4, tile.cellCount)
    }

    @Test
    fun `edge partial block counts actual cells without zero padding`() {
        // 3×3，块边长 2：右上角块只含第 3 列上下两格（2 与 5）。
        val grid = gridOf(3, 3, 0f, 1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f)

        val result = tileOk(TerrainHeightSampler.tile(grid, blockSize = 2))
        assertEquals(2, result.blockCols)
        assertEquals(2, result.blockRows)
        val partial = result.blocks.first { it.col == 1 && it.row == 0 }
        assertEquals(2, partial.cellCount)
        assertNear(2.0, partial.minHeight)
        assertNear(5.0, partial.maxHeight)
        assertNear(3.0, partial.range)
    }

    @Test
    fun `empty height array rejected as invalid grid`() {
        val grid = gridOf(1, 1)

        val result = TerrainHeightSampler.sample(grid, 0.5, 0.5)
        assertTrue("应 InvalidGrid，实得 $result", result is SampleResult.InvalidGrid)
        assertEquals(
            TerrainHeightSampler.REASON_GRID_EMPTY,
            (result as SampleResult.InvalidGrid).reason,
        )
    }

    @Test
    fun `non-positive dimension rejected as invalid grid`() {
        val grid = gridOf(0, 2)

        val result = TerrainHeightSampler.sample(grid, 0.5, 0.5)
        assertTrue("应 InvalidGrid，实得 $result", result is SampleResult.InvalidGrid)
        assertEquals(
            TerrainHeightSampler.REASON_GRID_DIM,
            (result as SampleResult.InvalidGrid).reason,
        )
    }

    @Test
    fun `array length mismatch rejected as invalid grid`() {
        val grid = gridOf(2, 2, 0f, 1f, 2f)

        val result = TerrainHeightSampler.sample(grid, 0.5, 0.5)
        assertTrue("应 InvalidGrid，实得 $result", result is SampleResult.InvalidGrid)
        assertEquals(
            TerrainHeightSampler.REASON_GRID_LENGTH,
            (result as SampleResult.InvalidGrid).reason,
        )
    }

    @Test
    fun `NaN coordinate rejected as invalid coord`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = TerrainHeightSampler.sample(grid, u = Double.NaN, v = 0.5)
        assertTrue("应 InvalidCoord，实得 $result", result is SampleResult.InvalidCoord)
        assertEquals(
            TerrainHeightSampler.REASON_COORD_NONFINITE,
            (result as SampleResult.InvalidCoord).reason,
        )
    }

    @Test
    fun `infinite coordinate rejected as invalid coord`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = TerrainHeightSampler.sample(grid, u = 0.5, v = Double.POSITIVE_INFINITY)
        assertTrue("应 InvalidCoord，实得 $result", result is SampleResult.InvalidCoord)
        assertEquals(
            TerrainHeightSampler.REASON_COORD_NONFINITE,
            (result as SampleResult.InvalidCoord).reason,
        )
    }

    @Test
    fun `non-finite height reported with first anomaly index`() {
        val grid = gridOf(2, 1, 0f, Float.NaN)

        val result = TerrainHeightSampler.sample(grid, 0.5, 0.0)
        assertTrue("应 DataAnomaly，实得 $result", result is SampleResult.DataAnomaly)
        assertEquals(1, (result as SampleResult.DataAnomaly).index)
    }

    @Test
    fun `lod non power of two rejected as invalid param`() {
        val grid = gridOf(4, 4, *FloatArray(16) { it.toFloat() })

        val result = TerrainHeightSampler.downsample(grid, factor = 3)
        assertTrue("应 InvalidParam，实得 $result", result is LodResult.InvalidParam)
        assertEquals(
            TerrainHeightSampler.REASON_LOD_PARAM,
            (result as LodResult.InvalidParam).reason,
        )
    }

    @Test
    fun `lod factor over upper bound rejected as invalid param`() {
        val grid = gridOf(8, 8, *FloatArray(64) { it.toFloat() })

        val result = TerrainHeightSampler.downsample(grid, factor = 128)
        assertTrue("应 InvalidParam，实得 $result", result is LodResult.InvalidParam)
        assertEquals(
            TerrainHeightSampler.REASON_LOD_PARAM,
            (result as LodResult.InvalidParam).reason,
        )
    }

    @Test
    fun `lod factor one rejected as invalid param`() {
        val grid = gridOf(4, 4, *FloatArray(16) { it.toFloat() })

        val result = TerrainHeightSampler.downsample(grid, factor = 1)
        assertTrue("应 InvalidParam，实得 $result", result is LodResult.InvalidParam)
        assertEquals(
            TerrainHeightSampler.REASON_LOD_PARAM,
            (result as LodResult.InvalidParam).reason,
        )
    }

    @Test
    fun `non-positive block size rejected as invalid param`() {
        val grid = gridOf(2, 2, *base2x2)

        val result = TerrainHeightSampler.tile(grid, blockSize = 0)
        assertTrue("应 InvalidParam，实得 $result", result is TilingResult.InvalidParam)
        assertEquals(
            TerrainHeightSampler.REASON_BLOCK_PARAM,
            (result as TilingResult.InvalidParam).reason,
        )
    }

    @Test
    fun `single column vertical lerp between two cells`() {
        val grid = gridOf(1, 2, 1f, 3f)

        val sample = sampleOk(TerrainHeightSampler.sample(grid, u = 0.5, v = 0.5))
        assertNear(2.0, sample.height)
    }

    @Test
    fun `repeated calls produce deterministic identical results`() {
        val grid = gridOf(4, 4, *FloatArray(16) { it.toFloat() })

        val firstSample = sampleOk(TerrainHeightSampler.sample(grid, 0.4, 0.6))
        val secondSample = sampleOk(TerrainHeightSampler.sample(grid, 0.4, 0.6))
        assertNear(firstSample.height, secondSample.height)
        assertEquals(firstSample.clamped, secondSample.clamped)

        val firstLod = lodOk(TerrainHeightSampler.downsample(grid, factor = 2))
        val secondLod = lodOk(TerrainHeightSampler.downsample(grid, factor = 2))
        assertTrue(firstLod.grid.heights.contentEquals(secondLod.grid.heights))

        val firstTile = tileOk(TerrainHeightSampler.tile(grid, blockSize = 2))
        val secondTile = tileOk(TerrainHeightSampler.tile(grid, blockSize = 2))
        assertEquals(firstTile.blocks.size, secondTile.blocks.size)
        for (i in firstTile.blocks.indices) {
            assertNear(firstTile.blocks[i].range, secondTile.blocks[i].range)
            assertEquals(firstTile.blocks[i].cellCount, secondTile.blocks[i].cellCount)
        }
    }
}
