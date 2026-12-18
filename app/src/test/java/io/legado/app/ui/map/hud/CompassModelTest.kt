package io.legado.app.ui.map.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 罗盘纯 JVM 模型单测：归一化（零 / 整周 / 负值 / 超周 / 非数值兜底）、八向边界、量化稳定性。
 * 断言打在 [CompassModel] 真实输出上，无 assume 跳过。
 */
class CompassModelTest {

    @Test
    fun `normalize zero stays zero`() {
        assertEquals(0.0, CompassModel.normalize(0.0), 1e-9)
    }

    @Test
    fun `normalize full turn wraps to zero`() {
        assertEquals(0.0, CompassModel.normalize(360.0), 1e-9)
    }

    @Test
    fun `normalize negative bearing wraps to positive`() {
        assertEquals(270.0, CompassModel.normalize(-90.0), 1e-9)
    }

    @Test
    fun `normalize over full turn wraps modulo`() {
        assertEquals(90.0, CompassModel.normalize(450.0), 1e-9)
    }

    @Test
    fun `normalize non finite falls back to north`() {
        assertEquals(0.0, CompassModel.normalize(Double.NaN), 1e-9)
        assertEquals(0.0, CompassModel.normalize(Double.POSITIVE_INFINITY), 1e-9)
        assertEquals(0.0, CompassModel.normalize(Double.NEGATIVE_INFINITY), 1e-9)
    }

    @Test
    fun `direction maps eight sectors by cardinal`() {
        assertEquals("N", CompassModel.direction(0.0).short)
        assertEquals("NE", CompassModel.direction(45.0).short)
        assertEquals("E", CompassModel.direction(90.0).short)
        assertEquals("SE", CompassModel.direction(135.0).short)
        assertEquals("S", CompassModel.direction(180.0).short)
        assertEquals("SW", CompassModel.direction(225.0).short)
        assertEquals("W", CompassModel.direction(270.0).short)
        assertEquals("NW", CompassModel.direction(315.0).short)
    }

    @Test
    fun `direction labels carry chinese names`() {
        assertEquals("北", CompassModel.direction(0.0).zh)
        assertEquals("东北", CompassModel.direction(45.0).zh)
        assertEquals("西", CompassModel.direction(270.0).zh)
    }

    @Test
    fun `direction sector boundaries resolve to nearest cardinal`() {
        // 八扇区边界（半宽 22.5°）成组钉死：平局沿顺时针归入下一扇区。
        val boundaries = listOf(
            22.5 to "NE",
            67.5 to "E",
            112.5 to "SE",
            157.5 to "S",
            202.5 to "SW",
            247.5 to "W",
            292.5 to "NW",
            337.5 to "N",
        )
        boundaries.forEach { (deg, expected) ->
            assertEquals(expected, CompassModel.direction(deg).short)
        }
        // 22.499 未越界，仍归 N。
        assertEquals("N", CompassModel.direction(22.499).short)
    }

    @Test
    fun `direction negative bearing resolves wrapped sector`() {
        assertEquals("W", CompassModel.direction(-90.0).short)
        assertEquals("NW", CompassModel.direction(-45.0).short)
    }

    @Test
    fun `quantized rounds to tick step and stays stable`() {
        assertEquals(10.0, CompassModel.quantized(10.4, 1.0), 1e-9)
        assertEquals(11.0, CompassModel.quantized(10.6, 1.0), 1e-9)
        // 同一输入两次量化结果一致（量化稳定，不随调用次数漂移）。
        assertTrue(
            CompassModel.quantized(12.3, 1.0) == CompassModel.quantized(12.3, 1.0),
        )
    }

    @Test
    fun `quantized non finite and invalid step fall back safely`() {
        assertEquals(0.0, CompassModel.quantized(Double.NaN, 1.0), 1e-9)
        // 非法步长回落 45° 档，不抛除零。
        assertEquals(45.0, CompassModel.quantized(45.0, 0.0), 1e-9)
    }
}
