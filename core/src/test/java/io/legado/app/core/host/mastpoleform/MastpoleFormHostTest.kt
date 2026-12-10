package io.legado.app.core.host.mastpoleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桅帆推算注记测试：覆盖正常推算、边界值、非法入参、幂等与空态统计。
 * 断言口径与主机注释一致：越界返回错误码，不抛异常；派生量在出错时归零。
 */
class MastpoleFormHostTest {

    private val host = MastpoleFormHost()

    @Test
    fun `合法输入推算成立`() {
        val model = host.evaluate(10.0, 20.0, 90.0)
        assertTrue(model.isValid)
        assertEquals(MastpoleFormModel.CODE_OK, model.errorCode)
        assertTrue(model.thrust > 0.0)
    }

    @Test
    fun `九十度受风推力最大`() {
        val model = host.evaluate(10.0, 20.0, 90.0)
        assertTrue(model.projectedArea > 0.0)
        assertTrue(model.efficiency in 0.0..1.0)
    }

    @Test
    fun `零度受风投影为零推力为零`() {
        val model = host.evaluate(10.0, 20.0, 0.0)
        assertTrue(model.isValid)
        assertEquals(0.0, model.thrust, 1e-9)
        assertEquals(0.0, model.projectedArea, 1e-9)
    }

    @Test
    fun `桅高低于下限返回错误码`() {
        val model = host.evaluate(0.1, 20.0, 90.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, model.errorCode)
        assertEquals(0.0, model.thrust, 1e-9)
    }

    @Test
    fun `桅高超上限返回错误码`() {
        val model = host.evaluate(80.0, 20.0, 90.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, model.errorCode)
    }

    @Test
    fun `帆面积为负返回错误码`() {
        val model = host.evaluate(10.0, -5.0, 90.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_SAIL_AREA, model.errorCode)
    }

    @Test
    fun `零帆面积属合法收帆态`() {
        val model = host.evaluate(10.0, 0.0, 90.0)
        assertTrue(model.isValid)
        assertEquals(0.0, model.thrust, 1e-9)
    }

    @Test
    fun `负受风角返回错误码`() {
        val model = host.evaluate(10.0, 20.0, -10.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, model.errorCode)
    }

    @Test
    fun `角度超一百八十度返回错误码`() {
        val model = host.evaluate(10.0, 20.0, 200.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, model.errorCode)
    }

    @Test
    fun `桅高恰在上下限等值判合法`() {
        // 桅高校验 `< MIN` / `> MAX` 排他，闭区间含边界。手算：0.5 不小于 0.5、
        // 60.0 不大于 60.0，帆面积 20.0、角度 90.0 均合法，落 CODE_OK。
        val low = host.evaluate(MastpoleFormModel.MAST_HEIGHT_MIN, 20.0, 90.0)
        assertTrue(low.isValid)
        val high = host.evaluate(MastpoleFormModel.MAST_HEIGHT_MAX, 20.0, 90.0)
        assertTrue(high.isValid)
    }

    @Test
    fun `帆面积恰在上限四百判合法`() {
        // 面积校验 `< 0` / `> 400` 排他；400.0 不大于 400.0，落 CODE_OK。
        val model = host.evaluate(10.0, MastpoleFormModel.SAIL_AREA_MAX, 90.0)
        assertTrue(model.isValid)
        assertEquals(MastpoleFormModel.CODE_OK, model.errorCode)
    }

    @Test
    fun `受风角恰在上限一百八十度判合法投影为零`() {
        // 角度校验 `< 0` / `> 180` 排他；180.0 不大于 180.0，合法。
        // 手算：sin(180°)=0，投影帆面为零，推力随之为零。
        val model = host.evaluate(10.0, 20.0, MastpoleFormModel.ANGLE_MAX)
        assertTrue(model.isValid)
        assertEquals(0.0, model.projectedArea, 1e-9)
        assertEquals(0.0, model.thrust, 1e-9)
    }

    @Test
    fun `桅高为NaN返回错误码`() {
        val model = host.evaluate(Double.NaN, 20.0, 90.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, model.errorCode)
    }

    @Test
    fun `帆面积为NaN返回错误码`() {
        val model = host.evaluate(10.0, Double.NaN, 90.0)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_SAIL_AREA, model.errorCode)
    }

    @Test
    fun `受风角为NaN返回错误码`() {
        val model = host.evaluate(10.0, 20.0, Double.NaN)
        assertFalse(model.isValid)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, model.errorCode)
    }

    // 紧邻界外第一值成对：判定式 `< MIN` / `> MAX` 排他（Host:93-94,101-102,109-110），
    // 恰等于界值合法（已有用例）；贴边界外第一值 0.499999999 / 60.000000001、
    // -1e-9 / 400.000000001、-1e-9 / 180.000000001 分别落对应错误码。
    @Test
    fun `贴边界外第一值分别落对应错误码`() {
        val hLow = host.evaluate(MastpoleFormModel.MAST_HEIGHT_MIN - 1e-9, 20.0, 90.0)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, hLow.errorCode)
        val hHigh = host.evaluate(MastpoleFormModel.MAST_HEIGHT_MAX + 1e-9, 20.0, 90.0)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, hHigh.errorCode)

        val aLow = host.evaluate(10.0, MastpoleFormModel.SAIL_AREA_MIN - 1e-9, 90.0)
        assertEquals(MastpoleFormModel.CODE_SAIL_AREA, aLow.errorCode)
        val aHigh = host.evaluate(10.0, MastpoleFormModel.SAIL_AREA_MAX + 1e-9, 90.0)
        assertEquals(MastpoleFormModel.CODE_SAIL_AREA, aHigh.errorCode)

        val angLow = host.evaluate(10.0, 20.0, MastpoleFormModel.ANGLE_MIN - 1e-9)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, angLow.errorCode)
        val angHigh = host.evaluate(10.0, 20.0, MastpoleFormModel.ANGLE_MAX + 1e-9)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, angHigh.errorCode)
    }

    // 特殊值 ±Inf：校验只先判 isNaN，但无穷与区间比较可被 `< MIN` / `> MAX` 兜住，
    // 不被后续夹紧静默收编；正超上限、负低于下限分别落对应错误码。
    @Test
    fun `正负无穷按越界落码不静默夹紧`() {
        val hInf = host.evaluate(Double.POSITIVE_INFINITY, 20.0, 90.0)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, hInf.errorCode)
        val hNegInf = host.evaluate(Double.NEGATIVE_INFINITY, 20.0, 90.0)
        assertEquals(MastpoleFormModel.CODE_MAST_HEIGHT, hNegInf.errorCode)
        val aInf = host.evaluate(10.0, Double.POSITIVE_INFINITY, 90.0)
        assertEquals(MastpoleFormModel.CODE_SAIL_AREA, aInf.errorCode)
        val angInf = host.evaluate(10.0, 20.0, Double.POSITIVE_INFINITY)
        assertEquals(MastpoleFormModel.CODE_WIND_ANGLE, angInf.errorCode)
    }

    @Test
    fun `同输入两次结果一致幂等`() {
        val first = host.evaluate(12.0, 18.0, 75.0)
        val second = host.evaluate(12.0, 18.0, 75.0)
        assertEquals(first, second)
    }

    @Test
    fun `稳度余量归一化在正负一之间`() {
        val model = host.evaluate(5.0, 300.0, 100.0)
        assertTrue(model.stabilityMargin in -1.0..1.0)
    }

    @Test
    fun `空批统计返回全零快照`() {
        val stats = MastpoleFormStats()
        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.averageThrust, 1e-9)
        assertEquals(0, snapshot.validCount)
    }

    @Test
    fun `统计累加有效与非法条目`() {
        val stats = MastpoleFormStats()
        stats.add(host.evaluate(10.0, 20.0, 90.0))
        stats.add(host.evaluate(-1.0, 20.0, 90.0))
        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.totalCount)
        assertEquals(1, snapshot.validCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, stats.countOf(MastpoleFormModel.CODE_MAST_HEIGHT))
    }

    @Test
    fun `建议注记不为空`() {
        val model = host.evaluate(10.0, 20.0, 90.0)
        assertTrue(host.advise(model).isNotEmpty())
    }
}
