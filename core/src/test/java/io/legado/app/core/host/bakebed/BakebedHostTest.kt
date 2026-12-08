package io.legado.app.core.host.bakebed

import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ALL_NAN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_EMPTY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_NEG_PATTERN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OK
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OVERSIZE
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_TINY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ZERO_THICKNESS
import io.legado.app.core.host.bakebed.BakebedStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：六种异常输入各落确定对象，禁止 null、禁止抛异常；另测正常分支与批次汇总。
 * 用例口径：case 码与 [BakebedModel] 常量一致；兜底派生量必须为零。
 */
class BakebedHostTest {

    private val host = BakebedHost()
    private val aggregator = BakebedStatsAggregator()

    @Test
    fun emptyShape_returnsEmptyCaseNonNull() {
        val model = host.emptyShape()
        assertNotNull(model)
        assertEquals(CASE_EMPTY, model.caseCode)
        assertTrue(model.isFallback)
    }

    @Test
    fun zeroThickness_returnsZeroThicknessCase() {
        val model = host.zeroThickness()
        assertEquals(CASE_ZERO_THICKNESS, model.caseCode)
        assertEquals(0.0, model.volume, 1e-9)
    }

    @Test
    fun negativePattern_returnsNegPatternCase() {
        val model = host.negativePattern()
        assertEquals(CASE_NEG_PATTERN, model.caseCode)
    }

    @Test
    fun allNaN_returnsAllNaNCase() {
        val model = host.allNaN()
        assertEquals(CASE_ALL_NAN, model.caseCode)
        assertTrue(model.isFallback)
    }

    @Test
    fun oversized_returnsOversizeCase() {
        val model = host.oversized()
        assertEquals(CASE_OVERSIZE, model.caseCode)
    }

    @Test
    fun tiny_returnsTinyCase() {
        val model = host.tiny()
        assertEquals(CASE_TINY, model.caseCode)
    }

    @Test
    fun safeEvaluate_valid_returnsOkCase() {
        val model = host.safeEvaluate(100.0, 10.0, 20)
        assertEquals(CASE_OK, model.caseCode)
        assertFalse(model.isFallback)
        assertTrue(model.volume > 0.0)
    }

    @Test
    fun safeEvaluate_allZero_routesToEmpty() {
        val model = host.safeEvaluate(0.0, 0.0, 0)
        assertEquals(CASE_EMPTY, model.caseCode)
    }

    @Test
    fun safeEvaluate_zeroThickness_routesToZeroThickness() {
        val model = host.safeEvaluate(100.0, 0.0, 5)
        assertEquals(CASE_ZERO_THICKNESS, model.caseCode)
    }

    @Test
    fun safeEvaluate_negPattern_routesToNegPattern() {
        val model = host.safeEvaluate(100.0, 10.0, -2)
        assertEquals(CASE_NEG_PATTERN, model.caseCode)
    }

    @Test
    fun safeEvaluate_nanInputs_routesToAllNaN() {
        val model = host.safeEvaluate(Double.NaN, Double.NaN, 0)
        assertEquals(CASE_ALL_NAN, model.caseCode)
    }

    @Test
    fun safeEvaluate_oversizeThickness_routesToOversize() {
        val model = host.safeEvaluate(100.0, 200.0, 5)
        assertEquals(CASE_OVERSIZE, model.caseCode)
    }

    @Test
    fun safeEvaluate_tinyDiameter_routesToTiny() {
        val model = host.safeEvaluate(1e-12, 10.0, 5)
        assertEquals(CASE_TINY, model.caseCode)
    }

    @Test
    fun fallback_fieldsAreZeroAndNonNull() {
        val model = host.safeEvaluate(600.0, 10.0, 5)
        assertNotNull(model.caseName)
        assertEquals(0.0, model.heatedArea, 1e-9)
        assertEquals(0.0, model.efficiency, 1e-9)
    }

    @Test
    fun stats_emptyBatch_allZero() {
        val stats = aggregator.summarize(emptyList())
        assertEquals(0, stats.count)
        assertTrue(stats.byCase.isEmpty() || stats.byCase.values.all { it == 0 })
    }

    @Test
    fun stats_fallbackTally_byCase() {
        val items = listOf(
            host.safeEvaluate(0.0, 0.0, 0),
            host.safeEvaluate(100.0, 0.0, 5),
            host.safeEvaluate(100.0, 10.0, 20)
        )
        val stats = aggregator.summarize(items)
        assertEquals(3, stats.count)
        assertEquals(1, stats.okCount)
        assertEquals(2, stats.fallbackCount)
        assertEquals(1, stats.byCase[CASE_EMPTY])
        assertEquals(1, stats.byCase[CASE_ZERO_THICKNESS])
    }

    @Test
    fun allFallback_trueWhenNoOk() {
        val items = listOf(host.oversized(), host.tiny(), host.allNaN())
        assertTrue(aggregator.allFallback(items))
    }

    @Test
    fun caseOf_matchesSafeEvaluateCaseCode() {
        val model = host.safeEvaluate(100.0, 10.0, -3)
        assertEquals(model.caseCode, host.caseOf(100.0, 10.0, -3))
        assertEquals(CASE_NEG_PATTERN, model.caseCode)
    }

    @Test
    fun dominantFallbackCase_mostFrequent() {
        val items = listOf(host.tiny(), host.tiny(), host.oversized())
        assertEquals(CASE_TINY, aggregator.dominantFallbackCase(items))
    }

    @Test
    fun sameCaseAndFallbackCodeClassifyCorrectly() {
        assertTrue(host.sameCase(host.emptyShape(), host.emptyShape()))
        assertFalse(host.sameCase(host.emptyShape(), host.safeEvaluate(100.0, 10.0, 20)))
        assertFalse(host.isFallbackCode(CASE_OK))
        assertTrue(host.isFallbackCode(CASE_EMPTY))
    }

    @Test
    fun marginToLowerOnlyMeaningfulOnOk() {
        val ok = host.safeEvaluate(100.0, 10.0, 20)
        assertEquals(100.0 - BakebedModel.EPS, host.marginToLower(ok), 1e-9)
        assertEquals(0.0, host.marginToLower(host.emptyShape()), 1e-9)
    }

    @Test
    fun describeCaseReturnsLabelOrUnknownFallback() {
        assertEquals("极微低于下限", host.describeCase(CASE_TINY))
        assertEquals("未分类兜底", host.describeCase(999))
    }

    @Test
    fun aggregatorCountFilterShareAndKinds() {
        val items = listOf(
            host.safeEvaluate(0.0, 0.0, 0),
            host.safeEvaluate(100.0, 0.0, 5),
            host.safeEvaluate(100.0, 10.0, 20)
        )
        assertEquals(1, aggregator.countOf(items, CASE_EMPTY))
        assertEquals(1, aggregator.filterOk(items).size)
        assertEquals(2, aggregator.filterFallback(items).size)
        assertEquals(0.5, aggregator.caseFallbackShare(items, CASE_EMPTY), 1e-9)
        assertEquals(1.0, aggregator.okVolumeShare(items, aggregator.filterOk(items)[0]), 1e-9)
        assertEquals(listOf("空饼形", "零厚度"), aggregator.presentFallbackKinds(items))
    }

    @Test
    fun fallbackAndOkRatioComplementOnMixedBatch() {
        val items = listOf(
            host.safeEvaluate(0.0, 0.0, 0),
            host.safeEvaluate(100.0, 0.0, 5),
            host.safeEvaluate(100.0, 10.0, 20)
        )
        val stats = aggregator.summarize(items)
        assertEquals(2.0 / 3.0, stats.fallbackRatio, 1e-9)
        assertEquals(1.0 / 3.0, stats.okRatio, 1e-9)
        assertEquals(0.0, BakebedStats.empty().fallbackRatio, 1e-9)
    }
}
