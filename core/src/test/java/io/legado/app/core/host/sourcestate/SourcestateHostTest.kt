package io.legado.app.core.host.sourcestate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcestate 启停状态机纯 JVM 单测。
 *
 * 判据回源派单：启用 / 停用 / 暂停单条切换与批量切换后的最终状态、变更数、
 * 未解析标识数；未知标识驳回；四态显式。断言取具体状态与计数。
 */
class SourcestateHostTest {

    private fun entry(id: String, toggle: SourceToggle) = StateEntry(id, toggle)

    private fun hostWith(entries: List<StateEntry>): SourcestateHost {
        val host = SourcestateHost()
        host.accept(StateEvent.DataReady(entries))
        return host
    }

    private fun resultWith(entries: List<StateEntry>): StateResult {
        val host = SourcestateHost()
        return host.accept(StateEvent.DataReady(entries))
    }

    private fun entriesOf(result: StateResult): List<StateEntry> = when (result.state) {
        is StateHostState.Ready -> result.state.entries
        is StateHostState.Degraded -> result.state.entries
        is StateHostState.Empty -> result.state.entries
        is StateHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun toggleOf(result: StateResult, id: String): SourceToggle =
        entriesOf(result).first { it.id == id }.toggle

    // 判据 1 · 单条启用：停用条目切到启用，变更数 1。
    @Test
    fun `single enable switches to enabled`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Disabled)))
        val result = host.accept(StateEvent.SetEnabled("a"))
        assertEquals(SourceToggle.Enabled, toggleOf(result, "a"))
        assertEquals(1, result.state.let { (it as StateHostState.Ready).changed })
    }

    // 判据 1 · 单条停用：启用条目切到停用。
    @Test
    fun `single disable switches to disabled`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        val result = host.accept(StateEvent.SetDisabled("a"))
        assertEquals(SourceToggle.Disabled, toggleOf(result, "a"))
    }

    // 判据 1 · 单条暂停：启用条目切到暂停。
    @Test
    fun `single pause switches to paused`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        val result = host.accept(StateEvent.SetPaused("a"))
        assertEquals(SourceToggle.Paused, toggleOf(result, "a"))
    }

    // 判据 4 · 未知标识驳回：条目不动，记 rejected。
    @Test
    fun `unknown id is rejected and unchanged`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        val result = host.accept(StateEvent.SetEnabled("ghost"))
        assertEquals(StateMark.INVALID, result.mark)
        assertEquals(SourceToggle.Enabled, toggleOf(result, "a"))
        assertTrue(host.stats().rejected >= 1)
    }

    // 判据 2 · 批量切换：两条命中且状态不同，变更数 2。
    @Test
    fun `bulk set counts two changes`() {
        val host = hostWith(
            listOf(
                entry("a", SourceToggle.Disabled),
                entry("b", SourceToggle.Paused),
            ),
        )
        val result = host.accept(StateEvent.BulkSet(SourceToggle.Enabled, listOf("a", "b")))
        assertEquals(SourceToggle.Enabled, toggleOf(result, "a"))
        assertEquals(SourceToggle.Enabled, toggleOf(result, "b"))
        assertEquals(2, (result.state as StateHostState.Ready).changed)
    }

    // 判据 3 · 批量切换：未解析标识计入 missing，可解析部分照常落库。
    @Test
    fun `bulk unknown ids counted missing`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Disabled)))
        val result = host.accept(StateEvent.BulkSet(SourceToggle.Enabled, listOf("a", "ghost")))
        assertTrue(result.state is StateHostState.Degraded)
        assertEquals(1, (result.state as StateHostState.Degraded).missing)
        assertEquals(1, (result.state as StateHostState.Degraded).changed)
    }

    // 判据 2 · 批量切换：目标态一致时变更数 0。
    @Test
    fun `bulk noop changes zero`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        val result = host.accept(StateEvent.BulkSet(SourceToggle.Enabled, listOf("a")))
        assertEquals(0, (result.state as StateHostState.Ready).changed)
    }

    // 判据 6 · 空列表进入 Empty 态。
    @Test
    fun `empty list yields empty state`() {
        val result = resultWith(emptyList())
        assertTrue(result.state is StateHostState.Empty)
        assertTrue(entriesOf(result).isEmpty())
    }

    // 判据 6 · DataMissing 进入 Failed 态；后续单条事件被驳回。
    @Test
    fun `failed state guards later events`() {
        val host = SourcestateHost()
        host.accept(StateEvent.DataMissing("状态数据缺失"))
        val guarded = host.accept(StateEvent.SetDisabled("a"))
        assertTrue(guarded.state is StateHostState.Failed)
        assertEquals("状态数据缺失", (guarded.state as StateHostState.Failed).reason)
        assertEquals(StateMark.INVALID, guarded.mark)
    }

    // 判据 3 · 批量含缺失进 Degraded；之后合法单条操作恢复 Ready。
    @Test
    fun `degraded recovers after valid single op`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Disabled)))
        host.accept(StateEvent.BulkSet(SourceToggle.Enabled, listOf("a", "ghost")))
        val recovered = host.accept(StateEvent.SetPaused("a"))
        assertTrue(recovered.state is StateHostState.Ready)
        assertEquals(SourceToggle.Paused, toggleOf(recovered, "a"))
    }

    // 判据 5 · 混合操作后的最终状态：先暂停 a，再批量停用 a / b。
    @Test
    fun `final state after mixed operations`() {
        val host = hostWith(
            listOf(
                entry("a", SourceToggle.Enabled),
                entry("b", SourceToggle.Enabled),
            ),
        )
        host.accept(StateEvent.SetPaused("a"))
        val final = host.accept(StateEvent.BulkSet(SourceToggle.Disabled, listOf("a", "b")))
        assertEquals(SourceToggle.Disabled, toggleOf(final, "a"))
        assertEquals(SourceToggle.Disabled, toggleOf(final, "b"))
        assertTrue(host.stats().changed >= 2)
    }

    // 判据 6 · Reset 清空全部条目。
    @Test
    fun `reset clears entries`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        val reset = host.accept(StateEvent.Reset)
        assertTrue(reset.state is StateHostState.Empty)
        assertTrue(entriesOf(reset).isEmpty())
    }

    // 对账：Empty 基线与实测快照不同对象；快照键名固定。
    @Test
    fun `stats baseline distinct and snapshot keys fixed`() {
        val host = hostWith(listOf(entry("a", SourceToggle.Enabled)))
        assertFalse(SourcestateStats.Empty === host.stats())
        assertEquals(0, SourcestateStats.Empty.snapshot()["missing"])
        assertEquals(setOf("events", "rejected", "missing", "changed", "bulk"), host.stats().snapshot().keys)
    }
}
