package io.legado.app.core.host.porcelainpillowform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 瓷枕体形制模块测试：覆盖正常、边界（0/负/NaN/无穷/极大）、非法入参、幂等与批量统计。 */
class PorcelainpillowformHostTest {

    private val host = PorcelainpillowformHost()

    @Test
    fun `有效枕体返回三个推算量且标记有效`() {
        val r = host.evaluate(30.0, 15.0, 12.0)
        assertTrue(r.valid)
        assertTrue(r.area > 0.0)
        assertTrue(r.glazeNeeded > 0.0)
        assertTrue(r.cavityVolume > 0.0)
        assertEquals(ERR_OK, r.errorCode)
    }

    @Test
    fun `承枕面面积等于长乘宽`() {
        val r = host.evaluate(30.0, 15.0, 12.0)
        assertEquals(450.0, r.area, 1e-9)
    }

    @Test
    fun `需釉量按外表面积乘釉厚与损耗系数`() {
        val r = host.evaluate(20.0, 10.0, 10.0)
        val surface = 2.0 * (20.0 * 10.0 + 20.0 * 10.0 + 10.0 * 10.0)
        val expected = surface * GLAZE_LAYER_THICKNESS_CM * GLAZE_WASTAGE_FACTOR
        assertEquals(expected, r.glazeNeeded, 1e-9)
    }

    @Test
    fun `枕腔容积按外廓体积乘空腔占比`() {
        val r = host.evaluate(20.0, 10.0, 10.0)
        val expected = 20.0 * 10.0 * 10.0 * CAVITY_RATIO
        assertEquals(expected, r.cavityVolume, 1e-9)
    }

    @Test
    fun `枕长为零判越界`() {
        val r = host.evaluate(0.0, 15.0, 12.0)
        assertTrue(!r.valid)
        assertEquals(ERR_LENGTH_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕宽为零判越界`() {
        val r = host.evaluate(30.0, 0.0, 12.0)
        assertTrue(!r.valid)
        assertEquals(ERR_WIDTH_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕高为零判越界`() {
        val r = host.evaluate(30.0, 15.0, 0.0)
        assertTrue(!r.valid)
        assertEquals(ERR_HEIGHT_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕长为负判越界`() {
        val r = host.evaluate(-5.0, 15.0, 12.0)
        assertEquals(ERR_LENGTH_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕长 NaN 判非有限值`() {
        val r = host.evaluate(Double.NaN, 15.0, 12.0)
        assertEquals(ERR_LENGTH_NONFINITE, r.errorCode)
    }

    @Test
    fun `枕宽 NaN 判非有限值`() {
        val r = host.evaluate(30.0, Double.NaN, 12.0)
        assertEquals(ERR_WIDTH_NONFINITE, r.errorCode)
    }

    @Test
    fun `枕高 NaN 判非有限值`() {
        val r = host.evaluate(30.0, 15.0, Double.NaN)
        assertEquals(ERR_HEIGHT_NONFINITE, r.errorCode)
    }

    @Test
    fun `枕长无穷判非有限值`() {
        val r = host.evaluate(Double.POSITIVE_INFINITY, 15.0, 12.0)
        assertEquals(ERR_LENGTH_NONFINITE, r.errorCode)
    }

    @Test
    fun `枕长超上限判越界`() {
        val r = host.evaluate(200.0, 15.0, 12.0)
        assertEquals(ERR_LENGTH_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕宽超上限判越界`() {
        val r = host.evaluate(30.0, 100.0, 12.0)
        assertEquals(ERR_WIDTH_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `枕高超上限判越界`() {
        val r = host.evaluate(30.0, 15.0, 60.0)
        assertEquals(ERR_HEIGHT_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `同一入参两次结果一致幂等`() {
        val first = host.evaluate(25.0, 12.0, 10.0)
        val second = host.evaluate(25.0, 12.0, 10.0)
        assertEquals(first.area, second.area, 1e-9)
        assertEquals(first.glazeNeeded, second.glazeNeeded, 1e-9)
        assertEquals(first.cavityVolume, second.cavityVolume, 1e-9)
    }

    @Test
    fun `批量统计区分有效与无效条目`() {
        val results = listOf(
            host.evaluate(30.0, 15.0, 12.0),
            host.evaluate(20.0, 10.0, 10.0),
            host.evaluate(0.0, 15.0, 12.0)
        )
        val stats = PillowFormStats.compute(results)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.avgArea > 0.0)
    }

    @Test
    fun `空批次统计全部归零`() {
        val stats = PillowFormStats.empty()
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.avgArea, 1e-9)
    }

    @Test
    fun `入参对象重载与直接入参结果一致`() {
        val r1 = host.evaluate(PillowFormInput(22.0, 11.0, 9.0))
        val r2 = host.evaluate(22.0, 11.0, 9.0)
        assertEquals(r1.area, r2.area, 1e-9)
        assertEquals(r1.valid, r2.valid)
    }

    @Test
    fun `dimensions at upper bound stay valid`() {
        val r = host.evaluate(PILLOW_LENGTH_MAX, PILLOW_WIDTH_MAX, PILLOW_HEIGHT_MAX)
        assertTrue(r.valid)
        assertEquals(ERR_OK, r.errorCode)
    }

    @Test
    fun `aspect ratio at square and long thresholds stays inclusive`() {
        val square = host.evaluate(12.0, 10.0, 8.0)
        assertEquals(SHAPE_SQUARE, square.shapeLabel)
        val long = host.evaluate(18.0, 10.0, 8.0)
        assertEquals(SHAPE_LONG, long.shapeLabel)
    }
}
