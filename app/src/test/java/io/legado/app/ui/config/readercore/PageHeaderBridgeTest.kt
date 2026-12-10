package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pageheader.HeaderMark
import io.legado.app.core.host.pageheader.HeaderStage
import io.legado.app.ui.config.readercore.bridge.PageHeaderBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉桥接缝单测：经 [PageHeaderBridge] 对 core 页眉装配状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：章序 0 基入桥、1 基入 core；段取舍结果与 core 一致；
 *  - 确实走 core：装配事件经桥进入 Host，保留段 / 丢弃段 / 统计计数可观测；
 *  - 边界换算正确：零宽落 Empty、非法宽 / 字号 / 章序落 Failed。
 */
class PageHeaderBridgeTest {

    @Test
    fun `all three segments fit and compose ready`() {
        val bridge = PageHeaderBridge()
        bridge.assemble(bookName = "录", chapterName = "卷一", chapterIndex0 = 0,
            screenWidthPx = 120, fontSizePx = 10, nowMs = 1000L)
        assertEquals(HeaderStage.Ready, bridge.stage())
        assertEquals("录 卷一 第1章", bridge.composed())
        assertEquals(3, bridge.segments().size)
        assertEquals(3, bridge.stats().snapshot()["retainedCount"])
    }

    @Test
    fun `book and order dropped when slots tight`() {
        val bridge = PageHeaderBridge()
        bridge.assemble(bookName = "沧海录", chapterName = "第一章风起", chapterIndex0 = 2,
            screenWidthPx = 70, fontSizePx = 10, nowMs = 1000L)
        assertEquals(HeaderStage.Degraded, bridge.stage())
        assertEquals(listOf("book", "order"), bridge.droppedRoles())
        assertEquals(1, bridge.segments().size)
        assertEquals("chapter", bridge.segments().first().role)
    }

    @Test
    fun `anchor segment truncated to avail slots`() {
        val bridge = PageHeaderBridge()
        bridge.assemble(bookName = "沧海录", chapterName = "第一章风起", chapterIndex0 = 2,
            screenWidthPx = 40, fontSizePx = 10, nowMs = 1000L)
        assertEquals(HeaderMark.TRUNCATED, bridge.lastMark())
        val seg = bridge.segments().first()
        assertTrue(seg.truncated)
        assertEquals(4, seg.kept)
        assertEquals(4, seg.cutAt)
        assertEquals("第一章风", bridge.composed())
    }

    @Test
    fun `negative width rejects as invalid`() {
        val bridge = PageHeaderBridge()
        bridge.assemble(bookName = "录", chapterName = "卷一", chapterIndex0 = 0,
            screenWidthPx = -1, fontSizePx = 10)
        assertEquals(HeaderStage.Failed, bridge.stage())
        assertEquals(HeaderMark.INVALID, bridge.lastMark())
        assertEquals(1, bridge.stats().snapshot()["invalidCount"])
    }

    @Test
    fun `zero font size rejects as invalid`() {
        val bridge = PageHeaderBridge()
        bridge.assemble(bookName = "录", chapterName = "卷一", chapterIndex0 = 0,
            screenWidthPx = 100, fontSizePx = 0)
        assertEquals(HeaderStage.Failed, bridge.stage())
        assertEquals(HeaderMark.INVALID, bridge.lastMark())
    }

    @Test
    fun `all empty inputs land empty`() {
        val bridge = PageHeaderBridge()
        // 全空页眉无章序：章序入桥为 -1（无章序哨兵），桥层按 0 基→1 基口径映射到 core chapterOrder=0，
        // core 三段候选全空落 Empty；传 0 会被 +1 折成 chapterOrder=1，多出「第1章」段。
        bridge.assemble(bookName = "   ", chapterName = "", chapterIndex0 = -1,
            screenWidthPx = 100, fontSizePx = 10)
        assertEquals(HeaderStage.Empty, bridge.stage())
        assertTrue(bridge.segments().isEmpty())
    }
}
