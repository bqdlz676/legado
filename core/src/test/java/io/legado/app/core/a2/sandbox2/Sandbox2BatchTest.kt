package io.legado.app.core.a2.sandbox2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sandbox2 三件（EvolutionStep / BatchEvolution / Sandbox2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：种子序列外部注入，本件不持随机源；种群夹在上下限之间；非法输入
 * 状态原样回退标 invalid；批量缺位种子按 0 补并计数。每条用例标注「改坏哪条规则会让它红」。
 */
class Sandbox2BatchTest {

    private fun seedState(pop: Double, step: Int = 0) = PopulationState(pop, step, 0)

    /** 正常：零号种子无调制，种群按基础生长率增长。 */
    @Test
    fun stepGrowsByBaseRateWithZeroSeed() {
        val report = EvolutionStep.step(
            current = seedState(100.0),
            minPop = 0.0,
            maxPop = 1000.0,
            seed = 0,
            growthRate = 0.1,
            bias = 0.0,
        )
        assertEquals(110.0, report.state.population, 1e-9)
        assertEquals(0.1, report.growth, 1e-9)
        assertEquals(Sandbox2Verdict.Assumed, report.verdict)
    }

    /** 确定性：同一种子序列复跑两步，种群与生长率完全一致。 */
    @Test
    fun sameSeedSequenceReplaysDeterministically() {
        val first = EvolutionStep.step(seedState(100.0), 0.0, 1000.0, 3, 0.1, 0.0)
        val second = EvolutionStep.step(seedState(100.0), 0.0, 1000.0, 3, 0.1, 0.0)
        assertEquals(first.state.population, second.state.population, 1e-9)
        assertEquals(first.growth, second.growth, 1e-9)
    }

    /** 正常：种子按取模调制生长率，非零种子结果偏离零号种子基线。 */
    @Test
    fun seedModulatesGrowthRate() {
        val base = EvolutionStep.step(seedState(100.0), 0.0, 1000.0, 0, 0.1, 0.0)
        val seeded = EvolutionStep.step(seedState(100.0), 0.0, 1000.0, 6, 0.1, 0.0)
        assertTrue(kotlin.math.abs(seeded.growth - base.growth) > 1e-9)
        assertTrue(seeded.state.population in 100.0..120.0)
    }

    /** 夹取：生长后越过上限，种群夹到上限并标 clampedHigh。 */
    @Test
    fun populationClampedAtUpperBound() {
        val report = EvolutionStep.step(
            current = seedState(900.0),
            minPop = 0.0,
            maxPop = 950.0,
            seed = 0,
            growthRate = 0.2,
            bias = 0.0,
        )
        assertTrue(report.clampedHigh)
        assertFalse(report.clampedLow)
        assertEquals(950.0, report.state.population, 1e-9)
        assertEquals(Sandbox2Verdict.Clamped, report.verdict)
    }

    /** 夹取：收缩后低于下限，种群夹到下限并标 clampedLow。 */
    @Test
    fun populationClampedAtLowerBound() {
        val report = EvolutionStep.step(
            current = seedState(10.0),
            minPop = 20.0,
            maxPop = 1000.0,
            seed = 0,
            growthRate = -0.5,
            bias = 0.0,
        )
        assertTrue(report.clampedLow)
        assertEquals(20.0, report.state.population, 1e-9)
        assertEquals(Sandbox2Verdict.Clamped, report.verdict)
    }

    /** 边界：上下限相等时种群被钉死在该值，无论生长方向。 */
    @Test
    fun equalBoundsPinPopulation() {
        val report = EvolutionStep.step(
            current = seedState(50.0),
            minPop = 50.0,
            maxPop = 50.0,
            seed = 2,
            growthRate = 0.3,
            bias = 0.0,
        )
        assertEquals(50.0, report.state.population, 1e-9)
        assertEquals(Sandbox2Verdict.Clamped, report.verdict)
    }

    /** 非法输入：上限低于下限判 invalid，状态原样回退，不抛异常。 */
    @Test
    fun invertedBoundsReturnInvalidState() {
        val current = seedState(100.0)
        val report = EvolutionStep.step(
            current = current,
            minPop = 80.0,
            maxPop = 50.0,
            seed = 0,
            growthRate = 0.1,
            bias = 0.0,
        )
        assertEquals(Sandbox2Verdict.Invalid, report.verdict)
        assertEquals(100.0, report.state.population, 1e-9)
        assertEquals(0, report.state.step)
    }

    /** 非法输入：种群为负判 invalid，状态原样回退。 */
    @Test
    fun negativePopulationIsInvalid() {
        val report = EvolutionStep.step(
            current = seedState(-4.0),
            minPop = 0.0,
            maxPop = 1000.0,
            seed = 0,
            growthRate = 0.1,
            bias = 0.0,
        )
        assertEquals(Sandbox2Verdict.Invalid, report.verdict)
        assertEquals(-4.0, report.state.population, 1e-9)
    }

    /** 非法输入：生长率为 NaN 判 invalid，不产生 NaN 种群。 */
    @Test
    fun nanGrowthRateIsInvalid() {
        val report = EvolutionStep.step(
            current = seedState(100.0),
            minPop = 0.0,
            maxPop = 1000.0,
            seed = 0,
            growthRate = Double.NaN,
            bias = 0.0,
        )
        assertEquals(Sandbox2Verdict.Invalid, report.verdict)
        assertFalse(report.state.population.isNaN())
    }

    /** 批量：步数超过种子序列长度时，缺位种子按 0 补并计入 fallback。 */
    @Test
    fun shortSeedListFillsZeroAndCountsFallback() {
        val batch = BatchEvolution.run(
            initial = seedState(100.0),
            stepCount = 3,
            seeds = listOf(1, 2),
            minPop = 0.0,
            maxPop = 1000.0,
            growthRate = 0.1,
            bias = 0.0,
        )
        assertEquals(3, batch.steps.size)
        assertEquals(1, batch.seedFallbackCount)
        assertEquals(3, batch.finalState.step)
    }

    /** 批量：末步状态与逐步手动推进一致，编排层不另算生长口径。 */
    @Test
    fun batchFinalStateMatchesManualSteps() {
        val batch = BatchEvolution.run(
            initial = seedState(80.0),
            stepCount = 2,
            seeds = listOf(4, 5),
            minPop = 0.0,
            maxPop = 1000.0,
            growthRate = 0.1,
            bias = 0.0,
        )
        val first = EvolutionStep.step(seedState(80.0), 0.0, 1000.0, 4, 0.1, 0.0)
        val second = EvolutionStep.step(first.state, 0.0, 1000.0, 5, 0.1, 0.0)
        assertEquals(second.state.population, batch.finalState.population, 1e-9)
    }

    /** 非法输入：步数 ≤0 批量判 invalid，报告序列为空，状态回退初始值。 */
    @Test
    fun nonPositiveStepCountIsInvalid() {
        val batch = BatchEvolution.run(
            initial = seedState(80.0),
            stepCount = 0,
            seeds = listOf(1),
            minPop = 0.0,
            maxPop = 1000.0,
            growthRate = 0.1,
            bias = 0.0,
        )
        assertEquals(Sandbox2Verdict.Invalid, batch.verdict)
        assertTrue(batch.steps.isEmpty())
        assertEquals(80.0, batch.finalState.population, 1e-9)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Sandbox2StatsRecorder().snapshot()
        assertEquals(Sandbox2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgPopulation, 1e-9)
    }

    /** 正常：统计累加步数、上下限夹取计数与末步种群。 */
    @Test
    fun recorderAggregatesEvolutionFacts() {
        val recorder = Sandbox2StatsRecorder()
        val good = BatchEvolution.run(
            seedState(100.0), 2, listOf(0, 0), 0.0, 1000.0, 0.1, 0.0,
        )
        recorder.record(good)
        val clamped = BatchEvolution.run(
            seedState(900.0), 1, listOf(0), 0.0, 950.0, 0.2, 0.0,
        )
        recorder.record(clamped)

        val stats = recorder.snapshot()
        assertEquals(3, stats.stepCount)
        assertEquals(1, stats.clampHighCount)
        assertEquals(0, stats.clampLowCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(950.0, stats.finalPopulation, 1e-9)
        assertTrue(stats.avgPopulation > 0.0)
    }

    /** 正常：夹取批次整批标 clamped，未夹取批次标 assumed。 */
    @Test
    fun batchVerdictReflectsStepClamps() {
        val free = BatchEvolution.run(
            seedState(100.0), 1, listOf(0), 0.0, 1000.0, 0.1, 0.0,
        )
        val pinned = BatchEvolution.run(
            seedState(50.0), 1, listOf(0), 50.0, 50.0, 0.3, 0.0,
        )
        assertEquals(Sandbox2Verdict.Assumed, free.verdict)
        assertEquals(Sandbox2Verdict.Clamped, pinned.verdict)
    }
}
