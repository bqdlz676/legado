package io.legado.app.core.icon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-ICON-01 图标注册表测试。
 * 断言：矢量名可登记；位图被拦截；同名不重复登记；未登记回退矢量；注册表无散落 png。纯 JVM。
 */
class IconRegistryTest {

    @Test
    fun `vector icon registers once`() {
        val registry = IconRegistry()
        assertTrue(registry.register("ic_favorite", "收藏"))
        assertFalse(registry.register("ic_favorite", "重复"))
        assertEquals(1, registry.size())
        assertEquals("收藏", registry.entryFor("ic_favorite").description)
    }

    @Test
    fun `raster icon rejected`() {
        val registry = IconRegistry()
        assertFalse(registry.register("icon_read_book.png", "位图"))
        assertFalse(registry.register("cover.jpg", "封面"))
        assertEquals(0, registry.size())
    }

    @Test
    fun `unknown entry falls back to vector`() {
        val registry = IconRegistry()
        assertEquals(IconRegistry.FALLBACK_VECTOR, registry.entryFor("missing").name)
    }

    @Test
    fun `raster extension detection`() {
        assertTrue(IconRegistry.isRaster("a.png"))
        assertTrue(IconRegistry.isRaster("b.JPG"))
        assertFalse(IconRegistry.isRaster("ic_book_has"))
    }
}
