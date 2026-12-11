package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkGalleryPendingReturn] 纯 JVM 单测（跨章两段式回跳待命目标生命周期）：
 * 登记 / 命中即清 / 章不符不动 / 重复登记覆盖 / 主动作废 / 无待命空操作。
 */
class InkGalleryPendingReturnTest {

    @Test
    fun `登记待命目标 重复登记覆盖最后一次`() {
        val state = InkGalleryPendingReturn()
        state.register(chapterIndex = 1, chapterPos = 30)
        assertEquals(GalleryReturnPending(1, 30), state.pending)

        // 连续两次登记：后一条覆盖前一条，只保留最后一次。
        state.register(chapterIndex = 2, chapterPos = 42)
        assertEquals(GalleryReturnPending(2, 42), state.pending)
        assertTrue(state.hasPending)
    }

    @Test
    fun `章号命中取出目标并清空 第二段只跳一次`() {
        val state = InkGalleryPendingReturn()
        state.register(chapterIndex = 2, chapterPos = 30)

        val first = state.match(currentChapterIndex = 2)
        assertEquals(GalleryReturnPending(2, 30), first)
        assertFalse("命中即清，待命目标不得残留", state.hasPending)

        // 第二次比对：已无待命，不再出跳。
        assertNull(state.match(currentChapterIndex = 2))
    }

    @Test
    fun `章号不符不跳 待命保留到目标章到达`() {
        val state = InkGalleryPendingReturn()
        state.register(chapterIndex = 2, chapterPos = 30)

        // 当前章还是 0：章不符 → 不出跳，待命目标不动。
        assertNull(state.match(currentChapterIndex = 0))
        assertEquals(GalleryReturnPending(2, 30), state.pending)

        // 目标章真正到达后再比：命中出跳。
        val target = state.match(currentChapterIndex = 2)
        assertEquals(GalleryReturnPending(2, 30), target)
    }

    @Test
    fun `主动作废清空待命 不出跳`() {
        val state = InkGalleryPendingReturn()
        state.register(chapterIndex = 2, chapterPos = 30)
        assertTrue(state.hasPending)

        state.invalidate()
        assertNull(state.pending)
        assertFalse(state.hasPending)
        assertNull(state.match(currentChapterIndex = 2))
    }

    @Test
    fun `无待命 match 返回 null 空操作`() {
        val state = InkGalleryPendingReturn()
        assertNull(state.match(currentChapterIndex = 0))
        assertFalse(state.hasPending)
    }
}
