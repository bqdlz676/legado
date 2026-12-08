package io.legado.app.core.host.inchruleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * InchruleBlankHost 单元测试：六种兜底情形、归一化取值、非空承诺、
 * 幂等、空态统计。JUnit4。
 */
class InchruleBlankHostTest {

    private val host = InchruleBlankHost()

    /** 空刻度：样本 null，返回空刻度兜底对象，对象本身非 null。 */
    @Test
    fun nullSamplesAreEmptyScale() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 0.5, null, "t"))
        assertNotNull(outcome)
        assertFalse(outcome.ok)
        assertEquals(InchruleBlankCase.EMPTY_SCALE.code, outcome.caseCode)
        assertEquals(0, outcome.sampleCount)
        assertEquals(0, outcome.validSampleCount)
    }

    /** 空刻度：样本为空表，同码兜底。 */
    @Test
    fun emptySamplesAreEmptyScale() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 0.5, emptyList(), "t"))
        assertEquals(InchruleBlankCase.EMPTY_SCALE.code, outcome.caseCode)
    }

    /** 零臂长：臂长为 0.0，按零臂长兜底，臂长哨兵为零值。 */
    @Test
    fun zeroArmLengthIsZeroArm() {
        val outcome = host.resolve(InchruleBlankInput(0.0, 0.5, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.ZERO_ARM.code, outcome.caseCode)
        assertEquals(0.0, outcome.normalizedArm, 1e-9)
    }

    /** 零臂长：臂长为 null，同样按零臂长兜底。 */
    @Test
    fun nullArmLengthIsZeroArm() {
        val outcome = host.resolve(InchruleBlankInput(null, 0.5, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.ZERO_ARM.code, outcome.caseCode)
    }

    /** 负分度：符号异常，归一化后分度取绝对值且为正。 */
    @Test
    fun negativeDivisionIsAbsNormalized() {
        val outcome = host.resolve(InchruleBlankInput(100.0, -0.3, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.NEGATIVE_DIVISION.code, outcome.caseCode)
        assertEquals(0.3, outcome.normalizedDivision, 1e-9)
        assertTrue(outcome.normalizedDivision > 0.0)
    }

    /** 全 NaN：样本非空但全部 NaN，有效样本数为零。 */
    @Test
    fun allNanSamplesAreAllNan() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 0.5, listOf(Double.NaN, Double.NaN), "t"))
        assertEquals(InchruleBlankCase.ALL_NAN.code, outcome.caseCode)
        assertEquals(2, outcome.sampleCount)
        assertEquals(0, outcome.validSampleCount)
    }

    /** 极巨：臂长达到极巨阈值，截断到极巨哨兵。 */
    @Test
    fun hugeArmIsClamped() {
        val outcome = host.resolve(InchruleBlankInput(2e300, 0.5, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.HUGE.code, outcome.caseCode)
        assertEquals(InchruleBlankConstants.HUGE_SENTINEL, outcome.normalizedArm, 1e-9)
    }

    /** 极微：分度达到极微阈值，抬升到极微哨兵。 */
    @Test
    fun tinyDivisionIsRaised() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 1e-301, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.TINY.code, outcome.caseCode)
        assertEquals(InchruleBlankConstants.TINY_SENTINEL, outcome.normalizedDivision, 1e-9)
    }

    /** 正常输入：臂长、分度、样本均合法，ok 为 true。 */
    @Test
    fun normalInputPassesThrough() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0, 2.0), "t"))
        assertTrue(outcome.ok)
        assertEquals(InchruleBlankCase.NORMAL.code, outcome.caseCode)
        assertEquals(100.0, outcome.normalizedArm, 1e-9)
        assertEquals(0.5, outcome.normalizedDivision, 1e-9)
        assertEquals(2, outcome.validSampleCount)
    }

    /** 非空承诺：六种情形加正常情形，结果对象都不为 null。 */
    @Test
    fun allOutcomesNonNull() {
        val inputs = listOf(
            InchruleBlankInput(null, null, null, "a"),
            InchruleBlankInput(0.0, 0.5, listOf(1.0), "b"),
            InchruleBlankInput(100.0, -0.2, listOf(1.0), "c"),
            InchruleBlankInput(100.0, 0.5, listOf(Double.NaN), "d"),
            InchruleBlankInput(3e300, 0.5, listOf(1.0), "e"),
            InchruleBlankInput(100.0, 2e-302, listOf(1.0), "f"),
            InchruleBlankInput(100.0, 0.5, listOf(1.0), "g")
        )
        host.resolveAll(inputs).forEach { assertNotNull(it) }
    }

    /** 幂等：同一输入解析两次，情形码与归一化值一致。 */
    @Test
    fun resolveIsIdempotent() {
        val input = InchruleBlankInput(100.0, -0.4, listOf(1.0, Double.NaN), "t")
        assertTrue(host.sameInputTwice(input))
    }

    /** 混合样本：有效样本只统计有限值，NaN 不计入。 */
    @Test
    fun validCountCountsFiniteOnly() {
        val outcome = host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0, Double.NaN, 3.0), "t"))
        assertEquals(3, outcome.sampleCount)
        assertEquals(2, outcome.validSampleCount)
    }

    /** 非法浮点臂长：NaN 臂长按零臂长兜底，不崩。 */
    @Test
    fun nanArmFallsBackToZeroArm() {
        val outcome = host.resolve(InchruleBlankInput(Double.NaN, 0.5, listOf(1.0), "t"))
        assertEquals(InchruleBlankCase.ZERO_ARM.code, outcome.caseCode)
    }

    /** 统计：分情形计数正确，兜底条目单列。 */
    @Test
    fun statsCountPerCase() {
        val stats = InchruleBlankStats()
        val inputs = listOf(
            InchruleBlankInput(null, null, null, "a"),
            InchruleBlankInput(0.0, 0.5, listOf(1.0), "b"),
            InchruleBlankInput(100.0, 0.5, listOf(1.0), "c")
        )
        stats.recordAll(host.resolveAll(inputs))
        val snap = stats.snapshot()
        assertEquals(3, snap.total)
        assertEquals(1, snap.normalCount)
        assertEquals(2, snap.fallbackCount)
        assertEquals(1, snap.caseCount(InchruleBlankCase.EMPTY_SCALE.code))
        assertEquals(1, snap.caseCount(InchruleBlankCase.ZERO_ARM.code))
    }

    /** 空态：无记录时统计快照回落零值。 */
    @Test
    fun statsEmptyState() {
        val snap = InchruleBlankStats().snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, snap.fallbackRate, 1e-9)
        assertEquals(0.0, snap.normalRate, 1e-9)
    }

    /** 摘要描述：正常输入返回可读摘要。 */
    @Test
    fun describeReturnsSummary() {
        val summary = host.describe(InchruleBlankInput(100.0, 0.5, listOf(1.0), "t"))
        assertTrue(summary.isNotEmpty())
    }

    /** 情形清单：含正常与六类兜底，枚举首尾固定。 */
    @Test
    fun knownCasesListAllSeven() {
        val cases = host.knownCases()
        assertEquals(7, cases.size)
        assertEquals(InchruleBlankCase.NORMAL, cases.first())
        assertEquals(InchruleBlankCase.TINY, cases.last())
    }

    /** 摘要描述：正常与空刻度分别回各自固定文案。 */
    @Test
    fun describeConcreteSummaryByCase() {
        assertEquals("输入正常，刻度可读", host.describe(InchruleBlankInput(100.0, 0.5, listOf(1.0), "t")))
        assertEquals("无样本刻度，器具状态待补录", host.describe(InchruleBlankInput(null, null, null, "t")))
    }

    /** 结果率与兜底标记：有限样本占比按有限条数算，正常条目无兜底。 */
    @Test
    fun outcomeRateAndFallbackFlag() {
        val normal = host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0, Double.NaN, 3.0), "t"))
        assertEquals(2.0 / 3.0, normal.validSampleRate(), 1e-9)
        assertFalse(normal.hasFallback())
        val empty = host.resolve(InchruleBlankInput(null, null, null, "t"))
        assertTrue(empty.hasFallback())
        assertEquals(0.0, empty.validSampleRate(), 1e-9)
    }

    /** 统计：多数情形码即主导码。 */
    @Test
    fun dominantCaseCodeMatchesMajority() {
        val stats = InchruleBlankStats()
        stats.record(host.resolve(InchruleBlankInput(null, null, null, "a")))
        stats.record(host.resolve(InchruleBlankInput(null, null, null, "b")))
        stats.record(host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0), "c")))
        assertEquals(InchruleBlankCase.EMPTY_SCALE.code, stats.dominantCaseCode())
    }

    /** 统计：两账合并后合计与分布按码累加。 */
    @Test
    fun mergeAccumulatesTotalsAndCases() {
        val a = InchruleBlankStats()
        val b = InchruleBlankStats()
        a.record(host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0), "a")))
        b.record(host.resolve(InchruleBlankInput(null, null, null, "b")))
        a.merge(b)
        val snap = a.snapshot()
        assertEquals(2, snap.total)
        assertEquals(1, snap.normalCount)
        assertEquals(1, snap.fallbackCount)
        assertEquals(1, snap.caseCount(InchruleBlankCase.EMPTY_SCALE.code))
    }

    /** 统计：清空后回落空账。 */
    @Test
    fun resetReturnsEmptyLedger() {
        val stats = InchruleBlankStats()
        stats.record(host.resolve(InchruleBlankInput(100.0, 0.5, listOf(1.0), "t")))
        stats.reset()
        val snap = stats.snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0, snap.total)
    }
}
