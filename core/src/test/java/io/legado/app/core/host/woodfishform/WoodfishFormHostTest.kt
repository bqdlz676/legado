package io.legado.app.core.host.woodfishform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鱼身形制包测试（JUnit4）。
 * 覆盖正常形制、边界（0 / 下限 / 极大 / NaN）、非法入参、幂等、空态与判语归属。
 */
class WoodfishFormHostTest {

    private val host = WoodfishFormHost()
    private val stats = WoodfishFormStats()

    @Test
    fun `合法形制校验通过`() {
        val model = host.validate(120.0, 60.0, 30.0)
        assertEquals(WoodfishFormCode.OK, model.statusCode)
        assertTrue(model.isValid)
    }

    @Test
    fun `内腔体积按椭球计算为正`() {
        val result = host.compute(120.0, 60.0, 30.0)
        assertTrue(result.cavityVolume > 0.0)
    }

    @Test
    fun `负鱼长判负值错误`() {
        val model = host.validate(-10.0, 60.0, 30.0)
        assertEquals(WoodfishFormCode.ERR_NEGATIVE, model.statusCode)
    }

    @Test
    fun `NaN 入参判 NaN 错误`() {
        val model = host.validate(Double.NaN, 60.0, 30.0)
        assertEquals(WoodfishFormCode.ERR_NAN, model.statusCode)
    }

    @Test
    fun `超上限判越界`() {
        val model = host.validate(9999.0, 60.0, 30.0)
        assertEquals(WoodfishFormCode.ERR_OUT_OF_RANGE, model.statusCode)
    }

    @Test
    fun `腹径低于下限判越界`() {
        val model = host.validate(120.0, 5.0, 10.0)
        assertEquals(WoodfishFormCode.ERR_OUT_OF_RANGE, model.statusCode)
    }

    @Test
    fun `鱼长腹径膛深恰在下限判合法`() {
        // 区间判定为闭区间 `>= MIN && <= MAX`。手算：length=60.0 不小于 60.0、
        // belly=30.0 不小于 30.0、depth=0.0 不小于 0.0，三项均落在下限内，落 OK。
        val model = host.validate(
            WoodfishFormBounds.LENGTH_MIN,
            WoodfishFormBounds.BELLY_MIN,
            WoodfishFormBounds.DEPTH_MIN
        )
        assertEquals(WoodfishFormCode.OK, model.statusCode)
        assertTrue(model.isValid)
    }

    @Test
    fun `鱼长腹径膛深恰在上限判合法`() {
        // 闭区间含上界。手算：length=600.0 不大于 600.0、belly=200.0 不大于 200.0、
        // depth=150.0 不大于 150.0；depth 150 < belly 200 未掏穿，落 OK。
        val model = host.validate(
            WoodfishFormBounds.LENGTH_MAX,
            WoodfishFormBounds.BELLY_MAX,
            WoodfishFormBounds.DEPTH_MAX
        )
        assertEquals(WoodfishFormCode.OK, model.statusCode)
        assertTrue(model.isValid)
    }

    @Test
    fun `膛深为零边界仍放行但体积为零`() {
        val model = host.validate(120.0, 60.0, 0.0)
        assertEquals(WoodfishFormCode.OK, model.statusCode)
        val result = host.compute(120.0, 60.0, 0.0)
        assertEquals(0.0, result.cavityVolume, 1e-9)
    }

    @Test
    fun `腹径为零被拦且不除零`() {
        val result = host.compute(120.0, 0.0, 0.0)
        assertFalse(result.model.isValid)
        assertEquals(0.0, result.wallUniformity, 1e-9)
    }

    @Test
    fun `壁厚均匀度落在零到一`() {
        val result = host.compute(120.0, 60.0, 30.0)
        assertTrue(result.wallUniformity in 0.0..1.0)
    }

    @Test
    fun `共鸣充盈比裁剪到零到一`() {
        val ratio = host.resonanceRatio(60.0, 90.0)
        assertTrue(ratio in 0.0..1.0)
    }

    @Test
    fun `汇总判语文字非空`() {
        val result = host.compute(120.0, 60.0, 30.0)
        val summary = stats.summarize(result)
        assertTrue(summary.wallGrade.isNotBlank())
        assertTrue(summary.resonanceClass.isNotBlank())
    }

    @Test
    fun `非法形制汇总给越界风险提示`() {
        val result = host.compute(-1.0, 60.0, 30.0)
        val summary = stats.summarize(result)
        assertTrue(summary.riskNote.contains("越界"))
    }

    @Test
    fun `同一入参两次计算结果一致幂等`() {
        val first = host.compute(120.0, 60.0, 30.0)
        val second = host.compute(120.0, 60.0, 30.0)
        assertEquals(first.cavityVolume, second.cavityVolume, 1e-9)
        assertEquals(first.resonanceVolume, second.resonanceVolume, 1e-9)
    }

    @Test
    fun `空模型不可用`() {
        val empty = WoodfishFormModel.empty()
        assertFalse(empty.isValid)
    }

    @Test
    fun `长径比修长判语`() {
        val label = stats.classifyShape(300.0, 60.0)
        assertEquals("修长", label)
    }

    @Test
    fun `长径比腹径为零返回外形未定`() {
        val label = stats.classifyShape(120.0, 0.0)
        assertEquals("外形未定", label)
    }
}
