package io.legado.app.core.host.guttermargin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心留白测算单测：正例（均分版心、奇数余量、单字宽）/ 边界（吃满画布、
 * 收缩降级、窄于一字）/ 非法（宽高非正、字数非正、字号为零）三类齐，
 * 断言均为具体值。
 */
class GutterMarginHostTest {

    private fun host() = GutterMarginHost()

    private fun model(
        width: Long,
        height: Long,
        targetChars: Int,
        fontSize: Int
    ) = GutterMarginModel(width, height, targetChars, fontSize, 1700000000000L)

    @Test
    fun `ready splits remaining width evenly`() {
        val state = host().resolve(model(1000L, 1600L, 20, 20))
        assertTrue(state is GutterMarginState.Ready)
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(300L, stats.marginLeft)
        assertEquals(300L, stats.marginRight)
        assertEquals(400L, stats.textWidth)
        assertEquals(20, stats.charsPerLine)
    }

    @Test
    fun `odd remainder falls to right margin`() {
        val state = host().resolve(model(1001L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(300L, stats.marginLeft)
        assertEquals(301L, stats.marginRight)
        assertEquals(400L, stats.textWidth)
        assertEquals(20, stats.charsPerLine)
    }

    @Test
    fun `target width exactly fills canvas degrades to fit`() {
        val state = host().resolve(model(400L, 1600L, 20, 20))
        assertTrue(state is GutterMarginState.Degraded)
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(0L, stats.marginLeft)
        assertEquals(0L, stats.marginRight)
        assertEquals(400L, stats.textWidth)
        assertEquals(20, stats.charsPerLine)
    }

    @Test
    fun `target wider than canvas shrinks to fit`() {
        val state = host().resolve(model(300L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(0L, stats.marginLeft)
        assertEquals(0L, stats.marginRight)
        assertEquals(300L, stats.textWidth)
        assertEquals(15, stats.charsPerLine)
    }

    @Test
    fun `degraded leftover pixels land on right margin`() {
        val state = host().resolve(model(310L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(0L, stats.marginLeft)
        assertEquals(10L, stats.marginRight)
        assertEquals(300L, stats.textWidth)
        assertEquals(15, stats.charsPerLine)
    }

    @Test
    fun `canvas narrower than one char is empty`() {
        val state = host().resolve(model(18L, 1600L, 1, 20))
        assertTrue(state is GutterMarginState.Empty)
        assertEquals("画布窄于一字：width=18 fontSize=20", (state as GutterMarginState.Empty).reason)
    }

    @Test
    fun `zero font size is empty`() {
        val state = host().resolve(model(1000L, 1600L, 20, 0))
        assertTrue(state is GutterMarginState.Empty)
    }

    @Test
    fun `zero canvas width is failed`() {
        val state = host().resolve(model(0L, 1600L, 20, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `zero canvas height is failed`() {
        val state = host().resolve(model(1000L, 0L, 20, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `zero target chars is failed`() {
        val state = host().resolve(model(1000L, 1600L, 0, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `negative target chars is failed`() {
        val state = host().resolve(model(1000L, 1600L, -3, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `negative canvas width is failed`() {
        val state = host().resolve(model(-10L, 1600L, 20, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `larger font keeps even split`() {
        val state = host().resolve(model(800L, 1200L, 10, 32))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(240L, stats.marginLeft)
        assertEquals(240L, stats.marginRight)
        assertEquals(320L, stats.textWidth)
        assertEquals(10, stats.charsPerLine)
    }

    @Test
    fun `single char ready leaves symmetric margin`() {
        val state = host().resolve(model(40L, 1600L, 1, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(10L, stats.marginLeft)
        assertEquals(10L, stats.marginRight)
        assertEquals(20L, stats.textWidth)
        assertEquals(1, stats.charsPerLine)
    }

    @Test
    fun `split margins differ by at most one pixel`() {
        val state = host().resolve(model(1003L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(301L, stats.marginLeft)
        assertEquals(302L, stats.marginRight)
        assertEquals(1L, stats.marginRight - stats.marginLeft)
    }

    @Test
    fun `canvas exactly one char wide degrades to single char`() {
        val state = host().resolve(model(20L, 1600L, 1, 20))
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(0L, stats.marginLeft)
        assertEquals(0L, stats.marginRight)
        assertEquals(20L, stats.textWidth)
        assertEquals(1, stats.charsPerLine)
    }

    @Test
    fun `canvas height does not change horizontal margin`() {
        val state = host().resolve(model(1000L, 800L, 20, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(300L, stats.marginLeft)
        assertEquals(300L, stats.marginRight)
        assertEquals(400L, stats.textWidth)
        assertEquals(20, stats.charsPerLine)
    }

    @Test
    fun `wide canvas leaves generous symmetric gutters`() {
        val state = host().resolve(model(1200L, 1600L, 16, 24))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(408L, stats.marginLeft)
        assertEquals(408L, stats.marginRight)
        assertEquals(384L, stats.textWidth)
        assertEquals(16, stats.charsPerLine)
    }

    @Test
    fun `single char ready leaves wide symmetric rest`() {
        val state = host().resolve(model(60L, 1600L, 1, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(20L, stats.marginLeft)
        assertEquals(20L, stats.marginRight)
        assertEquals(20L, stats.textWidth)
        assertEquals(1, stats.charsPerLine)
    }

    @Test
    fun `negative canvas height reports failed`() {
        val state = host().resolve(model(1000L, -8L, 20, 20))
        assertTrue(state is GutterMarginState.Failed)
    }

    @Test
    fun `degraded right margin never drops below zero`() {
        val state = host().resolve(model(25L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(0L, stats.marginLeft)
        assertEquals(5L, stats.marginRight)
        assertEquals(20L, stats.textWidth)
        assertEquals(1, stats.charsPerLine)
    }

    @Test
    fun `font wider than canvas lands in empty state`() {
        val state = host().resolve(model(19L, 1600L, 1, 20))
        assertTrue(state is GutterMarginState.Empty)
    }

    // 守恒 · Ready 左右边距加版心宽等于画布宽。
    @Test
    fun `margins plus text width equal canvas`() {
        val state = host().resolve(model(1000L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Ready).stats
        assertEquals(1000L, stats.marginLeft + stats.marginRight + stats.textWidth)
    }

    // 对账 · 降级按字宽折算可容字数，余像素计入右边距。
    @Test
    fun `degraded fit chars by char width`() {
        val state = host().resolve(model(340L, 1600L, 20, 20))
        val stats = (state as GutterMarginState.Degraded).stats
        assertEquals(17, stats.charsPerLine)
        assertEquals(340L, stats.textWidth)
        assertEquals(0L, stats.marginRight)
    }
}
