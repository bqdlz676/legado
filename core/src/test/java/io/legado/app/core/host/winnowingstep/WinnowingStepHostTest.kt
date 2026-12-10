package io.legado.app.core.host.winnowingstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 脱粒净度阶测试：覆盖五阶归属、边界左闭右开、非标准兜底与统计空态。 */
class WinnowingStepHostTest {

    private val host = WinnowingStepHost()
    private val stats = WinnowingStepStats()

    @Test
    fun premiumAt98() {
        assertEquals(StepGrade.PREMIUM, host.assign(98.0).grade)
    }

    @Test
    fun cleanAt90() {
        assertEquals(StepGrade.CLEAN, host.assign(90.0).grade)
    }

    @Test
    fun fineAt80() {
        assertEquals(StepGrade.FINE, host.assign(80.0).grade)
    }

    @Test
    fun coarseAt70() {
        assertEquals(StepGrade.COARSE, host.assign(70.0).grade)
    }

    @Test
    fun roughAt50() {
        assertEquals(StepGrade.ROUGH, host.assign(50.0).grade)
    }

    @Test
    fun boundary95Premium() {
        assertEquals(StepGrade.PREMIUM, host.assign(95.0).grade)
    }

    @Test
    fun boundary85Clean() {
        assertEquals(StepGrade.CLEAN, host.assign(85.0).grade)
    }

    @Test
    fun boundary75Fine() {
        assertEquals(StepGrade.FINE, host.assign(75.0).grade)
    }

    @Test
    fun boundary60Coarse() {
        assertEquals(StepGrade.COARSE, host.assign(60.0).grade)
    }

    @Test
    fun nanFallsToRough() {
        val r = host.assign(Double.NaN, "sample-a")
        assertEquals(StepGrade.ROUGH, r.grade)
        assertTrue(r.note.contains("NaN"))
    }

    @Test
    fun above100PremiumAttribution() {
        val r = host.assign(120.0)
        assertEquals(StepGrade.PREMIUM, r.grade)
        assertTrue(r.note.contains("测量异常"))
    }

    @Test
    fun negativeFallsToRough() {
        assertEquals(StepGrade.ROUGH, host.assign(-3.0).grade)
    }

    @Test
    fun idempotentAssignSame() {
        val first = host.assign(82.0, "b")
        val second = host.assign(82.0, "b")
        assertEquals(first.grade, second.grade)
        assertEquals(first.purityPct, second.purityPct, 1e-12)
    }

    @Test
    fun statsTallyCountMatchesSamples() {
        val samples = listOf(
            PuritySample(98.0, "a"),
            PuritySample(80.0, "b"),
            PuritySample(55.0, "c")
        )
        val tally = stats.tally(host.assignAll(samples))
        assertEquals(3, tally.total)
        assertEquals(1, tally.counts[StepGrade.PREMIUM] ?: 0)
    }

    @Test
    fun statsEmptyDeterministic() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertTrue(tally.ratios.values.all { it == 0.0 })
    }

    @Test
    fun equalityAttributionNearBoundary() {
        assertEquals(StepGrade.FINE, host.assign(84.999).grade)
        assertEquals(StepGrade.CLEAN, host.assign(85.0).grade)
    }

    @Test
    fun cleanRatio() {
        val samples = listOf(
            PuritySample(96.0, "a"),
            PuritySample(90.0, "b"),
            PuritySample(70.0, "c")
        )
        val results = host.assignAll(samples)
        assertEquals(2.0 / 3.0, stats.cleanRatio(results), 1e-9)
    }

    @Test
    fun gradeOfCodeFallbackRough() {
        assertEquals(StepGrade.ROUGH, host.gradeOfCode("unknown"))
        assertEquals(StepGrade.PREMIUM, host.gradeOfCode("premium"))
    }

    // 主路径：净度 0.0 压标准区间下限等号，不判负值，归入毛谷。
    @Test
    fun zeroPurityStandardLowerBound() {
        assertTrue(host.isStandard(0.0))
        assertEquals(StepGrade.ROUGH, host.assign(0.0).grade)
    }

    // 边界：净度 100.0 压标准区间上限等号，不判超界，归入精选。
    @Test
    fun hundredPurityStandardUpperBound() {
        assertTrue(host.isStandard(100.0))
        assertEquals(StepGrade.PREMIUM, host.assign(100.0).grade)
    }
}
