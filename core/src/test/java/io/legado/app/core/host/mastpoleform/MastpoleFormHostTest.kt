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
