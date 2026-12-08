package io.legado.app.core.sourcedeepen

import io.legado.app.core.sourcedeepen.toggle.ToggleAction
import io.legado.app.core.sourcedeepen.toggle.ToggleBatcher
import io.legado.app.core.sourcedeepen.toggle.TogglePlan
import io.legado.app.core.sourcedeepen.toggle.ToggleRule
import io.legado.app.core.sourcedeepen.toggle.ToggleSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcedeepen/toggle 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：按来源 / 分组批量启停、混选并集去重、越界剔除留痕、noop 与计数回报、参数非法。
 */
class ToggleTest {

    private fun inventory() = listOf(
        ToggleRule("r1", "web_a", "g1", enabled = true),
        ToggleRule("r2", "web_a", "g2", enabled = false),
        ToggleRule("r3", "web_b", "g1", enabled = true),
        ToggleRule("r4", "web_b", "g2", enabled = false),
    )

    private fun select(
        action: ToggleAction,
        ids: List<String> = emptyList(),
        sources: List<String> = emptyList(),
        groups: List<String> = emptyList(),
    ) = ToggleSelection(action = action, ids = ids, sources = sources, groups = groups)

    private fun applySuccess(selection: ToggleSelection, inv: List<ToggleRule> = inventory()) =
        (ToggleBatcher.apply(inv, selection) as TogglePlan.Success)

    @Test
    fun `按来源批量启用`() {
        val plan = applySuccess(select(ToggleAction.ENABLE, sources = listOf("web_a")))
        assertEquals(2, plan.matchedIds.size)
        assertEquals(1, plan.changedIds.size)
        assertEquals(1, plan.noopIds.size)
        assertTrue(plan.snapshot.first { it.id == "r2" }.enabled)
    }

    @Test
    fun `按分组批量停用`() {
        val plan = applySuccess(select(ToggleAction.DISABLE, groups = listOf("g1")))
        assertEquals(listOf("r1", "r3"), plan.matchedIds)
        assertEquals(2, plan.changedIds.size)
        assertTrue(plan.snapshot.all { !it.enabled })
    }

    @Test
    fun `混取显式 id 与来源取并集`() {
        val plan = applySuccess(
            select(ToggleAction.ENABLE, ids = listOf("r1"), sources = listOf("web_b")),
        )
        assertEquals(listOf("r1", "r3", "r4"), plan.matchedIds)
    }

    @Test
    fun `显式 id 重复按 id 去重`() {
        val plan = applySuccess(select(ToggleAction.ENABLE, ids = listOf("r1", "r1")))
        assertEquals(1, plan.matchedIds.size)
        assertEquals(listOf("r1"), plan.duplicateIds)
        assertEquals(1, plan.counts.duplicate)
    }

    @Test
    fun `越界 id 剔除并留痕`() {
        val plan = applySuccess(select(ToggleAction.ENABLE, ids = listOf("r1", "ghost")))
        assertEquals(listOf("r1"), plan.matchedIds)
        assertEquals(listOf("ghost"), plan.missingIds)
        assertEquals(1, plan.counts.missing)
    }

    @Test
    fun `已处目标态记 noop 不改写`() {
        val plan = applySuccess(select(ToggleAction.ENABLE, ids = listOf("r1")))
        assertEquals(listOf("r1"), plan.noopIds)
        assertTrue(plan.changedIds.isEmpty())
    }

    @Test
    fun `停用快照目标态为停用`() {
        val plan = applySuccess(select(ToggleAction.DISABLE, sources = listOf("web_b")))
        assertEquals(1, plan.changedIds.size)
        assertTrue(plan.snapshot.all { !it.enabled })
    }

    @Test
    fun `空库存出空回执`() {
        val plan = ToggleBatcher.apply(emptyList(), select(ToggleAction.ENABLE, ids = listOf("r1")))
        assertTrue(plan is TogglePlan.Empty)
    }

    @Test
    fun `库存重复 id 出非法回执`() {
        val inv = listOf(
            ToggleRule("r1", "web_a", "g1", true),
            ToggleRule("r1", "web_a", "g2", false),
        )
        val plan = ToggleBatcher.apply(inv, select(ToggleAction.ENABLE, ids = listOf("r1")))
        assertTrue(plan is TogglePlan.InvalidParameter)
        assertEquals(listOf("r1"), (plan as TogglePlan.InvalidParameter).badIds)
    }

    @Test
    fun `选择条件空白 id 出非法回执`() {
        val plan = ToggleBatcher.apply(inventory(), select(ToggleAction.ENABLE, ids = listOf("  ")))
        assertTrue(plan is TogglePlan.InvalidParameter)
        assertEquals(1, (plan as TogglePlan.InvalidParameter).badIds.size)
    }

    @Test
    fun `计数回报与清单一致`() {
        val plan = applySuccess(
            select(ToggleAction.DISABLE, ids = listOf("r1", "r1", "ghost"), groups = listOf("g1")),
        )
        assertEquals(3, plan.counts.requestedExplicit)
        assertEquals(2, plan.counts.matched)
        assertEquals(2, plan.counts.changed)
        assertEquals(0, plan.counts.noop)
        assertEquals(1, plan.counts.missing)
        assertEquals(1, plan.counts.duplicate)
    }

    @Test
    fun `动作方向原样回传`() {
        val plan = applySuccess(select(ToggleAction.DISABLE, ids = listOf("r2")))
        assertEquals(ToggleAction.DISABLE, plan.action)
    }

    @Test
    fun `显式命中与分组命中交叉只算一次`() {
        val plan = applySuccess(
            select(ToggleAction.ENABLE, ids = listOf("r1"), groups = listOf("g1")),
        )
        assertEquals(listOf("r1", "r3"), plan.matchedIds)
        assertEquals(listOf("r1"), plan.duplicateIds)
    }
}
