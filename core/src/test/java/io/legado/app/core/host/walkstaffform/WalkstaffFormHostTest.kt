package io.legado.app.core.host.walkstaffform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杖身形制测试：覆盖正常核算、边界零值/NaN/越界、幂等、空态汇总与弱杖计数。
 * 数值断言只看符号、比例与单调性，不绑死具体浮点，避免材料常数微调导致误红。
 */
class WalkstaffFormHostTest {

    private fun sample(length: Double = 0.9, diameter: Double = 0.024, modulus: Double = 12.0) =
        WalkstaffFormInput(length, diameter, modulus)

    @Test
    fun `正常输入返回 OK 码`() {
        val r = WalkstaffFormHost.evaluate(sample())
        assertEquals(WalkstaffFormCodes.OK, r.code)
    }

    @Test
    fun `临界屈曲载荷为正`() {
        val r = WalkstaffFormHost.evaluate(sample())
        assertTrue(r.criticalBucklingN > 0.0)
    }

    @Test
    fun `安全承重等于临界载荷除以安全系数`() {
        val r = WalkstaffFormHost.evaluate(sample())
        val expected = r.criticalBucklingN / WalkstaffFormLimits.SAFETY_FACTOR
        assertEquals(expected, r.safetyLoadN, 1e-9)
    }

    @Test
    fun `单位力摆幅为正`() {
        val r = WalkstaffFormHost.evaluate(sample())
        assertTrue(r.swayPerNewtonMm > 0.0)
    }

    @Test
    fun `零杖长返回错误码且不抛异常`() {
        val r = WalkstaffFormHost.evaluate(sample(length = 0.0))
        assertEquals(WalkstaffFormCodes.ERR_ZERO_LENGTH, r.code)
    }

    @Test
    fun `零杖径返回错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(diameter = 0.0))
        assertEquals(WalkstaffFormCodes.ERR_ZERO_DIAMETER, r.code)
    }

    @Test
    fun `零模量返回错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(modulus = 0.0))
        assertEquals(WalkstaffFormCodes.ERR_ZERO_MODULUS, r.code)
    }

    @Test
    fun `NaN 长度返回错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(length = Double.NaN))
        assertEquals(WalkstaffFormCodes.ERR_NAN, r.code)
    }

    @Test
    fun `超长杖返回越界错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(length = 3.0))
        assertEquals(WalkstaffFormCodes.ERR_OUT_OF_RANGE, r.code)
    }

    @Test
    fun `过细杖返回越界错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(diameter = 0.002))
        assertEquals(WalkstaffFormCodes.ERR_OUT_OF_RANGE, r.code)
    }

    @Test
    fun `模量超上限返回越界错误码`() {
        val r = WalkstaffFormHost.evaluate(sample(modulus = 300.0))
        assertEquals(WalkstaffFormCodes.ERR_OUT_OF_RANGE, r.code)
    }

    @Test
    fun `登记材质模量落在离散带内判相符`() {
        val r = WalkstaffFormHost.evaluate(
            WalkstaffFormInput(0.9, 0.024, 12.0, "硬木", null)
        )
        assertTrue(r.materialMatched)
    }

    @Test
    fun `未登记材质不判相符`() {
        val r = WalkstaffFormHost.evaluate(
            WalkstaffFormInput(0.9, 0.024, 12.0, "未知木", null)
        )
        assertTrue(!r.materialMatched)
    }

    @Test
    fun `端部约束标签随输入保留`() {
        val r = WalkstaffFormHost.evaluate(
            WalkstaffFormInput(0.9, 0.024, 12.0, null, "一端固定一端铰支")
        )
        assertEquals("一端固定一端铰支", r.endConditionLabel)
    }

    @Test
    fun `长细比与回转半径为正`() {
        val r = WalkstaffFormHost.evaluate(sample())
        assertTrue(r.slendernessRatio > 0.0)
        assertTrue(r.radiusOfGyrationM > 0.0)
    }

    @Test
    fun `同批次重复核算结果一致（幂等）`() {
        val first = WalkstaffFormHost.evaluate(sample())
        val second = WalkstaffFormHost.evaluate(sample())
        assertEquals(first.criticalBucklingN, second.criticalBucklingN, 1e-12)
        assertEquals(first.safetyLoadN, second.safetyLoadN, 1e-12)
        assertEquals(first.swayPerNewtonMm, second.swayPerNewtonMm, 1e-12)
    }

    @Test
    fun `空批次汇总为全零确定对象`() {
        val s = WalkstaffFormStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.okCount)
        assertEquals(0.0, s.avgSafetyLoadN, 1e-12)
        assertEquals(0.0, s.avgSwayMmPerN, 1e-12)
    }

    @Test
    fun `弱杖计数按安全承重阈值标记`() {
        val weak = WalkstaffFormResult(
            WalkstaffFormCodes.OK, 300.0, 90.0, 2.0, 120.0, 0.008, false, "两端铰支", 0.0, ""
        )
        val strong = WalkstaffFormResult(
            WalkstaffFormCodes.OK, 900.0, 300.0, 1.0, 150.0, 0.010, true, "两端铰支", 0.0, ""
        )
        val s = WalkstaffFormStats.summarize(listOf(weak, strong))
        assertEquals(1, s.weakCount)
        assertEquals(2, s.okCount)
    }

    @Test
    fun `同长同材细径杖摆幅大于粗径杖`() {
        val thin = WalkstaffFormHost.evaluate(sample(diameter = 0.016))
        val thick = WalkstaffFormHost.evaluate(sample(diameter = 0.032))
        assertTrue(thin.swayPerNewtonMm > thick.swayPerNewtonMm)
    }

    @Test
    fun `非法入参数值字段回零且不含 NaN`() {
        val r = WalkstaffFormHost.evaluate(sample(length = Double.NaN))
        assertEquals(0.0, r.criticalBucklingN, 1e-12)
        assertEquals(0.0, r.safetyLoadN, 1e-12)
        assertEquals(0.0, r.swayPerNewtonMm, 1e-12)
        assertTrue(!r.safetyLoadN.isNaN())
    }

    @Test
    fun `summarize counts error entries separately`() {
        val ok = WalkstaffFormHost.evaluate(sample())
        val bad = WalkstaffFormHost.evaluate(sample(length = 0.0))
        val s = WalkstaffFormStats.summarize(listOf(ok, bad))
        assertEquals(2, s.total)
        assertEquals(1, s.okCount)
        assertEquals(1, s.errorCount)
    }

    @Test
    fun `summarize matched material count and rate`() {
        val matched = WalkstaffFormResult(
            WalkstaffFormCodes.OK, 300.0, 200.0, 1.0, 120.0, 0.008, true, "两端铰支", 0.0, ""
        )
        val s = WalkstaffFormStats.summarize(listOf(matched))
        assertEquals(1, s.matchedMaterialCount)
        assertEquals(1.0, s.matchedRate, 1e-9)
    }

    @Test
    fun `invalid result leaves material unmatched and label empty`() {
        val r = WalkstaffFormHost.evaluate(sample(diameter = 0.0))
        assertTrue(!r.materialMatched)
        assertEquals("", r.endConditionLabel)
    }

    @Test
    fun `empty batch rates are zero`() {
        val s = WalkstaffFormStats.summarize(emptyList())
        assertEquals(0.0, s.matchedRate, 1e-12)
        assertEquals(0.0, s.shortColumnRate, 1e-12)
    }
}
