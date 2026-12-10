package io.legado.app.core.host.copperredstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 分阶包测试：五阶区间、四道边界归属（归高阶）、NaN 与负值、幂等、单调性、分布覆盖。
// 断言口径：边界值归更还原一侧；非法读数带错误码且不抛异常。

private val host = CopperRedStepHost()
private val stats = CopperRedStepStats()

@Test
fun `高氧分压归入氧化阶`() {
    assertEquals(CopperRedStep.OXIDATION, host.classify(21.0).step)
}

@Test
fun `极低氧分压归入强还原阶`() {
    assertEquals(CopperRedStep.STRONG_REDUCTION, host.classify(0.001).step)
}

@Test
fun `轻还原区间落轻还原`() {
    assertEquals(CopperRedStep.LIGHT_REDUCTION, host.classify(3.0).step)
}

@Test
fun `中还原区间落中还原`() {
    assertEquals(CopperRedStep.MEDIUM_REDUCTION, host.classify(0.5).step)
}

@Test
fun `重还原区间落重还原`() {
    assertEquals(CopperRedStep.HEAVY_REDUCTION, host.classify(0.05).step)
}

@Test
fun `边界 b1 归高阶轻还原`() {
    // 写死规则：等于 5.0 kPa 不入氧化，归轻还原。
    assertEquals(CopperRedStep.LIGHT_REDUCTION, host.classify(CopperRedStepBoundaries.B1_KPA).step)
}

@Test
fun `边界 b2 归高阶中还原`() {
    assertEquals(CopperRedStep.MEDIUM_REDUCTION, host.classify(CopperRedStepBoundaries.B2_KPA).step)
}

@Test
fun `边界 b3 归高阶重还原`() {
    assertEquals(CopperRedStep.HEAVY_REDUCTION, host.classify(CopperRedStepBoundaries.B3_KPA).step)
}

@Test
fun `边界 b4 归高阶强还原`() {
    assertEquals(CopperRedStep.STRONG_REDUCTION, host.classify(CopperRedStepBoundaries.B4_KPA).step)
}

@Test
fun `NaN 读数返回 NaN 错误码`() {
    assertEquals(CopperRedStepError.PO2_NAN, host.classify(Double.NaN).errorCode)
}

@Test
fun `负氧分压返回负值错误码`() {
    assertEquals(CopperRedStepError.PO2_NEGATIVE, host.classify(-1.0).errorCode)
}

@Test
fun `无穷大读数返回非有限错误码`() {
    assertEquals(CopperRedStepError.PO2_NAN, host.classify(Double.POSITIVE_INFINITY).errorCode)
    assertEquals(CopperRedStepError.PO2_NAN, host.classify(Double.NEGATIVE_INFINITY).errorCode)
}

@Test
fun `无穷大读数不计入合法分布`() {
    val outputs = host.classifyMany(listOf(21.0, Double.POSITIVE_INFINITY))
    val summary = stats.summarize(outputs)
    assertEquals(1, summary.distribution.invalidCount)
    assertEquals(0.0, summary.meanStageIndex, 0.001)
}

@Test
fun `同一读数两次落阶一致（幂等）`() {
    val first = host.classify(0.5)
    val second = host.classify(0.5)
    assertEquals(first.step, second.step)
    assertEquals(first.stageIndex, second.stageIndex)
}

@Test
fun `批量落阶不抛异常`() {
    host.classifyMany(listOf(21.0, 5.0, 1.0, 0.1, 0.01, 0.001, Double.NaN, -3.0))
}

@Test
fun `氧分压越高阶位索引越小（单调）`() {
    val high = host.classify(21.0)
    val low = host.classify(0.001)
    assertTrue(high.stageIndex < low.stageIndex)
}

@Test
fun `边界归属规则为归高阶`() {
    assertTrue(host.boundaryOwnershipIsHigherStage())
}

@Test
fun `五阶各取一样分布全覆盖`() {
    val outputs = host.classifyMany(listOf(21.0, 3.0, 0.5, 0.05, 0.001))
    val summary = stats.summarize(outputs)
    assertTrue(summary.allStagesCovered)
    assertEquals(5, outputs.size)
}

@Test
fun `非法读数不计入平均阶位`() {
    val outputs = host.classifyMany(listOf(21.0, Double.NaN, -1.0))
    val summary = stats.summarize(outputs)
    assertEquals(2, summary.distribution.invalidCount)
    assertEquals(0.0, summary.meanStageIndex, 0.001)
}

@Test
fun `transition reducing steady and invalid branches`() {
    val ox = host.classify(21.0)
    val mid = host.classify(0.5)
    val drift = host.transition(ox, mid)
    assertEquals(CopperRedTrend.REDUCING_DRIFT, drift.trend)
    assertEquals(2, drift.stageGap)
    val steady = host.transition(mid, mid)
    assertEquals(CopperRedTrend.STEADY, steady.trend)
    assertEquals(0, steady.stageGap)
    val bad = host.classify(Double.NaN)
    val invalid = host.transition(ox, bad)
    assertEquals(CopperRedTrend.INVALID, invalid.trend)
    assertEquals(0, invalid.stageGap)
}

@Test
fun `sequence trend reducing oxidizing steady and single sample`() {
    assertEquals(CopperRedTrend.REDUCING_DRIFT, host.sequenceTrend(listOf(21.0, 0.001)))
    assertEquals(CopperRedTrend.OXIDIZING_DRIFT, host.sequenceTrend(listOf(0.001, 21.0)))
    assertEquals(CopperRedTrend.STEADY, host.sequenceTrend(listOf(0.5, 0.5)))
    assertEquals(CopperRedTrend.INVALID, host.sequenceTrend(listOf(0.5)))
}

@Test
fun `physical plausibility range boundaries and non finite`() {
    assertTrue(host.isPhysicallyPlausible(0.0))
    assertTrue(host.isPhysicallyPlausible(100.0))
    assertFalse(host.isPhysicallyPlausible(Double.NaN))
    assertFalse(host.isPhysicallyPlausible(150.0))
}

@Test
fun `stage profile carries label description and note`() {
    val profile = host.stageProfile(CopperRedStep.OXIDATION)
    assertTrue(profile.contains("氧化"))
}

@Test
fun `stats dominant reduction strongest oxidation heavy count and spread`() {
    val outputs = host.classifyMany(listOf(21.0, 3.0, 0.5, 0.05, 0.001))
    assertEquals(CopperRedStep.OXIDATION, stats.dominantStep(outputs))
    assertEquals(0.8, stats.reductionRatio(outputs), 0.001)
    assertEquals(CopperRedStep.STRONG_REDUCTION, stats.strongestReduction(outputs)!!.step)
    assertEquals(CopperRedStep.OXIDATION, stats.mostOxidized(outputs)!!.step)
    assertEquals(0.2, stats.oxidationRatio(outputs), 0.001)
    assertEquals(2, stats.heavyReductionCount(outputs))
    assertEquals(4, stats.stageIndexSpread(outputs))
}
