package io.legado.app.ui.book.toc

import io.legado.app.core.host.chapterlistpane.ChapterMark
import io.legado.app.core.host.chapterlistpane.ChapterRow
import io.legado.app.core.host.chapterlistpane.PaneMark
import io.legado.app.core.host.chapterlistpane.PaneStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节面板桥接行为单测：经 [ChapterListPaneBridge] 对 core 面板状态机做断言。
 * 断言对象为列表 / 计数 / 状态枚举 / 选中索引 / 展示顺序，数值按 core 实现真实输出
 * 手算得出，改坏行为即变红，不做子串放宽。
 */
class ChapterListPaneBridgeTest {

    private fun bridge() = ChapterListPaneBridge()

    private fun sampleRows(): List<ChapterRow> = listOf(
        ChapterRow(index = 0, title = "第一章", mark = ChapterMark.NONE),
        ChapterRow(index = 1, title = "第二章", mark = ChapterMark.NONE),
        ChapterRow(index = 2, title = "第三章", mark = ChapterMark.NONE),
    )

    @Test
    fun `initial state is empty`() {
        val bridge = bridge()
        assertEquals(PaneStage.Empty, bridge.stage())
        assertEquals(-1, bridge.state().current)
        assertTrue(bridge.state().rows.isEmpty())
    }

    @Test
    fun `data ready enters ready with rows`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        assertEquals(PaneStage.Ready, bridge.stage())
        assertEquals(3, bridge.state().rows.size)
    }

    @Test
    fun `jump in range updates current index`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.jump(1)
        assertEquals(1, bridge.state().current)
    }

    @Test
    fun `jump below zero rejected and current untouched`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.jump(1)
        bridge.jump(-1)
        assertEquals(1, bridge.state().current)
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(PaneMark.REJECTED, bridge.lastMark())
    }

    @Test
    fun `jump above size rejected and current untouched`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.jump(0)
        bridge.jump(3)
        assertEquals(0, bridge.state().current)
        assertEquals(1, bridge.stats().rejectedCount)
    }

    @Test
    fun `mark read sets row mark to read`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.markRead(0)
        assertEquals(ChapterMark.READ, bridge.state().rows[0].mark)
    }

    @Test
    fun `mark read on current row keeps current mark and counts priority`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.jump(2)
        bridge.markRead(2)
        assertEquals(ChapterMark.CURRENT, bridge.displayRows()[2].mark)
        assertEquals(1, bridge.stats().priorityCount)
        assertEquals(PaneMark.PRIORITY, bridge.lastMark())
    }

    @Test
    fun `repeated mark read is idempotent`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.markRead(0)
        bridge.markRead(0)
        assertEquals(1, bridge.stats().repeatedCount)
        assertEquals(PaneMark.IDENTICAL, bridge.lastMark())
    }

    @Test
    fun `reversed only flips display order and keeps source index`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.setReversed(true)
        assertTrue(bridge.state().reversed)
        assertEquals(2, bridge.displayRows()[0].index)
        assertEquals(0, bridge.displayRows()[2].index)
        assertEquals(0, bridge.state().rows[0].index)
    }

    @Test
    fun `empty data ready list enters empty stage`() {
        val bridge = bridge()
        bridge.dataReady(emptyList())
        assertEquals(PaneStage.Empty, bridge.stage())
    }

    @Test
    fun `data missing after data ready enters failed and retains rows`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.dataMissing("network")
        assertEquals(PaneStage.Failed, bridge.stage())
        assertEquals(3, bridge.state().rows.size)
    }

    @Test
    fun `data ready after missing clears failed`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.dataMissing("network")
        bridge.dataReady(sampleRows())
        assertEquals(PaneStage.Ready, bridge.stage())
        assertFalse(bridge.state().rows.isEmpty())
    }

    @Test
    fun `mark read out of bounds is rejected`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.markRead(9)
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(PaneMark.REJECTED, bridge.lastMark())
    }

    @Test
    fun `reset restores empty while events retained`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.jump(1)
        bridge.reset()
        assertEquals(PaneStage.Empty, bridge.stage())
        assertEquals(-1, bridge.state().current)
        assertTrue(bridge.stats().eventTotal > 0)
    }

    @Test
    fun `set reversed false keeps source order`() {
        val bridge = bridge()
        bridge.dataReady(sampleRows())
        bridge.setReversed(false)
        assertEquals(0, bridge.displayRows()[0].index)
        assertEquals(2, bridge.displayRows()[2].index)
    }
}
