package io.legado.app.ui.config.backuptool

import io.legado.app.core.host.backupselect.SelectItem
import io.legado.app.core.host.backupselect.SelectMark
import io.legado.app.core.host.backupselect.SelectStage
import io.legado.app.ui.config.backuptool.bridge.BackupSelectBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份项选择器入口单测：经 [BackupSelectBridge] 对 core `backupselect` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 状态流转：单项切换选中再取消，canStart 随选中数翻转；
 *  - 边界：不可选项忽略并 Degraded；id 未命中记 NotFound；全选只勾可选项；
 *  - 桥确实被调：事件经桥进入 Host，累计事件数 / 可勾选数可观测；
 *  - 空态：空清单落 Empty 并给人读原因；复位后回到空载。
 *
 * 数值按 core 实现真实输出手算；改坏行为即变红。
 */
class BackupSelectBridgeTest {

    private fun item(id: String, label: String, selectable: Boolean = true) =
        SelectItem(id = id, label = label, selectable = selectable)

    @Test
    fun `toggle selects then deselects and canStart flips`() {
        val bridge = BackupSelectBridge()
        bridge.load(listOf(item("a", "书库"), item("b", "进度")))
        val first = bridge.toggle("a")
        assertEquals(1, first.snapshot.selectedCount)
        assertTrue(first.snapshot.canStart)
        val second = bridge.toggle("a")
        assertEquals(0, second.snapshot.selectedCount)
        assertFalse(second.snapshot.canStart)
    }

    @Test
    fun `non selectable degrades and missing id reports not found`() {
        val bridge = BackupSelectBridge()
        bridge.load(listOf(item("a", "书库", selectable = false)))
        val degraded = bridge.toggle("a")
        assertEquals(SelectMark.Degraded, degraded.mark)
        assertEquals(SelectStage.Degraded, bridge.stage())
        assertEquals(0, degraded.snapshot.selectedCount)
        val missing = bridge.toggle("ghost")
        assertEquals(SelectMark.NotFound, missing.mark)
        assertEquals(0, missing.snapshot.selectedCount)
    }

    @Test
    fun `bridge dispatches events into core host`() {
        val bridge = BackupSelectBridge()
        bridge.load(listOf(item("a", "书库"), item("b", "进度"), item("c", "书签", selectable = false)))
        bridge.selectAll()
        val stats = bridge.stats()
        assertTrue(stats.events >= 2)
        assertEquals(2, stats.selectableCount)
        assertEquals(2, bridge.snapshot().selectedCount)
    }

    @Test
    fun `empty source lands empty stage with reason and reset clears`() {
        val bridge = BackupSelectBridge()
        val result = bridge.load(emptyList())
        assertEquals(SelectStage.Empty, bridge.stage())
        assertEquals(0, result.snapshot.totalCount)
        assertFalse(result.snapshot.canStart)
        assertEquals("未选择任何备份项", result.snapshot.reason)
        bridge.reset()
        assertEquals(SelectStage.Empty, bridge.stage())
        assertTrue(bridge.snapshot().selectedIds.isEmpty())
    }

    @Test
    fun `select all marks only selectable and invert flips them`() {
        val bridge = BackupSelectBridge()
        bridge.load(listOf(item("a", "书库"), item("b", "进度", selectable = false)))
        val all = bridge.selectAll()
        assertEquals(1, all.snapshot.selectedCount)
        assertTrue(all.snapshot.selectedIds.contains("a"))
        val inverted = bridge.invert()
        assertEquals(0, inverted.snapshot.selectedCount)
        assertFalse(inverted.snapshot.canStart)
    }
}
