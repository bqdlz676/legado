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

    private fun asSwitched(state: DictPackState): DictPackState.Switched =
        state as DictPackState.Switched

    private fun asFallback(state: DictPackState): DictPackState.Fallback =
        state as DictPackState.Fallback

    private fun asRejected(state: DictPackState): DictPackState.Rejected =
        state as DictPackState.Rejected

    @Test
    fun `single enabled pack switches with its id in order`() {
        val raw = DictPackSwitcher.configure(listOf(pack("a", "甲典", enabled = true, priority = 1)))

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
        assertEquals(listOf("a"), state.order)
        assertTrue(state.conflicts.isEmpty())
    }

    @Test
    fun `two packs are ordered by priority ascending smaller first`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 2),
            pack("b", "乙典", enabled = true, priority = 1),
        )

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
        assertEquals(listOf("b", "a"), state.order)
    }

    @Test
    fun `disabling one pack keeps the remaining enabled pack`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )
        val switched = DictPackSwitcher.configure(roster)

        val raw = DictPackSwitcher.disable(switched, roster, "b")

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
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
        val afterB = DictPackSwitcher.disable(switched, roster, "b")
        val afterC = DictPackSwitcher.disable(afterB, roster, "c")
        val last = asFallback(DictPackSwitcher.disable(afterC, roster, "a"))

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

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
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

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Rejected)
        val state = asRejected(raw)
        assertEquals(DictPackRejectReason.DUPLICATE_ID, state.reason)
        assertEquals(2, state.rejected.size)
    }

    @Test
    fun `blank name is rejected`() {
        val roster = listOf(
            pack("a", "   ", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Rejected)
        val state = asRejected(raw)
        assertEquals(DictPackRejectReason.EMPTY_NAME, state.reason)
    }

    @Test
    fun `enabled count over cap is rejected`() {
        val roster = List(DictPackLimits.MAX_ENABLED_PACKS + 1) { index ->
            pack("d$index", "典$index", enabled = true, priority = index + 1)
        }

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Rejected)
        val state = asRejected(raw)
        assertEquals(DictPackRejectReason.OVER_CAP, state.reason)
    }

    @Test
    fun `enabling an already enabled pack is idempotent`() {
        val roster = listOf(
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )
        val switched = asSwitched(DictPackSwitcher.configure(roster))

        val againRaw = DictPackSwitcher.enable(switched, roster, "a")

        assertTrue(againRaw is DictPackState.Switched)
        val again = asSwitched(againRaw)
        assertEquals(switched.order, again.order)
    }

    @Test
    fun `single pack disable falls back to retaining itself`() {
        val roster = listOf(pack("a", "甲典", enabled = true, priority = 1))
        val switched = DictPackSwitcher.configure(roster)

        val raw = DictPackSwitcher.disable(switched, roster, "a")

        assertTrue(raw is DictPackState.Fallback)
        val state = asFallback(raw)
        assertEquals("a", state.retained.id)
    }

    @Test
    fun `three packs in shuffled input order sort stably by priority`() {
        val roster = listOf(
            pack("c", "丙典", enabled = true, priority = 3),
            pack("a", "甲典", enabled = true, priority = 1),
            pack("b", "乙典", enabled = true, priority = 2),
        )

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
        assertEquals(listOf("a", "b", "c"), state.order)
    }

    @Test
    fun `three same priority ids are ordered lexicographically`() {
        val roster = listOf(
            pack("c", "丙典", enabled = true, priority = 5),
            pack("a", "甲典", enabled = true, priority = 5),
            pack("b", "乙典", enabled = true, priority = 5),
        )

        val raw = DictPackSwitcher.configure(roster)

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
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

        val restoredRaw = DictPackSwitcher.enable(disabled, roster, "b")

        assertTrue(restoredRaw is DictPackState.Switched)
        val restored = asSwitched(restoredRaw)
        assertEquals(listOf("a", "b"), restored.order)
    }

    @Test
    fun `same input repeated yields the same deterministic order`() {
        val roster = listOf(
            pack("b", "乙典", enabled = true, priority = 2),
            pack("a", "甲典", enabled = true, priority = 1),
            pack("c", "丙典", enabled = true, priority = 2),
        )

        val firstRaw = DictPackSwitcher.configure(roster)
        val secondRaw = DictPackSwitcher.configure(roster)

        assertTrue(firstRaw is DictPackState.Switched)
        assertTrue(secondRaw is DictPackState.Switched)
        val first = asSwitched(firstRaw)
        val second = asSwitched(secondRaw)
        assertEquals(first.order, second.order)
    }

    @Test
    fun `empty state then enabling first pack reaches switched`() {
        val roster = listOf(
            pack("a", "甲典", enabled = false, priority = 1),
            pack("b", "乙典", enabled = false, priority = 2),
        )

        val raw = DictPackSwitcher.enable(DictPackState.Idle, roster, "a")

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
        assertEquals(listOf("a"), state.order)
    }

    @Test
    fun `toggle on unknown id is a no op preserving state`() {
        val roster = listOf(pack("a", "甲典", enabled = true, priority = 1))
        val switched = DictPackSwitcher.configure(roster)

        val raw = DictPackSwitcher.toggle(switched, roster, "ghost")

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
        assertEquals(listOf("a"), state.order)
    }

    @Test
    fun `empty input list is rejected`() {
        val raw = DictPackSwitcher.configure(emptyList())

        assertTrue(raw is DictPackState.Rejected)
        val state = asRejected(raw)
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

        val raw = DictPackSwitcher.enable(switched, roster, "extra")

        assertTrue(raw is DictPackState.Rejected)
        val state = asRejected(raw)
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

        val raw = DictPackSwitcher.enable(fallback, roster, "b")

        assertTrue(raw is DictPackState.Switched)
        val state = asSwitched(raw)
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

        val raw = DictPackSwitcher.disable(fallback, roster, "a")

        assertTrue(raw is DictPackState.Fallback)
        val state = asFallback(raw)
        assertEquals("a", state.retained.id)
    }
}
