package io.legado.app.core.host.lanternform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灯筐形制 Host/Stats 单测：覆盖正常、边界、非法入参、幂等与汇总口径。
 */
class LanternFormHostTest {

    private val host = LanternFormHost()
    private val stats = LanternFormStats()

    @Test
    fun `合法形制推算通过校验`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        assertTrue(r.ok)
        assertEquals(FORM_CODE_OK, r.errorCode)
    }

    @Test
    fun `竹篾总长为正且由肋箍收口构成`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        assertTrue(r.bambooLength > 0.0)
    }

    @Test
    fun `糊纸面积含上下收口不小于侧面积`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        val side = Math.PI * 20.0 * 30.0
        assertTrue(r.paperArea >= side)
    }

    @Test
    fun `透光通量等于面积乘基准透光率`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        assertEquals(r.paperArea * FORM_PAPER_TRANSMITTANCE, r.fluxEstimate, 1e-9)
    }

    @Test
    fun `骨架径为零判越界`() {
        val r = host.compute(LanternFormInput(0.0, 30.0, 6))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_DIAMETER, r.errorCode)
    }

    @Test
    fun `灯高为负判越界`() {
        val r = host.compute(LanternFormInput(20.0, -5.0, 6))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_HEIGHT, r.errorCode)
    }

    @Test
    fun `灯面数不足三面判越界`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 2))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_FACES, r.errorCode)
    }

    @Test
    fun `灯面数超二十四判越界`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 25))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_FACES, r.errorCode)
    }

    @Test
    fun `骨架径为 NaN 判非有限值`() {
        val r = host.compute(LanternFormInput(Double.NaN, 30.0, 6))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_NON_FINITE, r.errorCode)
    }

    @Test
    fun `灯高为无穷大判非有限值`() {
        val r = host.compute(LanternFormInput(20.0, Double.POSITIVE_INFINITY, 6))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_NON_FINITE, r.errorCode)
    }

    @Test
    fun `骨架径下限边界合法`() {
        val r = host.compute(LanternFormInput(FORM_MIN_DIAMETER, 30.0, 6))
        assertTrue(r.ok)
    }

    @Test
    fun `骨架径上限边界合法`() {
        val r = host.compute(LanternFormInput(FORM_MAX_DIAMETER, 30.0, 6))
        assertTrue(r.ok)
    }

    @Test
    fun `灯高上下限边界合法`() {
        assertTrue(host.compute(LanternFormInput(20.0, FORM_MIN_HEIGHT, 6)).ok)
        assertTrue(host.compute(LanternFormInput(20.0, FORM_MAX_HEIGHT, 6)).ok)
    }

    @Test
    fun `同一入参重复推算结果一致幂等`() {
        val input = LanternFormInput(18.0, 24.0, 8)
        val a = host.compute(input)
        val b = host.compute(input)
        assertEquals(a.bambooLength, b.bambooLength, 1e-12)
        assertEquals(a.paperArea, b.paperArea, 1e-12)
        assertEquals(a.fluxEstimate, b.fluxEstimate, 1e-12)
    }

    @Test
    fun `非法结果派生量回落为零`() {
        val r = host.compute(LanternFormInput(0.0, 0.0, 1))
        assertEquals(0.0, r.bambooLength, 1e-12)
        assertEquals(0.0, r.paperArea, 1e-12)
        assertEquals(0.0, r.fluxEstimate, 1e-12)
    }

    @Test
    fun `四边灯筐弦长等于直径乘根号二除二`() {
        val chord = chordOf(10.0, 4)
        assertEquals(10.0 * Math.sin(Math.PI / 4), chord, 1e-12)
    }

    @Test
    fun `汇总合法与非法条数分别归类`() {
        val results = host.computeAll(
            listOf(
                LanternFormInput(20.0, 30.0, 6),
                LanternFormInput(0.0, 30.0, 6),
                LanternFormInput(20.0, -1.0, 6)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(1, summary.okCount)
        assertEquals(2, summary.invalidCount)
    }

    @Test
    fun `错误码计数之和等于非法条数`() {
        val results = host.computeAll(
            listOf(
                LanternFormInput(0.0, 30.0, 6),
                LanternFormInput(20.0, -1.0, 6),
                LanternFormInput(20.0, 30.0, 2)
            )
        )
        val summary = stats.summarize(results)
        assertTrue(stats.breakdownMatches(summary))
    }

    @Test
    fun `单瓣面宽为周长除以面数`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        val geo = host.geometryOf(r)
        assertEquals(Math.PI * 20.0 / 6.0, geo.faceWidth, 1e-9)
    }

    @Test
    fun `下料清单肋按面数箍按三道`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        val recipe = host.recipeOf(r)
        assertEquals(6, recipe.ribCount)
        assertEquals(3, recipe.hoopCount)
    }

    @Test
    fun `leanest 取竹篾最短的合法件`() {
        val small = host.compute(LanternFormInput(10.0, 12.0, 4))
        val tall = host.compute(LanternFormInput(20.0, 30.0, 6))
        assertEquals(small, stats.leanest(listOf(tall, small)))
    }

    @Test
    fun `用料强度为竹篾长除以糊纸面积`() {
        val r = host.compute(LanternFormInput(20.0, 30.0, 6))
        assertEquals(r.bambooLength / r.paperArea, stats.materialIntensity(r), 1e-9)
    }

    @Test
    fun `错误码说明文案非空`() {
        assertTrue(host.messageOf(FORM_CODE_DIAMETER).isNotBlank())
    }

    @Test
    fun `空批汇总合法条数为零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.okCount)
        assertEquals(0, summary.invalidCount)
    }
}
