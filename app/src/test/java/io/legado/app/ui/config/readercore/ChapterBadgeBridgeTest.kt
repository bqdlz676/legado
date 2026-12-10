package io.legado.app.ui.config.readercore

import io.legado.app.core.host.chapterbadge.BadgeStateBadge
import io.legado.app.core.host.chapterbadge.ChapterbadgeMark
import io.legado.app.core.host.chapterbadge.ChapterbadgeStage
import io.legado.app.ui.config.readercore.bridge.ChapterBadgeBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 章节徽标桥接缝单测：经 [ChapterBadgeBridge] 对 core 徽标状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：非法档位回落「未读」，条目保留并落 Degraded；
 *  - 空态：空序列被拒，落 Empty；
 *  - 非法输入：负下标徽记丢弃，不计入可见序列。
 */
class ChapterBadgeBridgeTest {

    @Test
    fun `invalid status normalizes to unread and degrades`() {
        val bridge = ChapterBadgeBridge()
        bridge.dataReady(
            listOf(
                BadgeStateBadge(index = 0, status = "已读", annotated = false),
                BadgeStateBadge(index = 1, status = "闲逛", annotated = false),
            ),
        )
        assertEquals(2, bridge.state().badges.size)
        assertEquals("未读", bridge.state().badges[1].status)
        assertEquals(ChapterbadgeMark.INVALID, bridge.lastMark())
        assertEquals(ChapterbadgeStage.Degraded, bridge.stage())
    }

    @Test
    fun `empty list is rejected and stays empty`() {
        val bridge = ChapterBadgeBridge()
        bridge.dataReady(emptyList())
        assertEquals(ChapterbadgeStage.Empty, bridge.stage())
        assertEquals(ChapterbadgeMark.REJECTED, bridge.lastMark())
        assertEquals(0, bridge.state().badges.size)
    }

    @Test
    fun `negative index badge is dropped`() {
        val bridge = ChapterBadgeBridge()
        bridge.dataReady(
            listOf(
                BadgeStateBadge(index = -1, status = "已读", annotated = false),
                BadgeStateBadge(index = 0, status = "未读", annotated = false),
            ),
        )
        assertEquals(1, bridge.state().badges.size)
        assertEquals(0, bridge.state().badges[0].index)
        assertEquals(ChapterbadgeMark.DROPPED, bridge.lastMark())
    }
}
