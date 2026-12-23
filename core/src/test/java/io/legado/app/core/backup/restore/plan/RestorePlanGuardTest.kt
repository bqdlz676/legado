package io.legado.app.core.backup.restore.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plan 包单测：拓扑序与破环留痕、空计划 / 重复 / 未知实体兜底、覆盖数与清空标志。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class RestorePlanGuardTest {

    private fun step(entity: String, action: RestoreAction = RestoreAction.OVERWRITE, dep: List<String> = emptyList()) =
        RestoreStep(entity = entity, action = action, dependsOn = dep)

    // —— 拓扑排序 ——

    @Test
    fun `依赖实体先于被依赖实体落地`() {
        val order = RestoreOrder.plan(
            listOf(
                step("books", dep = listOf("settings")),
                step("settings"),
                step("marks", dep = listOf("books")),
            ),
        )
        assertEquals(listOf("settings", "books", "marks"), order.ordered)
        assertFalse(order.hasCycle())
    }

    @Test
    fun `同层无依赖按实体名字典序兜底`() {
        val order = RestoreOrder.plan(listOf(step("b"), step("a")))
        assertEquals(listOf("a", "b"), order.ordered)
    }

    @Test
    fun `有环不抛错环上实体字典序补出并留痕`() {
        val order = RestoreOrder.plan(
            listOf(step("a", dep = listOf("b")), step("b", dep = listOf("a")), step("c")),
        )
        assertTrue(order.hasCycle())
        assertEquals(listOf("a", "b"), order.cycleMembers)
        assertTrue(order.ordered.contains("a"))
        assertTrue(order.ordered.contains("b"))
        assertTrue(order.ordered.contains("c"))
    }

    @Test
    fun `自依赖计入成环留痕`() {
        val order = RestoreOrder.plan(listOf(step("solo", dep = listOf("solo"))))
        assertTrue(order.hasCycle())
        assertEquals(listOf("solo"), order.cycleMembers)
        assertEquals(listOf("solo"), order.ordered)
    }

    // —— 守卫三类非法情形 ——

    @Test
    fun `空计划落 EMPTY_PLAN 且 accepted 为空`() {
        val result = PlanGuard.check(emptyList(), knownEntities = setOf("books"))
        assertEquals(PlanIssue.EMPTY_PLAN, result.reasonCodes.single())
        assertTrue(result.accepted.isEmpty())
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun `重复步骤保留首条后条落 DUPLICATE_STEP`() {
        val result = PlanGuard.check(
            listOf(step("books"), step("books", RestoreAction.MERGE)),
            knownEntities = setOf("books"),
        )
        assertEquals(1, result.accepted.size)
        assertEquals(1, result.rejected.size)
        assertTrue(PlanIssue.DUPLICATE_STEP in result.reasonCodes)
        assertEquals("books", result.accepted[0].entity)
    }

    @Test
    fun `实体名不在已知集合落 UNKNOWN_ENTITY`() {
        val result = PlanGuard.check(listOf(step("ghost")), knownEntities = setOf("books"))
        assertTrue(PlanIssue.UNKNOWN_ENTITY in result.reasonCodes)
        assertEquals(1, result.rejected.size)
        assertTrue(result.accepted.isEmpty())
    }

    @Test
    fun `依赖指向未知实体落 UNKNOWN_ENTITY`() {
        val result = PlanGuard.check(
            listOf(step("books", dep = listOf("ghost"))),
            knownEntities = setOf("books"),
        )
        assertTrue(PlanIssue.UNKNOWN_ENTITY in result.reasonCodes)
        assertEquals(1, result.rejected.size)
    }

    // —— 整份计划归组 ——

    @Test
    fun `覆盖数清空标志与动作归组`() {
        val plan = RestorePlan.build(
            listOf(
                step("books", RestoreAction.OVERWRITE),
                step("marks", RestoreAction.MERGE),
                step("covers", RestoreAction.SKIP),
            ),
        )
        assertEquals(3, plan.stepCount())
        assertEquals(1, plan.expectedOverwriteCount)
        assertEquals(1, plan.mergeCount())
        assertEquals(1, plan.skipCount())
        assertTrue(plan.needsClearFirst)
    }

    @Test
    fun `无覆盖动作时不需先清空`() {
        val plan = RestorePlan.build(listOf(step("marks", RestoreAction.MERGE)))
        assertFalse(plan.needsClearFirst)
        assertEquals(0, plan.expectedOverwriteCount)
    }

    @Test
    fun `空计划快照计数全零不需清空`() {
        val plan = RestorePlan.EMPTY
        assertTrue(plan.isEmpty())
        assertEquals(0, plan.stepCount())
        assertEquals(0, plan.expectedOverwriteCount)
        assertFalse(plan.needsClearFirst)
    }
}
