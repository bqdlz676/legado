package io.legado.app.core.host.bronzemirrorform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镜形评估 Host 测试。
 * 覆盖：正常几何、边界 0/1/极大/极微、非法入参、幂等、空态；
 * 断言口径与 Host 计算口径一一对应，避免测试自造公式。
 */
class MirrorFormHostTest {

    private val host = MirrorFormHost()

    @Test
    fun evaluate_validInput_returnsOk() {
        val model = host.evaluate(200.0, 1000.0, 8.0)
        assertEquals(FormCode.OK, model.errorCode)
        assertTrue(model.isValid)
        assertNotNull(model.note)
    }

    @Test
    fun fNumber_equalsRadiusOverTwoTimesDiameter() {
        // 球面镜焦距 R/2，焦比 f/D = R/(2D)；用确定性数值反推公式是否落实。
        val model = host.evaluate(200.0, 1000.0, 8.0)
        val expected = 1000.0 / (2.0 * 200.0)
        assertEquals(expected, model.fNumber, 1e-9)
    }

    @Test
    fun geometricArea_matchesCircleFormula() {
        val model = host.evaluate(200.0, 1000.0, 8.0)
        val expected = Math.PI * 100.0 * 100.0
        assertEquals(expected, model.geometricAreaMm2, 1e-6)
    }

    @Test
    fun effectiveArea_noGreaterThanGeometric() {
        val model = host.evaluate(200.0, 1000.0, 8.0)
        assertTrue(model.effectiveAreaMm2 <= model.geometricAreaMm2 + 1e-9)
    }

    @Test
    fun deformationRate_withinZeroOne() {
        val model = host.evaluate(120.0, 600.0, 4.0)
        assertTrue(model.deformationRate >= 0.0)
        assertTrue(model.deformationRate <= 1.0)
    }

    @Test
    fun zeroDiameter_returnsEmptyDimension_noThrow() {
        val model = host.evaluate(0.0, 1000.0, 8.0)
        assertEquals(FormCode.EMPTY_DIMENSION, model.errorCode)
        assertTrue(!model.isValid)
    }

    @Test
    fun negativeDiameter_returnsNonPositive() {
        val model = host.evaluate(-5.0, 1000.0, 8.0)
        assertEquals(FormCode.NONPOSITIVE_DIAMETER, model.errorCode)
    }

    @Test
    fun zeroRadius_returnsNonPositiveRadius() {
        val model = host.evaluate(200.0, 0.0, 8.0)
        assertEquals(FormCode.NONPOSITIVE_RADIUS, model.errorCode)
    }

    @Test
    fun negativeThickness_returnsNonPositiveThickness() {
        val model = host.evaluate(200.0, 1000.0, -1.0)
        assertEquals(FormCode.NONPOSITIVE_THICKNESS, model.errorCode)
    }

    @Test
    fun NaN_input_returnsNanCode_noThrow() {
        val model = host.evaluate(Double.NaN, 1000.0, 8.0)
        assertEquals(FormCode.NAN_INPUT, model.errorCode)
    }

    @Test
    fun extremeLargeDiameter_outOfRange() {
        val model = host.evaluate(6000.0, 1000.0, 8.0)
        assertEquals(FormCode.OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun extremeSmallDiameter_outOfRange() {
        val model = host.evaluate(0.01, 1000.0, 8.0)
        assertEquals(FormCode.OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun evaluate_isIdempotent() {
        // 同一入参连续两次评估结果应完全相等：Host 不持有可变状态。
        val first = host.evaluate(160.0, 800.0, 6.0)
        val second = host.evaluate(160.0, 800.0, 6.0)
        assertEquals(first, second)
    }

    @Test
    fun emptyBatch_returnsEmptyList() {
        val result = host.evaluateAll(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun thinnerMirror_hasHigherDeformation() {
        // 口径与半径固定时，厚度越薄形变率越高：校验形变公式的单调性方向。
        const val d = 200.0
        const val r = 1000.0
        val thick = host.evaluate(d, r, 8.0)
        val thin = host.evaluate(d, r, 2.0)
        assertTrue(thin.deformationRate > thick.deformationRate)
    }

    @Test
    fun invalidModel_isNotValidAndZeroed() {
        val model = host.evaluate(-1.0, -1.0, -1.0)
        assertTrue(!model.isValid)
        assertEquals(0.0, model.fNumber, 1e-9)
        assertEquals(0.0, model.effectiveAreaMm2, 1e-9)
    }
}
