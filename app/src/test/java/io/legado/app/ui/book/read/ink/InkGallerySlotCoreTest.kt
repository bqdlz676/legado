package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkGallerySlotCore] 纯 JVM 单测：空图集 / 越界 / 空白 src 兜底归类 + Ready 目标裁决。
 * 无 android.* / androidx.* import，不 new Android 对象，不用 Robolectric。
 */
class InkGallerySlotCoreTest {

    @Test
    fun `空图集裁决为 Empty 不给 src`() {
        val target = InkGallerySlotCore.resolve(emptyList(), 0)
        assertEquals(InkSlotState.Empty, target.state)
        assertNull(target.ref)
        assertEquals("", target.src)
    }

    @Test
    fun `负序号越界裁决为 Out`() {
        val refs = listOf(InkImageRef("img-0.png"))
        val target = InkGallerySlotCore.resolve(refs, -1)
        assertEquals(InkSlotState.Out, target.state)
        assertNull(target.ref)
        assertEquals("", target.src)
    }

    @Test
    fun `序号超出末条裁决为 Out`() {
        val refs = listOf(InkImageRef("img-0.png"), InkImageRef("img-1.png"))
        val target = InkGallerySlotCore.resolve(refs, 2)
        assertEquals(InkSlotState.Out, target.state)
        assertNull(target.ref)
        assertEquals("", target.src)
    }

    @Test
    fun `src 空白裁决为 Blank 保留原 ref`() {
        val refs = listOf(InkImageRef("   "))
        val target = InkGallerySlotCore.resolve(refs, 0)
        assertEquals(InkSlotState.Blank, target.state)
        assertEquals("   ", target.ref?.src)
        assertEquals("", target.src)
    }

    @Test
    fun `合法首条裁决为 Ready 透传 src`() {
        val refs = listOf(InkImageRef("img-0.png"), InkImageRef("img-1.png"))
        val target = InkGallerySlotCore.resolve(refs, 0)
        assertEquals(InkSlotState.Ready, target.state)
        assertEquals("img-0.png", target.src)
        assertEquals("img-0.png", target.ref?.src)
    }

    @Test
    fun `合法次条裁决为 Ready 对齐被点图片`() {
        val refs = listOf(InkImageRef("img-0.png"), InkImageRef("img-1.png"))
        val target = InkGallerySlotCore.resolve(refs, 1)
        assertEquals(InkSlotState.Ready, target.state)
        assertEquals("img-1.png", target.src)
    }

    @Test
    fun `src 带空白被 trim 后 Ready`() {
        val refs = listOf(InkImageRef("  img-0.png  "))
        val target = InkGallerySlotCore.resolve(refs, 0)
        assertEquals(InkSlotState.Ready, target.state)
        assertEquals("img-0.png", target.src)
    }

    @Test
    fun `displayable 判定 null 与空白不可展示 非空可展示`() {
        assertFalse(InkGallerySlotCore.displayable(null))
        assertFalse(InkGallerySlotCore.displayable(""))
        assertFalse(InkGallerySlotCore.displayable("   "))
        assertTrue(InkGallerySlotCore.displayable("img-0.png"))
    }
}
