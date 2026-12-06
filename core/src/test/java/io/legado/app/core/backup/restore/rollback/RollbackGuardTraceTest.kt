package io.legado.app.core.backup.restore.rollback

import io.legado.app.core.backup.restore.plan.RestoreAction
import io.legado.app.core.backup.restore.plan.RestoreStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rollback 包单测：逆序回滚、跳过不回滚、中途失败保留部分待人工、留痕计数与空样本不除零。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class RollbackGuardTraceTest {

    private fun step(entity: String, action: RestoreAction = RestoreAction.OVERWRITE) =
        RestoreStep(entity = entity, action = action)

    // —— 回滚顺序编排 ——

    @Test
    fun `回滚按执行逆序排列`() {
        val plan = RollbackPlan.from(
            steps = listOf(step("a"), step("b"), step("c")),
            executed = setOf("a", "b", "c"),
        )
        assertEquals(listOf("c", "b", "a"), plan.rollbackEntities)
        assertTrue(plan.skippedEntities.isEmpty())
    }

    @Test
    fun `跳过步骤不回滚但进跳过留痕`() {
        val plan = RollbackPlan.from(
            steps = listOf(step("a"), step("cover", RestoreAction.SKIP), step("b")),
            executed = setOf("a", "cover", "b"),
        )
        assertEquals(listOf("b", "a"), plan.rollbackEntities)
        assertEquals(listOf("cover"), plan.skippedEntities)
    }

    @Test
    fun `未执行步骤不进回滚清单`() {
        val plan = RollbackPlan.from(
            steps = listOf(step("a"), step("b")),
            executed = setOf("a"),
        )
        assertEquals(listOf("a"), plan.rollbackEntities)
    }

    // —— 回滚守卫 ——

    @Test
    fun `全部回滚成功落 DONE`() {
        val plan = RollbackPlan(listOf("c", "b", "a"), emptyList())
        val outcome = RollbackGuard.guard(plan, failedEntities = emptySet())
        assertEquals(listOf("c", "b", "a"), outcome.rolledBack)
        assertTrue(outcome.pendingManual.isEmpty())
        assertEquals(RollbackMark.DONE, outcome.mark)
        assertTrue(outcome.allCleared())
    }

    @Test
    fun `中途再失败保留已完成部分失败点及其余待人工`() {
        val plan = RollbackPlan(listOf("c", "b", "a"), emptyList())
        val outcome = RollbackGuard.guard(plan, failedEntities = setOf("b"))
        assertEquals(listOf("c"), outcome.rolledBack)
        assertEquals(listOf("b", "a"), outcome.pendingManual)
        assertEquals(RollbackMark.PARTIAL_PENDING_MANUAL, outcome.mark)
        assertFalse(outcome.allCleared())
    }

    @Test
    fun `无待回滚步骤落 NOT_EXECUTED`() {
        val outcome = RollbackGuard.guard(RollbackPlan(emptyList(), emptyList()), emptySet())
        assertTrue(outcome.rolledBack.isEmpty())
        assertTrue(outcome.pendingManual.isEmpty())
        assertEquals(RollbackMark.NOT_EXECUTED, outcome.mark)
    }

    @Test
    fun `计划外失败实体不触达回滚清单`() {
        val plan = RollbackPlan(listOf("c", "b", "a"), emptyList())
        val outcome = RollbackGuard.guard(plan, failedEntities = setOf("ghost"))
        assertEquals(listOf("c", "b", "a"), outcome.rolledBack)
        assertEquals(RollbackMark.DONE, outcome.mark)
    }

    // —— 快照标记 ——

    @Test
    fun `检查点保留实体步骤号与时刻`() {
        val checkpoint = Checkpoint(entity = "books", stepNo = 3, atMs = 1700000000000L)
        assertEquals("books", checkpoint.entity)
        assertEquals(3, checkpoint.stepNo)
        assertEquals(1700000000000L, checkpoint.atMs)
    }

    // —— 恢复留痕 ——

    @Test
    fun `空样本比率回零不除零`() {
        assertTrue(RestoreTrace.EMPTY.isEmpty())
        assertEquals(0.0, RestoreTrace.EMPTY.conflictRate(), 1e-9)
        assertEquals(0.0, RestoreTrace.EMPTY.rollbackRate(), 1e-9)
    }

    @Test
    fun `留痕计数与占比按步数归组`() {
        val trace = RestoreTrace(stepCount = 4, overwriteCount = 1, conflictCount = 2, rollbackCount = 1)
        assertFalse(trace.isEmpty())
        assertEquals(0.5, trace.conflictRate(), 1e-9)
        assertEquals(0.25, trace.rollbackRate(), 1e-9)
    }

    @Test
    fun `两段留痕逐字段累加`() {
        val merged = RestoreTrace.merge(
            RestoreTrace(stepCount = 2, overwriteCount = 1, conflictCount = 1, rollbackCount = 0),
            RestoreTrace(stepCount = 3, overwriteCount = 0, conflictCount = 1, rollbackCount = 1),
        )
        assertEquals(5, merged.stepCount)
        assertEquals(1, merged.overwriteCount)
        assertEquals(2, merged.conflictCount)
        assertEquals(1, merged.rollbackCount)
    }
}
