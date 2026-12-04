package io.legado.app.core.text.layout.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行高度量单测：取整损失区间、基线与上伸量一致、整像素行盒。
 */
class LineMetricsTest {

    @Test
    fun `取整损失落在 0 到 1 之间`() {
        listOf(10f, 13.5f, 18f, 22.75f, 31.25f).forEach { size ->
            val metrics = LineMetrics.measure(size)
            assertTrue("字号 $size 损失应非负", metrics.roundingLoss >= 0f)
            assertTrue("字号 $size 损失应小于 1 像素", metrics.roundingLoss <= 1f)
        }
    }

    @Test
    fun `首行基线等于上伸量且行高为整数像素`() {
        val metrics = LineMetrics.measure(18f, 1.6f)
        assertEquals(metrics.ascentPx, metrics.baselinePx)
        assertTrue(metrics.lineHeightPx >= metrics.ascentPx + metrics.descentPx - 1)
        // 原始行高保留回源，不取整值
        assertEquals(18f * 1.6f, metrics.rawLineHeight, 1e-4f)
    }
}
