package io.legado.app.core.a2.bootstrap2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bootstrap2 三件（PhaseSorter / BudgetAllotter / BootPhaseStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：依赖拓扑出执行序列与分层；空序列、重复 id、未知依赖、
 * 依赖环落 invalid 并带回退序列，不死循环、不抛异常；脏权重脏预算落 clamped；
 * 预算按权重摊分，卡住阶段砍半；统计批次、阶段、环、降级与平均预算逐项对账。
 */
class Bootstrap2BatchTest {

    /** 正常：单依赖两阶段，先依赖后被依赖，分层各一层。 */
    @Test
    fun dependencyOrdersBaseBeforeDependent() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("b", listOf("a"), 1, 100),
                PhaseDef("a", emptyList(), 1, 100),
            ),
        )
        assertTrue(outcome is PhaseOrder.Assumed)
        val assumed = outcome as PhaseOrder.Assumed
        assertEquals(listOf("a", "b"), assumed.ordered)
        assertEquals(listOf(listOf("a"), listOf("b")), assumed.levels)
    }

    /** 正常：互不依赖的同批阶段进同一层，按 id 排序保证确定性。 */
    @Test
    fun independentPhasesShareLevel() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("b", emptyList(), 1, 100),
                PhaseDef("a", emptyList(), 1, 100),
            ),
        )
        val assumed = outcome as PhaseOrder.Assumed
        assertEquals(listOf("a", "b"), assumed.ordered)
        assertEquals(1, assumed.levels.size)
    }

    /** 正常：菱形依赖三层展开，b、c 同层。 */
    @Test
    fun diamondDependencyLevels() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("d", listOf("b", "c"), 1, 100),
                PhaseDef("b", listOf("a"), 1, 100),
                PhaseDef("c", listOf("a"), 1, 100),
                PhaseDef("a", emptyList(), 1, 100),
            ),
        )
        val assumed = outcome as PhaseOrder.Assumed
        assertEquals(listOf("a", "b", "c", "d"), assumed.ordered)
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("d")), assumed.levels)
    }

    /** 非法：空阶段序列落 Invalid，回退序列为空，不抛异常。 */
    @Test
    fun emptyPhaseListIsInvalid() {
        val outcome = PhaseSorter.order(emptyList())
        assertTrue(outcome is PhaseOrder.Invalid)
        val invalid = outcome as PhaseOrder.Invalid
        assertTrue(invalid.reason.isNotEmpty())
        assertTrue(invalid.fallbackOrdered.isEmpty())
    }

    /** 非法：重复 id 落 Invalid，回退序列保留入参次序。 */
    @Test
    fun duplicateIdIsInvalid() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("a", emptyList(), 1, 100),
                PhaseDef("a", emptyList(), 1, 100),
            ),
        )
        assertTrue(outcome is PhaseOrder.Invalid)
        assertEquals(listOf("a", "a"), (outcome as PhaseOrder.Invalid).fallbackOrdered)
    }

    /** 非法：依赖未定义阶段落 Invalid，未知依赖原因外露。 */
    @Test
    fun unknownDependencyIsInvalid() {
        val outcome = PhaseSorter.order(
            listOf(PhaseDef("a", listOf("ghost"), 1, 100)),
        )
        assertTrue(outcome is PhaseOrder.Invalid)
        assertTrue((outcome as PhaseOrder.Invalid).reason.contains("ghost"))
    }

    /** 非法：两阶段互依赖构成环，落 Invalid 且不死循环，回退入参次序。 */
    @Test
    fun circularDependencyIsInvalid() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("a", listOf("b"), 1, 100),
                PhaseDef("b", listOf("a"), 1, 100),
            ),
        )
        assertTrue(outcome is PhaseOrder.Invalid)
        val invalid = outcome as PhaseOrder.Invalid
        assertTrue(invalid.reason.contains("环"))
        assertEquals(listOf("a", "b"), invalid.fallbackOrdered)
    }

    /** 边界：负权重与负预算落 Clamped，执行序列仍完整给出。 */
    @Test
    fun dirtyWeightAndBudgetAreClamped() {
        val outcome = PhaseSorter.order(
            listOf(
                PhaseDef("a", emptyList(), -2, -50),
                PhaseDef("b", listOf("a"), 1, 100),
            ),
        )
        assertTrue(outcome is PhaseOrder.Clamped)
        val clamped = outcome as PhaseOrder.Clamped
        assertTrue(clamped.reason.contains("权重"))
        assertTrue(clamped.reason.contains("预算"))
        assertEquals(listOf("a", "b"), clamped.ordered)
    }

    /** 正常：预算按权重比例摊分，末位阶段拿余数。 */
    @Test
    fun allotSplitsByWeight() {
        val budgets = BudgetAllotter.allot(
            totalBudgetMs = 300L,
            defs = listOf(
                PhaseDef("a", emptyList(), 1, 100),
                PhaseDef("b", emptyList(), 2, 100),
            ),
        )
        assertEquals(2, budgets.size)
        assertEquals(100L, budgets[0].allocatedMs)
        assertEquals(200L, budgets[1].allocatedMs)
        assertEquals(1.0 / 3.0, budgets[0].share, 1e-9)
        assertEquals(2.0 / 3.0, budgets[1].share, 1e-9)
    }

    /** 非法：总预算非正，各阶段预算归 0 并标降级，不抛异常。 */
    @Test
    fun nonPositiveBudgetDegradesAll() {
        val budgets = BudgetAllotter.allot(
            totalBudgetMs = 0L,
            defs = listOf(PhaseDef("a", emptyList(), 1, 100)),
        )
        assertEquals(1, budgets.size)
        assertEquals(0L, budgets[0].allocatedMs)
        assertTrue(budgets[0].degraded)
        assertEquals(0.0, budgets[0].share, 1e-9)
    }

    /** 边界：空阶段表返回空预算表。 */
    @Test
    fun emptyDefsAllotEmpty() {
        assertTrue(BudgetAllotter.allot(1000L, emptyList()).isEmpty())
    }

    /** 边界：非正权重按中性权重参与均分，不被排除出表。 */
    @Test
    fun nonPositiveWeightUsesNeutral() {
        val budgets = BudgetAllotter.allot(
            totalBudgetMs = 200L,
            defs = listOf(
                PhaseDef("a", emptyList(), 0, 100),
                PhaseDef("b", emptyList(), 2, 100),
            ),
        )
        assertEquals(2, budgets.size)
        assertTrue(budgets[0].share in 0.0..1.0)
        assertTrue(budgets[1].share in 0.0..1.0)
    }

    /** 正常：卡住阶段预算砍半并标降级，其余阶段保持原值。 */
    @Test
    fun degradeHalvesStuckPhase() {
        val budgets = BudgetAllotter.allot(
            totalBudgetMs = 300L,
            defs = listOf(
                PhaseDef("a", emptyList(), 1, 100),
                PhaseDef("b", emptyList(), 2, 100),
            ),
        )
        val degraded = BudgetAllotter.degrade("a", budgets)
        assertEquals(50L, degraded[0].allocatedMs)
        assertTrue(degraded[0].degraded)
        assertEquals(200L, degraded[1].allocatedMs)
    }

    /** 边界：降级目标不在表内时原样返回，不猜阶段、不补预算。 */
    @Test
    fun degradeUnknownIdLeavesBudgetUntouched() {
        val budgets = BudgetAllotter.allot(
            totalBudgetMs = 100L,
            defs = listOf(PhaseDef("a", emptyList(), 1, 100)),
        )
        val untouched = BudgetAllotter.degrade("ghost", budgets)
        assertEquals(budgets, untouched)
    }

    /** 对账：批次、排定阶段、环、降级计数与平均预算逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordBatchCycleDegradeAndAverage() {
        val recorder = BootPhaseStatsRecorder()
        recorder.recordBatch(orderedPhaseCount = 2, budgetMsList = listOf(100L, 200L))
        recorder.recordCycle()
        recorder.recordDegraded()
        val stats = recorder.snapshot()
        assertEquals(1L, stats.plannedCount)
        assertEquals(2L, stats.orderedCount)
        assertEquals(1L, stats.cycleCount)
        assertEquals(1L, stats.degradedCount)
        assertEquals(150.0, stats.averageBudgetMs, 1e-9)

        assertEquals(0L, BootPhaseStats.EMPTY.plannedCount)
        assertEquals(0.0, BootPhaseStats.EMPTY.averageBudgetMs, 1e-9)
        assertEquals(0.0, BootPhaseStatsRecorder().snapshot().averageBudgetMs, 1e-9)
    }
}
