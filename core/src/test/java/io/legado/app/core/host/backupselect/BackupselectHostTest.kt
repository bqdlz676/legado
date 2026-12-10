package io.legado.app.core.host.backupselect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** backupselect 选择状态机纯 JVM 单测；纯函数入参，断言均为具体值。 */
class BackupselectHostTest {

    private fun item(id: String, label: String, selectable: Boolean = true) =
        SelectItem(id = id, label = label, selectable = selectable)

    private fun seededHost(items: List<SelectItem>): BackupselectHost {
        val host = BackupselectHost()
        host.accept(SelectEvent.Load(items))
        return host
    }

    @Test
    fun `load ready with zero selected and cannot start`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度")))
        assertEquals(SelectStage.Ready, host.stage())
        assertEquals(2, host.snapshot().totalCount)
        assertEquals(0, host.snapshot().selectedCount)
        assertFalse(host.snapshot().canStart)
        assertEquals("未选择任何备份项", host.snapshot().reason)
    }

    @Test
    fun `select all marks only selectable items`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度", selectable = false)))
        val result = host.accept(SelectEvent.SelectAll)
        assertEquals(SelectMark.Ok, result.mark)
        assertEquals(1, result.snapshot.selectedCount)
        assertTrue(result.snapshot.selectedIds.contains("a"))
        assertFalse(result.snapshot.selectedIds.contains("b"))
        assertTrue(result.snapshot.canStart)
    }

    @Test
    fun `deselect all clears selection`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度")))
        host.accept(SelectEvent.SelectAll)
        val result = host.accept(SelectEvent.DeselectAll)
        assertEquals(0, result.snapshot.selectedCount)
        assertFalse(result.snapshot.canStart)
    }

    @Test
    fun `invert flips selectable selection`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度"), item("c", "书签", selectable = false)))
        host.accept(SelectEvent.Toggle("a"))
        val result = host.accept(SelectEvent.Invert)
        assertEquals(1, result.snapshot.selectedCount)
        assertTrue(result.snapshot.selectedIds.contains("b"))
        assertFalse(result.snapshot.selectedIds.contains("a"))
    }

    @Test
    fun `toggle single selects then deselects`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度")))
        val first = host.accept(SelectEvent.Toggle("a"))
        assertEquals(1, first.snapshot.selectedCount)
        assertTrue(first.snapshot.canStart)
        val second = host.accept(SelectEvent.Toggle("a"))
        assertEquals(0, second.snapshot.selectedCount)
        assertFalse(second.snapshot.canStart)
    }

    @Test
    fun `toggle non selectable item is ignored and degrade`() {
        val host = seededHost(listOf(item("a", "书库", selectable = false)))
        val result = host.accept(SelectEvent.Toggle("a"))
        assertEquals(SelectMark.Degraded, result.mark)
        assertEquals(SelectStage.Degraded, host.stage())
        assertEquals(0, result.snapshot.selectedCount)
    }

    @Test
    fun `toggle missing id reports not found`() {
        val host = seededHost(listOf(item("a", "书库")))
        val result = host.accept(SelectEvent.Toggle("ghost"))
        assertEquals(SelectMark.NotFound, result.mark)
        assertEquals(0, result.snapshot.selectedCount)
    }

    @Test
    fun `empty load is empty stage`() {
        val host = seededHost(emptyList())
        assertEquals(SelectStage.Empty, host.stage())
        assertEquals(0, host.snapshot().totalCount)
        assertFalse(host.snapshot().canStart)
    }

    @Test
    fun `all non selectable reports no selectable on select all`() {
        val host = seededHost(listOf(item("a", "书库", selectable = false), item("b", "进度", selectable = false)))
        val result = host.accept(SelectEvent.SelectAll)
        assertEquals(SelectMark.NoSelectable, result.mark)
        assertEquals(SelectStage.Degraded, host.stage())
        assertEquals(0, result.snapshot.selectedCount)
    }

    @Test
    fun `selection after mixed operations counts correctly`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度"), item("c", "书签")))
        host.accept(SelectEvent.SelectAll)
        host.accept(SelectEvent.Toggle("b"))
        host.accept(SelectEvent.Invert)
        assertEquals(1, host.snapshot().selectedCount)
        assertTrue(host.snapshot().selectedIds.contains("b"))
    }

    @Test
    fun `reset clears items and selection`() {
        val host = seededHost(listOf(item("a", "书库")))
        host.accept(SelectEvent.SelectAll)
        val result = host.accept(SelectEvent.Reset)
        assertEquals(SelectStage.Empty, host.stage())
        assertEquals(0, result.snapshot.totalCount)
        assertEquals(0, result.snapshot.selectedCount)
    }

    @Test
    fun `selected ids keep source item order`() {
        val host = seededHost(listOf(item("c", "书签"), item("a", "书库"), item("b", "进度")))
        host.accept(SelectEvent.SelectAll)
        assertEquals(listOf("c", "a", "b"), host.snapshot().selectedIds)
    }

    @Test
    fun `stats record selection totals and action`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度")))
        host.accept(SelectEvent.SelectAll)
        val stats = host.stats()
        assertEquals(2, stats.totalCount)
        assertEquals(2, stats.selectedCount)
        assertEquals(2, stats.selectableCount)
        assertEquals("SelectAll", stats.lastAction)
    }

    @Test
    fun `select all on empty source stays empty`() {
        val host = BackupselectHost()
        val result = host.accept(SelectEvent.SelectAll)
        assertEquals(SelectMark.EmptySource, result.mark)
        assertEquals(SelectStage.Empty, host.stage())
    }

    @Test
    fun `stats snapshot exposes total selected selectable by key`() {
        val host = seededHost(listOf(item("a", "书库"), item("b", "进度"), item("c", "书签")))
        host.accept(SelectEvent.Toggle("a"))
        val snap = host.stats().snapshot()
        assertEquals(3, snap["totalCount"])
        assertEquals(1, snap["selectedCount"])
        assertEquals(3, snap["selectableCount"])
        assertEquals("Toggle", host.stats().lastAction)
    }

    @Test
    fun `not found and non selectable reasons carry target id`() {
        val host = seededHost(listOf(item("a", "书库", selectable = false)))
        val missing = host.accept(SelectEvent.Toggle("ghost"))
        assertEquals("条目未命中：ghost", missing.reason)
        val locked = host.accept(SelectEvent.Toggle("a"))
        assertEquals("该条目不可勾选：a", locked.reason)
    }
}
