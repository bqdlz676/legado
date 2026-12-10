package io.legado.app.core.a2.migrate2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * migrate2 三件（Step / Order / MigrateStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：回退请求标 ROLLBACK 拒绝；缺中间步标 GAP 并给可达
 * 最高版本；成环标 CYCLIC 拒绝执行；同层并列标 parallel；统计计数与版本跨度逐项
 * 对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Migrate2Test {

    /** 正常：单步直达目标版本，放行。 */
    @Test
    fun directStepIsAccepted() {
        val available = listOf(MigrationStep("s1", 1, 3))
        val result = MigrationStepPlanner.check(available, from = 1, to = 3)
        assertTrue(result.accepted)
        assertEquals(StepReason.OK, result.reason)
        assertEquals(3, result.reachableVersion)
    }

    /** 正常：多步链式可达，放行。 */
    @Test
    fun chainedStepsReachTarget() {
        val available = listOf(
            MigrationStep("s1", 1, 2),
            MigrationStep("s2", 2, 4),
        )
        val result = MigrationStepPlanner.check(available, from = 1, to = 4)
        assertTrue(result.accepted)
        assertEquals(StepReason.OK, result.reason)
    }

    /** 非法：目标版本低于当前版本，判 ROLLBACK 拒绝并留痕。 */
    @Test
    fun rollbackRequestIsRejected() {
        val available = listOf(MigrationStep("s1", 3, 1))
        val result = MigrationStepPlanner.check(available, from = 3, to = 1)
        assertFalse(result.accepted)
        assertEquals(StepReason.ROLLBACK, result.reason)
        assertEquals(null, result.reachableVersion)
    }

    /** 边界：起止同版本，视为无操作放行。 */
    @Test
    fun sameVersionIsAccepted() {
        val result = MigrationStepPlanner.check(emptyList(), from = 2, to = 2)
        assertTrue(result.accepted)
        assertEquals(StepReason.OK, result.reason)
    }

    /** 非法：链路中途断档，标 GAP，给出可达最高版本与缺号清单。 */
    @Test
    fun missingMiddleStepIsGapWithReachableVersion() {
        val available = listOf(MigrationStep("s1", 1, 2))
        val result = MigrationStepPlanner.check(available, from = 1, to = 4)
        assertFalse(result.accepted)
        assertEquals(StepReason.GAP, result.reason)
        assertEquals(2, result.reachableVersion)
        assertEquals(listOf(3, 4), result.gapMissing)
    }

    /** 边界：可用步骤自环，裁决必须断出不死循环，按 GAP 收口。 */
    @Test
    fun selfLoopChainDoesNotHang() {
        val available = listOf(
            MigrationStep("s1", 1, 2),
            MigrationStep("s2", 2, 1),
        )
        val result = MigrationStepPlanner.check(available, from = 1, to = 5)
        assertFalse(result.accepted)
        assertEquals(StepReason.GAP, result.reason)
        assertEquals(2, result.reachableVersion)
    }

    /** 正常：无依赖单步，拓扑序只出一层。 */
    @Test
    fun singleStepIsOrdered() {
        val result = StepOrderer.order(listOf(OrderStep("a", emptyList())))
        assertEquals(OrderStatus.ORDERED, result.status)
        assertEquals(listOf(listOf("a")), result.groups)
        assertFalse(result.parallel)
    }

    /** 正常：依赖串行，分层依次出队。 */
    @Test
    fun serialDepsAreLayered() {
        val steps = listOf(
            OrderStep("a", emptyList()),
            OrderStep("b", listOf("a")),
            OrderStep("c", listOf("b")),
        )
        val result = StepOrderer.order(steps)
        assertEquals(OrderStatus.ORDERED, result.status)
        assertEquals(listOf(listOf("a"), listOf("b"), listOf("c")), result.groups)
    }

    /** 正常：两个步骤互不相依同层并列，标 parallel。 */
    @Test
    fun independentSiblingsAreParallel() {
        val steps = listOf(
            OrderStep("a", emptyList()),
            OrderStep("b", emptyList()),
            OrderStep("c", listOf("a", "b")),
        )
        val result = StepOrderer.order(steps)
        assertEquals(OrderStatus.ORDERED, result.status)
        assertTrue(result.parallel)
        assertEquals(listOf("a", "b"), result.groups.first())
    }

    /** 非法：互相成环依赖，标 CYCLIC 并列出环内成员，不死循环。 */
    @Test
    fun cyclicDepsAreRejected() {
        val steps = listOf(
            OrderStep("a", listOf("b")),
            OrderStep("b", listOf("a")),
        )
        val result = StepOrderer.order(steps)
        assertEquals(OrderStatus.CYCLIC, result.status)
        assertTrue(result.groups.isEmpty())
        assertEquals(setOf("a", "b"), result.cycleMembers.toSet())
        assertFalse(result.parallel)
    }

    /** 对账：GAP 与 ROLLBACK 分别入账，OK 不进异常计数。 */
    @Test
    fun statsCountGapAndRollback() {
        val recorder = MigrateStatsRecorder()
        recorder.recordCheck(MigrationStepPlanner.check(listOf(MigrationStep("s1", 1, 2)), 1, 4))
        recorder.recordCheck(MigrationStepPlanner.check(emptyList(), 3, 1))
        recorder.recordCheck(MigrationStepPlanner.check(emptyList(), 2, 2))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.stepCheckCount)
        assertEquals(1L, stats.gapCount)
        assertEquals(1L, stats.rollbackCount)
    }

    /** 对账：cyclic/parallel 计数与历史最大版本跨度入账。 */
    @Test
    fun statsCountCyclicParallelAndSpan() {
        val recorder = MigrateStatsRecorder()
        recorder.recordOrder(StepOrderer.order(
            listOf(OrderStep("a", emptyList()), OrderStep("b", emptyList())),
        ))
        recorder.recordOrder(StepOrderer.order(
            listOf(OrderStep("a", listOf("b")), OrderStep("b", listOf("a"))),
        ))
        recorder.recordMigration(from = 1, to = 4)
        recorder.recordMigration(from = 0, to = 2)
        val stats = recorder.snapshot()
        assertEquals(2L, stats.orderCount)
        assertEquals(1L, stats.cyclicCount)
        assertEquals(1L, stats.parallelCount)
        assertEquals(3, stats.versionSpan)
    }

    /** 兜底：无记录时计数全归零。 */
    @Test
    fun emptyRecorderBaselineIsZero() {
        val stats = MigrateStatsRecorder().snapshot()
        assertEquals(0, stats.versionSpan)
        assertEquals(MigrateStats.Empty, stats)
    }
}
