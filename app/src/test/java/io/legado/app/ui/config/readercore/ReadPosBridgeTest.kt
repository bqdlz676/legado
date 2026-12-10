package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readpos.PosMark
import io.legado.app.core.host.readpos.PosStage
import io.legado.app.ui.config.readercore.bridge.ReadPosBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读位置桥接缝单测：经 [ReadPosBridge] 对 core 位置状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：合法切章落 Ready，章内页随步进 / 跳页迁移；
 *  - 边界降级：章末 NextPage 钳回并置 atChapterEnd；
 *  - 非法输入：非法空章进 Failed，空态翻页拒绝不崩。
 */
class ReadPosBridgeTest {

    @Test
    fun `set chapter then next page advances within bounds`() {
        val bridge = ReadPosBridge()
        bridge.setChapter(index = 0, pageCount = 10)
        assertEquals(PosStage.Ready, bridge.stage())
        assertEquals(0, bridge.state().pageInChapter)
        bridge.nextPage()
        assertEquals(1, bridge.state().pageInChapter)
        assertEquals(PosMark.PLAIN, bridge.lastMark())
        assertFalse(bridge.atChapterEnd())
    }

    @Test
    fun `next at chapter end clamps and flags end`() {
        val bridge = ReadPosBridge()
        bridge.setChapter(index = 0, pageCount = 1)
        bridge.nextPage()
        assertTrue(bridge.atChapterEnd())
        assertEquals(PosMark.CLAMPED, bridge.lastMark())
        assertEquals(0, bridge.state().pageInChapter)
        assertEquals(1, bridge.stats().snapshot()["clampedCount"])
    }

    @Test
    fun `invalid empty chapter lands failed and rejects further turns`() {
        val bridge = ReadPosBridge()
        bridge.setChapter(index = 0, pageCount = 0)
        assertEquals(PosStage.Failed, bridge.stage())
        assertTrue(bridge.reason()?.isNotBlank() == true)
        bridge.nextPage()
        assertEquals(PosMark.INVALID, bridge.lastMark())
        assertEquals(0, bridge.state().pageInChapter)
    }
}
