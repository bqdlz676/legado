package io.legado.app.core.host.settinggroup

import io.legado.app.core.host.settinggroup.GroupEntry
import io.legado.app.core.host.settinggroup.GroupEvent
import io.legado.app.core.host.settinggroup.GroupHostState
import io.legado.app.core.host.settinggroup.GroupMark
import io.legado.app.core.host.settinggroup.GroupStage
import io.legado.app.core.host.settinggroup.GroupState
import io.legado.app.core.host.settinggroup.SettinggroupHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settinggroup 分组折叠状态机纯 JVM 单测。
 *
 * 覆盖：载入顺序、命中自动展开、无命中折叠、跨组命中汇总、手动翻转覆盖、未知分组拦截、
 * 孤儿命中降级、失败回填、清空 / 复位、逐组命中数、统计口径、覆盖态跨过滤保持。
 * 断言按列表与计数全等比对，改坏即红，不做子串放宽。
 */
class SettinggroupHostTest {

    private fun host(): SettinggroupHost = SettinggroupHost()

    private fun snapState(state: GroupHostState): GroupState =
        when (state) {
            is GroupHostState.Ready -> state.snapshot
            is GroupHostState.Degraded -> state.snapshot
            is GroupHostState.Empty -> state.snapshot
            is GroupHostState.Failed -> state.snapshot
        }

    private fun snap(result: io.legado.app.core.host.settinggroup.GroupResult): GroupState =
        snapState(result.state)

    private fun grp(id: String, title: String, vararg entries: String): GroupEntry =
        GroupEntry(id, title, entries.toList())

    // 正例①：载入分组保持顺序，未过滤时全部折叠、总命中为零。
    @Test
    fun `load keeps order and collapses all`() {
        val h = host()
        val result = h.accept(
            GroupEvent.Load(listOf(grp("g1", "通用", "e1"), grp("g2", "阅读", "e2"))),
        )
        val state = snap(result)
        assertEquals(listOf("g1", "g2"), state.groups.map { it.groupId })
        assertEquals(0, state.totalHits)
        assertEquals(2, state.collapsedCount)
        assertTrue(state.expandedIds.isEmpty())
    }

    // 正例②：命中分组自动展开并视为可见。
    @Test
    fun `hit group expands automatically`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"), grp("g2", "阅读", "e2"))))
        val result = h.accept(GroupEvent.Filter(listOf("e1")))
        val state = snap(result)
        val g1 = state.groups.first { it.groupId == "g1" }
        assertTrue(g1.expanded)
        assertTrue(g1.visible)
        assertEquals(1, g1.hitCount)
    }

    // 正例③：无命中分组保持折叠。
    @Test
    fun `miss group stays collapsed`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"), grp("g2", "阅读", "e2"))))
        val result = h.accept(GroupEvent.Filter(listOf("e1")))
        val g2 = snap(result).groups.first { it.groupId == "g2" }
        assertFalse(g2.expanded)
        assertFalse(g2.visible)
        assertEquals(0, g2.hitCount)
    }

    // 边界④：总命中数跨组求和。
    @Test
    fun `total hits sums across groups`() {
        val h = host()
        h.accept(
            GroupEvent.Load(
                listOf(grp("g1", "通用", "e1", "e3"), grp("g2", "阅读", "e2")),
            ),
        )
        val result = h.accept(GroupEvent.Filter(listOf("e1", "e2", "e3")))
        assertEquals(3, snap(result).totalHits)
    }

    // 正例⑤：手动展开折叠分组，展开标识进入 expandedIds。
    @Test
    fun `manual toggle expands collapsed group`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g2", "阅读", "e2"))))
        h.accept(GroupEvent.Filter(listOf("e1")))
        val result = h.accept(GroupEvent.Toggle("g2"))
        assertEquals(listOf("g2"), snap(result).expandedIds)
        assertTrue(snap(result).groups.first().expanded)
    }

    // 正例⑥：手动折叠已自动展开的命中分组。
    @Test
    fun `manual toggle collapses expanded hit group`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        h.accept(GroupEvent.Filter(listOf("e1")))
        val result = h.accept(GroupEvent.Toggle("g1"))
        assertFalse(snap(result).groups.first().expanded)
        assertEquals(0, snap(result).expandedIds.size)
    }

    // 非法⑦：翻转未知分组被拦截，状态不动，计 rejected。
    @Test
    fun `toggle unknown group is rejected`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        val result = h.accept(GroupEvent.Toggle("ghost"))
        assertEquals(GroupMark.INVALID, result.mark)
        assertEquals("unknownGroup", result.reasonCode)
        assertEquals(1, h.stats().snapshot()["rejected"])
    }

    // 边界⑧：无归属命中记为孤儿，落 Degraded 并保留标识序列。
    @Test
    fun `orphan hits land degraded with ids`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        val result = h.accept(GroupEvent.Filter(listOf("e1", "zzz")))
        assertEquals(GroupStage.Degraded, h.stage())
        val degraded = result.state as GroupHostState.Degraded
        assertEquals(listOf("zzz"), degraded.orphanIds)
    }

    // 正例⑨：失败回执进入 Failed，原因码原样携带。
    @Test
    fun `failure carries reason code`() {
        val h = host()
        val result = h.accept(GroupEvent.Failure("offline"))
        assertEquals(GroupStage.Failed, h.stage())
        val failed = result.state as GroupHostState.Failed
        assertEquals("offline", failed.reasonCode)
    }

    // 正例⑩：Clear 清空分组落 Empty。
    @Test
    fun `clear empties groups`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        h.accept(GroupEvent.Clear)
        assertEquals(GroupStage.Empty, h.stage())
        assertTrue(snapState(h.state()).groups.isEmpty())
    }

    // 正例⑪：Reset 从失败态回到无分组初始态。
    @Test
    fun `reset returns to empty after failure`() {
        val h = host()
        h.accept(GroupEvent.Failure("offline"))
        h.accept(GroupEvent.Reset)
        assertEquals(GroupStage.Empty, h.stage())
        assertTrue(snapState(h.state()).groups.isEmpty())
    }

    // 边界⑫：逐组命中数与组内命中条目一一对应。
    @Test
    fun `per group hit count matches entries`() {
        val h = host()
        h.accept(
            GroupEvent.Load(
                listOf(grp("g1", "通用", "e1", "e2"), grp("g2", "阅读", "e3", "e4")),
            ),
        )
        val result = h.accept(GroupEvent.Filter(listOf("e1", "e4")))
        val byId = snap(result).groups.associate { it.groupId to it.hitCount }
        assertEquals(1, byId["g1"])
        assertEquals(1, byId["g2"])
    }

    // 边界⑬：统计口径记录展开 / 折叠分组数与归属命中数。
    @Test
    fun `stats snapshot records expand collapse and assigned hits`() {
        val h = host()
        h.accept(
            GroupEvent.Load(
                listOf(grp("g1", "通用", "e1"), grp("g2", "阅读", "e2")),
            ),
        )
        h.accept(GroupEvent.Filter(listOf("e1")))
        val snap = h.stats().snapshot()
        assertEquals(1, snap["expandedGroups"])
        assertEquals(1, snap["collapsedGroups"])
        assertEquals(1, snap["hitsAssigned"])
        assertEquals(0, snap["orphanHits"])
    }

    // 边界⑭：手动折叠覆盖态跨下一次过滤保持，不被自动展开冲掉。
    @Test
    fun `manual collapse survives next filter`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        h.accept(GroupEvent.Filter(listOf("e1")))
        h.accept(GroupEvent.Toggle("g1"))
        h.accept(GroupEvent.Filter(listOf("e1")))
        assertFalse(snapState(h.state()).groups.first().expanded)
    }

    // 主路径：失败回执后再次正常载入与过滤，Failed 态可恢复为 Ready。
    @Test
    fun `failed state recovers on next load`() {
        val h = host()
        h.accept(GroupEvent.Failure("offline"))
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1"))))
        h.accept(GroupEvent.Filter(listOf("e1")))
        assertEquals(GroupStage.Ready, h.stage())
    }

    // 边界：同一命中条目在过滤清单重复出现，组内命中数仍只计一次。
    @Test
    fun `duplicate hit entry counts once`() {
        val h = host()
        h.accept(GroupEvent.Load(listOf(grp("g1", "通用", "e1", "e2"))))
        val result = h.accept(GroupEvent.Filter(listOf("e1", "e1", "e1")))
        assertEquals(1, snap(result).groups.first().hitCount)
        assertEquals(1, snap(result).totalHits)
    }
}
