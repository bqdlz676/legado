package io.legado.app.core.host.winnowerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 箕身形制推算宿主单测：覆盖正常、边界、非法入参、幂等与空态。 */
class WinnowerFormHostTest {

    private val host = WinnowerFormHost

    @Test
    fun `正常尺寸推算容量为正`() {
        val r = host.analyze(30.0, 20.0, 10.0)
        assertEquals(FORM_OK, r.code)
        assertTrue(r.capacityLiter > 0.0)
    }

    @Test
    fun `容量折算升数与公式一致`() {
        // 30×20×10=6000 cm³=6 升；delta 容差 1e-9。
        val r = host.analyze(30.0, 20.0, 10.0)
        assertEquals(6.0, r.capacityLiter, 1e-9)
    }

    @Test
    fun `篾条用量为正`() {
        val r = host.analyze(30.0, 20.0, 10.0)
        assertTrue(r.stripUsageCm > 0.0)
    }

    @Test
    fun `扬簸幅度落在合理区间`() {
        val r = host.analyze(30.0, 20.0, 10.0)
        assertTrue(r.tossAmplitude in 2.0..30.0)
    }

    @Test
    fun `箕口宽低于下限报错 101`() {
        val r = host.analyze(5.0, 20.0, 10.0)
        assertEquals(FORM_ERR_MOUTH, r.code)
    }

    @Test
    fun `箕口宽超上限报错 101`() {
        val r = host.analyze(200.0, 20.0, 10.0)
        assertEquals(FORM_ERR_MOUTH, r.code)
    }

    @Test
    fun `箕深低于下限报错 102`() {
        val r = host.analyze(30.0, 1.0, 10.0)
        assertEquals(FORM_ERR_DEPTH, r.code)
    }

    @Test
    fun `帮高低于下限报错 103`() {
        val r = host.analyze(30.0, 20.0, 0.5)
        assertEquals(FORM_ERR_HEIGHT, r.code)
    }

    @Test
    fun `口宽为 NaN 报错 104`() {
        val r = host.analyze(Double.NaN, 20.0, 10.0)
        assertEquals(FORM_ERR_NONFINITE, r.code)
    }

    @Test
    fun `箕深为无穷大报错 104`() {
        val r = host.analyze(30.0, Double.POSITIVE_INFINITY, 10.0)
        assertEquals(FORM_ERR_NONFINITE, r.code)
    }

    @Test
    fun `零口宽报错而非除零`() {
        val r = host.analyze(0.0, 20.0, 10.0)
        assertTrue(r.code != FORM_OK)
        assertEquals(0.0, r.tossAmplitude, 1e-9)
    }

    @Test
    fun `重复推算结果幂等一致`() {
        val a = host.analyze(30.0, 20.0, 10.0)
        val b = host.analyze(30.0, 20.0, 10.0)
        assertEquals(a, b)
    }

    @Test
    fun `下限边界值合格`() {
        val r = host.analyze(10.0, 5.0, 2.0)
        assertEquals(FORM_OK, r.code)
    }

    @Test
    fun `上限边界值合格`() {
        val r = host.analyze(120.0, 60.0, 30.0)
        assertEquals(FORM_OK, r.code)
    }

    @Test
    fun `非法结果三项产物置零`() {
        val r = host.analyze(5.0, 1.0, 0.5)
        assertEquals(0.0, r.capacityLiter, 1e-9)
        assertEquals(0.0, r.stripUsageCm, 1e-9)
        assertEquals(0.0, r.tossAmplitude, 1e-9)
    }

    // 手算：区间判定 `<MIN || >MAX`，端点含边界；紧邻界外 9.9/4.9/1.9 归三项下限码，
    // 120.1/60.1/30.1 归三项上限码，错误码按参数位分开。
    @Test
    fun `紧邻边界第一值三参分别越界`() {
        assertEquals(FORM_ERR_MOUTH, host.analyze(9.9, 20.0, 10.0).code)
        assertEquals(FORM_ERR_DEPTH, host.analyze(30.0, 4.9, 10.0).code)
        assertEquals(FORM_ERR_HEIGHT, host.analyze(30.0, 20.0, 1.9).code)
        assertEquals(FORM_ERR_MOUTH, host.analyze(120.1, 20.0, 10.0).code)
        assertEquals(FORM_ERR_DEPTH, host.analyze(30.0, 60.1, 10.0).code)
        assertEquals(FORM_ERR_HEIGHT, host.analyze(30.0, 20.0, 30.1).code)
    }

    // 手算：档位 `<2.0` 小箕、`<8.0` 中箕、其余大箕；2.0 与 8.0 含边界归上一档。
    @Test
    fun `档位界二与八归属`() {
        assertEquals(SizeBand.SMALL, host.bandOf(1.99))
        assertEquals(SizeBand.MID, host.bandOf(2.0))
        assertEquals(SizeBand.MID, host.bandOf(7.99))
        assertEquals(SizeBand.LARGE, host.bandOf(8.0))
    }

    @Test
    fun `批次汇总区分合格与非法`() {
        val results = listOf(
            host.analyze(30.0, 20.0, 10.0),
            host.analyze(5.0, 1.0, 0.5)
        )
        val stats = WinnowerFormStats.summarize(results)
        assertEquals(2, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(1, stats.invalid)
    }
}
