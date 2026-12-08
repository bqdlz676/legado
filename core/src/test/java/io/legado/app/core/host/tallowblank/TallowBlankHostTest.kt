package io.legado.app.core.host.tallowblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种异常输入各一条确定路径，外加正常态、幂等、批量守恒与有限值契约。
 * 口径：每条断言核对 case 标签、修复标志与修复后数值，不依赖内部私有字段。
 */
class TallowBlankHostTest {

    private val host = TallowBlankHost()

    @Test
    fun nullInputsFallBackToEmpty() {
        val model = host.guard(null, 60.0, 30.0)
        assertEquals(BlankCase.EMPTY, model.caseTag)
        assertTrue(model.recovered)
        assertEquals(TallowBlankModel.FALLBACK_HEIGHT, model.heightMm, 1.0e-12)
        assertEquals(TallowBlankModel.FALLBACK_DIAMETER, model.diameterMm, 1.0e-12)
        assertEquals(TallowBlankModel.FALLBACK_APERTURE, model.apertureMm, 1.0e-12)
    }

    @Test
    fun zeroDiameterRepaired() {
        val model = host.guard(100.0, 0.0, 20.0)
        assertEquals(BlankCase.ZERO_DIAMETER, model.caseTag)
        assertTrue(model.recovered)
        assertEquals(TallowBlankModel.FALLBACK_DIAMETER, model.diameterMm, 1.0e-12)
    }

    @Test
    fun negativeApertureClamped() {
        val model = host.guard(100.0, 60.0, -5.0)
        assertEquals(BlankCase.NEGATIVE_APERTURE, model.caseTag)
        assertEquals(0.0, model.apertureMm, 1.0e-12)
        assertEquals(60.0, model.diameterMm, 1.0e-12)
    }

    @Test
    fun allNaNFallBack() {
        val model = host.guard(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, model.caseTag)
        assertTrue(model.recovered)
        assertTrue(model.recoveredFinite)
    }

    @Test
    fun hugeValueCapped() {
        val model = host.guard(2.0e6, 60.0, 30.0)
        assertEquals(BlankCase.HUGE, model.caseTag)
        assertEquals(TallowBlankModel.MAX_DIM_MM, model.heightMm, 1.0e-12)
        assertTrue(model.heightMm <= TallowBlankModel.MAX_DIM_MM)
    }

    @Test
    fun tinyValueFloored() {
        val model = host.guard(1.0e-12, 60.0, 30.0)
        assertEquals(BlankCase.TINY, model.caseTag)
        assertEquals(TallowBlankModel.MIN_DIM_MM, model.heightMm, 1.0e-12)
    }

    @Test
    fun normalInputUnrecovered() {
        val model = host.guard(100.0, 60.0, 30.0)
        assertEquals(BlankCase.OK, model.caseTag)
        assertFalse(model.recovered)
        assertTrue(model.isValid)
    }

    @Test
    fun everyCaseReturnsNonNull() {
        val cases = listOf(
            host.guard(null, null, null),
            host.guard(100.0, 0.0, 20.0),
            host.guard(100.0, 60.0, -1.0),
            host.guard(Double.NaN, 1.0, 2.0),
            host.guard(3.0e6, 60.0, 30.0),
            host.guard(1.0e-12, 1.0e-12, 1.0e-12)
        )
        cases.forEach { assertNotNull(it) }
        assertEquals(6, cases.size)
    }

    @Test
    fun recoveredValuesFinite() {
        val model = host.guard(2.0e6, 0.0, -8.0)
        assertTrue(model.recoveredFinite)
        assertFalse(model.heightMm.isNaN())
        assertFalse(model.diameterMm.isInfinite())
    }

    @Test
    fun negativeApertureKeepsOtherSizes() {
        val model = host.guard(120.0, 70.0, -3.0)
        assertEquals(120.0, model.heightMm, 1.0e-12)
        assertEquals(70.0, model.diameterMm, 1.0e-12)
    }

    @Test
    fun guardIsIdempotent() {
        val first = host.guard(2.0e6, 60.0, -5.0)
        val second = host.guard(2.0e6, 60.0, -5.0)
        assertEquals(first.caseTag, second.caseTag)
        assertEquals(first.heightMm, second.heightMm, 1.0e-12)
        assertEquals(first.diameterMm, second.diameterMm, 1.0e-12)
        assertEquals(first.apertureMm, second.apertureMm, 1.0e-12)
    }

    @Test
    fun hugeDoesNotExceedMax() {
        val model = host.guard(9.0e6, 9.0e6, 9.0e6)
        assertTrue(model.heightMm <= TallowBlankModel.MAX_DIM_MM)
        assertTrue(model.diameterMm <= TallowBlankModel.MAX_DIM_MM)
        assertTrue(model.apertureMm <= TallowBlankModel.MAX_DIM_MM)
    }

    @Test
    fun emptyStateDoesNotThrow() {
        var ran = false
        val model = host.guard(null, null, null)
        ran = model.recoveredFinite
        assertTrue(ran)
    }

    @Test
    fun zeroDiameterTakesPrecedenceOverNegativeAperture() {
        val model = host.guard(100.0, 0.0, -4.0)
        assertEquals(BlankCase.ZERO_DIAMETER, model.caseTag)
        assertEquals(TallowBlankModel.ERR_ZERO_DIAMETER, model.errorCode)
    }

    @Test
    fun batchSizeConserved() {
        val batch = host.guardAll(
            listOf(
                Triple(100.0, 60.0, 30.0),
                Triple(null, 60.0, 30.0),
                Triple(1.0e-12, 60.0, 30.0)
            )
        )
        assertEquals(3, batch.size)
        assertTrue(batch[0].isValid)
        assertFalse(batch[1].isValid)
        assertFalse(batch[2].isValid)
    }

    @Test
    fun defaultDimensionsMatchConstants() {
        val (h, d, a) = host.defaultDimensions()
        assertEquals(TallowBlankModel.FALLBACK_HEIGHT, h, 1.0e-12)
        assertEquals(TallowBlankModel.FALLBACK_DIAMETER, d, 1.0e-12)
        assertEquals(TallowBlankModel.FALLBACK_APERTURE, a, 1.0e-12)
    }

    // 主路径：三项恰为下限 1e-9 等号，不判极微，正常收口不兜底。
    @Test
    fun minDimensionEqualValidNormal() {
        val model = host.guard(
            TallowBlankModel.MIN_DIM_MM,
            TallowBlankModel.MIN_DIM_MM,
            TallowBlankModel.MIN_DIM_MM
        )
        assertEquals(BlankCase.OK, model.caseTag)
        assertFalse(model.recovered)
    }

    // 边界：三项恰为上限 1e6 等号，不判极巨，正常收口不兜底。
    @Test
    fun maxDimensionEqualValidNormal() {
        val model = host.guard(
            TallowBlankModel.MAX_DIM_MM,
            TallowBlankModel.MAX_DIM_MM,
            TallowBlankModel.MAX_DIM_MM
        )
        assertEquals(BlankCase.OK, model.caseTag)
        assertFalse(model.recovered)
    }
}
