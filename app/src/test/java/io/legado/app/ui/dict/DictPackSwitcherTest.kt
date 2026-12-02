package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictPackSwitcher] 状态机单测：逐 sealed 分支与边界推演整轮配置、逐个启停、全停用降级、
 * 最高优先级保留、并列冲突留痕、id 重复 / 名称为空 / 超上限拒绝、幂等、稳定序与空集再启用。
 * 纯 JVM，不引平台 / 视图类型；断言都打到状态类型、id 序、优先级、冲突清单与原因码，可失败。
 */
class DictPackSwitcherTest {

    private fun pack(id: String, name: String, enabled: Boolean, priority: Int): DictPackEntry =
        DictPackEntry(id = id, name = name, enabled = enabled, priority = priority)

    @Test
    fun `single enabled pack switches with its id in order`() {
        val state = DictPackSwitcher.configure(listOf(pack("a", "甲典", enabled = true, priority = 1)))

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a"), state.order)
        assertTrue(state.conflicts.isEmpty())
    }

    @Test
    fun `two packs are ordered by priority ascending smaller first`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 2),
            pack("b", "乙典", enabled = true, priority = 1),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("b", "a"), state.order)
    }

    @Test
    fun `disabling one pack keeps the remaining enabled pack`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)

        val state = DictPackSwitcher.disable(switched, roster, "b")

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a"), state.order)
    }

    @Test
    fun `disabling every pack falls back instead of going silent empty`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)
        val afterFirst = DictPackSwitcher.disable(switched, roster, "b")
        val afterSecond = DictPackSwitcher.disable(afterFirst, roster, "a")

        assertTrue(afterSecond is DictPackState.Fallback)
        assertFalse(afterSecond is DictPackState.Idle)
    }

    @Test
    fun `fallback retains the highest priority pack and marks it enabled`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 3),
            pack("c", "丙典", enabled = true, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)
        val state = DictPackSwitcher.disable(switched, roster, "b")
        val last = DictPackSwitcher.disable(state, roster, "c")

        assertTrue(last is DictPackState.Fallback)
        assertEquals("a", last.retained.id)
        assertTrue(last.retained.enabled)
        assertEquals(1, last.priorHighestPriority)
    }

    @Test
    fun `equal priority reports conflict and tie breaks by id lexicographic`() {
        val roster = listOf(
            pack("b", "乙典", enabled = true, priority = 2),
            pack("a", "甲典", enabled = true, priority = 2),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a", "b"), state.order)
        assertEquals(1, state.conflicts.size)
        assertEquals(2, state.conflicts.first().priority)
        assertEquals(listOf("a", "b"), state.conflicts.first().ids)
    }

    @Test
    fun `duplicate id is rejected`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("a", "乙典", enabled = true, priority = 2),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Rejected)
        assertEquals(DictPackRejectReason.DUPLICATE_ID, state.reason)
        assertEquals(2, state.rejected.size)
    }

    @Test
    fun `blank name is rejected`() {
        val roster = listOf(
            pack("a", "   ", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Rejected)
        assertEquals(DictPackRejectReason.EMPTY_NAME, state.reason)
    }

    @Test
    fun `enabled count over cap is rejected`() {
        val roster = List(DictPackLimits.MAX_ENABLED_PACKS + 1) { index ->
            pack("d$index", "典$index", enabled = true, priority = index + 1)
        }

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Rejected)
        assertEquals(DictPackRejectReason.OVER_CAP, state.reason)
    }

    @Test
    fun `enabling an already enabled pack is idempotent`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)

        val again = DictPackSwitcher.enable(switched, roster, "a")

        assertTrue(again is DictPackState.Switched)
        assertEquals(switched.order, again.order)
    }

    @Test
    fun `single pack disable falls back to retaining itself`() {
        val roster = listOf(pack("a", "甲典", enabled = true, priority = 1))
        val switched = DictPackSwitcher.configure(roster)

        val state = DictPackSwitcher.disable(switched, roster, "a")

        assertTrue(state is DictPackState.Fallback)
        assertEquals("a", state.retained.id)
    }

    @Test
    fun `three packs in shuffled input order sort stably by priority`() {
        val roster = listOf(
            pack("c", "丙典", enabled = true, priority = 3),
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a", "b", "c"), state.order)
    }

    @Test
    fun `three same priority ids are ordered lexicographically`() {
        val roster = listOf(
            pack("c", "丙典", enabled = true, priority = 5),
            pack("a", "甲典", enabled = true, priority = 5),
            pack("b", "乙典", enabled = true, priority = 5),
        )

        val state = DictPackSwitcher.configure(roster)

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a", "b", "c"), state.order)
        assertEquals(1, state.conflicts.size)
        assertEquals(listOf("a", "b", "c"), state.conflicts.first().ids)
    }

    @Test
    fun `re enabling after disable restores the switched set`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)
        val disabled = DictPackSwitcher.disable(switched, roster, "b")

        val restored = DictPackSwitcher.enable(disabled, roster, "b")

        assertTrue(restored is DictPackState.Switched)
        assertEquals(listOf("a", "b"), restored.order)
    }

    @Test
    fun `same input repeated yields the same deterministic order`() {
        val roster = listOf(
            pack("b", "乙典", enabled = true, priority = 2),
            pack("a", "甲典", enabled = true, priority = 1),
            pack("c", "丙典", enabled = true, priority = 2),
        )

        val first = DictPackSwitcher.configure(roster)
        val second = DictPackSwitcher.configure(roster)

        assertTrue(first is DictPackState.Switched)
        assertTrue(second is DictPackState.Switched)
        assertEquals(first.order, second.order)
    }

    @Test
    fun `empty state then enabling first pack reaches switched`() {
        val roster = listOf(
            pack("a", "甲典", enabled = false, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )

        val state = DictPackSwitcher.enable(DictPackState.Idle, roster, "a")

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a"), state.order)
    }

    @Test
    fun `toggle on unknown id is a no op preserving state`() {
        val roster = listOf(pack("a", "甲典", enabled = true, priority = 1))
        val switched = DictPackSwitcher.configure(roster)

        val state = DictPackSwitcher.toggle(switched, roster, "ghost")

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a"), state.order)
    }

    @Test
    fun `empty input list is rejected`() {
        val state = DictPackSwitcher.configure(emptyList())

        assertTrue(state is DictPackState.Rejected)
        assertEquals(DictPackRejectReason.EMPTY_INPUT, state.reason)
    }

    @Test
    fun `reset event returns to idle`() {
        val roster = listOf(pack("a", "甲典", enabled = true, priority = 1))
        val switched = DictPackSwitcher.configure(roster)

        val state = DictPackSwitcher.reduce(switched, DictPackEvent.Reset, roster)

        assertTrue(state is DictPackState.Idle)
    }

    @Test
    fun `enable at cap is rejected with over cap reason`() {
        val roster = List(DictPackLimits.MAX_ENABLED_PACKS) { index ->
            pack("d$index", "典$index", enabled = true, priority = index + 1)
        } + pack("extra", "候补典", enabled = false, priority = 9)
        val switched = DictPackSwitcher.configure(roster)

        val state = DictPackSwitcher.enable(switched, roster, "extra")

        assertTrue(state is DictPackState.Rejected)
        assertEquals(DictPackRejectReason.OVER_CAP, state.reason)
    }

    @Test
    fun `fallback then enabling another pack returns to switched`() {
        val allDisabled = listOf(
            pack("a", "甲典", enabled = false, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )
        val fallback = DictPackSwitcher.configure(allDisabled)
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )

        val state = DictPackSwitcher.enable(fallback, roster, "b")

        assertTrue(state is DictPackState.Switched)
        assertEquals(listOf("a", "b"), state.order)
    }

    @Test
    fun `disabling the retained pack stays in fallback with same retained`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )
        val fallback = DictPackSwitcher.disable(
            DictPackSwitcher.configure(listOf(pack("a", "甲典", enabled = true, priority = 1))),
            roster,
            "a",
        )

        val state = DictPackSwitcher.disable(fallback, roster, "a")

        assertTrue(state is DictPackState.Fallback)
        assertEquals("a", state.retained.id)
    }
}
