package io.legado.app.core.host.menugroup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单分组单测：分组序 / 可见项数 / 折叠标记逐条对照判据，断言均为具体值。
 */
class MenugroupHostTest {

    private fun host() = MenugroupHost()

    private fun item(id: String, domain: GroupDomain, enabled: Boolean = true) =
        GroupItem(id = id, domain = domain, enabled = enabled)

    @Test
    fun `ready groups follow fixed domain order with counts`() {
        val h = host()
        val items = listOf(
            item("c1", GroupDomain.Copy),
            item("n1", GroupDomain.Note),
            item("t1", GroupDomain.Translate),
            item("m1", GroupDomain.More),
        )
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertEquals(GroupStage.Ready, h.stage)
        assertEquals(
            listOf(GroupDomain.Copy, GroupDomain.Note, GroupDomain.Translate, GroupDomain.More),
            h.state.groups.map { it.domain },
        )
        h.state.groups.forEach { assertEquals(1, it.visibleCount) }
    }

    @Test
    fun `groups with zero visible items are omitted`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        assertEquals(1, h.state.groups.size)
        assertEquals(GroupDomain.Copy, h.state.groups.first().domain)
    }

    @Test
    fun `group over capacity collapses automatically`() {
        val h = host()
        val items = (1..4).map { item("c$it", GroupDomain.Copy) }
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertTrue(h.state.groups.first().collapsed)
        assertEquals(4, h.state.groups.first().visibleCount)
    }

    @Test
    fun `toggle collapse flips group marker`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        h.dispatch(GroupEvent.ToggleCollapse(GroupDomain.Copy))
        assertTrue(h.state.groups.first().collapsed)
        h.dispatch(GroupEvent.ToggleCollapse(GroupDomain.Copy))
        assertFalse(h.state.groups.first().collapsed)
    }

    @Test
    fun `toggle absent group rejects without changing state`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        h.dispatch(GroupEvent.ToggleCollapse(GroupDomain.Note))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GroupMark.INVALID, h.lastMark)
        assertEquals(1, h.state.groups.size)
    }

    @Test
    fun `blank id item is dropped and degrades`() {
        val h = host()
        val items = listOf(item("c1", GroupDomain.Copy), item("  ", GroupDomain.Note))
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertEquals(GroupStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.allItems.none { it.id.isBlank() })
    }

    @Test
    fun `disabled items are not counted in any group`() {
        val h = host()
        val items = listOf(
            item("c1", GroupDomain.Copy),
            item("n1", GroupDomain.Note, enabled = false),
        )
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertEquals(1, h.state.groups.size)
        assertFalse(h.state.groups.any { it.domain == GroupDomain.Note })
    }

    @Test
    fun `within-group order preserves input order`() {
        val h = host()
        val items = listOf(
            item("c3", GroupDomain.Copy),
            item("c1", GroupDomain.Copy),
            item("c2", GroupDomain.Copy),
        )
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertEquals(listOf("c3", "c1", "c2"), h.state.groups.first().visibleIds)
    }

    @Test
    fun `items missing settles failed with reason`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsMissing("group context offline"))
        assertEquals(GroupStage.Failed, h.stage)
        assertEquals("group context offline", h.reason)
        assertEquals(GroupMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears groups back to empty`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        h.dispatch(GroupEvent.Reset)
        assertEquals(GroupStage.Empty, h.stage)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `reset while empty counts rejected`() {
        val h = host()
        h.dispatch(GroupEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GroupMark.INVALID, h.lastMark)
    }

    @Test
    fun `group at capacity exactly stays expanded`() {
        val h = host()
        val items = (1..3).map { item("c$it", GroupDomain.Copy) }
        h.dispatch(GroupEvent.ItemsReady(items, 3))
        assertFalse(h.state.groups.first().collapsed)
    }

    @Test
    fun `multiple items in same domain land together`() {
        val h = host()
        val items = listOf(
            item("c1", GroupDomain.Copy),
            item("n1", GroupDomain.Note),
            item("c2", GroupDomain.Copy),
        )
        h.dispatch(GroupEvent.ItemsReady(items, 5))
        val copy = h.state.groups.first { it.domain == GroupDomain.Copy }
        assertEquals(2, copy.visibleCount)
        assertEquals(1, h.state.groups.first { it.domain == GroupDomain.Note }.visibleCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        val snap = MenugroupStats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("invalidCount"))
        assertTrue(snap.containsKey("degradedCount"))
        assertTrue(snap.containsKey("clampedCount"))
    }

    @Test
    fun `non positive capacity degrades`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 0))
        assertEquals(GroupStage.Degraded, h.stage)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy)), 3))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable six keys`() {
        val snap = host().stats.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("rejectedCount"))
        assertTrue(snap.containsKey("cycleCount"))
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        assertTrue(MenugroupStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `all disabled items yield empty stage`() {
        val h = host()
        h.dispatch(GroupEvent.ItemsReady(listOf(item("c1", GroupDomain.Copy, enabled = false)), 3))
        assertEquals(GroupStage.Empty, h.stage)
        assertTrue(h.state.groups.isEmpty())
    }
}
