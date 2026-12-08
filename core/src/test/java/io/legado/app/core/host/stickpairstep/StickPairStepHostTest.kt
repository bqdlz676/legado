package io.legado.app.core.host.stickpairstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配双分阶单测。
 * 覆盖：五阶落位、四个边界归属（归低阶）、非法入参、NaN/负值、幂等、空态、分布汇总。
 */
class StickPairStepHostTest {

    @Test
    fun `小差值落断料阶`() {
        val r = StickPairStepHost.classify(5.0, 4.9)
        assertEquals(StepCode.OK, r.code)
        assertEquals(1, r.stageIndex)
        assertEquals("断料", r.stageName)
    }

    @Test
    fun `边界零点二零归断料低阶`() {
        val r = StickPairStepHost.classify(5.20, 5.00)
        assertEquals(1, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `刚过零点二零落削头阶`() {
        val r = StickPairStepHost.classify(5.21, 5.00)
        assertEquals(2, r.stageIndex)
        assertEquals("削头", r.stageName)
    }

    @Test
    fun `边界零点六零归削头低阶`() {
        val r = StickPairStepHost.classify(5.60, 5.00)
        assertEquals(2, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `刚过零点六零落磨圆阶`() {
        val r = StickPairStepHost.classify(5.61, 5.00)
        assertEquals(3, r.stageIndex)
        assertEquals("磨圆", r.stageName)
    }

    @Test
    fun `边界一点二零归磨圆低阶`() {
        val r = StickPairStepHost.classify(6.20, 5.00)
        assertEquals(3, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `刚过一点二零落上漆阶`() {
        val r = StickPairStepHost.classify(6.21, 5.00)
        assertEquals(4, r.stageIndex)
        assertEquals("上漆", r.stageName)
    }

    @Test
    fun `边界二点零零归上漆低阶`() {
        val r = StickPairStepHost.classify(7.00, 5.00)
        assertEquals(4, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `刚过二点零零落配双阶`() {
        val r = StickPairStepHost.classify(7.01, 5.00)
        assertEquals(5, r.stageIndex)
        assertEquals("配双", r.stageName)
    }

    @Test
    fun `头尾相等差值为零落断料阶`() {
        val r = StickPairStepHost.classify(5.0, 5.0)
        assertEquals(1, r.stageIndex)
        assertEquals(0.0, r.deltaMm, 1e-9)
    }

    @Test
    fun `负头径报错不抛异常`() {
        val r = StickPairStepHost.classify(-1.0, 2.0)
        assertEquals(StepCode.ERR_NEGATIVE, r.code)
        assertEquals(0, r.stageIndex)
    }

    @Test
    fun `尾径大于头径报错`() {
        val r = StickPairStepHost.classify(3.0, 4.0)
        assertEquals(StepCode.ERR_ORDER, r.code)
    }

    @Test
    fun `NaN 入参报错不抛异常`() {
        val r = StickPairStepHost.classify(Double.NaN, 2.0)
        assertEquals(StepCode.ERR_NAN, r.code)
    }

    @Test
    fun `同一入参两次结果一致幂等`() {
        val first = StickPairStepHost.classify(6.21, 5.0)
        val second = StickPairStepHost.classify(6.21, 5.0)
        assertEquals(first, second)
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = StickPairStepStats.summarize(emptyList())
        assertEquals(0, s.validCount)
        assertEquals(0.0, s.avgDeltaMm, 1e-9)
        assertEquals(0, StickPairStepStats.countOf(s, 3))
    }

    @Test
    fun `汇总分布按阶计数且错误件单列`() {
        val a = StickPairStepHost.classify(5.0, 4.9)
        val b = StickPairStepHost.classify(7.01, 5.0)
        val bad = StickPairStepHost.classify(-1.0, 2.0)
        val s = StickPairStepStats.summarize(listOf(a, b, bad))
        assertEquals(2, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, StickPairStepStats.countOf(s, 1))
        assertEquals(1, StickPairStepStats.countOf(s, 5))
        assertEquals(0.5, s.distribution[1], 1e-9)
    }

    // 主路径：头尾径均为 0.0 压在下限等号，非负且次序成立，落断料、差值 0。
    @Test
    fun `zero diameters equal accepted lower bound`() {
        val r = StickPairStepHost.classify(0.0, 0.0)
        assertEquals(StepCode.OK, r.code)
        assertEquals(1, r.stageIndex)
        assertEquals(0.0, r.deltaMm, 1e-9)
    }

    // 边界：尾径 0.0、头径为正，次序等号合法不报错，差值 5.0 落配双阶。
    @Test
    fun `tail zero valid order falls paired stage`() {
        val r = StickPairStepHost.classify(5.0, 0.0)
        assertEquals(StepCode.OK, r.code)
        assertEquals(5, r.stageIndex)
        assertEquals(5.0, r.deltaMm, 1e-9)
    }

    // 负向保护：双 +Inf 过 NaN/负值/次序校验，相减得 NaN；NaN 只进相等比较与落阶，不进乘法链。
    @Test
    fun `双 Inf 头尾径差值为 NaN 落开口阶不传染不抛异常`() {
        val r = StickPairStepHost.classify(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY)
        assertEquals(StepCode.OK, r.code)
        assertTrue(r.deltaMm.isNaN())
        assertFalse(r.boundaryHit)
        assertEquals(5, r.stageIndex)
    }
}
