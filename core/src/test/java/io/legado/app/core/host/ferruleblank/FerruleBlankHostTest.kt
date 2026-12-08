package io.legado.app.core.host.ferruleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：覆盖空杖身、零杖径、负杖长、全 NaN、极巨、极微六类案例，
 * 外加正常输入、幂等、兜底标记、判定优先级、空态汇总与恢复值区间校验。
 * 所有案例都必须返回确定对象：测试中不捕获异常，若处理器抛错即用例直接失败。
 */
class FerruleBlankHostTest {

    @Test
    fun `空杖身回落默认杖`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(null, null, null))
        assertEquals(FerruleBlankCodes.CASE_EMPTY, r.caseCode)
        assertNotNull(r.recoveredLengthM)
        assertTrue(r.fallback)
    }

    @Test
    fun `零杖径案例杖径回落默认值`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(0.9, 0.0, 12.0))
        assertEquals(FerruleBlankCodes.CASE_ZERO_DIAMETER, r.caseCode)
        assertEquals(FerruleBlankLimits.FALLBACK_DIAMETER_M, r.recoveredDiameterM, 1e-12)
    }

    @Test
    fun `负杖长案例长度回落默认值`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(-0.5, 0.024, 12.0))
        assertEquals(FerruleBlankCodes.CASE_NEGATIVE_LENGTH, r.caseCode)
        assertEquals(FerruleBlankLimits.FALLBACK_LENGTH_M, r.recoveredLengthM, 1e-12)
    }

    @Test
    fun `参数全 NaN 三项回落默认值`() {
        val r = FerruleBlankHost.dispatch(
            FerruleBlankInput(Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(FerruleBlankCodes.CASE_ALL_NAN, r.caseCode)
        assertEquals(FerruleBlankLimits.FALLBACK_LENGTH_M, r.recoveredLengthM, 1e-12)
        assertEquals(FerruleBlankLimits.FALLBACK_DIAMETER_M, r.recoveredDiameterM, 1e-12)
        assertEquals(FerruleBlankLimits.FALLBACK_MODULUS_GPA, r.recoveredModulusGpa, 1e-12)
    }

    @Test
    fun `极巨输入钳到上限`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(3.0, 0.1, 300.0))
        assertEquals(FerruleBlankCodes.CASE_EXTREME_LARGE, r.caseCode)
        assertEquals(FerruleBlankLimits.MAX_LENGTH_M, r.recoveredLengthM, 1e-12)
        assertEquals(FerruleBlankLimits.MAX_DIAMETER_M, r.recoveredDiameterM, 1e-12)
        assertEquals(FerruleBlankLimits.MAX_MODULUS_GPA, r.recoveredModulusGpa, 1e-12)
    }

    @Test
    fun `极微输入钳到下限`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(0.01, 0.001, 0.2))
        assertEquals(FerruleBlankCodes.CASE_EXTREME_SMALL, r.caseCode)
        assertEquals(FerruleBlankLimits.MIN_LENGTH_M, r.recoveredLengthM, 1e-12)
        assertEquals(FerruleBlankLimits.MIN_DIAMETER_M, r.recoveredDiameterM, 1e-12)
        assertEquals(FerruleBlankLimits.MIN_MODULUS_GPA, r.recoveredModulusGpa, 1e-12)
    }

    @Test
    fun `六个显式处理器均返回非空对象`() {
        assertNotNull(FerruleBlankHost.handleEmptyStaff())
        assertNotNull(FerruleBlankHost.handleZeroDiameter(0.9, 12.0))
        assertNotNull(FerruleBlankHost.handleNegativeLength(0.024, 12.0))
        assertNotNull(FerruleBlankHost.handleAllNaN())
        assertNotNull(FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0))
        assertNotNull(FerruleBlankHost.handleExtremeSmall(0.01, 0.001, 0.2))
    }

    @Test
    fun `合法输入原样保留且不标兜底`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(0.9, 0.024, 12.0))
        assertEquals(FerruleBlankCodes.CASE_OK, r.caseCode)
        assertFalse(r.fallback)
        assertEquals(0.9, r.recoveredLengthM, 1e-12)
    }

    @Test
    fun `同一输入两次分流结果一致（幂等）`() {
        val input = FerruleBlankInput(3.0, 0.1, 300.0)
        assertEquals(FerruleBlankHost.dispatch(input).caseCode, FerruleBlankHost.dispatch(input).caseCode)
    }

    @Test
    fun `兜底案例 fallback 标记为真`() {
        val cases = listOf(
            FerruleBlankHost.handleEmptyStaff(),
            FerruleBlankHost.handleZeroDiameter(0.9, 12.0),
            FerruleBlankHost.handleNegativeLength(0.024, 12.0),
            FerruleBlankHost.handleAllNaN(),
            FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0),
            FerruleBlankHost.handleExtremeSmall(0.01, 0.001, 0.2)
        )
        assertTrue(cases.all { it.fallback })
    }

    @Test
    fun `同时超上限与低于下限时优先判极巨`() {
        val r = FerruleBlankHost.dispatch(FerruleBlankInput(3.0, 0.001, 12.0))
        assertEquals(FerruleBlankCodes.CASE_EXTREME_LARGE, r.caseCode)
    }

    @Test
    fun `批次案例计数按固定顺序对齐`() {
        val results = listOf(
            FerruleBlankHost.handleEmptyStaff(),
            FerruleBlankHost.handleZeroDiameter(0.9, 12.0),
            FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0),
            FerruleBlankHost.dispatch(FerruleBlankInput(0.9, 0.024, 12.0))
        )
        val s = FerruleBlankStats.summarize(results)
        assertEquals(4, s.total)
        assertEquals(listOf(1, 1, 0, 0, 1, 0, 1), s.caseCounts)
        assertEquals(3, s.fallbackCount)
    }

    @Test
    fun `兜底案例处置口径文案非空`() {
        val r = FerruleBlankHost.handleAllNaN()
        assertTrue(r.policyNote.isNotEmpty())
    }

    @Test
    fun `有效恢复条目平均杖长落在限值区间内`() {
        val results = listOf(
            FerruleBlankHost.handleEmptyStaff(),
            FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0)
        )
        val s = FerruleBlankStats.summarize(results)
        assertTrue(s.avgRecoveredLengthM >= FerruleBlankLimits.MIN_LENGTH_M)
        assertTrue(s.avgRecoveredLengthM <= FerruleBlankLimits.MAX_LENGTH_M)
    }

    @Test
    fun `空批次汇总为全零确定对象`() {
        val s = FerruleBlankStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.coveredCases)
        assertTrue(s.allRecoveredValid)
    }

    @Test
    fun `所有恢复值均落在限值区间内`() {
        val results = listOf(
            FerruleBlankHost.handleEmptyStaff(),
            FerruleBlankHost.handleZeroDiameter(0.9, 12.0),
            FerruleBlankHost.handleNegativeLength(0.024, 12.0),
            FerruleBlankHost.handleAllNaN(),
            FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0),
            FerruleBlankHost.handleExtremeSmall(0.01, 0.001, 0.2)
        )
        val s = FerruleBlankStats.summarize(results)
        assertTrue(s.allRecoveredValid)
    }

    @Test
    fun `完整度按有限项占比默认杖同源恢复值有效`() {
        val ok = FerruleBlankHost.dispatch(FerruleBlankInput(0.9, 0.024, 12.0))
        assertEquals(1.0, ok.completeness, 1e-12)
        val zero = FerruleBlankHost.handleZeroDiameter(0.9, 12.0)
        assertEquals(2.0 / 3.0, zero.completeness, 1e-12)
        assertEquals(FerruleBlankHost.handleEmptyStaff().caseCode, FerruleBlankHost.defaultStaff().caseCode)
        assertTrue(FerruleBlankHost.isRecoveredValid(ok))
    }

    @Test
    fun `批次兜底占比完整度覆盖度与平均杖长`() {
        val results = listOf(
            FerruleBlankHost.handleEmptyStaff(),
            FerruleBlankHost.handleZeroDiameter(0.9, 12.0),
            FerruleBlankHost.handleExtremeLarge(3.0, 0.1, 300.0),
            FerruleBlankHost.dispatch(FerruleBlankInput(0.9, 0.024, 12.0))
        )
        val s = FerruleBlankStats.summarize(results)
        assertEquals(0.75, s.fallbackRate, 1e-12)
        assertEquals(4, s.coveredCases)
        assertEquals(0, s.invalidRecoveryCount)
        assertEquals(0.666667, s.avgCompleteness, 1e-6)
        assertEquals(1.175, s.avgRecoveredLengthM, 1e-12)
    }
}
