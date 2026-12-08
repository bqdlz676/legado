package io.legado.app.core.host.roadsidepavilionform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 路亭形制测算测试：覆盖正常折算、区间边界、非法入参、非数值、幂等与汇总归档。
 * 口径与 host 保持一致：越界判错误码，不依赖抛异常做断言。
 */
class RoadsidePavilionFormHostTest {

    private val host = RoadsidePavilionFormHost()

    @Test
    fun normalComputeProducesPositiveOutputs() {
        val model = host.compute(4.0, 3.0, 3.0)
        assertTrue(model.isValid())
        assertEquals(0, model.errorCode)
        assertTrue(model.guests > 0)
        assertTrue(model.rainArea > 0.0)
        assertTrue(model.ventilationRatio > 0.0)
    }

    @Test
    fun guestsAreFlooredByOccupancy() {
        // 12 ㎡ 除以人均 2.5 ㎡ 得 4.8，向下取整记 4 人，余数不进位
        val model = host.compute(4.0, 3.0, 3.0)
        assertEquals(4, model.guests)
    }

    @Test
    fun rainAreaIsWidthTimesDepth() {
        val model = host.compute(4.0, 3.0, 3.0)
        assertEquals(12.0, model.rainArea, 1e-9)
    }

    @Test
    fun ventilationRatioFollowsFourSideFormula() {
        // 2 * 檐高 * (面阔 + 进深) / 遮雨面积 = 2*3*7/12 = 3.5
        val model = host.compute(4.0, 3.0, 3.0)
        assertEquals(3.5, model.ventilationRatio, 1e-9)
    }

    @Test
    fun widthZeroReturnsWidthError() {
        val model = host.compute(0.0, 3.0, 3.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_WIDTH, model.errorCode)
        assertEquals(0, model.guests)
    }

    @Test
    fun depthZeroReturnsDepthError() {
        val model = host.compute(4.0, 0.0, 3.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_DEPTH, model.errorCode)
    }

    @Test
    fun heightZeroReturnsHeightError() {
        val model = host.compute(4.0, 3.0, 0.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_HEIGHT, model.errorCode)
    }

    @Test
    fun negativeWidthReturnsWidthError() {
        val model = host.compute(-2.0, 3.0, 3.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_WIDTH, model.errorCode)
    }

    @Test
    fun heightAboveMaxReturnsHeightError() {
        val model = host.compute(4.0, 3.0, RoadsidePavilionFormModel.MAX_HEIGHT + 1.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_HEIGHT, model.errorCode)
    }

    @Test
    fun nanWidthReturnsNumericError() {
        val model = host.compute(Double.NaN, 3.0, 3.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_NUMERIC, model.errorCode)
    }

    @Test
    fun allNaNReturnsNumericError() {
        val model = host.compute(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(RoadsidePavilionFormModel.ERROR_NUMERIC, model.errorCode)
    }

    @Test
    fun infiniteValueReturnsNumericError() {
        val model = host.compute(Double.POSITIVE_INFINITY, 3.0, 3.0)
        assertEquals(RoadsidePavilionFormModel.ERROR_NUMERIC, model.errorCode)
    }

    @Test
    fun repeatedComputeIsIdempotent() {
        val first = host.compute(4.0, 3.0, 3.0)
        val second = host.compute(4.0, 3.0, 3.0)
        assertEquals(first, second)
    }

    @Test
    fun invalidModelCarriesZeroGuestsAndArea() {
        val model = host.compute(0.0, 0.0, 0.0)
        assertEquals(0, model.guests)
        assertEquals(0.0, model.rainArea, 1e-9)
        assertEquals(0.0, model.ventilationRatio, 1e-9)
    }

    @Test
    fun oneMeterBoundaryIsAcceptedAsValid() {
        val model = host.compute(1.0, 1.0, 1.0)
        assertTrue(model.isValid())
        assertEquals(1.0, model.rainArea, 1e-9)
    }

    @Test
    fun upperBoundValuesAreAccepted() {
        val model = host.compute(
            RoadsidePavilionFormModel.MAX_WIDTH,
            RoadsidePavilionFormModel.MAX_DEPTH,
            RoadsidePavilionFormModel.MAX_HEIGHT
        )
        assertTrue(model.isValid())
    }

    @Test
    fun checkHelpersReturnEmptyForValidInput() {
        assertEquals("", host.checkWidth(4.0))
        assertEquals("", host.checkDepth(3.0))
        assertEquals("", host.checkHeight(3.0))
    }

    @Test
    fun safeComputeNeverThrowsOnOddInput() {
        val model = host.computeSafe(Double.NaN, -1.0, Double.NEGATIVE_INFINITY)
        assertTrue(!model.isValid())
    }

    @Test
    fun statsSplitValidAndInvalid() {
        val valid = host.compute(4.0, 3.0, 3.0)
        val invalid = host.compute(0.0, 3.0, 3.0)
        val stats = RoadsidePavilionFormStats.summarize(listOf(valid, invalid))
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.errorCodeCounts[RoadsidePavilionFormModel.ERROR_WIDTH])
    }

    @Test
    fun bandBoundariesAreAssignedCorrectly() {
        assertEquals("低", RoadsidePavilionFormStats.bandOf(5.0))
        assertEquals("中", RoadsidePavilionFormStats.bandOf(10.0))
        assertEquals("中", RoadsidePavilionFormStats.bandOf(30.0))
        assertEquals("高", RoadsidePavilionFormStats.bandOf(31.0))
        assertEquals("", RoadsidePavilionFormStats.bandOf(0.0))
    }

    @Test
    fun `正无穷比值回退未知档不落通透`() {
        assertEquals("未知", host.ratioBand(Double.POSITIVE_INFINITY))
        assertTrue(host.ratioBand(Double.POSITIVE_INFINITY) != "通透")
    }

    @Test
    fun `正无穷面积归档为空串不落高档`() {
        assertEquals("", RoadsidePavilionFormStats.bandOf(Double.POSITIVE_INFINITY))
        assertTrue(RoadsidePavilionFormStats.bandOf(Double.POSITIVE_INFINITY) != "高")
    }
}
