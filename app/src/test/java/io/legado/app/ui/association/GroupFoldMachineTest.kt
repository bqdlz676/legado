package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB149 · 分组折叠 / 展开状态机单测：单组折叠、双组折叠留一组、折叠成员总数、展开回填报数、
 * 空组折叠拒绝、全折叠致可见 0 拒绝、分组键空白拒绝、分组键重复拒绝、分组数超上限拒绝、
 * 折叠再展开还原、幂等、单成员组、乱序输入归一、折叠序稳定、大样本抽样、确定序、未在册键拒绝、
 * 键超长拒绝、批内重复键拒绝、拒绝态留快照重试、重复展开幂等、空折叠清单无操作。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断簇清单、成员数、回填数、可见成员与原因码。
 */
class GroupFoldMachineTest {

    private fun group(key: String, vararg ids: String): FoldGroup =
        FoldGroup(groupKey = key, memberIds = ids.toList())

    private fun load(vararg groups: FoldGroup): GroupFoldState =
        GroupFoldMachine.load(groups.toList())

    private fun expanded(state: GroupFoldState): GroupFoldState.Expanded =
        state as GroupFoldState.Expanded

    private fun folded(state: GroupFoldState): GroupFoldState.Folded =
        state as GroupFoldState.Folded

    private fun rejected(state: GroupFoldState): GroupFoldState.Rejected =
        state as GroupFoldState.Rejected

    // ── 折叠主路径 ──

    @Test
    fun `单组折叠成员收进簇并保留簇内成员次序`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1"),
            group("其他", "c1"),
        )

        val result = GroupFoldMachine.fold(state, listOf("门派"))

        val f = folded(result)
        assertEquals(1, f.clusters.size)
        assertEquals("门派", f.clusters.first().groupKey)
        assertEquals(listOf("b1"), f.clusters.first().memberIds)
        assertEquals(1, f.foldedMemberCount)
        assertEquals(2, f.expandedGroups.size)
        assertEquals(3, f.expandedMemberCount)
        assertEquals(1, f.foldedThisTurn)
    }

    @Test
    fun `双组折叠留一组展开可见成员对账`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1", "b2", "b3"),
        )

        val f = folded(GroupFoldMachine.fold(state, listOf("家族")))

        assertEquals(2, f.foldedMemberCount)
        assertEquals(3, f.expandedMemberCount)
        assertEquals(listOf("门派"), f.expandedGroups.map { it.groupKey })
        assertEquals(listOf("b1", "b2", "b3"), f.visibleMembers.map { it.nodeId })
    }

    @Test
    fun `折叠后成员总数等于各簇成员数之和`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1"),
            group("其他", "c1", "c2", "c3"),
        )

        val f = folded(GroupFoldMachine.fold(state, listOf("家族", "其他")))

        assertEquals(2, f.clusters.size)
        assertEquals(5, f.foldedMemberCount)
        assertEquals(1, f.expandedMemberCount)
        assertEquals(
            f.clusters.sumOf { it.memberCount },
            f.foldedMemberCount,
        )
    }

    @Test
    fun `展开回填成员并报回填数`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1", "b2", "b3"),
        )
        val folded = folded(GroupFoldMachine.fold(state, listOf("家族")))

        val result = GroupFoldMachine.expand(folded, "家族")

        val e = expanded(result)
        assertEquals(2, e.backfilledCount)
        assertEquals(5, e.members.size)
        assertEquals(listOf("家族", "门派"), e.expandedGroupKeys)
    }

    @Test
    fun `单成员组折叠展开计数均为一`() {
        val state = load(
            group("家族", "a1"),
            group("门派", "b1", "b2"),
        )

        val f = folded(GroupFoldMachine.fold(state, listOf("家族")))
        assertEquals(1, f.clusters.first().memberCount)

        val e = expanded(GroupFoldMachine.expand(f, "家族"))
        assertEquals(1, e.backfilledCount)
        assertEquals("a1", e.members.first().nodeId)
    }

    // ── 拒绝分支 ──

    @Test
    fun `空组折叠被拒绝不生成空簇`() {
        val state = load(
            group("空组"),
            group("门派", "b1"),
        )

        val rej = rejected(GroupFoldMachine.fold(state, listOf("空组")))

        assertEquals(GroupFoldRejectReason.EMPTY_GROUP_FOLD, rej.reason)
        assertTrue(rej.detail.contains("空组"))
        assertEquals(1, rej.stateBefore!!.snapshotMembers.size)
    }

    @Test
    fun `全折叠致可见零被拒绝至少留一组展开`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1", "b2", "b3"),
        )

        val rej = rejected(GroupFoldMachine.fold(state, listOf("家族", "门派")))

        assertEquals(GroupFoldRejectReason.ALL_FOLDED_VISIBLE_EMPTY, rej.reason)
        assertTrue(rej.detail.contains("可见成员为 0"))
        assertEquals(5, rej.stateBefore!!.snapshotMembers.size)
    }

    @Test
    fun `分组键空白被拒绝不生成空键分组`() {
        val rej = rejected(load(group("   ", "x1")))

        assertEquals(GroupFoldRejectReason.BLANK_GROUP_KEY, rej.reason)
        assertTrue(rej.detail.contains("空白"))
        assertTrue(rej.stateBefore == null)
    }

    @Test
    fun `分组键重复被拒绝整批不落半批`() {
        val rej = rejected(
            load(group("家族", "a1"), group("家族", "a2")),
        )

        assertEquals(GroupFoldRejectReason.DUPLICATE_GROUP_KEY, rej.reason)
        assertTrue(rej.detail.contains("家族"))
    }

    @Test
    fun `分组数超上限整批拒绝`() {
        val oversized = (1..GroupFoldLimits.MAX_GROUP_COUNT + 1).map {
            group("组$it", "n$it")
        }

        val rej = rejected(GroupFoldMachine.load(oversized))

        assertEquals(GroupFoldRejectReason.GROUP_COUNT_EXCEEDED, rej.reason)
        assertTrue(rej.detail.contains(GroupFoldLimits.MAX_GROUP_COUNT.toString()))
    }

    @Test
    fun `分组键超长被拒绝不静默截断`() {
        val longKey = "家".repeat(GroupFoldLimits.MAX_GROUP_KEY_LENGTH + 1)

        val rej = rejected(load(group(longKey, "x1")))

        assertEquals(GroupFoldRejectReason.KEY_TOO_LONG, rej.reason)
        assertTrue(rej.detail.contains(GroupFoldLimits.MAX_GROUP_KEY_LENGTH.toString()))
    }

    @Test
    fun `折叠目标未在册被拒绝`() {
        val state = load(group("家族", "a1"), group("门派", "b1"))

        val rej = rejected(GroupFoldMachine.fold(state, listOf("掌门")))

        assertEquals(GroupFoldRejectReason.UNREGISTERED_GROUP_KEY, rej.reason)
        assertTrue(rej.detail.contains("掌门"))
    }

    @Test
    fun `折叠批次内重复键被拒绝`() {
        val state = load(group("家族", "a1", "a2"), group("门派", "b1"))

        val rej = rejected(GroupFoldMachine.fold(state, listOf("家族", "家族")))

        assertEquals(GroupFoldRejectReason.DUPLICATE_GROUP_KEY, rej.reason)
        assertTrue(rej.detail.contains("重复"))
    }

    // ── 还原、幂等与确定序 ──

    @Test
    fun `折叠再展开成员清单逐字段还原`() {
        val original = expanded(load(
            group("家族", "a1", "a2"),
            group("门派", "b1", "b2", "b3"),
            group("其他", "c1"),
        ))

        val f = folded(GroupFoldMachine.fold(original, listOf("门派", "其他")))
        val partial = folded(GroupFoldMachine.expand(f, "门派"))
        val restored = expanded(GroupFoldMachine.expand(partial, "其他"))

        assertEquals(original.groups, restored.groups)
        assertEquals(original.members, restored.members)
        assertEquals(original.expandedGroupKeys, restored.expandedGroupKeys)
    }

    @Test
    fun `同一输入两次归约结果逐字段一致幂等`() {
        val seeded = load(group("家族", "a1", "a2"), group("门派", "b1"))
        val event = GroupFoldEvent.Fold(listOf("门派"))

        val first = GroupFoldMachine.reduce(seeded, event)
        val second = GroupFoldMachine.reduce(seeded, event)

        assertEquals(first, second)
    }

    @Test
    fun `重复折叠已在册簇不增量`() {
        val seeded = load(group("家族", "a1", "a2"), group("门派", "b1"))
        val once = folded(GroupFoldMachine.fold(seeded, listOf("门派")))
        val twice = folded(GroupFoldMachine.fold(once, listOf("门派")))

        assertEquals(once.clusters, twice.clusters)
        assertEquals(once.foldedMemberCount, twice.foldedMemberCount)
        assertEquals(0, twice.foldedThisTurn)
    }

    @Test
    fun `已展开分组重复展开幂等无操作`() {
        val seeded = load(group("家族", "a1"), group("门派", "b1", "b2"))

        val result = GroupFoldMachine.expand(seeded, "家族")

        assertEquals(seeded, result)
        assertFalse(result is GroupFoldState.Folded)
    }

    @Test
    fun `空折叠清单原样返回当前态`() {
        val seeded = load(group("家族", "a1"), group("门派", "b1"))

        val result = GroupFoldMachine.fold(seeded, emptyList())

        assertEquals(seeded, result)
    }

    @Test
    fun `乱序输入归一输出按键字典序`() {
        val state = load(
            group("其他", "c1"),
            group("家族", "a1", "a2"),
            group("门派", "b1"),
        )

        val e = expanded(state)
        assertEquals(listOf("其他", "家族", "门派"), e.expandedGroupKeys)
    }

    @Test
    fun `折叠簇清单按分组键稳定序与输入次序无关`() {
        val state = load(
            group("家族", "a1", "a2"),
            group("门派", "b1"),
            group("其他", "c1", "c2"),
        )

        val f = folded(GroupFoldMachine.fold(state, listOf("门派", "其他", "家族")))

        assertEquals(
            listOf("其他", "家族", "门派"),
            f.clusters.map { it.groupKey },
        )
    }

    @Test
    fun `两路独立归约同输入不同列举次序结论一致`() {
        val left = load(
            group("家族", "a1", "a2"),
            group("门派", "b1"),
            group("其他", "c1"),
        )
        val right = load(
            group("门派", "b1"),
            group("其他", "c1"),
            group("家族", "a1", "a2"),
        )

        val leftFolded = GroupFoldMachine.fold(left, listOf("门派"))
        val rightFolded = GroupFoldMachine.fold(right, listOf("门派"))

        assertEquals(leftFolded, rightFolded)
    }

    @Test
    fun `大样本分组折叠后折叠与可见计数对账`() {
        val groups = (1..GroupFoldLimits.MAX_GROUP_COUNT).map { index ->
            group("组$index", * (1..5).map { "n$index-$it" }.toTypedArray())
        }
        val seeded = load(*groups.toTypedArray())

        val foldKeys = groups.take(GroupFoldLimits.MAX_GROUP_COUNT / 2)
            .map { it.groupKey }
        val f = folded(GroupFoldMachine.fold(seeded, foldKeys))

        val half = GroupFoldLimits.MAX_GROUP_COUNT / 2
        assertEquals(half, f.clusters.size)
        assertEquals(half * 5, f.foldedMemberCount)
        assertEquals((GroupFoldLimits.MAX_GROUP_COUNT - half) * 5, f.expandedMemberCount)
        assertEquals(f.foldedMemberCount + f.expandedMemberCount, seeded.snapshotMembers.size)
    }

    @Test
    fun `拒绝态保留前快照改输入后可重试恢复`() {
        val seeded = load(group("家族", "a1", "a2"), group("门派", "b1", "b2", "b3"))
        val bad = GroupFoldMachine.fold(seeded, listOf("家族", "门派"))

        val rej = rejected(bad)
        assertEquals(GroupFoldRejectReason.ALL_FOLDED_VISIBLE_EMPTY, rej.reason)

        val recovered = folded(GroupFoldMachine.fold(bad, listOf("家族")))
        assertEquals(1, recovered.clusters.size)
        assertEquals(3, recovered.expandedMemberCount)
    }
}
