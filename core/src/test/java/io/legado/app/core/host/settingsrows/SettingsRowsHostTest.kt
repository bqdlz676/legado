package io.legado.app.core.host.settingsrows

import io.legado.app.core.host.settingsrows.RowsEvent
import io.legado.app.core.host.settingsrows.RowsHostState
import io.legado.app.core.host.settingsrows.RowsMark
import io.legado.app.core.host.settingsrows.RowsResult
import io.legado.app.core.host.settingsrows.RowsState
import io.legado.app.core.host.settingsrows.RowKind
import io.legado.app.core.host.settingsrows.SettingRow
import io.legado.app.core.host.settingsrows.SettingsRowsHost
import io.legado.app.core.host.settingsrows.SettingsRowsStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingsrows 设置行卡状态机纯 JVM 单测。
 *
 * 判据回源派单 §2：HEADER 驳回、空组隐藏、搜索子串与大小写、六种行类型分派、
 * 禁用驳回、折叠保值、重复去重、四态显式。断言按列表 / 集合 / 数值全等比对，
 * 改坏即红，不做子串放宽，不把精确断言放成区间。
 */
class SettingsRowsHostTest {

    private fun row(
        id: String,
        group: String,
        title: String,
        kind: RowKind = RowKind.SWITCH,
        enabled: Boolean = true,
        subtitle: String? = null,
    ) = SettingRow(id, group, title, subtitle, kind, enabled)

    private fun snapshotOf(result: RowsResult): RowsState = when (result.state) {
        is RowsHostState.Ready -> result.state.snapshot
        is RowsHostState.Degraded -> result.state.snapshot
        is RowsHostState.Empty -> result.state.snapshot
        is RowsHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun readyHost(groups: List<String>, rows: List<SettingRow>): SettingsRowsHost {
        val host = SettingsRowsHost()
        host.accept(RowsEvent.DataReady(groups, rows))
        return host
    }

    // §2 判据 1 · HEADER 行只是分组标题：点击 consumed=false，计 rejected，不消费。
    @Test
    fun `header row click is rejected and not consumed`() {
        val host = readyHost(
            listOf("g1"),
            listOf(
                row("h1", "g1", "分组标题", RowKind.HEADER),
                row("s1", "g1", "开关"),
            ),
        )
        val result = host.accept(RowsEvent.Click("h1"))
        assertEquals(RowsMark.REJECTED, result.mark)
        assertFalse(result.consumed)
        assertEquals(1, host.stats().rejected)
        assertEquals(0, host.stats().invalid)
    }

    // §2 判据 2 · 只有 HEADER 的分组自动隐藏，计 hiddenGroups，整体进 Degraded。
    @Test
    fun `group with only header row is hidden and counted`() {
        val host = readyHost(
            listOf("g1", "g2"),
            listOf(
                row("h1", "g1", "空组标题", RowKind.HEADER),
                row("s1", "g2", "开关"),
            ),
        )
        val result = host.accept(RowsEvent.ClearSearch)
        val snapshot = snapshotOf(result)
        assertEquals(listOf("g2"), snapshot.groups)
        assertEquals(listOf("s1"), snapshot.rows.map { it.id })
        assertEquals(1, host.stats().hiddenGroups)
        assertTrue(result.state is RowsHostState.Degraded)
    }

    // §2 判据 3 · 搜索按 title 子串匹配，大小写不敏感。
    @Test
    fun `search matches title case insensitively`() {
        val host = readyHost(
            listOf("g1"),
            listOf(row("a1", "g1", "Ink Well"), row("a2", "g1", "Silk Scroll")),
        )
        val result = host.accept(RowsEvent.Search("ink"))
        val snapshot = snapshotOf(result)
        assertEquals(listOf("a1"), snapshot.rows.map { it.id })
    }

    // §2 判据 3 · 搜索同样匹配 subtitle 子串。
    @Test
    fun `search matches subtitle substring`() {
        val host = readyHost(
            listOf("g1"),
            listOf(row("a1", "g1", "甲", subtitle = "典故出处")),
        )
        val result = host.accept(RowsEvent.Search("典故"))
        assertEquals(listOf("a1"), snapshotOf(result).rows.map { it.id })
    }

    // §2 判据 3 · 组内无命中整组隐藏；空查询等同清空，两组都回来。
    @Test
    fun `group without match hidden and empty query restores all`() {
        val host = readyHost(
            listOf("g1", "g2"),
            listOf(row("w1", "g1", "武侠"), row("k1", "g2", "科幻")),
        )
        val searched = host.accept(RowsEvent.Search("武侠"))
        assertEquals(listOf("g1"), snapshotOf(searched).groups)
        val cleared = host.accept(RowsEvent.ClearSearch)
        assertEquals(listOf("g1", "g2"), snapshotOf(cleared).groups)
        assertEquals(listOf("w1", "k1"), snapshotOf(cleared).rows.map { it.id })
    }

    // §2 判据 4 · SWITCH 翻转布尔，再点翻回。
    @Test
    fun `switch flips boolean and flips back`() {
        val host = readyHost(listOf("g1"), listOf(row("s1", "g1", "开关")))
        val first = host.accept(RowsEvent.Click("s1"))
        assertTrue(first.consumed)
        assertEquals(1, host.valueOf("s1"))
        val second = host.accept(RowsEvent.Click("s1"))
        assertTrue(second.consumed)
        assertEquals(0, host.valueOf("s1"))
    }

    // §2 判据 4 · TRI_STATE 三态循环 0→1→2→0。
    @Test
    fun `tri state cycles zero one two zero`() {
        val host = readyHost(
            listOf("g1"),
            listOf(row("t1", "g1", "三态", RowKind.TRI_STATE)),
        )
        host.accept(RowsEvent.Click("t1"))
        assertEquals(1, host.valueOf("t1"))
        host.accept(RowsEvent.Click("t1"))
        assertEquals(2, host.valueOf("t1"))
        host.accept(RowsEvent.Click("t1"))
        assertEquals(0, host.valueOf("t1"))
    }

    // §2 判据 4 · SLIDER 在此处不改值：consumed=true，值保持 null（交上层处理）。
    @Test
    fun `slider click consumed but value unchanged`() {
        val host = readyHost(
            listOf("g1"),
            listOf(row("l1", "g1", "滑杆", RowKind.SLIDER)),
        )
        val result = host.accept(RowsEvent.Click("l1"))
        assertTrue(result.consumed)
        assertNull(host.valueOf("l1"))
    }

    // §2 判据 4 · CHOICE / ACTION 只报事件，不改值。
    @Test
    fun `choice and action report event without changing value`() {
        val host = readyHost(
            listOf("g1"),
            listOf(
                row("c1", "g1", "选项", RowKind.CHOICE),
                row("a1", "g1", "动作", RowKind.ACTION),
            ),
        )
        val choice = host.accept(RowsEvent.Click("c1"))
        assertTrue(choice.consumed)
        assertNull(host.valueOf("c1"))
        val action = host.accept(RowsEvent.Click("a1"))
        assertTrue(action.consumed)
        assertNull(host.valueOf("a1"))
    }

    // §2 判据 5 · enabled=false 的行任何点击 consumed=false 且值不变，计 rejected。
    @Test
    fun `disabled row click rejected and value unchanged`() {
        val host = readyHost(
            listOf("g1"),
            listOf(row("d1", "g1", "禁用", enabled = false)),
        )
        val result = host.accept(RowsEvent.Click("d1"))
        assertEquals(RowsMark.REJECTED, result.mark)
        assertFalse(result.consumed)
        assertEquals(0, host.valueOf("d1"))
        assertEquals(1, host.stats().rejected)
    }

    // §2 判据 6 · 折叠后行不可见但值真的保留；展开原样恢复；与另一组互不影响。
    @Test
    fun `collapse preserves row values and expand restores`() {
        val host = readyHost(
            listOf("g1", "g2"),
            listOf(
                row("s1", "g1", "开关一"),
                row("s2", "g2", "开关二"),
            ),
        )
        host.accept(RowsEvent.Click("s1"))
        assertEquals(1, host.valueOf("s1"))
        val collapsed = host.accept(RowsEvent.Collapse("g1"))
        val collapsedSnapshot = snapshotOf(collapsed)
        assertFalse(collapsedSnapshot.rows.any { it.id == "s1" })
        assertTrue(collapsedSnapshot.rows.any { it.id == "s2" })
        assertEquals(1, host.valueOf("s1"))
        val expanded = host.accept(RowsEvent.Expand("g1"))
        val expandedSnapshot = snapshotOf(expanded)
        assertEquals(listOf("s1", "s2"), expandedSnapshot.rows.map { it.id })
        assertEquals(1, host.valueOf("s1"))
        assertEquals(0, host.valueOf("s2"))
    }

    // §2 判据 7 · id 重复只保留首条，计 deduped。
    @Test
    fun `duplicate id keeps first and counts deduped`() {
        val host = readyHost(
            listOf("g1"),
            listOf(
                row("x", "g1", "首条标题"),
                row("x", "g1", "重复标题"),
            ),
        )
        val snapshot = snapshotOf(host.accept(RowsEvent.ClearSearch))
        assertEquals(listOf("首条标题"), snapshot.rows.map { it.title })
        assertEquals(1, host.stats().deduped)
    }

    // §2 判据 8 · 四态：Ready / Degraded / Empty / Failed 分流正确。
    @Test
    fun `states ready degraded empty failed`() {
        val clean = readyHost(listOf("g1"), listOf(row("s1", "g1", "开关")))
        assertTrue(clean.accept(RowsEvent.ClearSearch).state is RowsHostState.Ready)

        val degraded = readyHost(
            listOf("g1"),
            listOf(row("x", "g1", "甲"), row("x", "g1", "乙")),
        )
        assertTrue(degraded.accept(RowsEvent.ClearSearch).state is RowsHostState.Degraded)

        val empty = readyHost(listOf("g1"), listOf(row("s1", "g1", "武侠")))
        assertTrue(empty.accept(RowsEvent.Search("查无此词")).state is RowsHostState.Empty)

        val failed = SettingsRowsHost()
        val missing = failed.accept(RowsEvent.DataMissing("设置离线，缓存为空"))
        assertTrue(missing.state is RowsHostState.Failed)
        assertEquals("设置离线，缓存为空", (missing.state as RowsHostState.Failed).reason)
    }

    // 非法引用：点击不存在的行，INVALID 且状态不动。
    @Test
    fun `click unknown row is invalid and state unchanged`() {
        val host = readyHost(listOf("g1"), listOf(row("s1", "g1", "开关")))
        val before = snapshotOf(host.accept(RowsEvent.ClearSearch))
        val result = host.accept(RowsEvent.Click("ghost"))
        assertEquals(RowsMark.INVALID, result.mark)
        assertFalse(result.consumed)
        val after = snapshotOf(result)
        assertEquals(before.rows, after.rows)
        assertEquals(1, host.stats().invalid)
    }

    // 对账：事件总数如实累计；Empty 基线与实测快照不同对象，键名固定。
    @Test
    fun `stats snapshot and empty baseline`() {
        val host = readyHost(listOf("g1"), listOf(row("s1", "g1", "开关")))
        host.accept(RowsEvent.Click("ghost"))
        host.accept(RowsEvent.Search("词"))
        val stats: SettingsRowsStats = host.stats()
        assertTrue(stats.events >= 3)
        assertEquals(1, stats.invalid)
        assertFalse(SettingsRowsStats.Empty === stats)
        assertEquals(0, SettingsRowsStats.Empty.snapshot()["deduped"])
        assertEquals(0, SettingsRowsStats.Empty.snapshot()["hiddenGroups"])
    }

    // 主路径：Failed 态下非数据事件一律驳回，状态保持原样。
    @Test
    fun `failed state rejects click events`() {
        val host = SettingsRowsHost()
        host.accept(RowsEvent.DataMissing("离线"))
        val result = host.accept(RowsEvent.Click("s1"))
        assertEquals(RowsMark.INVALID, result.mark)
        assertFalse(result.consumed)
        assertTrue(result.state is RowsHostState.Failed)
    }

    // 边界：折叠不存在的分组被记为非法引用，不进折叠集合。
    @Test
    fun `collapse unknown group is invalid`() {
        val host = readyHost(listOf("g1"), listOf(row("s1", "g1", "开关")))
        val result = host.accept(RowsEvent.Collapse("ghost"))
        assertEquals(RowsMark.INVALID, result.mark)
        assertFalse(result.consumed)
        assertEquals(1, host.stats().invalid)
    }
}
