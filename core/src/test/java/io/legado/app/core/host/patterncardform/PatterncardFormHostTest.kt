package io.legado.app.core.host.patterncardform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 花板形制层单测：覆盖正常、边界、非法入参、幂等与空态；全程断言不抛异常。 */
class PatterncardFormHostTest {

    private val host = PatterncardFormHost()
    private val stats = PatterncardFormStats()

    @Test
    fun `合法输入返回可计算状态`() {
        val r = host.evaluate(PatterncardFormInput(holes = 24, length = 120.0, thickness = 6.0))
        assertEquals(FORM_OK, r.errorCode)
        assertTrue(r.message.isNotBlank())
    }

    @Test
    fun `单板纹样数等于有效孔数`() {
        val r = host.evaluate(PatterncardFormInput(holes = 36, length = 100.0, thickness = 5.0))
        assertEquals(36, r.patternCount)
    }

    @Test
    fun `板厚越大刚度越高`() {
        val thin = host.evaluate(PatterncardFormInput(20, 100.0, 2.0))
        val thick = host.evaluate(PatterncardFormInput(20, 100.0, 8.0))
        assertTrue(thick.stiffness > thin.stiffness)
    }

    @Test
    fun `板长为零返回错误码且不抛异常`() {
        val r = host.evaluate(PatterncardFormInput(20, 0.0, 5.0))
        assertEquals(FORM_ERR_LENGTH, r.errorCode)
        assertEquals(0.0, r.stiffness, 0.0)
    }

    @Test
    fun `板长为负返回长度错误码`() {
        val r = host.evaluate(PatterncardFormInput(20, -12.0, 5.0))
        assertEquals(FORM_ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `孔数为负返回孔数错误码`() {
        val r = host.evaluate(PatterncardFormInput(-3, 100.0, 5.0))
        assertEquals(FORM_ERR_HOLES, r.errorCode)
    }

    @Test
    fun `板厚为负返回厚度错误码`() {
        val r = host.evaluate(PatterncardFormInput(20, 100.0, -2.0))
        assertEquals(FORM_ERR_THICKNESS, r.errorCode)
    }

    @Test
    fun `板长 NaN 返回长度错误码`() {
        val r = host.evaluate(PatterncardFormInput(20, Double.NaN, 5.0))
        assertEquals(FORM_ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `板厚无穷大返回厚度错误码`() {
        val r = host.evaluate(PatterncardFormInput(20, 100.0, Double.POSITIVE_INFINITY))
        assertTrue(r.errorCode != FORM_OK)
    }

    @Test
    fun `板长极短仍出有限值不除零`() {
        val r = host.evaluate(PatterncardFormInput(10, 1.0, 0.1))
        assertTrue(r.stiffness.isFinite())
        assertTrue(r.swapSeconds.isFinite())
    }

    @Test
    fun `同一输入两次计算结果一致幂等`() {
        val input = PatterncardFormInput(28, 90.0, 4.5)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first, second)
    }

    @Test
    fun `空列表汇总不崩溃且全零`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.avgPatterns, 0.0)
    }

    @Test
    fun `孔数超上限返回越界错误码`() {
        val r = host.evaluate(PatterncardFormInput(20000, 100.0, 5.0))
        assertEquals(FORM_ERR_OVERSIZE, r.errorCode)
    }

    @Test
    fun `合法结果三个数值均为有限值`() {
        val r = host.evaluate(PatterncardFormInput(40, 150.0, 7.0))
        assertTrue(r.stiffness.isFinite())
        assertTrue(r.swapSeconds.isFinite())
        assertTrue(r.patternCount >= 0)
    }

    @Test
    fun `孔数越多换板耗时越长`() {
        val few = host.evaluate(PatterncardFormInput(10, 100.0, 5.0))
        val many = host.evaluate(PatterncardFormInput(60, 100.0, 5.0))
        assertTrue(many.swapSeconds > few.swapSeconds)
    }

    @Test
    fun `汇总把非法板单列不计入有效均值`() {
        val good = host.evaluate(PatterncardFormInput(30, 100.0, 5.0))
        val bad = host.evaluate(PatterncardFormInput(-1, 100.0, 5.0))
        val summary = stats.summarize(listOf(good, bad))
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.errorCount)
    }

    @Test
    fun `batch validate and capacity margin`() {
        val inputs = listOf(
            PatterncardFormInput(24, 120.0, 6.0),
            PatterncardFormInput(36, 100.0, 5.0)
        )
        val outs = host.evaluateAll(inputs)
        assertEquals(2, outs.size)
        assertEquals(FORM_OK, host.validateCode(inputs[0]))
        assertEquals(FORM_ERR_HOLES, host.validateCode(PatterncardFormInput(-3, 100.0, 5.0)))
        assertEquals(9976, host.holeCapacityMargin(PatterncardFormInput(24, 120.0, 6.0)))
    }

    @Test
    fun `derived values grades and swap`() {
        val r = host.evaluate(PatterncardFormInput(24, 120.0, 6.0))
        assertEquals(0.2, r.holeDensity, 1e-9)
        assertEquals(14.4, r.boardWeight, 1e-9)
        assertEquals(0.062, r.stiffness, 1e-6)
        assertEquals(StiffnessGrade.SOFT, r.stiffnessGrade)
        assertEquals(1.78, r.swapSeconds, 1e-6)
        assertEquals(SwapGrade.FAST, r.swapGrade)
    }
}
