package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整章图集浮层状态机单测（对账 I-3、E-8）。
 *
 * 覆盖：空图集态、序号夹取、前后翻页边界、关闭清空、倍率夹取。
 */
class InkImageGalleryTest {

    private fun refs(count: Int) = (0 until count).map { InkImageRef(src = "img-$it.png", caption = "图 $it") }

    @Test
    fun `空图集 打开即关闭态 无当前条目`() {
        val state = InkImageGalleryState(emptyList())
        assertFalse(state.visible)
        assertNull(state.current)
        assertFalse(state.hasNext)
        assertFalse(state.hasPrev)
    }

    @Test
    fun `打开图集 越界序号夹取到末张`() {
        val state = InkImageGalleryState(refs(3), initialIndex = 99)
        assertTrue(state.visible)
        assertEquals(2, state.position)
        assertEquals("img-2.png", state.current?.src)
    }

    @Test
    fun `末张翻下一张返回 false 序号不变 首张翻上一张返回 false`() {
        val state = InkImageGalleryState(refs(3), initialIndex = 2)
        assertFalse(state.next())
        assertEquals(2, state.position)

        state.open(refs(3), 0)
        assertFalse(state.prev())
        assertEquals(0, state.position)
    }

    @Test
    fun `前后翻页 在边界内推进并复位倍率`() {
        val state = InkImageGalleryState(refs(3), initialIndex = 0)
        state.zoomTo(2.5f)
        assertTrue(state.next())
        assertEquals(1, state.position)
        assertEquals(1f, state.scale, 0f)

        assertTrue(state.prev())
        assertEquals(0, state.position)
    }

    @Test
    fun `关闭清空图集引用与序号`() {
        val state = InkImageGalleryState(refs(3), initialIndex = 1)
        state.close()
        assertFalse(state.visible)
        assertEquals(0, state.refs.size)
        assertEquals(0, state.position)
        assertNull(state.current)
    }

    @Test
    fun `缩放倍率越界夹取到上下限`() {
        val state = InkImageGalleryState(refs(2))
        state.zoomTo(0.2f)
        assertEquals(InkImageGalleryState.MIN_SCALE, state.scale, 0f)
        state.zoomTo(9f)
        assertEquals(InkImageGalleryState.MAX_SCALE, state.scale, 0f)
    }
}
