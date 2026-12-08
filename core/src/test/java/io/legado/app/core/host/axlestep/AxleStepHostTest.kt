package io.legado.app.core.host.axlestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 载重阶测试：五阶正常归属、边界左闭右开、非法入参、幂等、空态逐项覆盖。
 */
class AxleStepHostTest {

    private fun levelOf(load: Double): StepLevel {
        val result = AxleStepHost.classify(load)
        assertTrue("应当成功", result is StepResult.Success)
        return (result as StepResult.Success).stats.level
    }

    private fun failureCodeOf(load: Double): StepErrorCode {
        val result = AxleStepHost.classify(load)
        assertTrue("应当失败", result is StepResult.Failure)
        return (result as StepResult.Failure).check.code
    }

    @Test
    fun `半吨落轻阶`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.5))
    }

    @Test
    fun `两吨落常阶`() {
        assertEquals(StepLevel.NORMAL, levelOf(2.0))
    }

    @Test
    fun `五吨落重阶`() {
        assertEquals(StepLevel.HEAVY, levelOf(5.0))
    }

    @Test
    fun `十吨落大阶`() {
        assertEquals(StepLevel.LARGE, levelOf(10.0))
    }

    @Test
    fun `二十吨落超阶`() {
        assertEquals(StepLevel.OVER, levelOf(20.0))
    }

    @Test
    fun `分界一点零归常阶左闭右开`() {
        assertEquals(StepLevel.NORMAL, levelOf(1.0))
    }

    @Test
    fun `分界三点零归重阶`() {
        assertEquals(StepLevel.HEAVY, levelOf(3.0))
    }

    @Test
    fun `分界八点零归大阶`() {
        assertEquals(StepLevel.LARGE, levelOf(8.0))
    }

    @Test
    fun `分界十五点零归超阶`() {
        assertEquals(StepLevel.OVER, levelOf(15.0))
    }

    @Test
    fun `零点九九九仍归轻阶`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.999))
    }

    @Test
    fun `载重 NaN 判 E_NAN`() {
        assertEquals(StepErrorCode.E_NAN, failureCodeOf(Double.NaN))
    }

    @Test
    fun `载重无穷判 E_INFINITE`() {
        assertEquals(StepErrorCode.E_INFINITE, failureCodeOf(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `负载重判 E_NEGATIVE`() {
        assertEquals(StepErrorCode.E_NEGATIVE, failureCodeOf(-0.5))
    }

    @Test
    fun `重复落阶幂等一致`() {
        val first = AxleStepHost.classify(5.0)
        val second = AxleStepHost.classify(5.0)
        assertEquals(first::class, second::class)
        val a = (first as StepResult.Success).stats
        val b = (second as StepResult.Success).stats
        assertTrue(a.sameRank(b))
    }

    @Test
    fun `零载重归轻阶下界闭`() {
        assertEquals(StepLevel.LIGHT, levelOf(0.0))
    }

    @Test
    fun `失败分支返回确定非法对象`() {
        val result = AxleStepHost.classify(-1.0)
        val failure = result as StepResult.Failure
        assertTrue(failure.check.code != StepErrorCode.OK)
        assertTrue(failure.check.message.isNotEmpty())
    }

    @Test
    fun `阶序号与枚举序号一致`() {
        val stats = (AxleStepHost.classify(5.0) as StepResult.Success).stats
        assertEquals(StepLevel.HEAVY.rank, stats.rank)
    }

    @Test
    fun `分界点探测命中与不命中`() {
        assertTrue(AxleStepHost.isAtBoundary(3.0))
        assertFalse(AxleStepHost.isAtBoundary(2.0))
    }

    @Test
    fun `合法阶数固定五档`() {
        assertEquals(5, AxleStepHost.legalLevelCount())
    }
}
