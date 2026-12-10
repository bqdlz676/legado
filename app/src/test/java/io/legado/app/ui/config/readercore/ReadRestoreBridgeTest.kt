package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readrestore.RestoreMark
import io.legado.app.core.host.readrestore.RestoreStage
import io.legado.app.ui.config.readercore.bridge.ReadRestoreBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 位置恢复 / 撤销桥接缝单测：经 [ReadRestoreBridge] 对 core 撤销栈状态机做行为断言。
 *
 * 三类等价断言：
 *  - 状态映射：连续保存入栈，撤销弹出栈顶成为 current；
 *  - 空态：空白书号被拒，current 置 null 落 Empty；
 *  - 切书清栈：跨书切换清空撤销栈，不保留旧书记录。
 */
class ReadRestoreBridgeTest {

    @Test
    fun `save then undo restores previous spot`() {
        val bridge = ReadRestoreBridge()
        bridge.save(bookId = "book-a", chapterIndex = 0, pageInChapter = 0, atMs = 100L)
        bridge.save(bookId = "book-a", chapterIndex = 1, pageInChapter = 2, atMs = 200L)
        assertEquals(1, bridge.state().undoDepth)
        bridge.undo()
        assertEquals(0, bridge.state().current?.chapterIndex)
        assertEquals(RestoreMark.PLAIN, bridge.lastMark())
    }

    @Test
    fun `blank book id is rejected and stays empty`() {
        val bridge = ReadRestoreBridge()
        bridge.save(bookId = "", chapterIndex = 0, pageInChapter = 0, atMs = 100L)
        assertEquals(RestoreStage.Empty, bridge.stage())
        assertEquals(RestoreMark.REJECTED, bridge.lastMark())
        assertNull(bridge.state().current)
    }

    @Test
    fun `switch book clears undo stack`() {
        val bridge = ReadRestoreBridge()
        bridge.save(bookId = "book-a", chapterIndex = 0, pageInChapter = 0, atMs = 100L)
        bridge.save(bookId = "book-b", chapterIndex = 1, pageInChapter = 1, atMs = 200L)
        bridge.switchBook("book-c")
        assertEquals(0, bridge.state().undoDepth)
        assertNull(bridge.state().current)
        assertEquals(RestoreMark.CLEARED, bridge.lastMark())
    }
}
