package io.legado.app.core.host.sackbagblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 空态兜底测试：六种退化输入逐条断言场景、截断值与确定性指纹。 */
class SackbagBlankHostTest {

    private val host = SackbagBlankHost()
    private val stats = SackbagBlankStats()

    @Test
    fun emptyYardReturnsDeterministic() {
        val o = host.resolve(BlankInput(0.0, 30.0, 3.0, 90.0, 5.0))
        assertEquals(BlankScenario.EMPTY_YARD, o.scenario)
        assertEquals(1, o.fallbackCode)
        assertEquals(0.0, o.areaM2, 1e-9)
    }

    @Test
    fun zeroThicknessReturnsDeterministic() {
        val o = host.resolve(BlankInput(100.0, 0.0, 3.0, 90.0, 5.0))
        assertEquals(BlankScenario.ZERO_THICK, o.scenario)
        assertEquals(2, o.fallbackCode)
    }

    @Test
    fun negativeWindReturnsDeterministic() {
        val o = host.resolve(BlankInput(100.0, 30.0, -2.0, 90.0, 5.0))
        assertEquals(BlankScenario.NEG_WIND, o.scenario)
        assertEquals(3, o.fallbackCode)
        assertEquals(0.0, o.windMs, 1e-9)
    }

    @Test
    fun allNanReturnsDeterministic() {
        val o = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankScenario.ALL_NAN, o.scenario)
        assertEquals(4, o.fallbackCode)
        assertTrue(o.areaM2.isFinite())
    }

    @Test
    fun hugeNoException() {
        val o = host.resolve(BlankInput(1.0e18, 30.0, 3.0, 90.0, 5.0))
        assertEquals(BlankScenario.HUGE, o.scenario)
        assertTrue(o.areaM2.isFinite())
    }

    @Test
    fun tinyReturnsDeterministic() {
        val o = host.resolve(BlankInput(1.0e-13, 30.0, 3.0, 90.0, 5.0))
        assertEquals(BlankScenario.TINY, o.scenario)
        assertEquals(6, o.fallbackCode)
    }

    @Test
    fun scenarioLabelsCorrect() {
        assertEquals("空场院", BlankScenario.EMPTY_YARD.label)
        assertEquals("零厚度", BlankScenario.ZERO_THICK.label)
        assertEquals("负风量", BlankScenario.NEG_WIND.label)
        assertEquals("参数全NaN", BlankScenario.ALL_NAN.label)
        assertEquals("极巨", BlankScenario.HUGE.label)
        assertEquals("极微", BlankScenario.TINY.label)
    }

    @Test
    fun fingerprintIdempotent() {
        val input = BlankInput(100.0, 30.0, -2.0, 90.0, 5.0)
        assertEquals(stats.fingerprint(host.resolve(input)), stats.fingerprint(host.resolve(input)))
    }

    @Test
    fun outcomeFieldsNonNull() {
        val o = host.resolve(BlankInput(Double.NaN, 0.0, -1.0, 200.0, -5.0))
        assertTrue(o.message.isNotEmpty())
        assertTrue(o.scenario.code.isNotEmpty())
    }

    @Test
    fun nanReplacedWithFallback() {
        val o = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(0.0, o.purityPct, 1e-9)
        assertEquals(0.0, o.lossRatePct, 1e-9)
    }

    @Test
    fun hugeClampedToLimit() {
        val o = host.resolve(BlankInput(1.0e18, 1.0e18, 1.0e18, 1.0e18, 1.0e18))
        assertEquals(10000.0, o.areaM2, 1e-9)
        assertEquals(300.0, o.thicknessMm, 1e-9)
        assertEquals(25.0, o.windMs, 1e-9)
        assertEquals(100.0, o.purityPct, 1e-9)
    }

    @Test
    fun tinyMergedToZero() {
        val o = host.resolve(BlankInput(1.0e-13, 1.0e-13, 1.0e-13, 1.0e-13, 1.0e-13))
        assertEquals(0.0, o.areaM2, 1e-9)
        assertEquals(0.0, o.thicknessMm, 1e-9)
    }

    @Test
    fun statsTallySixScenarios() {
        val inputs = listOf(
            BlankInput(0.0, 30.0, 3.0, 90.0, 5.0),
            BlankInput(100.0, 0.0, 3.0, 90.0, 5.0),
            BlankInput(100.0, 30.0, -2.0, 90.0, 5.0),
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN),
            BlankInput(1.0e18, 30.0, 3.0, 90.0, 5.0),
            BlankInput(1.0e-13, 30.0, 3.0, 90.0, 5.0)
        )
        val tally = stats.tally(host.resolveAll(inputs))
        assertEquals(6, tally.total)
        assertEquals(1, tally.counts[BlankScenario.HUGE] ?: 0)
        assertEquals(1, tally.counts[BlankScenario.TINY] ?: 0)
    }

    @Test
    fun statsEmptyDeterministic() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(0, stats.distinctFingerprints(emptyList()))
    }

    @Test
    fun differentInputsDifferentFingerprint() {
        val a = host.resolve(BlankInput(0.0, 30.0, 3.0, 90.0, 5.0))
        val b = host.resolve(BlankInput(100.0, 30.0, 3.0, 90.0, 5.0))
        assertTrue(stats.fingerprint(a) != stats.fingerprint(b))
    }

    @Test
    fun normalRatio() {
        val inputs = listOf(
            BlankInput(100.0, 30.0, 3.0, 90.0, 5.0),
            BlankInput(0.0, 30.0, 3.0, 90.0, 5.0)
        )
        assertEquals(0.5, stats.normalRatio(host.resolveAll(inputs)), 1e-9)
    }

    // 主路径：正常规范输入落 NORMAL，回退码 0，五项截断值原样保留。
    @Test
    fun normalInputKeepsValuesAndZeroCode() {
        val o = host.resolve(BlankInput(100.0, 30.0, 3.0, 90.0, 5.0))
        assertEquals(BlankScenario.NORMAL, o.scenario)
        assertEquals(0, o.fallbackCode)
        assertEquals(100.0, o.areaM2, 1e-9)
        assertEquals(30.0, o.thicknessMm, 1e-9)
        assertEquals(5.0, o.lossRatePct, 1e-9)
    }

    // 边界：按字段名截断，超上限压到业务上限；字段名查不到按 0 兜底。
    @Test
    fun clampNamedCapsKnownFieldAndZeroesUnknown() {
        assertEquals(10000.0, host.clampNamed("areaM2", 15000.0), 1e-9)
        assertEquals(0.0, host.clampNamed("unknownField", 1234.0), 1e-9)
    }
}
