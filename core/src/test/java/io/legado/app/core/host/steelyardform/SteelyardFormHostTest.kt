package io.legado.app.core.host.steelyardform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SteelyardFormHost 单元测试：覆盖正常路径、边界（0/1/极大/NaN）、
 * 非法入参、幂等、空态统计。JUnit4。
 */
class SteelyardFormHostTest {

    private val host = SteelyardFormHost()

    /** 合法输入：臂长、砣位、格数、每格值均在区间内，应通过校验。 */
    @Test
    fun legalInputShouldPass() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.8, divisions = 50, divisionValue = 2.0)
        val result = host.evaluate(input)
        assertTrue(result.ok)
        assertEquals(SteelyardFormCode.OK.code, result.code)
    }

    /** 量程公式：满格格数 × 每格值 × 砣位行程比例。 */
    @Test
    fun rangeMaxFollowsFormula() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.5, divisions = 40, divisionValue = 3.0)
        val result = host.evaluate(input)
        assertEquals(60.0, result.rangeMax, 1e-9)
    }

    /** 最小分度值直接取每格标称值。 */
    @Test
    fun minDivisionEqualsDivisionValue() {
        val input = SteelyardFormInput(armLength = 80.0, poisePosition = 0.9, divisions = 20, divisionValue = 1.25)
        val result = host.evaluate(input)
        assertEquals(1.25, result.minDivision, 1e-9)
    }

    /** 相对误差必须为有限非负值，并截断在 1 以内。 */
    @Test
    fun relativeErrorIsFiniteAndNonNegative() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.7, divisions = 30, divisionValue = 5.0)
        val result = host.evaluate(input)
        assertTrue(result.relativeError >= 0.0)
        assertTrue(result.relativeError <= 1.0)
        assertTrue(result.relativeError.isFinite())
    }

    /** 边界：臂长为零，判臂长非正。 */
    @Test
    fun zeroArmLengthRejected() {
        val input = SteelyardFormInput(armLength = 0.0, poisePosition = 0.8, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertFalse(result.ok)
        assertEquals(SteelyardFormCode.ERR_ARM_NONPOSITIVE.code, result.code)
    }

    /** 边界：臂长为负，同码拦截。 */
    @Test
    fun negativeArmLengthRejected() {
        val input = SteelyardFormInput(armLength = -5.0, poisePosition = 0.8, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_ARM_NONPOSITIVE.code, result.code)
    }

    /** 边界：砣位为零，砣无滑动空间。 */
    @Test
    fun zeroPoiseRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.0, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_POISE_OUT_OF_RANGE.code, result.code)
    }

    /** 边界：砣位大于 1，砣滑出秤尾。 */
    @Test
    fun poiseOverOneRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 1.2, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_POISE_OUT_OF_RANGE.code, result.code)
    }

    /** 砣位等于 1 是上界含点，应判合法。 */
    @Test
    fun poiseExactlyOneAccepted() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 1.0, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertTrue(result.ok)
    }

    /** 格数为零，刻度不存在。 */
    @Test
    fun zeroDivisionsRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.8, divisions = 0, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_DIVISIONS_INVALID.code, result.code)
    }

    /** 格数为负，同码拦截。 */
    @Test
    fun negativeDivisionsRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.8, divisions = -3, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_DIVISIONS_INVALID.code, result.code)
    }

    /** 每格标称值为零，分度值无意义。 */
    @Test
    fun zeroDivisionValueRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = 0.8, divisions = 10, divisionValue = 0.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_DIVISION_VALUE_NONPOSITIVE.code, result.code)
    }

    /** 非法浮点：臂长 NaN，先行拦截为浮点错误。 */
    @Test
    fun nanArmLengthRejected() {
        val input = SteelyardFormInput(armLength = Double.NaN, poisePosition = 0.8, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_NAN.code, result.code)
    }

    /** 非法浮点：砣位正无穷，先行拦截。 */
    @Test
    fun infinitePoiseRejected() {
        val input = SteelyardFormInput(armLength = 100.0, poisePosition = Double.POSITIVE_INFINITY, divisions = 10, divisionValue = 1.0)
        val result = host.evaluate(input)
        assertEquals(SteelyardFormCode.ERR_NAN.code, result.code)
    }

    /** 错误条目量测字段回落零值，且结果对象本身非 null。 */
    @Test
    fun errorResultFieldsAreZeroedAndNonNull() {
        val input = SteelyardFormInput(armLength = 0.0, poisePosition = 0.0, divisions = 0, divisionValue = -1.0)
        val result = host.evaluate(input)
        assertFalse(result.ok)
        assertEquals(0.0, result.rangeMax, 1e-9)
        assertEquals(0.0, result.minDivision, 1e-9)
        assertEquals(0.0, result.relativeError, 1e-9)
        assertTrue(result.message.isNotEmpty())
    }

    /** 幂等：同一输入核算两次，量测字段与错误码一致。 */
    @Test
    fun evaluateIsIdempotent() {
        val input = SteelyardFormInput(armLength = 60.0, poisePosition = 0.6, divisions = 25, divisionValue = 2.5)
        assertTrue(host.sameInputTwice(input))
    }

    /** 统计：记录两条通过条目，通过率与均值口径正确。 */
    @Test
    fun statsRecordOkEntries() {
        val stats = SteelyardFormStats()
        val a = host.evaluate(SteelyardFormInput(100.0, 0.8, 40, 2.0))
        val b = host.evaluate(SteelyardFormInput(80.0, 0.6, 20, 1.0))
        stats.recordAll(listOf(a, b))
        val snap = stats.snapshot()
        assertEquals(2, snap.total)
        assertEquals(2, snap.okCount)
        assertEquals(0, snap.errorCount)
        assertEquals(1.0, snap.passRate, 1e-9)
    }

    /** 空态：无记录时统计快照各项回落零值，不出现除零结果。 */
    @Test
    fun statsEmptyStateZeros() {
        val stats = SteelyardFormStats()
        val snap = stats.snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, snap.passRate, 1e-9)
        assertEquals(0.0, snap.averageRelativeError, 1e-9)
        assertEquals(0.0, snap.minRelativeError, 1e-9)
        assertEquals(0.0, snap.maxRelativeError, 1e-9)
    }

    /** 错误分布：记录一条错误条目，对应错误码计数为 1。 */
    @Test
    fun statsTrackErrorCode() {
        val stats = SteelyardFormStats()
        val bad = host.evaluate(SteelyardFormInput(-1.0, 0.8, 10, 1.0))
        stats.record(bad)
        assertEquals(1, stats.errorCountOf(SteelyardFormCode.ERR_ARM_NONPOSITIVE.code))
        assertEquals(1, stats.snapshot().errorCount)
    }

    /** 评级：细档器具相对误差应落在细档。 */
    @Test
    fun gradeOfFineInstrument() {
        val input = SteelyardFormInput(100.0, 1.0, 1000, 0.001)
        val result = host.evaluate(input)
        assertEquals("细", host.gradeOf(result))
    }
}
