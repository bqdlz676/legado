package io.legado.app.core.text.layout.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 缩略缓存键单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩同参数必等、参数不同必异；负参与空身份判 invalid 返回 null。
 */
class CacheKeyTest {

    @Test
    fun `同参数多次调用必得同一键`() {
        val first = CacheKey.key("page-12", ThumbTier.BLOCK, 96, 128, "style-a")
        val second = CacheKey.key("page-12", ThumbTier.BLOCK, 96, 128, "style-a")
        assertNotNull(first)
        assertEquals(first, second)
    }

    @Test
    fun `任一参数不同必得不同键`() {
        val base = CacheKey.key("page-12", ThumbTier.BLOCK, 96, 128, "style-a")
        assertNotEquals(base, CacheKey.key("page-13", ThumbTier.BLOCK, 96, 128, "style-a"))
        assertNotEquals(base, CacheKey.key("page-12", ThumbTier.DETAIL, 96, 128, "style-a"))
        assertNotEquals(base, CacheKey.key("page-12", ThumbTier.BLOCK, 80, 128, "style-a"))
        assertNotEquals(base, CacheKey.key("page-12", ThumbTier.BLOCK, 96, 100, "style-a"))
        // 风格哈希不同即换肤：键必须分开，不得复用旧图。
        assertNotEquals(base, CacheKey.key("page-12", ThumbTier.BLOCK, 96, 128, "style-b"))
    }

    @Test
    fun `负尺寸与空身份判 invalid 返回 null`() {
        assertNull(CacheKey.key("page-12", ThumbTier.BLOCK, -1, 128, "style-a"))
        assertNull(CacheKey.key("page-12", ThumbTier.BLOCK, 96, -1, "style-a"))
        assertNull(CacheKey.key("", ThumbTier.BLOCK, 96, 128, "style-a"))
        assertNull(CacheKey.key("page-12", ThumbTier.BLOCK, 96, 128, "  "))
    }
}
