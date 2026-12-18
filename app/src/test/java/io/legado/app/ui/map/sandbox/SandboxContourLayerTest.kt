package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 等高线分层单测。
 *
 * 几何零件最容易在边界处炸 NaN 或画出越界线，所以这里除了正常值，
 * 专门压维度不足、长度不足、步长非法、平坦栅格、等高端点、超界夹紧这些分支。
 */
class SandboxContourLayerTest {

    @Test
    fun `levelStep 正常值均分档高`() {
        assertEquals(20f, SandboxContourLayer.levelStep(100f, 5), 1e-6f)
    }

    @Test
    fun `levelStep max 为 0 回 1`() {
        assertEquals(1f, SandboxContourLayer.levelStep(0f, 6), 1e-6f)
    }

    @Test
    fun `levelStep 档数为 0 回 1`() {
        assertEquals(1f, SandboxContourLayer.levelStep(100f, 0), 1e-6f)
    }

    @Test
    fun `2x2 单格对角线高差出 1 段`() {
        // 仅左上高于阈值，其余三角落在阈值之下：标准情形 1，连上边与左边成一段
        val heights = floatArrayOf(10f, 0f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 2, 2, 5f)
        assertEquals(1, segments.size)
    }

    @Test
    fun `平坦栅格全等高出 0 段`() {
        val heights = floatArrayOf(7f, 7f, 7f, 7f, 7f, 7f, 7f, 7f, 7f)
        val segments = SandboxContourLayer.contours(heights, 3, 3, 5f)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `cols 小于 2 返回空`() {
        val heights = floatArrayOf(10f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 1, 3, 5f)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `rows 小于 2 返回空`() {
        val heights = floatArrayOf(10f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 3, 1, 5f)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `heights 长度不足返回空`() {
        val heights = floatArrayOf(10f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 2, 2, 5f)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `step 小于等于 0 返回空`() {
        val heights = floatArrayOf(10f, 0f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 2, 2, 0f)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `step 为 NaN 返回空`() {
        val heights = floatArrayOf(10f, 0f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 2, 2, Float.NaN)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `归一坐标都在 0 到 1 闭区间`() {
        val heights = peakGrid()
        val segments = SandboxContourLayer.contours(heights, 3, 3, 10f)
        assertTrue(segments.isNotEmpty())
        segments.forEach { s ->
            assertTrue(s.x0 in 0f..1f)
            assertTrue(s.y0 in 0f..1f)
            assertTrue(s.x1 in 0f..1f)
            assertTrue(s.y1 in 0f..1f)
        }
    }

    @Test
    fun `同一栅格多档位出多条且 levelIndex 覆盖至少两档`() {
        val heights = peakGrid()
        val segments = SandboxContourLayer.contours(heights, 3, 3, 10f)
        assertTrue(segments.size >= 2)
        val bands = segments.map { it.levelIndex }.toSet()
        assertTrue(bands.size >= 2)
    }

    @Test
    fun `两端等高取中点不产生 NaN`() {
        // 上边、下边两端各自等高，等高端点走中点防御分支，坐标不得出现 NaN
        val heights = floatArrayOf(8f, 8f, 0f, 0f)
        val segments = SandboxContourLayer.contours(heights, 2, 2, 5f)
        segments.forEach { s ->
            assertTrue(s.x0.isFinite() && s.y0.isFinite())
            assertTrue(s.x1.isFinite() && s.y1.isFinite())
        }
    }

    @Test
    fun `返回列表没有 NaN 或 Infinity 坐标全量断言`() {
        val grids = listOf(
            peakGrid() to (3 to 3),
            floatArrayOf(10f, 0f, 0f, 0f) to (2 to 2),
            floatArrayOf(8f, 8f, 0f, 0f) to (2 to 2),
        )
        grids.forEach { (heights, dims) ->
            val segments = SandboxContourLayer.contours(heights, dims.first, dims.second, 10f)
            segments.forEach { s ->
                assertTrue(s.x0.isFinite() && s.y0.isFinite())
                assertTrue(s.x1.isFinite() && s.y1.isFinite())
                assertFalse(s.x0.isNaN() || s.y0.isNaN())
                assertFalse(s.x1.isNaN() || s.y1.isNaN())
            }
        }
    }

    @Test
    fun `异常入参不清空调用方已有的列表`() {
        val preset = ContourSegment(0f, 0f, 1f, 1f, 0)
        val out = mutableListOf(preset)
        SandboxContourLayer.contours(floatArrayOf(1f), 2, 2, 5f, out)
        assertEquals(1, out.size)
        assertEquals(preset, out.first())
    }

    @Test
    fun `bandColor 四档各取一点色值互不相同`() {
        val low = SandboxContourLayer.bandColor(10f, 100f)
        val mid = SandboxContourLayer.bandColor(50f, 100f)
        val ridge = SandboxContourLayer.bandColor(75f, 100f)
        val snow = SandboxContourLayer.bandColor(95f, 100f)
        val set = setOf(low, mid, ridge, snow)
        assertEquals(4, set.size)
    }

    @Test
    fun `bandColor maxElevation 为 0 回 bgSurface`() {
        assertEquals(SandboxTokens.bgSurface, SandboxContourLayer.bandColor(50f, 0f))
    }

    @Test
    fun `bandColor elevation 超界夹紧仍返回四档之一`() {
        val over = SandboxContourLayer.bandColor(9999f, 100f)
        assertEquals(SandboxContourLayer.bandColor(100f, 100f), over)
        // 超界被夹到 e=1，落雪线档最上端：与最低地档必然不同。
        // 原断言写「over 属于四个采样锚点集合」是错的——95% 那点只是档内中间色，不等于雪线端点（验收已抓）。
        assertTrue(over != SandboxContourLayer.bandColor(10f, 100f))
    }

    @Test
    fun `bandColor 负海拔夹紧到低地`() {
        assertEquals(
            SandboxContourLayer.bandColor(0f, 100f),
            SandboxContourLayer.bandColor(-50f, 100f),
        )
    }

    /** 3×3 栅格：中心 60 峰，四周 0，供多档位 / 坐标范围断言复用。 */
    private fun peakGrid(): FloatArray = floatArrayOf(
        0f, 0f, 0f,
        0f, 60f, 0f,
        0f, 0f, 0f,
    )
}
