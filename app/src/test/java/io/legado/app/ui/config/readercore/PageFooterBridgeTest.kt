package io.legado.app.ui.config.readercore

import io.legado.app.core.host.pagefooter.FooterMark
import io.legado.app.core.host.pagefooter.FooterStage
import io.legado.app.ui.config.readercore.bridge.PageFooterBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页脚桥接缝单测：经 [PageFooterBridge] 对 core 页脚装配状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：app 0f..1f 浮点进度折千分比整数后入 core；段取舍结果与 core 一致；
 *  - 确实走 core：装配事件经桥进入 Host，保留段 / 丢弃段 / 统计计数可观测；
 *  - 边界换算正确：浮点进度夹到 [0,1f]，零总页落 Empty，非法剩余落 Failed。
 */
class PageFooterBridgeTest {

    @Test
    fun `progress float converts to per mille`() {
        val bridge = PageFooterBridge()
        assertEquals(250, bridge.progressPerMille(0.25f))
        assertEquals(1000, bridge.progressPerMille(1f))
        assertEquals(1000, bridge.progressPerMille(1.5f))
        assertEquals(0, bridge.progressPerMille(-0.2f))
        assertEquals(0, bridge.progressPerMille(0f))
    }

    @Test
    fun `all three segments fit and compose ready`() {
        val bridge = PageFooterBridge()
        bridge.assemble(currentPage = 2, totalPages = 5, chapterProgressFloat = 0.4f,
            remainMinutes = 6, screenWidthPx = 120, fontSizePx = 10, nowMs = 1000L)
        assertEquals(FooterStage.Ready, bridge.stage())
        assertEquals("p2/5 40% 剩6分", bridge.composed())
        assertEquals(3, bridge.segments().size)
        assertEquals(3, bridge.stats().snapshot()["retainedCount"])
    }

    @Test
    fun `progress and remainder dropped when slots tight`() {
        val bridge = PageFooterBridge()
        bridge.assemble(currentPage = 2, totalPages = 5, chapterProgressFloat = 0.4f,
            remainMinutes = 6, screenWidthPx = 70, fontSizePx = 10, nowMs = 1000L)
        assertEquals(FooterStage.Degraded, bridge.stage())
        assertEquals(listOf("progress", "remain"), bridge.droppedRoles())
        assertEquals(1, bridge.segments().size)
    }

    @Test
    fun `anchor segment truncated to avail slots`() {
        val bridge = PageFooterBridge()
        // avail = 30 / 10 = 3 槽；锚点标签 "p2/5" 长 4，长于可用槽位才入 TRUNCATED 档
        // （core 截断判据为 label.length > avail，等槽位属整段保留、其余段丢弃的 DROPPED 档）。
        bridge.assemble(currentPage = 2, totalPages = 5, chapterProgressFloat = 0.4f,
            remainMinutes = 6, screenWidthPx = 30, fontSizePx = 10, nowMs = 1000L)
        assertEquals(FooterMark.TRUNCATED, bridge.lastMark())
        val seg = bridge.segments().first()
        assertTrue(seg.truncated)
        assertEquals(3, seg.kept)
        assertEquals(3, seg.cutAt)
        assertEquals("p2/", bridge.composed())
    }

    @Test
    fun `negative remainder rejects as invalid`() {
        val bridge = PageFooterBridge()
        bridge.assemble(currentPage = 2, totalPages = 5, chapterProgressFloat = 0.4f,
            remainMinutes = -1, screenWidthPx = 120, fontSizePx = 10)
        assertEquals(FooterStage.Failed, bridge.stage())
        assertEquals(FooterMark.INVALID, bridge.lastMark())
        assertEquals(1, bridge.stats().snapshot()["invalidCount"])
    }

    @Test
    fun `zero total pages lands empty`() {
        val bridge = PageFooterBridge()
        bridge.assemble(currentPage = 0, totalPages = 0, chapterProgressFloat = 0f,
            remainMinutes = 0, screenWidthPx = 100, fontSizePx = 10)
        assertEquals(FooterStage.Empty, bridge.stage())
        assertTrue(bridge.segments().isEmpty())
    }
}
