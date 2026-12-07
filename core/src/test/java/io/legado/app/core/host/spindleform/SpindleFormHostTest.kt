package io.legado.app.core.host.spindleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spindleform 锭杆形制单测（JUnit4）。
 * 覆盖正常路径、边界值（0/1/极大/NaN）、非法入参、幂等、空态与错误码归属。
 */
class SpindleFormHostTest {

    private val host = SpindleFormHost()
    private val stats = SpindleFormStats()

    @Test
    fun `正常锭杆三项指标均为正且状态码 OK`() {
        val model = host.evaluate(0.8, 12.0, 4000.0)
        assertTrue(model.isValid)
        assertEquals(SpindleFormModel.CODE_OK, model.errorCode)
        assertTrue(model.outputPerHourKg > 0.0)
        assertTrue(model.twistPerMeter > 0.0)
        assertTrue(model.powerNeededWatt > 0.0)
    }

    @Test
    fun `同锭径锭长转速越高小时产量越大`() {
        val slow = host.evaluate(0.8, 12.0, 2000.0)
        val fast = host.evaluate(0.8, 12.0, 8000.0)
        assertTrue(fast.outputPerHourKg > slow.outputPerHourKg)
    }

    @Test
    fun `捻度与锭径周长成反比粗锭捻度更低`() {
        val slim = host.evaluate(0.8, 2.0, 4000.0)
        val thick = host.evaluate(0.8, 30.0, 4000.0)
        assertTrue(slim.twistPerMeter > thick.twistPerMeter)
    }

    @Test
    fun `长锭杆需动力高于短锭杆`() {
        val short = host.evaluate(0.2, 12.0, 4000.0)
        val long = host.evaluate(1.6, 12.0, 4000.0)
        assertTrue(long.powerNeededWatt > short.powerNeededWatt)
    }

    @Test
    fun `锭长超出上限返回 E_LEN`() {
        val model = host.evaluate(3.5, 12.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_LEN, model.errorCode)
        assertFalse(model.isValid)
    }

    @Test
    fun `锭长低于下限返回 E_LEN`() {
        val model = host.evaluate(0.01, 12.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_LEN, model.errorCode)
    }

    @Test
    fun `零锭径被拦截不发生除零`() {
        val model = host.evaluate(0.8, 0.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_DIAM, model.errorCode)
        assertEquals(0.0, model.twistPerMeter, 1e-9)
    }

    @Test
    fun `负锭径返回 E_DIAM`() {
        val model = host.evaluate(0.8, -5.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_DIAM, model.errorCode)
    }

    @Test
    fun `锭径超上限返回 E_DIAM`() {
        val model = host.evaluate(0.8, 80.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_DIAM, model.errorCode)
    }

    @Test
    fun `锭径等于下限边界值按有效处理`() {
        val model = host.evaluate(0.8, SpindleFormConst.DIAMETER_MIN_MM, 4000.0)
        assertEquals(SpindleFormModel.CODE_OK, model.errorCode)
    }

    @Test
    fun `负转速返回 E_SPEED`() {
        val model = host.evaluate(0.8, 12.0, -300.0)
        assertEquals(SpindleFormModel.CODE_SPEED, model.errorCode)
    }

    @Test
    fun `转速超上限返回 E_SPEED`() {
        val model = host.evaluate(0.8, 12.0, 20000.0)
        assertEquals(SpindleFormModel.CODE_SPEED, model.errorCode)
    }

    @Test
    fun `转速低于下限返回 E_SPEED`() {
        val model = host.evaluate(0.8, 12.0, 20.0)
        assertEquals(SpindleFormModel.CODE_SPEED, model.errorCode)
    }

    @Test
    fun `NaN 参数返回 E_NAN 且不抛异常`() {
        val model = host.evaluate(Double.NaN, 12.0, 4000.0)
        assertEquals(SpindleFormModel.CODE_NAN, model.errorCode)
        assertTrue(model.outputPerHourKg == 0.0)
    }

    @Test
    fun `无穷大转速返回 E_NAN`() {
        val model = host.evaluate(0.8, 12.0, Double.POSITIVE_INFINITY)
        assertEquals(SpindleFormModel.CODE_NAN, model.errorCode)
    }

    @Test
    fun `非法条目三项兜底指标全为零`() {
        val model = host.evaluate(0.0, 0.0, 0.0)
        assertEquals(0.0, model.outputPerHourKg, 1e-9)
        assertEquals(0.0, model.twistPerMeter, 1e-9)
        assertEquals(0.0, model.powerNeededWatt, 1e-9)
    }

    @Test
    fun `同一输入重复评估结果相等幂等`() {
        val first = host.evaluate(0.9, 10.0, 3600.0)
        val second = host.evaluate(0.9, 10.0, 3600.0)
        assertEquals(first.outputPerHourKg, second.outputPerHourKg, 1e-12)
        assertEquals(first.twistPerMeter, second.twistPerMeter, 1e-12)
        assertEquals(first.powerNeededWatt, second.powerNeededWatt, 1e-12)
    }

    @Test
    fun `空批汇总有效数为零极值归零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.averageTwistPerMeter, 1e-9)
        assertEquals(0.0, summary.minOutputKg, 1e-9)
        assertEquals(0.0, summary.maxOutputKg, 1e-9)
    }

    @Test
    fun `批量评估顺序与入参对齐`() {
        val models = host.evaluateAll(
            listOf(0.8, 0.6),
            listOf(12.0, 8.0),
            listOf(4000.0, 3000.0)
        )
        assertEquals(2, models.size)
        assertTrue(models[0].isValid)
        assertTrue(models[1].isValid)
    }

    @Test
    fun `错误码分布按条目计数`() {
        val models = listOf(
            host.evaluate(0.8, 12.0, 4000.0),
            host.evaluate(0.8, 0.0, 4000.0),
            host.evaluate(0.8, 12.0, -1.0)
        )
        val summary = stats.summarize(models)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.validCount)
        assertEquals(2, summary.invalidCount)
        assertEquals(1, summary.errorCodeBreakdown[SpindleFormModel.CODE_DIAM])
        assertEquals(1, summary.errorCodeBreakdown[SpindleFormModel.CODE_SPEED])
    }

    @Test
    fun `阈值筛选只纳入有效条目`() {
        val models = listOf(
            host.evaluate(0.8, 12.0, 4000.0),
            host.evaluate(0.8, 0.0, 4000.0)
        )
        val picked = stats.filterByOutput(models, 0.0)
        assertEquals(1, picked.size)
    }
}
