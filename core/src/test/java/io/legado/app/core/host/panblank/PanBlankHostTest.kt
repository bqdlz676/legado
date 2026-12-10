// W1071 六种兜底包 · JUnit4 验收
// 覆盖：六类场景归一、确定性、空态统计、未知键兜底；全程无 null、无异常。
package io.legado.app.core.host.panblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanBlankHostTest {

    private val host = PanBlankHost()

    // 1. 空戥杆：缺注杆长补默认杆长，安全值有限。
    @Test
    fun emptyRodFillsDefault() {
        val m = host.resolve(PanBlankCase.EMPTY_ROD, Double.NaN, 0.0, PAN_DEFAULT_LOAD)
        assertEquals(PAN_DEFAULT_ROD, m.safeRod, 1e-9)
        assertTrue(m.finite)
    }

    // 2. 零皮重：皮重归一为零，不补默认。
    @Test
    fun zeroTareStaysZero() {
        val m = host.resolve(PanBlankCase.ZERO_TARE, PAN_DEFAULT_ROD, 0.0, PAN_DEFAULT_LOAD)
        assertEquals(0.0, m.safeTare, 1e-9)
    }

    // 3. 负杆长：钳到杆长下限。
    @Test
    fun negativeRodClampedLow() {
        val m = host.resolve(PanBlankCase.NEG_ROD, -12.0, 0.0, PAN_DEFAULT_LOAD)
        assertEquals(PAN_MIN_ROD, m.safeRod, 1e-9)
        assertEquals(PanFallback.CLAMP_LOW, m.fallbackKind)
    }

    // 4. 参数全 NaN：脏值清零/补默认，归一后全部有限。
    @Test
    fun allNanNormalizedFinite() {
        val m = host.resolve(PanBlankCase.ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        assertTrue(m.safeRod.isFinite())
        assertTrue(m.safeTare.isFinite())
        assertTrue(m.safeLoad.isFinite())
        assertTrue(m.finite)
    }

    // 5. 极巨输入：杆长与称量钳到上限。
    @Test
    fun hugeClampedHigh() {
        val m = host.resolve(PanBlankCase.HUGE, 99999.0, 0.0, 99999.0)
        assertEquals(PAN_MAX_ROD, m.safeRod, 1e-9)
        assertEquals(PAN_MAX_LOAD, m.safeLoad, 1e-9)
        assertEquals(PanFallback.CLAMP_HIGH, m.fallbackKind)
    }

    // 6. 极微输入：杆长低于下限钳低，称量低于下限补默认。
    @Test
    fun tinyClampedLow() {
        val m = host.resolve(PanBlankCase.TINY, 0.001, 0.0, 0.0001)
        assertEquals(PAN_MIN_ROD, m.safeRod, 1e-9)
        assertTrue(m.safeLoad > 0.0)
    }

    // 7. resolveAll 一次出齐六类场景。
    @Test
    fun resolveAllHasSixCases() {
        val all = host.resolveAll()
        assertEquals(6, all.size)
    }

    // 8. 每条安全值均有限，不残留 NaN/Inf。
    @Test
    fun allSafeValuesFinite() {
        for (m in host.resolveAll()) {
            assertTrue(m.safeRod.isFinite())
            assertTrue(m.safeTare.isFinite())
            assertTrue(m.safeLoad.isFinite())
        }
    }

    // 9. 确定性：同一原值走两次归一结果一致。
    @Test
    fun resolveIsDeterministic() {
        val a = host.resolve(PanBlankCase.NEG_ROD, -6.0, 0.0, 80.0)
        val b = host.resolve(PanBlankCase.NEG_ROD, -6.0, 0.0, 80.0)
        assertEquals(a.safeRod, b.safeRod, 1e-9)
        assertEquals(a.safeLoad, b.safeLoad, 1e-9)
    }

    // 10. 零称量补默认正值，不留零。
    @Test
    fun zeroLoadFillsDefault() {
        val m = host.resolve("custom", PAN_DEFAULT_ROD, 0.0, 0.0)
        assertTrue(m.safeLoad > 0.0)
        assertEquals(PAN_DEFAULT_LOAD, m.safeLoad, 1e-9)
    }

    // 11. 兜底方式逐条留痕。
    @Test
    fun fallbackKindRecorded() {
        val m = host.resolve(PanBlankCase.ALL_NAN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PanFallback.ZERO, m.fallbackKind)
    }

    // 12. 统计：六类场景逐条归集，总数为六。
    @Test
    fun statsCountSix() {
        val stats = PanBlankStats().summarize(host.resolveAll())
        assertEquals(6, stats.total)
        assertEquals(6, stats.finiteCount)
    }

    // 13. 统计确定性复核为真。
    @Test
    fun statsDeterministic() {
        val models = host.resolveAll()
        val stats = PanBlankStats().summarize(models)
        assertTrue(stats.deterministic)
        assertTrue(PanBlankStats().verifyDeterminism(models, host))
    }

    // 14. 未知场景键仍回确定模型，不抛异常、不留 null。
    @Test
    fun unknownCaseStillReturnsModel() {
        val m = host.resolve("unknown_case", -3.0, Double.NaN, 5000.0)
        assertTrue(m.finite)
        assertEquals(PanFallback.DEFAULT, m.fallbackKind)
    }

    // 15. 统计极值落在归一量程内。
    @Test
    fun statsExtremaWithinRange() {
        val stats = PanBlankStats().summarize(host.resolveAll())
        assertTrue(stats.minSafeRod >= PAN_MIN_ROD)
        assertTrue(stats.maxSafeRod <= PAN_MAX_ROD)
    }

    // 16. 场景描述、逐字段注与返工建议口径一致。
    @Test
    fun describeFieldReportAndAdvice() {
        val desc = host.describe(PanBlankCase.EMPTY_ROD)
        assertEquals("空戥杆", desc.title)
        assertEquals("缺注", desc.dirtyKind)
        assertEquals("未登记场景", host.describe("ghost").title)

        val m = host.resolve(PanBlankCase.NEG_ROD, -12.0, 0.0, PAN_DEFAULT_LOAD)
        val notes = host.fieldReport(m)
        assertEquals(listOf("杆长", "皮重", "称量"), notes.map { it.field })
        val advice = host.recoverAdvice(m)
        assertTrue(advice.any { it.contains("复核量具") })
    }

    // 17. 归一器直调、场景登记与统计辅助函数口径一致。
    @Test
    fun normalizersCanonicalAndStatsHelpers() {
        assertEquals(PAN_DEFAULT_ROD, host.normalizeRod(Double.NaN), 1e-9)
        assertEquals(PAN_MIN_ROD, host.normalizeRod(-12.0), 1e-9)
        assertEquals(PAN_MAX_ROD, host.normalizeRod(99999.0), 1e-9)
        assertEquals(20.0, host.normalizeRod(20.0), 1e-9)
        assertEquals(0.0, host.normalizeTare(-1.0), 1e-9)
        assertEquals(PAN_MAX_LOAD, host.normalizeTare(5000.0), 1e-9)
        assertEquals(PAN_DEFAULT_LOAD, host.normalizeLoad(0.0), 1e-9)
        assertEquals(PAN_MAX_LOAD, host.normalizeLoad(5000.0), 1e-9)

        assertTrue(host.isCanonical(PanBlankCase.EMPTY_ROD))
        assertTrue(!host.isCanonical("ghost"))
        assertEquals(6, host.canonicalCases().size)

        val stats = PanBlankStats()
        assertEquals("补默认值", stats.kindName(PanFallback.DEFAULT))
        assertEquals("未归类", stats.kindName("ghost"))
        val models = host.resolveAll()
        assertEquals(6, stats.coveredScenarios(models).size)
        assertTrue(stats.missingScenarios(models).isEmpty())
        val summary = stats.summarize(models)
        assertEquals(2, summary.clampLow)
        assertEquals(2, summary.clampHigh)
    }
}
