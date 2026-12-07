package io.legado.app.core.host.causewayblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底宿主测试：六种边界输入各返回确定对象，覆盖标志位、清洗值、
 * 有限性与幂等；任何情形都不许返回 null 或抛异常。
 */
class CausewayBlankHostTest {

    private val host = CausewayBlankHost

    @Test
    fun `空跨径 NaN 归入 empty_span 情形`() {
        val result = host.resolve(Double.NaN, 10.0, 10.0)
        assertEquals(CausewayBlankModel.BLANK_EMPTY_SPAN, result.code)
        assertEquals("empty_span", result.category)
    }

    @Test
    fun `零拱矢归入 zero_rise 情形`() {
        val result = host.resolve(100.0, 0.0, 10.0)
        assertEquals(CausewayBlankModel.BLANK_ZERO_RISE, result.code)
        assertTrue(result.hadZeroRise)
    }

    @Test
    fun `负宽归入 neg_width 且桥宽钳零`() {
        val result = host.resolve(100.0, 20.0, -6.0)
        assertEquals(CausewayBlankModel.BLANK_NEG_WIDTH, result.code)
        assertTrue(result.hadNegativeWidth)
        assertEquals(0.0, result.widthM, 1e-12)
    }

    @Test
    fun `三项全 NaN 归入 all_nan 情形`() {
        val result = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(CausewayBlankModel.BLANK_ALL_NAN, result.code)
        assertEquals("all_nan", result.category)
    }

    @Test
    fun `极巨跨径归入 huge 并钳到上限`() {
        val result = host.resolve(1e305, 20.0, 10.0)
        assertEquals(CausewayBlankModel.BLANK_HUGE, result.code)
        assertTrue(result.hadHuge)
        assertEquals(CausewayBlankModel.HUGE_CAP, result.spanM, 1e290)
    }

    @Test
    fun `极微跨径归入 tiny 情形`() {
        val result = host.resolve(1e-250, 20.0, 10.0)
        assertEquals(CausewayBlankModel.BLANK_TINY, result.code)
        assertTrue(result.hadTiny)
    }

    @Test
    fun `正常输入归入 normal 情形`() {
        val result = host.resolve(100.0, 20.0, 12.0)
        assertEquals(CausewayBlankModel.BLANK_OK, result.code)
        assertEquals("normal", result.category)
    }

    @Test
    fun `同批重复解析结果一致满足幂等`() {
        val first = host.resolve(80.0, 16.0, 11.0)
        val second = host.resolve(80.0, 16.0, 11.0)
        assertEquals(first.code, second.code)
        assertEquals(first.category, second.category)
        assertEquals(first.spanM, second.spanM, 1e-12)
    }

    @Test
    fun `NaN 跨径打上缺失标志位`() {
        val result = host.resolve(Double.NaN, 10.0, 10.0)
        assertTrue(result.hadNaN)
    }

    @Test
    fun `NaN 拱矢同样打上缺失标志位`() {
        val result = host.resolve(100.0, Double.NaN, 10.0)
        assertTrue(result.hadNaN)
    }

    @Test
    fun `正常输入不打缺失标志位`() {
        val result = host.resolve(100.0, 20.0, 12.0)
        assertFalse(result.hadNaN)
        assertFalse(result.hadNegativeWidth)
        assertFalse(result.hadZeroRise)
        assertFalse(result.hadHuge)
        assertFalse(result.hadTiny)
    }

    @Test
    fun `清洗后的跨径拱矢桥宽均为有限值`() {
        val result = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertTrue(result.spanM.isFinite())
        assertTrue(result.riseM.isFinite())
        assertTrue(result.widthM.isFinite())
    }

    @Test
    fun `负宽清洗后不为负`() {
        val result = host.resolve(100.0, 20.0, -30.0)
        assertTrue(result.widthM >= 0.0)
    }

    @Test
    fun `无穷跨径按缺失清洗为零`() {
        val result = host.resolve(Double.POSITIVE_INFINITY, 20.0, 10.0)
        assertEquals(0.0, result.spanM, 1e-12)
        assertTrue(result.hadNaN)
    }

    @Test
    fun `兜底结果对象始终存在不返回空引用`() {
        val cases = listOf(
            host.resolve(Double.NaN, 0.0, -1.0),
            host.resolve(1e305, 0.0, 0.0),
            host.resolve(1e-250, 20.0, 12.0)
        )
        assertEquals(3, cases.size)
        for (item in cases) {
            assertTrue(item.category.isNotBlank())
        }
    }

    @Test
    fun `极微跨径原值保留不被钳零`() {
        val result = host.resolve(1e-250, 20.0, 10.0)
        assertEquals(1e-250, result.spanM, 1e-256)
    }
}
