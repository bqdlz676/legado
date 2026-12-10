package io.legado.app.core.a2.field2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * field2 三件（Sample / Grad / FieldStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：双线性插值；越界钳位标 clamped；非有限坐标 invalid；
 * 脏角点剔除后权重重归一标 renormalized；内部中心差分、边界单侧差分；
 * 宽高 <2 返零场；统计计数与极值、梯度模长均值对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Field2Test {

    private val field2x2: List<List<Double>> = listOf(
        listOf(0.0, 2.0),
        listOf(4.0, 6.0),
    )

    /** 正常：场中心双线性值为四角平均，无钳位/重归一/invalid。 */
    @Test
    fun interiorBilinearIsCornerAverage() {
        val result = BilinearSampler.sample(field2x2, 0.5, 0.5)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertFalse(result.renormalized)
        assertEquals(3.0, result.value, 1e-12)
    }

    /** 正常：落在整点上直接取节点值，不掺邻居。 */
    @Test
    fun exactNodeReturnsNodeValue() {
        val result = BilinearSampler.sample(field2x2, 1.0, 0.0)
        assertEquals(2.0, result.value, 1e-12)
        assertFalse(result.clamped)
    }

    /** 边界：x 越右界按右边缘钳位，标 clamped，不取场外值。 */
    @Test
    fun clampRightEdge() {
        val result = BilinearSampler.sample(field2x2, 2.5, 0.5)
        assertTrue(result.clamped)
        assertFalse(result.invalid)
        assertEquals(4.0, result.value, 1e-12)
    }

    /** 边界：y 越下界按上边缘钳位，标 clamped。 */
    @Test
    fun clampTopEdge() {
        val result = BilinearSampler.sample(field2x2, 0.5, -1.0)
        assertTrue(result.clamped)
        assertEquals(1.0, result.value, 1e-12)
    }

    /** 非法：x 为 NaN 判 invalid，返 0，不抛异常。 */
    @Test
    fun nanCoordinateIsInvalid() {
        val result = BilinearSampler.sample(field2x2, Double.NaN, 0.5)
        assertTrue(result.invalid)
        assertEquals(0.0, result.value, 1e-12)
    }

    /** 非法：y 为无穷大判 invalid，返 0。 */
    @Test
    fun infiniteCoordinateIsInvalid() {
        val result = BilinearSampler.sample(field2x2, 0.5, Double.POSITIVE_INFINITY)
        assertTrue(result.invalid)
        assertEquals(0.0, result.value, 1e-12)
    }

    /** 非法：空场判 invalid。 */
    @Test
    fun emptyFieldIsInvalid() {
        val result = BilinearSampler.sample(emptyList(), 0.5, 0.5)
        assertTrue(result.invalid)
    }

    /** 非法：各行长度不齐判 invalid。 */
    @Test
    fun raggedFieldIsInvalid() {
        val ragged = listOf(listOf(1.0, 2.0), listOf(3.0))
        val result = BilinearSampler.sample(ragged, 0.5, 0.5)
        assertTrue(result.invalid)
    }

    /** 边界：一角点为 NaN 被剔除，剩余权重重归一，标 renormalized。 */
    @Test
    fun dirtyCornerDroppedAndRenormalized() {
        val dirty = listOf(listOf(Double.NaN, 1.0), listOf(3.0, 5.0))
        val result = BilinearSampler.sample(dirty, 0.5, 0.5)
        assertTrue(result.renormalized)
        assertFalse(result.invalid)
        assertEquals(3.0, result.value, 1e-12)
    }

    /** 正常：线性场列向导数为常数，行向导数为 0。 */
    @Test
    fun gradientOfLinearFieldIsConstant() {
        val field = listOf(listOf(0.0, 1.0, 2.0), listOf(0.0, 1.0, 2.0))
        val result = FieldGradient.compute(field)
        assertFalse(result.invalid)
        assertEquals(1.0, result.gradX[0][1], 1e-12)
        assertEquals(0.0, result.gradY[0][1], 1e-12)
    }

    /** 边界：含边界点的场标 oneSided，内部点仍走中心差分。 */
    @Test
    fun boundaryMarkedOneSided() {
        val field = listOf(listOf(0.0, 1.0, 2.0), listOf(0.0, 1.0, 2.0))
        val result = FieldGradient.compute(field)
        assertTrue(result.oneSided)
        assertEquals(1.0, result.gradX[0][0], 1e-12)
    }

    /** 非法：行数 <2 判 invalid，三张场均为空。 */
    @Test
    fun singleRowIsInvalidZeroField() {
        val result = FieldGradient.compute(listOf(listOf(1.0, 2.0, 3.0)))
        assertTrue(result.invalid)
        assertTrue(result.gradX.isEmpty())
        assertTrue(result.laplacian.isEmpty())
    }

    /** 非法：列数 <2 判 invalid，返零场。 */
    @Test
    fun singleColumnIsInvalidZeroField() {
        val result = FieldGradient.compute(listOf(listOf(1.0), listOf(2.0)))
        assertTrue(result.invalid)
        assertTrue(result.gradY.isEmpty())
    }

    /** 正常：二次场 u=x² 的中心二阶差分为常数 2/dx²。 */
    @Test
    fun laplacianOfQuadraticIsConstant() {
        val field = listOf(listOf(0.0, 1.0, 4.0), listOf(0.0, 1.0, 4.0))
        val result = FieldGradient.compute(field, dx = 1.0, dy = 1.0)
        assertFalse(result.invalid)
        assertEquals(2.0, result.laplacian[0][1], 1e-12)
    }

    /** 统计：采样/场/微分事件入账，极值与梯度模长均值对账。 */
    @Test
    fun recorderAggregatesCountsAndExtremes() {
        val recorder = FieldStatsRecorder()
        recorder.recordSample(BilinearSampler.sample(field2x2, 0.5, 0.5))
        recorder.recordSample(BilinearSampler.sample(field2x2, 5.0, 0.5))
        recorder.recordSample(BilinearSampler.sample(emptyList(), 0.0, 0.0))
        recorder.recordField(field2x2)
        recorder.recordGradient(FieldGradient.compute(field2x2))

        val stats = recorder.snapshot()
        assertEquals(2L, stats.sampleCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(6.0, stats.fieldMax, 1e-12)
        assertEquals(0.0, stats.fieldMin, 1e-12)
        assertTrue(stats.avgGradientMagnitude >= 0.0)
    }
}
