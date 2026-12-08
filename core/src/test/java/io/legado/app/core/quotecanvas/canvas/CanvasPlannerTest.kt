package io.legado.app.core.quotecanvas.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画布尺寸规划测试：覆盖三档比例、字数分档、padding 取整、grow 只增不减。
 * 仅用 JUnit Assert，不依赖系统视图或时钟。
 */
class CanvasPlannerTest {

    @Test
    fun `三档画幅比例分别为 1 0_8 0_5625`() {
        assertEquals(1.0f, CanvasStyle.toAspect(CanvasStyle.SQUARE), 1e-6f)
        assertEquals(0.8f, CanvasStyle.toAspect(CanvasStyle.PORTRAIT), 1e-6f)
        assertEquals(0.5625f, CanvasStyle.toAspect(CanvasStyle.TALL), 1e-6f)
    }

    @Test
    fun `默认宽度 1080 且 padding 按 6% 四舍五入取整`() {
        val c = CanvasPlanner.plan(100, CanvasStyle.SQUARE)
        assertEquals(1080, c.width)
        // 1080 × 0.06 = 64.8 → 四舍五入 65。
        assertEquals(65, c.padding)
    }

    @Test
    fun `自定义宽度下 padding 仍按 6% 取整`() {
        val c = CanvasPlanner.plan(100, CanvasStyle.SQUARE, baseWidth = 800)
        assertEquals(800, c.width)
        // 800 × 0.06 = 48.0 → 48。
        assertEquals(48, c.padding)
    }

    @Test
    fun `字数增多画布走向高档高度`() {
        val short = CanvasPlanner.plan(40, CanvasStyle.TALL)
        val long = CanvasPlanner.plan(600, CanvasStyle.TALL)
        assertTrue(long.height > short.height)
        assertEquals(short.width, long.width)
    }

    @Test
    fun `grow 在 extraLines 非正时原样返回`() {
        val c = QuoteCanvas(1080, 1600, 65)
        assertEquals(c, CanvasFitter.grow(c, 0, 80))
        assertEquals(c, CanvasFitter.grow(c, -3, 80))
    }

    @Test
    fun `grow 行高非正时原样返回不出现负高度`() {
        val c = QuoteCanvas(1080, 1600, 65)
        assertEquals(c, CanvasFitter.grow(c, 2, 0))
        assertEquals(c, CanvasFitter.grow(c, 2, -20))
    }

    @Test
    fun `grow 只增高度不改宽度与边距`() {
        val c = QuoteCanvas(1080, 1600, 65)
        val g = CanvasFitter.grow(c, 2, 80)
        assertTrue(g.height > c.height)
        assertEquals(1760, g.height)
        assertEquals(c.width, g.width)
        assertEquals(c.padding, g.padding)
    }

    @Test
    fun `小字数方形画布高度不小于宽度`() {
        val c = CanvasPlanner.plan(20, CanvasStyle.SQUARE)
        assertTrue(c.height >= c.width)
        assertTrue(c.padding >= 0)
    }

    @Test
    fun `极端空字数不崩溃且返回有效尺寸`() {
        val c = CanvasPlanner.plan(0, CanvasStyle.PORTRAIT)
        assertTrue(c.width >= 320)
        assertTrue(c.height >= c.width)
        assertTrue(c.padding > 0)
    }
}
