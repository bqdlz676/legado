package io.legado.app.core.host.inkcakeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// inkcakeform 单测：覆盖正常、边界（0 / 1 / 极大 / NaN）、非法入参、幂等、空态、等值归属。
class InkcakeformHostTest {

    // 正常研磨：合法出口，浓度与蒸发落在 0 到 1，字数非负。
    @Test
    fun normalGrindReturnsValidMeasure() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, 2.0)
        assertTrue(outcome.ok)
        assertEquals(0, outcome.code)
        assertTrue(outcome.measure.concentration in 0.0..1.0)
        assertTrue(outcome.measure.evaporationRatio in 0.0..1.0)
        assertTrue(outcome.measure.writableChars >= 0.0)
    }

    // 零圈数：合法但墨量未释放，浓度记 0，字数记 0。
    @Test
    fun zeroLapsIsValidAndConcentrationZero() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 0.0, 2.0)
        assertTrue(outcome.ok)
        assertEquals(0.0, outcome.measure.concentration, 1e-9)
        assertEquals(0.0, outcome.measure.writableChars, 1e-9)
    }

    // 零水量：合法，按干墨口径浓度记 1.0，字数仍为 0（无墨液承载）。
    @Test
    fun zeroWaterIsDryInkConcentrationOne() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, 0.0)
        assertTrue(outcome.ok)
        assertEquals(FormConstants.DRY_CONCENTRATION, outcome.measure.concentration, 1e-9)
        assertEquals(0.0, outcome.measure.writableChars, 1e-9)
    }

    // 圈数上限内极大值：合法，蒸发损耗收口不超过 1。
    @Test
    fun maxLapsWithinCapStaysValid() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, FormConstants.MAX_LAP, 2.0)
        assertTrue(outcome.ok)
        assertTrue(outcome.measure.evaporationRatio <= 1.0)
    }

    // 超上限圈数：返回圈数错误码，不抛异常。
    @Test
    fun overMaxLapsReturnsLapError() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, FormConstants.MAX_LAP + 1.0, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.LAP_INVALID.code, outcome.code)
    }

    // 负圈数：返回圈数错误码。
    @Test
    fun negativeLapsReturnsLapError() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, -1.0, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.LAP_INVALID.code, outcome.code)
    }

    // 负水量：返回水量错误码。
    @Test
    fun negativeWaterReturnsWaterError() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, -0.5)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.WATER_INVALID.code, outcome.code)
    }

    // 超上限水量：返回水量错误码。
    @Test
    fun overMaxWaterReturnsWaterError() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, FormConstants.MAX_WATER_ML + 1.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.WATER_INVALID.code, outcome.code)
    }

    // 尺寸过小：低于最小可磨尺寸，返回尺寸错误码。
    @Test
    fun tinyDimensionReturnsShapeError() {
        val outcome = InkcakeformHost.measure(0.05, 10.0, 5.0, 30.0, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.DIMENSION_INVALID.code, outcome.code)
    }

    // 尺寸过大：超过上限，返回尺寸错误码。
    @Test
    fun hugeDimensionReturnsShapeError() {
        val outcome = InkcakeformHost.measure(600.0, 10.0, 5.0, 30.0, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.DIMENSION_INVALID.code, outcome.code)
    }

    // NaN 尺寸：优先判非有限，返回 NON_FINITE。
    @Test
    fun nanDimensionReturnsNonFinite() {
        val outcome = InkcakeformHost.measure(Double.NaN, 10.0, 5.0, 30.0, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.NON_FINITE.code, outcome.code)
    }

    // NaN 圈数：返回 NON_FINITE，而不是圈数区间错误。
    @Test
    fun nanLapsReturnsNonFinite() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, Double.NaN, 2.0)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.NON_FINITE.code, outcome.code)
    }

    // 无穷大水量：返回 NON_FINITE。
    @Test
    fun infiniteWaterReturnsNonFinite() {
        val outcome = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, Double.POSITIVE_INFINITY)
        assertTrue(!outcome.ok)
        assertEquals(FormErrorCode.NON_FINITE.code, outcome.code)
    }

    // 幂等：同名入参两次调用，出口与三个量逐字相等。
    @Test
    fun measureIsIdempotent() {
        val first = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, 2.0)
        val second = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, 2.0)
        assertEquals(first.ok, second.ok)
        assertEquals(first.code, second.code)
        assertEquals(first.measure.concentration, second.measure.concentration, 1e-12)
        assertEquals(first.measure.writableChars, second.measure.writableChars, 1e-12)
        assertEquals(first.measure.evaporationRatio, second.measure.evaporationRatio, 1e-12)
    }

    // 空态：全零入参落尺寸错误码，占位 measure 全零且非 null。
    @Test
    fun allZeroReturnsDeterministicZeroMeasure() {
        val outcome = InkcakeformHost.measure(0.0, 0.0, 0.0, 0.0, 0.0)
        assertNotNull(outcome)
        assertNotNull(outcome.measure)
        assertTrue(!outcome.ok)
        assertEquals(0.0, outcome.measure.concentration, 1e-9)
        assertEquals(0.0, outcome.measure.writableChars, 1e-9)
        assertEquals(0.0, outcome.measure.evaporationRatio, 1e-9)
    }

    // 等值归属：尺寸恰等于上下限均合法；圈数与水量恰等于下限合法。
    @Test
    fun boundaryValuesAreAccepted() {
        val low = InkcakeformHost.measure(FormConstants.MIN_DIM_MM, FormConstants.MIN_DIM_MM, FormConstants.MIN_DIM_MM, FormConstants.MIN_LAP, FormConstants.MIN_WATER_ML)
        assertTrue(low.ok)
        val high = InkcakeformHost.measure(FormConstants.MAX_DIM_MM, FormConstants.MAX_DIM_MM, FormConstants.MAX_DIM_MM, FormConstants.MAX_LAP, FormConstants.MAX_WATER_ML)
        assertTrue(high.ok)
    }

    // 批次汇总：合法 / 非法计数与台账一致；空批次各量记零不抛异常。
    @Test
    fun statsSummarizesValidAndInvalid() {
        val valid = InkcakeformHost.measure(10.0, 10.0, 5.0, 30.0, 2.0)
        val invalid = InkcakeformHost.measure(-1.0, 10.0, 5.0, 30.0, 2.0)
        val summary = InkcakeformStats.summarize(listOf(valid, invalid))
        assertEquals(2, summary.total)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertTrue(summary.reasonTally.containsKey(FormErrorCode.DIMENSION_INVALID.code))
        val empty = InkcakeformStats.summarize(emptyList())
        assertEquals(0, empty.total)
        assertEquals(0.0, empty.avgConcentration, 1e-9)
    }

    // 非法条目注记文案：describe 不返 null，且说明未入墨原因。
    @Test
    fun describeInvalidOutcomeIsNonBlank() {
        val outcome = InkcakeformHost.measure(-1.0, 10.0, 5.0, 30.0, 2.0)
        val note = InkcakeformHost.describe(outcome)
        assertNotNull(note)
        assertTrue(note.startsWith("未入墨"))
    }

    // 纯函数直测：体积 / 饱和墨量 / 浓度 / 干湿比 / 蒸发 / 每毫升字数 / 可写字数均给具体值。
    @Test
    fun pureHelpersReturnConcreteValues() {
        val shape = CakeShape(10.0, 10.0, 5.0)
        assertEquals(500.0, InkcakeformHost.cakeVolume(shape), 1e-9)
        assertEquals(250.0, InkcakeformHost.releasedInkVolume(shape, 30.0), 1e-9)
        assertEquals(250.0 / 252.0, InkcakeformHost.concentrationOf(250.0, 2.0), 1e-9)
        assertEquals(1.0, InkcakeformHost.concentrationOf(250.0, 0.0), 1e-9)
        assertEquals(0.0, InkcakeformHost.concentrationOf(0.0, 0.0), 1e-9)
        assertEquals(125.0, InkcakeformHost.dryWetRatio(250.0, 2.0), 1e-9)
        assertEquals(0.0, InkcakeformHost.dryWetRatio(250.0, 0.0), 1e-9)
        assertEquals(0.01, InkcakeformHost.evaporationOf(0.0), 1e-9)
        assertEquals(0.014, InkcakeformHost.evaporationOf(100.0), 1e-9)
        assertEquals(120.0, InkcakeformHost.charsPerMl(1.0, 0.0), 1e-9)
        assertEquals(240.0, InkcakeformHost.writableCharsOf(2.0, 1.0, 0.0), 1e-9)
        assertTrue(InkcakeformHost.isValid(shape, GrindRecord(30.0, 2.0)))
        assertFalse(InkcakeformHost.isValid(shape, GrindRecord(-1.0, 2.0)))
    }

    // Stats 助手：合法率 / 极差 / 高带占比 / 分档文案 / 批次对比均给具体值。
    @Test
    fun statsHelpersBandRatioAndSpreadConcrete() {
        val high = FormOutcome(true, 0, "ok", FormMeasure(0.9, 100.0, 0.1))
        val low = FormOutcome(true, 0, "ok", FormMeasure(0.2, 40.0, 0.2))
        val invalid = FormOutcome(false, 1, "x", FormMeasure(0.0, 0.0, 0.0))
        val outcomes = listOf(high, low, invalid)
        assertEquals(2.0 / 3.0, InkcakeformStats.validRatio(outcomes), 1e-9)
        assertEquals(0.7, InkcakeformStats.concentrationSpread(outcomes), 1e-9)
        assertEquals(0.1, InkcakeformStats.evaporationSpread(outcomes), 1e-9)
        assertEquals(0.5, InkcakeformStats.highBandShare(outcomes), 1e-9)
        assertTrue(InkcakeformStats.isHighBand(0.7))
        assertFalse(InkcakeformStats.isHighBand(0.69))
        assertEquals("浓墨带", InkcakeformStats.bandLabel(0.7))
        assertEquals("中墨带", InkcakeformStats.bandLabel(0.5))
        assertEquals("淡墨带", InkcakeformStats.bandLabel(0.2))
        val highSummary = InkcakeformStats.summarize(listOf(high))
        val lowSummary = InkcakeformStats.summarize(listOf(low))
        assertEquals(1, InkcakeformStats.compareByConcentration(highSummary, lowSummary))
        assertEquals(0.0, InkcakeformStats.validRatio(emptyList()), 1e-9)
    }
}
