package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 翻页动画枚举 / 仿真掀角几何 / 节奏口径单测（离线 JVM）。
 */
class InkPageAnimTest {

    @Test
    fun `旧 code 到枚举一一对应 未知回落 None`() {
        assertEquals(InkPageAnim.Cover, InkPageAnim.fromCode(0))
        assertEquals(InkPageAnim.Slide, InkPageAnim.fromCode(1))
        assertEquals(InkPageAnim.Simulation, InkPageAnim.fromCode(2))
        assertEquals(InkPageAnim.Scroll, InkPageAnim.fromCode(3))
        assertEquals(InkPageAnim.None, InkPageAnim.fromCode(4))
        assertEquals(InkPageAnim.None, InkPageAnim.fromCode(99))
        assertEquals(InkPageAnim.None, InkPageAnim.fromCode(-1))
    }

    @Test
    fun `只有 Scroll 是连续滚动形态`() {
        assertFalse(InkPageAnim.Cover.isContinuousScroll)
        assertFalse(InkPageAnim.Slide.isContinuousScroll)
        assertFalse(InkPageAnim.Simulation.isContinuousScroll)
        assertTrue(InkPageAnim.Scroll.isContinuousScroll)
        assertFalse(InkPageAnim.None.isContinuousScroll)
        assertTrue(InkPageAnim.isScrollFor(3))
        assertFalse(InkPageAnim.isScrollFor(0))
    }

    @Test
    fun `掀角按触点归属最近角 右下`() {
        val corner = PeelGeometry.peelCorner(x = 800f, y = 900f, width = 1000f, height = 1600f)
        assertEquals(1000f, corner.cornerX, 1e-6f)
        assertEquals(1600f, corner.cornerY, 1e-6f)
        assertFalse(corner.rightTopOrLeftBottom)
    }

    @Test
    fun `掀角右上与左下判为对角形态`() {
        val rightTop = PeelGeometry.peelCorner(x = 800f, y = 100f, width = 1000f, height = 1600f)
        assertTrue(rightTop.rightTopOrLeftBottom)
        val leftBottom = PeelGeometry.peelCorner(x = 100f, y = 900f, width = 1000f, height = 1600f)
        assertTrue(leftBottom.rightTopOrLeftBottom)
    }

    @Test
    fun `退化尺寸回落左上角不崩`() {
        val corner = PeelGeometry.peelCorner(10f, 10f, 0f, 0f)
        assertEquals(0f, corner.cornerX, 1e-6f)
        assertEquals(0f, corner.cornerY, 1e-6f)
        assertFalse(corner.rightTopOrLeftBottom)
    }

    @Test
    fun `最长对角线等于宽高斜边`() {
        assertEquals(hypot(300.0, 400.0).toFloat(), PeelGeometry.maxDiagonal(300f, 400f), 1e-6f)
    }

    @Test
    fun `自动翻页延时按秒乘千毫秒 下限一秒`() {
        assertEquals(3000L, AnimTiming.autoPageDelayMillis(3))
        assertEquals(1000L, AnimTiming.autoPageDelayMillis(0))
        assertEquals(1000L, AnimTiming.autoPageDelayMillis(-7))
    }
}
