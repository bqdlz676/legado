package io.legado.app.core.host.clipblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态文案单测：逐条对照派单判据，断言文案键、命中原因、建议与统计具体值。
 */
class ClipblankHostTest {

    private fun host() = ClipblankHost()

    @Test
    fun `valid content reports ready with ready key`() {
        val h = host()
        val r = h.probe("正文", 0, 2, 2, 5, 100L)
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals("clip.ready", r.key)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `blank body reports empty stage and body key`() {
        val h = host()
        val r = h.probe("   ", 0, 0, 0, 5, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("clip.blank.body", r.key)
        assertEquals("body", r.reason)
    }

    @Test
    fun `negative selection reports failed stage`() {
        val h = host()
        val r = h.probe("正文", -1, 2, 2, 5, 100L)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals("clip.blank.selection", r.key)
        assertEquals("selection", r.reason)
    }

    @Test
    fun `selection end beyond body length reports failed stage`() {
        val h = host()
        val r = h.probe("正文", 0, 9, 2, 5, 100L)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals("clip.blank.selection", r.key)
    }

    @Test
    fun `selection start after end reports failed stage`() {
        val h = host()
        val r = h.probe("正文", 3, 1, 2, 5, 100L)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals("selection", r.reason)
    }

    @Test
    fun `zero limit reports degraded stage and limit key`() {
        val h = host()
        val r = h.probe("正文", 0, 2, 2, 0, 100L)
        assertEquals(BlankStage.Degraded, h.stage())
        assertEquals("clip.blank.limit", r.key)
        assertEquals("limit", r.reason)
    }

    @Test
    fun `negative limit also reports degraded stage`() {
        val h = host()
        val r = h.probe("正文", 0, 2, 2, -3, 100L)
        assertEquals(BlankStage.Degraded, h.stage())
        assertEquals("clip.blank.limit", r.key)
    }

    @Test
    fun `zero body length reports empty stage`() {
        val h = host()
        val r = h.probe("", 0, 0, 0, 5, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("clip.blank.body", r.key)
    }

    @Test
    fun `stats count body blank selection illegal and limit zero`() {
        val h = host()
        h.probe("", 0, 0, 0, 5, 1L)
        h.probe("正文", -1, 2, 2, 5, 2L)
        h.probe("正文", 0, 2, 2, 0, 3L)
        val snap = h.stats().snapshot()
        // snapshot 计数为 Long（ClipblankStats:34），断言按 Long 字面量钉值
        assertEquals(3L, snap["events"])
        assertEquals(1L, snap["bodyBlank"])
        assertEquals(1L, snap["selectionIllegal"])
        assertEquals(1L, snap["limitZero"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
        assertEquals(1L, snap["degraded"])
    }

    @Test
    fun `body blank carries concrete suggestion`() {
        val h = host()
        val r = h.probe("", 0, 0, 0, 5, 100L)
        assertEquals("当前没有可复制的正文。", r.message)
        assertEquals("翻到有正文的章节后再执行摘录。", r.suggestion)
    }

    @Test
    fun `illegal selection carries concrete suggestion`() {
        val h = host()
        val r = h.probe("正文", -1, 2, 2, 5, 100L)
        assertEquals("选区无效，请重新选择要复制的文字。", r.message)
        assertEquals("拖动起止手柄，使选区落在正文范围内。", r.suggestion)
    }

    @Test
    fun `ready carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe("正文", 0, 2, 2, 5, 100L)
        assertEquals("可以开始摘录复制。", r.message)
        assertEquals("选中文字后选择引用格式即可复制。", r.suggestion)
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe("正文", 0, 2, 2, 5, 100L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", h.state().key)
        assertEquals("", h.state().message)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = BlankEvent.Probe("正文", 0, 2, 2, 4, 7L)
        val r = h.accept(event)
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals("clip.ready", r.key)
        assertEquals(7L, r.nowMs)
    }
}
