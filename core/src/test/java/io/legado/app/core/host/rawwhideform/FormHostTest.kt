package io.legado.app.core.host.rawwhideform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 生皮形制模块测试：覆盖正常折算、边界值（0 / 1 / 极大 / NaN）、非法入参、
// 幂等、空态与分档归属。断言口径与 Host 注释一致，不引入平台依赖。

/** 正常样本：面积 2.0 ㎡、厚度 2.5 mm、含水率 0.48，落在最优中值附近。 */
private fun normalInput() = FormInput(2.0, 2.5, 0.48)

class FormHostTest {

    private val host = FormHost()
    private val stats = FormStats()

    @Test
    fun `正常样本估算可用且净重为正`() {
        val model = host.compute(normalInput())
        assertTrue(model.usable)
        assertTrue(model.netWeightKg > 0.0)
        assertTrue(model.grossWeightKg > 0.0)
        assertTrue(model.finishedEstimateKg > 0.0)
    }

    @Test
    fun `正常样本成革率落在经验区间`() {
        val model = host.compute(normalInput())
        assertTrue(model.yieldRatio >= FormConstants.YIELD_MIN)
        assertTrue(model.yieldRatio <= FormConstants.YIELD_MAX)
    }

    @Test
    fun `面积为零归空皮张错误码且数值归零`() {
        val model = host.compute(FormInput(0.0, 2.5, 0.48))
        assertEquals(FormCode.AREA_ZERO, model.code)
        assertTrue(!model.usable)
        assertEquals(0.0, model.netWeightKg, 0.0)
    }

    @Test
    fun `厚度为零归零厚度错误码`() {
        val model = host.compute(FormInput(2.0, 0.0, 0.48))
        assertEquals(FormCode.THICKNESS_ZERO, model.code)
        assertTrue(!model.usable)
    }

    @Test
    fun `面积 NaN 归面积缺值错误码`() {
        val model = host.compute(FormInput(Double.NaN, 2.5, 0.48))
        assertEquals(FormCode.AREA_NAN, model.code)
    }

    @Test
    fun `厚度 NaN 归厚度缺值错误码`() {
        val model = host.compute(FormInput(2.0, Double.NaN, 0.48))
        assertEquals(FormCode.THICKNESS_NAN, model.code)
    }

    @Test
    fun `含水率 NaN 归含水率缺值错误码`() {
        val model = host.compute(FormInput(2.0, 2.5, Double.NaN))
        assertEquals(FormCode.MOISTURE_NAN, model.code)
    }

    @Test
    fun `面积超上限归越界错误码`() {
        val model = host.compute(FormInput(20.0, 2.5, 0.48))
        assertEquals(FormCode.AREA_OUT_OF_RANGE, model.code)
    }

    @Test
    fun `面积低于下限归越界错误码`() {
        val model = host.compute(FormInput(0.01, 2.5, 0.48))
        assertEquals(FormCode.AREA_OUT_OF_RANGE, model.code)
    }

    @Test
    fun `厚度超上限归越界错误码`() {
        val model = host.compute(FormInput(2.0, 12.0, 0.48))
        assertEquals(FormCode.THICKNESS_OUT_OF_RANGE, model.code)
    }

    @Test
    fun `含水率超上限归越界错误码`() {
        val model = host.compute(FormInput(2.0, 2.5, 0.95))
        assertEquals(FormCode.MOISTURE_OUT_OF_RANGE, model.code)
    }

    @Test
    fun `含水率低于下限归越界错误码`() {
        val model = host.compute(FormInput(2.0, 2.5, 0.10))
        assertEquals(FormCode.MOISTURE_OUT_OF_RANGE, model.code)
    }

    @Test
    fun `同一入参重复折算结果一致幂等`() {
        val first = host.compute(normalInput())
        val second = host.compute(normalInput())
        assertTrue(host.sameShape(first, second))
        assertEquals(first.finishedEstimateKg, second.finishedEstimateKg, 1e-9)
    }

    @Test
    fun `批量折算保持顺序且残缺样本保留`() {
        val inputs = listOf(normalInput(), FormInput(0.0, 2.5, 0.48), FormInput(2.0, 0.0, 0.48))
        val models = host.batchCompute(inputs)
        assertEquals(3, models.size)
        assertEquals(1, host.validOnly(models).size)
        assertEquals(2, host.invalidOnly(models).size)
    }

    @Test
    fun `空批汇总返回零值对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgYield, 0.0)
        assertEquals(0.0, summary.maxFinishedKg, 0.0)
    }

    @Test
    fun `汇总只统计可用样本均值`() {
        val models = host.batchCompute(listOf(normalInput(), FormInput(0.0, 2.5, 0.48)))
        val summary = stats.summarize(models)
        assertEquals(2, summary.total)
        assertEquals(1, summary.validCount)
        assertTrue(summary.avgYield > 0.0)
    }

    @Test
    fun `成革量降序排列残缺样本沉底`() {
        val big = FormInput(4.0, 3.0, 0.50)
        val small = FormInput(1.0, 1.0, 0.40)
        val broken = FormInput(0.0, 2.5, 0.48)
        val models = host.batchCompute(listOf(small, broken, big))
        val ordered = host.finishedDescending(models)
        assertEquals("成革量最大应居首", big.areaSquareMeter, ordered[0].input.areaSquareMeter, 0.0)
        assertTrue(!ordered.last().usable)
    }

    @Test
    fun `band helpers and note`() {
        val ok = host.compute(normalInput())
        assertEquals("中", host.thicknessBand(ok))
        assertEquals("适中", host.moistureBand(ok))
        assertEquals("平", host.yieldBand(ok))
        assertEquals("薄", host.thicknessBand(host.compute(FormInput(2.0, 1.0, 0.48))))
        assertEquals("厚", host.thicknessBand(host.compute(FormInput(2.0, 6.0, 0.48))))
        assertEquals("偏干", host.moistureBand(host.compute(FormInput(2.0, 2.5, 0.20))))
        assertEquals("偏湿", host.moistureBand(host.compute(FormInput(2.0, 2.5, 0.80))))
        assertTrue(host.noteFor(FormCode.OK).isNotBlank())
        assertEquals(FormCode.OK, host.validate(normalInput()))
    }

    @Test
    fun `math helpers concrete values`() {
        assertEquals(0.005, FormMath.volumeCubicMeter(2.0, 2.5), 1e-12)
        assertEquals(5.25, FormMath.grossWeight(0.005), 1e-9)
        assertEquals(2.73, FormMath.netWeight(5.25, 0.48), 1e-9)
        assertEquals(0.6156, FormMath.penetrationRatio(0.48), 1e-9)
        assertEquals(1.0, FormMath.thicknessFactor(2.5), 1e-9)
        assertEquals(1.0, FormMath.moistureFactor(0.48), 1e-9)
        assertEquals(0.42, FormMath.estimateYield(2.5, 0.48), 1e-9)
        assertEquals(0.3, FormMath.clamp(0.1, 0.3, 0.9, 0.5), 1e-9)
        assertEquals(0.5, FormMath.clamp(Double.NaN, 0.3, 0.9, 0.5), 1e-9)

        val model = host.compute(normalInput())
        assertEquals(1.539, model.penetrationDepthMm, 1e-9)
        assertEquals(1.1466, model.finishedEstimateKg, 1e-9)
    }
}
