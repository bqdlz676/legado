package io.legado.app.ui.config.backuptool

import io.legado.app.core.host.exportrange.RangeEntry
import io.legado.app.core.host.exportrange.RangeStage
import io.legado.app.core.host.exportrange.RangeVerdict
import io.legado.app.core.host.exportrange.rangeKey
import io.legado.app.ui.config.backuptool.bridge.ExportRangeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导出范围过滤入口单测：经 [ExportRangeBridge] 对 core `exportrange` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 状态流转：规整区间命中落 Ready / PLAIN，命中按章节、start、end 升序；
 *  - 边界：区间倒置交换归一落 Degraded / SWAPPED；负章节请求钳到 0；
 *  - 桥确实被调：事件经桥进入 Host，事件总数 / 勾选命中数可观测；
 *  - 空态：无命中落 Empty 且首尾为全零哨兵；数据源缺失落 Failed 并回告原因。
 *
 * 数值按 core 实现真实输出手算；改坏行为即变红。
 */
class ExportRangeBridgeTest {

    private fun entry(chapter: Int, start: Int = 10, end: Int = 20, bookId: String = "b1") =
        RangeEntry(bookId = bookId, chapterIndex = chapter, start = start, end = end, text = "摘录")

    @Test
    fun `plain resolve keeps in-range entries sorted`() {
        val bridge = ExportRangeBridge()
        val entries = listOf(
            entry(chapter = 2, start = 9, end = 10),
            entry(chapter = 0, start = 30, end = 31),
            entry(chapter = 0, start = 12, end = 14),
        )
        val result = bridge.resolve(entries, 0, 2, selectedOnly = false, selectedKeys = emptySet())
        assertEquals(3, result.count)
        assertEquals("0@12-14", result.first.locator)
        assertEquals("2@9-10", result.last.locator)
        assertEquals(RangeStage.Ready, bridge.stage())
        assertEquals(RangeVerdict.PLAIN, bridge.lastMark())
    }

    @Test
    fun `inverted range swaps bounds and negative chapter clamps to zero`() {
        val bridge = ExportRangeBridge()
        bridge.resolve(listOf(entry(2), entry(3)), fromChapter = 5, toChapter = 1,
            selectedOnly = false, selectedKeys = emptySet())
        assertEquals(1, bridge.result().fromChapter)
        assertEquals(5, bridge.result().toChapter)
        assertEquals(2, bridge.result().count)
        assertEquals(RangeStage.Degraded, bridge.stage())
        assertEquals(RangeVerdict.SWAPPED, bridge.lastMark())

        val clamped = ExportRangeBridge()
        clamped.resolve(listOf(entry(0)), fromChapter = -4, toChapter = -1,
            selectedOnly = false, selectedKeys = emptySet())
        assertEquals(0, clamped.result().fromChapter)
        assertEquals(0, clamped.result().toChapter)
    }

    @Test
    fun `bridge dispatches events and selected intersection counts`() {
        val bridge = ExportRangeBridge()
        val a = entry(chapter = 0, start = 1, end = 2)
        val b = entry(chapter = 0, start = 5, end = 6)
        bridge.resolve(listOf(a, b), 0, 2, selectedOnly = true, selectedKeys = setOf(rangeKey(a)))
        assertEquals(1, bridge.result().count)
        assertEquals("0@1-2", bridge.result().first.locator)
        val snap = bridge.stats().snapshot()
        assertTrue(snap.eventTotal >= 1)
        assertEquals(1, snap.selectedMatched)
    }

    @Test
    fun `empty hit uses sentinel anchors and data missing lands failed`() {
        val bridge = ExportRangeBridge()
        bridge.resolve(listOf(entry(9)), 3, 6, selectedOnly = false, selectedKeys = emptySet())
        assertEquals(0, bridge.result().count)
        assertEquals(RangeStage.Empty, bridge.stage())
        assertEquals("", bridge.result().first.locator)
        assertEquals("", bridge.result().last.locator)

        val missing = bridge.dataMissing("条目库不可读")
        assertEquals(RangeStage.Failed, bridge.stage())
        assertEquals("条目库不可读", bridge.reason())
        assertEquals(0, missing.count)
    }

    @Test
    fun `reset clears result back to empty sentinel`() {
        val bridge = ExportRangeBridge()
        bridge.resolve(listOf(entry(1)), 0, 2, selectedOnly = false, selectedKeys = emptySet())
        bridge.reset()
        assertEquals(RangeStage.Empty, bridge.stage())
        assertEquals(0, bridge.result().count)
        assertTrue(bridge.result().first.locator.isEmpty())
    }
}
