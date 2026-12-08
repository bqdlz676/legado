package io.legado.app.core.host.springwellblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底测试：覆盖六类残缺输入、兜底修复、可用值齐备与汇总分布。
 * 口径：任何入参都返回确定模型，可用值恒为正有限数，不出现 null 与异常。
 */
class SpringwellBlankHostTest {

    private val host = SpringwellBlankHost()

    @Test
    fun emptyFaceIsRecoveredAndUsable() {
        val model = host.resolve(BlankCase.EMPTY_FACE, 0.0, 3.0, 2.8)
        assertTrue(model.recovered)
        assertTrue(model.isUsable())
        assertEquals(SpringwellBlankModel.FALLBACK_WIDTH, model.width, 1e-9)
    }

    @Test
    fun zeroDepthFallsBackToDepthConstant() {
        val model = host.resolve(BlankCase.ZERO_DEPTH, 3.0, 0.0, 2.8)
        assertEquals(SpringwellBlankModel.FALLBACK_DEPTH, model.depth, 1e-9)
        assertTrue(model.recovered)
    }

    @Test
    fun negativeEaveFallsBackToHeightConstant() {
        val model = host.resolve(BlankCase.NEGATIVE_EAVE, 3.0, 2.0, -1.5)
        assertEquals(SpringwellBlankModel.FALLBACK_HEIGHT, model.eaveHeight, 1e-9)
        assertTrue(model.recovered)
    }

    @Test
    fun allNaNFallsBackToPositiveConstants() {
        val model = host.resolve(
            BlankCase.ALL_NAN,
            Double.NaN,
            Double.NaN,
            Double.NaN
        )
        assertTrue(model.isUsable())
        assertTrue(model.width > 0.0)
        assertTrue(model.depth > 0.0)
        assertTrue(model.eaveHeight > 0.0)
    }

    @Test
    fun hugeValueIsClampedToFallback() {
        val model = host.resolve(BlankCase.HUGE, 1e15, 1e15, 1e15)
        assertEquals(SpringwellBlankModel.FALLBACK_WIDTH, model.width, 1e-9)
        assertEquals(SpringwellBlankModel.FALLBACK_DEPTH, model.depth, 1e-9)
        assertEquals(SpringwellBlankModel.FALLBACK_HEIGHT, model.eaveHeight, 1e-9)
    }

    @Test
    fun tinyValueIsReplacedByFallback() {
        val model = host.resolve(BlankCase.TINY, 1e-12, 1e-12, 1e-12)
        assertTrue(model.width >= SpringwellBlankModel.TINY_THRESHOLD)
        assertTrue(model.recovered)
    }

    @Test
    fun noteIsNeverBlank() {
        val models = host.resolveAll()
        assertTrue(models.all { it.note.isNotBlank() })
    }

    @Test
    fun resolveAllCoversSixCases() {
        val models = host.resolveAll()
        assertEquals(6, models.size)
        val cases = models.map { it.case }.toSet()
        assertEquals(6, cases.size)
    }

    @Test
    fun repeatedResolveAllIsIdempotent() {
        assertEquals(host.resolveAll(), host.resolveAll())
    }

    @Test
    fun hugeRawValueDoesNotSurviveIntoUsableFields() {
        val model = host.resolve(BlankCase.HUGE, 1e15, 2.0, 2.8)
        assertTrue(model.width < SpringwellBlankModel.HUGE_THRESHOLD)
        assertEquals(1e15, model.rawWidth, 1e-9)
    }

    @Test
    fun tinyUsableValueRisesAboveTinyThreshold() {
        val model = host.resolve(BlankCase.TINY, 1e-12, 2.0, 2.8)
        assertTrue(model.width >= SpringwellBlankModel.TINY_THRESHOLD)
    }

    @Test
    fun fallbackConstantsAreAllPositive() {
        assertTrue(SpringwellBlankModel.FALLBACK_WIDTH > 0.0)
        assertTrue(SpringwellBlankModel.FALLBACK_DEPTH > 0.0)
        assertTrue(SpringwellBlankModel.FALLBACK_HEIGHT > 0.0)
    }

    @Test
    fun statsCountSixRecoveredModels() {
        val stats = SpringwellBlankStats.summarize(host.resolveAll())
        assertEquals(6, stats.totalCount)
        assertEquals(6, stats.recoveredCount)
        assertEquals(6, stats.usableCount)
    }

    @Test
    fun statsSeparateHugeAndTinyCases() {
        val stats = SpringwellBlankStats.summarize(host.resolveAll())
        assertEquals(1, stats.hugeCount)
        assertEquals(1, stats.tinyCount)
        assertTrue(stats.hasCase(BlankCase.HUGE))
        assertTrue(stats.hasCase(BlankCase.TINY))
    }

    @Test
    fun mixedHugeAndTinyAreBothSanitized() {
        val model = host.resolve(BlankCase.HUGE, 1e15, 1e-12, -3.0)
        assertTrue(model.isUsable())
        assertTrue(model.recovered)
    }

    @Test
    fun safeResolveNeverThrowsOnOddInput() {
        val model = host.safeResolve(
            BlankCase.ALL_NAN,
            Double.NaN,
            Double.NEGATIVE_INFINITY,
            -7.0
        )
        assertTrue(model.isUsable())
    }

    @Test
    fun resolveByCaseReturnsStoredModel() {
        val model = host.resolveByCase(BlankCase.ZERO_DEPTH)
        assertEquals(BlankCase.ZERO_DEPTH, model.case)
        assertTrue(model.isUsable())
    }

    // 主路径：面阔恰为极微阈值 TINY_THRESHOLD 等号合法，不判极微，原值保留不修复。
    @Test
    fun `tiny threshold equal keeps original`() {
        val model = host.resolve(BlankCase.EMPTY_FACE, SpringwellBlankModel.TINY_THRESHOLD, 3.0, 2.0)
        assertEquals(SpringwellBlankModel.TINY_THRESHOLD, model.width, 1e-12)
        assertFalse(model.recovered)
        assertEquals("参数正常", model.note)
    }

    // 边界：面阔恰为极巨阈值 HUGE_THRESHOLD 等号合法，不判极巨，原值保留不修复。
    @Test
    fun `huge threshold equal keeps original`() {
        val model = host.resolve(BlankCase.HUGE, SpringwellBlankModel.HUGE_THRESHOLD, 3.0, 2.0)
        assertEquals(SpringwellBlankModel.HUGE_THRESHOLD, model.width, 1.0)
        assertFalse(model.recovered)
    }
}
