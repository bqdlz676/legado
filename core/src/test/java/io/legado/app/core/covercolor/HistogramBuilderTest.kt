package io.legado.app.core.covercolor

import io.legado.app.core.covercolor.sample.AlphaGuard
import io.legado.app.core.covercolor.sample.HistogramBuilder
import io.legado.app.core.covercolor.sample.PixelSampler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 采样与直方图测试：覆盖步长兜底、透明跳过、量化合并、top 排序与可见占比。
 */
class HistogramBuilderTest {

    @Test
    fun `stride 兜底与正常取值`() {
        assertEquals(1, PixelSampler.stride(0, 10))
        assertEquals(1, PixelSampler.stride(100, 0))
        assertEquals(1, PixelSampler.stride(-5, 10))
        assertEquals(10, PixelSampler.stride(100, 10))
        assertEquals(1, PixelSampler.stride(5, 100))
    }

    @Test
    fun `build 跳过全透明像素并量化合并相近色`() {
        val pixels = intArrayOf(
            0x00000000.toInt(), // 全透明，跳过
            0xFFFF0000.toInt(),
            0xFFF00000.toInt(), // 与上者量化后同桶
            0xFF0000FF.toInt()
        )
        val h = HistogramBuilder.build(pixels, 1)
        assertEquals(2, h.buckets.size)
        val redKey = (0xF shl 8) or (0 shl 4) or 0
        assertEquals(2, h.buckets[redKey])
    }

    @Test
    fun `top 按频次降序且空参数稳定返回`() {
        val pixels = intArrayOf(
            0xFF00FF00.toInt(), 0xFF00FF00.toInt(), 0xFF00FF00.toInt(),
            0xFF0000FF.toInt(), 0xFF0000FF.toInt(),
            0xFFFF0000.toInt()
        )
        val h = HistogramBuilder.build(pixels, 1)
        val top = h.top(2)
        assertEquals(2, top.size)
        val greenKey = (0 shl 8) or (0xF shl 4) or 0
        assertEquals(greenKey, top[0])
        assertTrue(h.top(0).isEmpty())
        assertEquals(3, h.top(5).size)
    }

    @Test
    fun `空数组直方图为空且占比归零`() {
        val empty = intArrayOf()
        val h = HistogramBuilder.build(empty, 1)
        assertTrue(h.buckets.isEmpty())
        assertEquals(0f, AlphaGuard.opaqueRatio(empty), 0.0001f)
    }

    @Test
    fun `stride 非法值视为 1 且可见占比正确`() {
        val pixels = intArrayOf(0x00000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF808080.toInt())
        val h = HistogramBuilder.build(pixels, -3)
        assertEquals(2, h.buckets.size)
        assertEquals(2f / 3f, AlphaGuard.opaqueRatio(pixels), 0.0001f)
    }
}
