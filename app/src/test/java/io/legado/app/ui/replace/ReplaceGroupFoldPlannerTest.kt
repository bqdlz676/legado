package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceGroupFoldPlanner] 与 [ReplaceGroupFoldState] 分组折叠 / 展开序状态机单测。
 *
 * 覆盖：空条目确定空序 / 空白组键拒绝 / 纯空白组键拒绝 / 重复组键拒绝 / 空组拒绝 / 组数超上限拒绝 /
 * 规则数超上限拒绝 / 恰为组数上限不拒绝 / 恰为规则数上限不拒绝 / 组间键名稳定序 / 组内规则键稳定序 /
 * 组内计数回挂 / 全展开 / 全折叠 / 已全展开确定无迁移 / 已全折叠确定无迁移 / 单组翻转只动目标组 /
 * 切换目标不明拒绝 / 混合展开态标志 / 事件提交迁移 / 重置基线 / 幂等 / 拒绝明细回挂 / 拒绝态空组清单 /
 * 默认全展开标志。每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，红绿只认云端 CI；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplaceGroupFoldPlannerTest {

    private fun rule(key: String) = ReplaceGroupFoldRule(key)

    private fun entry(groupKey: String, vararg rules: String) =
        ReplaceGroupFoldEntry(groupKey, rules.map { rule(it) })

    private fun planned(state: ReplaceGroupFoldState) = state as ReplaceGroupFoldState.Planned

    private fun groupKeys(state: ReplaceGroupFoldState): List<String> =
        planned(state).groups.map { it.groupKey }

    @Test
    fun `empty entry set returns empty planned order deterministically`() {
        val state = ReplaceGroupFoldPlanner.plan(emptyList())

        val planned = planned(state)
        assertTrue(planned.groups.isEmpty())
        assertTrue(planned.allExpanded)
        assertTrue(planned.allCollapsed)
    }

    @Test
    fun `blank group key rejected`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("", "r1")))

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.BLANK_GROUP_KEY, rejected.reason)
        assertEquals("", rejected.offendingGroupKey)
    }

    @Test
    fun `whitespace only group key rejected`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("   ", "r1")))

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.BLANK_GROUP_KEY, rejected.reason)
    }

    @Test
    fun `duplicate group key rejected with offending key`() {
        val state = ReplaceGroupFoldPlanner.plan(
            listOf(entry("A", "r1"), entry("A", "r2")),
        )

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.DUPLICATE_GROUP_KEY, rejected.reason)
        assertEquals("A", rejected.offendingGroupKey)
    }

    @Test
    fun `group with zero members rejected`() {
        val state = ReplaceGroupFoldPlanner.plan(
            listOf(entry("A", "r1"), entry("B")),
        )

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.EMPTY_GROUP_MEMBERS, rejected.reason)
        assertEquals("B", rejected.offendingGroupKey)
    }

    @Test
    fun `group count over limit rejected without partial release`() {
        val entries = (0..ReplaceGroupFoldLimits.MAX_GROUP_COUNT).map { entry("g$it", "r$it") }

        val state = ReplaceGroupFoldPlanner.plan(entries)

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.GROUP_COUNT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `rule count over limit rejected without truncating tail`() {
        val rules = (0..ReplaceGroupFoldLimits.MAX_RULE_COUNT).map { "r$it" }.toTypedArray()
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", *rules)))

        val rejected = state as ReplaceGroupFoldState.Rejected
        assertEquals(ReplaceGroupFoldRejectReason.RULE_COUNT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `group count exactly at limit does not reject`() {
        val entries = (0 until ReplaceGroupFoldLimits.MAX_GROUP_COUNT).map { entry("g$it", "r$it") }

        val state = ReplaceGroupFoldPlanner.plan(entries)

        assertTrue(state is ReplaceGroupFoldState.Planned)
        assertEquals(ReplaceGroupFoldLimits.MAX_GROUP_COUNT, groupKeys(state).size)
    }

    @Test
    fun `rule count exactly at limit does not reject`() {
        val rules = (0 until ReplaceGroupFoldLimits.MAX_RULE_COUNT).map { "r$it" }.toTypedArray()

        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", *rules)))

        val planned = planned(state)
        assertEquals(1, planned.groups.size)
        assertEquals(ReplaceGroupFoldLimits.MAX_RULE_COUNT, planned.groups.first().memberCount)
    }

    @Test
    fun `groups order by group key ascending under input permutation`() {
        val original = listOf(entry("C", "r1"), entry("A", "r2"), entry("B", "r3"))
        val shuffled = listOf(entry("B", "r3"), entry("C", "r1"), entry("A", "r2"))

        assertEquals(groupKeys(ReplaceGroupFoldPlanner.plan(original)), groupKeys(ReplaceGroupFoldPlanner.plan(shuffled)))
        assertEquals(listOf("A", "B", "C"), groupKeys(ReplaceGroupFoldPlanner.plan(original)))
    }

    @Test
    fun `members order by rule key ascending inside group`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "b", "a", "c")))

        val members = planned(state).groups.first().rules.map { it.key }
        assertEquals(listOf("a", "b", "c"), members)
    }

    @Test
    fun `planned groups carry member count matching rules size`() {
        val state = ReplaceGroupFoldPlanner.plan(
            listOf(entry("A", "r1", "r2"), entry("B", "r3")),
        )

        val groups = planned(state).groups
        assertEquals(2, groups[0].memberCount)
        assertEquals(1, groups[1].memberCount)
        assertEquals(3, groups.sumOf { it.memberCount })
    }

    @Test
    fun `expand all expands every group`() {
        val seeded = ReplaceGroupFoldPlanner.reduce(
            ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2"))),
            ReplaceGroupFoldEvent.CollapseAll,
        )

        val state = ReplaceGroupFoldPlanner.reduce(seeded, ReplaceGroupFoldEvent.ExpandAll)

        val planned = planned(state)
        assertTrue(planned.allExpanded)
        assertFalse(planned.allCollapsed)
        assertTrue(planned.groups.all { it.expanded })
    }

    @Test
    fun `collapse all collapses every group`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2")))

        val collapsed = ReplaceGroupFoldPlanner.reduce(state, ReplaceGroupFoldEvent.CollapseAll)

        val planned = planned(collapsed)
        assertTrue(planned.allCollapsed)
        assertFalse(planned.allExpanded)
        assertTrue(planned.groups.none { it.expanded })
    }

    @Test
    fun `expand all on already expanded state is deterministic no-op`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2")))

        val again = ReplaceGroupFoldPlanner.reduce(state, ReplaceGroupFoldEvent.ExpandAll)

        assertEquals(state, again)
        assertTrue(planned(again).allExpanded)
    }

    @Test
    fun `collapse all on already collapsed state is deterministic no-op`() {
        val seeded = ReplaceGroupFoldPlanner.reduce(
            ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2"))),
            ReplaceGroupFoldEvent.CollapseAll,
        )

        val again = ReplaceGroupFoldPlanner.reduce(seeded, ReplaceGroupFoldEvent.CollapseAll)

        assertEquals(seeded, again)
        assertTrue(planned(again).allCollapsed)
    }

    @Test
    fun `toggle group flips only the target group`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2"), entry("C", "r3")))

        val toggled = ReplaceGroupFoldPlanner.reduce(state, ReplaceGroupFoldEvent.ToggleGroup("B"))

        val groups = planned(toggled).groups
        assertEquals(false, groups.first { it.groupKey == "B" }.expanded)
        assertEquals(true, groups.first { it.groupKey == "A" }.expanded)
        assertEquals(true, groups.first { it.groupKey == "C" }.expanded)
    }

    @Test
    fun `toggle unknown group rejected with unknown key reason`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1")))

        val rejected = ReplaceGroupFoldPlanner.reduce(state, ReplaceGroupFoldEvent.ToggleGroup("ghost"))
                as ReplaceGroupFoldState.Rejected

        assertEquals(ReplaceGroupFoldRejectReason.UNKNOWN_GROUP_KEY, rejected.reason)
        assertEquals("ghost", rejected.offendingGroupKey)
    }

    @Test
    fun `mixed expansion flags neither all expanded nor all collapsed`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2")))
        val mixed = ReplaceGroupFoldPlanner.reduce(state, ReplaceGroupFoldEvent.ToggleGroup("A"))

        val planned = planned(mixed)
        assertFalse(planned.allExpanded)
        assertFalse(planned.allCollapsed)
    }

    @Test
    fun `entries submitted event plans through reducer`() {
        val state = ReplaceGroupFoldPlanner.reduce(
            ReplaceGroupFoldState.Planned(emptyList(), allExpanded = true, allCollapsed = true),
            ReplaceGroupFoldEvent.EntriesSubmitted(listOf(entry("B", "r1"), entry("A", "r2"))),
        )

        assertEquals(listOf("A", "B"), groupKeys(state))
    }

    @Test
    fun `reset event returns empty baseline state`() {
        val busy = ReplaceGroupFoldState.Planned(
            groups = listOf(ReplaceFoldGroup("A", listOf(rule("r1")), expanded = true)),
            allExpanded = true,
            allCollapsed = false,
        )

        val state = ReplaceGroupFoldPlanner.reduce(busy, ReplaceGroupFoldEvent.Reset)

        val planned = planned(state)
        assertTrue(planned.groups.isEmpty())
        assertTrue(planned.allExpanded)
        assertTrue(planned.allCollapsed)
    }

    @Test
    fun `plan is idempotent across repeated calls`() {
        val entries = listOf(entry("B", "b", "a"), entry("A", "c"))

        assertEquals(ReplaceGroupFoldPlanner.plan(entries), ReplaceGroupFoldPlanner.plan(entries))
    }

    @Test
    fun `rejected detail carries offending group key`() {
        val rejected = ReplaceGroupFoldPlanner.plan(
            listOf(entry("Dup", "r1"), entry("Dup", "r2")),
        ) as ReplaceGroupFoldState.Rejected

        assertTrue(rejected.detail.contains("Dup"))
    }

    @Test
    fun `rejected state carries empty group list`() {
        val rejected = ReplaceGroupFoldPlanner.plan(listOf(entry("Ghost")))
                as ReplaceGroupFoldState.Rejected

        assertTrue(rejected.groups.isEmpty())
    }

    @Test
    fun `default planned state starts fully expanded`() {
        val state = ReplaceGroupFoldPlanner.plan(listOf(entry("A", "r1"), entry("B", "r2")))

        val planned = planned(state)
        assertTrue(planned.allExpanded)
        assertFalse(planned.allCollapsed)
    }
}
