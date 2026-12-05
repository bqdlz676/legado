package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictGroupMachine] 分组状态机单测：逐 sealed 分支与边界推演仅内置、仅外置、两源混合、
 * 跨源同名冲突留痕、同源同名不报冲突、组内字典序、幂等、确定序、名称大小写归一、条目数汇总、
 * 大样本抽样，以及 id 重复 / id 空白 / 名称为空 / 名称超长 / 条目数为负 / 超上限 / 空输入拒绝。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、来源序、成员 id 序、冲突对与原因码，可失败。
 */
class DictGroupMachineTest {

    private fun entry(
        id: String,
        name: String,
        source: DictSource,
        count: Int = 10,
    ): DictGroupEntry = DictGroupEntry(id = id, name = name, source = source, entryCount = count)

    @Test
    fun `builtin only yields a single builtin group`() {
        val state = DictGroupMachine.group(
            listOf(entry("b1", "说文", DictSource.BUILTIN, 120)),
        )

        assertTrue(state is DictGroupState.SingleGroup)
        val single = state as DictGroupState.SingleGroup
        assertEquals(DictSource.BUILTIN, single.group.source)
        assertEquals(1, single.count)
        assertEquals(120, single.totalEntryCount)
    }

    @Test
    fun `external only yields a single external group`() {
        val state = DictGroupMachine.group(
            listOf(entry("e1", "CC词典", DictSource.EXTERNAL, 88)),
        )

        assertTrue(state is DictGroupState.SingleGroup)
        val single = state as DictGroupState.SingleGroup
        assertEquals(DictSource.EXTERNAL, single.group.source)
        assertEquals(1, single.count)
    }

    @Test
    fun `mixed sources produce two groups builtin first external second`() {
        val roster = listOf(
            entry("e1", "外置甲", DictSource.EXTERNAL, 3),
            entry("b1", "内置甲", DictSource.BUILTIN, 5),
        )

        val state = DictGroupMachine.group(roster)

        assertTrue(state is DictGroupState.Grouped)
        val grouped = state as DictGroupState.Grouped
        assertEquals(listOf(DictSource.BUILTIN, DictSource.EXTERNAL), grouped.groups.map { it.source })
        assertEquals(1, grouped.builtinCount)
        assertEquals(1, grouped.externalCount)
    }

    @Test
    fun `same name across sources is listed as a conflict pair`() {
        val roster = listOf(
            entry("b1", "同名词", DictSource.BUILTIN),
            entry("e1", "同名词", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        assertTrue(state is DictGroupState.Conflicted)
        val conflicted = state as DictGroupState.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        val pair = conflicted.conflicts.first()
        assertEquals("同名词", pair.normalizedName)
        assertEquals("b1", pair.builtinId)
        assertEquals("e1", pair.externalId)
    }

    @Test
    fun `same name within one source reports no conflict`() {
        val roster = listOf(
            entry("b1", "重名", DictSource.BUILTIN),
            entry("b2", "重名", DictSource.BUILTIN),
            entry("e1", "外置独名", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        assertTrue(state is DictGroupState.Grouped)
        val grouped = state as DictGroupState.Grouped
        assertEquals(3, grouped.builtinCount + grouped.externalCount)
    }

    @Test
    fun `duplicate id is rejected`() {
        val roster = listOf(
            entry("b1", "甲典", DictSource.BUILTIN),
            entry("b1", "乙典", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        assertTrue(state is DictGroupState.Rejected)
        val rejected = state as DictGroupState.Rejected
        assertEquals(DictGroupRejectReason.DUPLICATE_ID, rejected.reason)
        assertEquals(2, rejected.rejected.size)
    }

    @Test
    fun `blank id is rejected`() {
        val state = DictGroupMachine.group(
            listOf(entry("   ", "甲典", DictSource.BUILTIN)),
        )

        assertTrue(state is DictGroupState.Rejected)
        assertEquals(DictGroupRejectReason.BLANK_ID, (state as DictGroupState.Rejected).reason)
    }

    @Test
    fun `negative entry count is rejected`() {
        val state = DictGroupMachine.group(
            listOf(entry("x1", "甲典", DictSource.BUILTIN, count = -1)),
        )

        assertTrue(state is DictGroupState.Rejected)
        assertEquals(DictGroupRejectReason.NEGATIVE_ENTRY_COUNT, (state as DictGroupState.Rejected).reason)
    }

    @Test
    fun `dict count over cap is rejected`() {
        val roster = List(DictGroupLimits.MAX_DICT_COUNT + 1) { index ->
            val source = if (index % 2 == 0) DictSource.BUILTIN else DictSource.EXTERNAL
            entry("d$index", "典$index", source)
        }

        val state = DictGroupMachine.group(roster)

        assertTrue(state is DictGroupState.Rejected)
        val rejected = state as DictGroupState.Rejected
        assertEquals(DictGroupRejectReason.OVER_CAP, rejected.reason)
        assertEquals(DictGroupLimits.MAX_DICT_COUNT + 1, rejected.rejected.size)
    }

    @Test
    fun `members are sorted by normalized name lexically`() {
        val roster = listOf(
            entry("b2", "乙典", DictSource.BUILTIN),
            entry("b1", "甲典", DictSource.BUILTIN),
            entry("b3", "丙典", DictSource.BUILTIN),
        )

        val state = DictGroupMachine.group(roster)

        val single = state as DictGroupState.SingleGroup
        // Unicode 码位序：丙典 U+4E19 < 乙典 U+4E59 < 甲典 U+7532。
        assertEquals(listOf("丙典", "乙典", "甲典"), single.group.members.map { it.name })
    }

    @Test
    fun `grouping is idempotent across repeated calls`() {
        val roster = listOf(
            entry("b1", "甲典", DictSource.BUILTIN, 11),
            entry("e1", "乙典", DictSource.EXTERNAL, 22),
        )

        val first = DictGroupMachine.group(roster)
        val second = DictGroupMachine.group(roster)

        assertEquals(first::class, second::class)
        val a = first as DictGroupState.Grouped
        val b = second as DictGroupState.Grouped
        assertEquals(a.groups.map { it.members.map { m -> m.id } }, b.groups.map { it.members.map { m -> m.id } })
    }

    @Test
    fun `single dictionary roster yields a single group of one`() {
        val state = DictGroupMachine.group(
            listOf(entry("only", "孤本词典", DictSource.EXTERNAL, 7)),
        )

        val single = state as DictGroupState.SingleGroup
        assertEquals(1, single.count)
        assertEquals(7, single.totalEntryCount)
    }

    @Test
    fun `case difference normalizes into one cross-source conflict`() {
        val roster = listOf(
            entry("b1", "Apple", DictSource.BUILTIN),
            entry("e1", "apple", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        val conflicted = state as DictGroupState.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        assertEquals("apple", conflicted.conflicts.first().normalizedName)
    }

    @Test
    fun `entry counts are summed across groups`() {
        val roster = listOf(
            entry("b1", "甲典", DictSource.BUILTIN, 10),
            entry("e1", "乙典", DictSource.EXTERNAL, 20),
            entry("e2", "丙典", DictSource.EXTERNAL, 30),
        )

        val state = DictGroupMachine.group(roster)

        val grouped = state as DictGroupState.Grouped
        assertEquals(60, grouped.totalEntryCount)
        assertEquals(1, grouped.builtinCount)
        assertEquals(2, grouped.externalCount)
    }

    @Test
    fun `large sample keeps deterministic counts and summary`() {
        val roster = (0 until DictGroupLimits.MAX_DICT_COUNT).map { index ->
            val source = if (index % 2 == 0) DictSource.BUILTIN else DictSource.EXTERNAL
            entry("d$index", "典$index", source, count = index + 1)
        }

        val state = DictGroupMachine.group(roster)

        val grouped = state as DictGroupState.Grouped
        assertEquals(10, grouped.builtinCount)
        assertEquals(10, grouped.externalCount)
        assertEquals((1..20).sum(), grouped.totalEntryCount)
    }

    @Test
    fun `reversed input yields the same deterministic member order`() {
        val roster = listOf(
            entry("b1", "甲典", DictSource.BUILTIN),
            entry("b2", "乙典", DictSource.BUILTIN),
            entry("e1", "丙典", DictSource.EXTERNAL),
            entry("e2", "丁典", DictSource.EXTERNAL),
        )

        val first = DictGroupMachine.group(roster)
        val second = DictGroupMachine.group(roster.reversed())

        val a = first as DictGroupState.Grouped
        val b = second as DictGroupState.Grouped
        assertEquals(a.groups.map { it.members.map { m -> m.id } }, b.groups.map { it.members.map { m -> m.id } })
    }

    @Test
    fun `name over length cap is rejected`() {
        val longName = "名".repeat(DictGroupLimits.MAX_NAME_LENGTH + 1)

        val state = DictGroupMachine.group(
            listOf(entry("x1", longName, DictSource.BUILTIN)),
        )

        assertTrue(state is DictGroupState.Rejected)
        assertEquals(DictGroupRejectReason.NAME_TOO_LONG, (state as DictGroupState.Rejected).reason)
    }

    @Test
    fun `empty input is rejected`() {
        val state = DictGroupMachine.group(emptyList())

        assertTrue(state is DictGroupState.Rejected)
        assertEquals(DictGroupRejectReason.EMPTY_INPUT, (state as DictGroupState.Rejected).reason)
    }

    @Test
    fun `one builtin matching two externals yields two conflict pairs`() {
        val roster = listOf(
            entry("b1", "同名词", DictSource.BUILTIN),
            entry("e1", "同名词", DictSource.EXTERNAL),
            entry("e2", "同名词", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        val conflicted = state as DictGroupState.Conflicted
        assertEquals(2, conflicted.conflicts.size)
        assertEquals(listOf("e1", "e2"), conflicted.conflicts.map { it.externalId })
    }

    @Test
    fun `reset event returns to idle`() {
        val roster = listOf(entry("b1", "甲典", DictSource.BUILTIN))
        val started = DictGroupMachine.reduce(DictGroupState.Idle, DictGroupEvent.Group(roster))
        assertFalse(started is DictGroupState.Idle)

        val reset = DictGroupMachine.reduce(started, DictGroupEvent.Reset)

        assertTrue(reset is DictGroupState.Idle)
    }

    @Test
    fun `blank name is rejected`() {
        val state = DictGroupMachine.group(
            listOf(entry("x1", "   ", DictSource.BUILTIN)),
        )

        assertTrue(state is DictGroupState.Rejected)
        assertEquals(DictGroupRejectReason.EMPTY_NAME, (state as DictGroupState.Rejected).reason)
    }

    @Test
    fun `conflict pairs are sorted by normalized name then ids`() {
        val roster = listOf(
            entry("b2", "Beta", DictSource.BUILTIN),
            entry("b1", "Alpha", DictSource.BUILTIN),
            entry("e2", "beta", DictSource.EXTERNAL),
            entry("e1", "alpha", DictSource.EXTERNAL),
        )

        val state = DictGroupMachine.group(roster)

        val conflicted = state as DictGroupState.Conflicted
        assertEquals(listOf("alpha", "beta"), conflicted.conflicts.map { it.normalizedName })
        assertEquals("b1", conflicted.conflicts.first().builtinId)
        assertEquals("e1", conflicted.conflicts.first().externalId)
    }
}
