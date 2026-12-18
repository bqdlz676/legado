package io.legado.app.ui.map.sandbox.atlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多类别 LRU 字节预算缓存单测（纯 JVM）。
 *
 * 缓存最容易在计费与淘汰顺序上出暗病：这里逐条断言超预算淘汰最久未用、
 * 覆盖计费不重复、预算 0 安全、命中刷新新鲜度、钉住条目不被淘汰、按类别口径生效。
 */
class TextureCacheTest {

    @Test
    fun `超预算淘汰最久未用条目`() {
        val cache = TextureCache<String>(maxBytes = 100)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "b", "B", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "c", "C", sizeBytes = 50)

        assertNull(cache.get(TextureKind.ATLAS, "a"))
        assertEquals("B", cache.get(TextureKind.ATLAS, "b"))
        assertEquals("C", cache.get(TextureKind.ATLAS, "c"))
        assertEquals(100, cache.sizeBytes)
    }

    @Test
    fun `同 key 覆盖先扣旧账再加新账`() {
        val cache = TextureCache<String>(maxBytes = 100)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "a", "A2", sizeBytes = 20)

        assertEquals(1, cache.entryCount)
        assertEquals(20, cache.sizeBytes)
        assertEquals("A2", cache.get(TextureKind.ATLAS, "a"))
    }

    @Test
    fun `预算 0 不保留任何条目`() {
        val cache = TextureCache<String>(maxBytes = 0)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 50)

        assertEquals(0, cache.entryCount)
        assertEquals(0, cache.sizeBytes)
        assertNull(cache.get(TextureKind.ATLAS, "a"))
    }

    @Test
    fun `命中提升新鲜度被再次访问的条目后淘汰`() {
        val cache = TextureCache<String>(maxBytes = 100)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "b", "B", sizeBytes = 50)

        // 回访 a，刷新其新鲜度；再写入 c，最旧的 b 应被淘汰。
        assertEquals("A", cache.get(TextureKind.ATLAS, "a"))
        cache.put(TextureKind.ATLAS, "c", "C", sizeBytes = 50)

        assertEquals("A", cache.get(TextureKind.ATLAS, "a"))
        assertNull(cache.get(TextureKind.ATLAS, "b"))
        assertEquals("C", cache.get(TextureKind.ATLAS, "c"))
    }

    @Test
    fun `钉住条目不被淘汰`() {
        val cache = TextureCache<String>(maxBytes = 100)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "b", "B", sizeBytes = 50)
        cache.pin(TextureKind.ATLAS, "a")
        cache.put(TextureKind.ATLAS, "c", "C", sizeBytes = 50)

        assertEquals("A", cache.get(TextureKind.ATLAS, "a"))
        assertNull(cache.get(TextureKind.ATLAS, "b"))
        assertEquals("C", cache.get(TextureKind.ATLAS, "c"))
    }

    @Test
    fun `按类别 LRU 在最重类别内淘汰`() {
        val cache = TextureCache<String>(
            maxBytes = 60,
            evictionScope = EvictionScope.PER_KIND_LRU,
        )
        cache.put(TextureKind.HEIGHT, "a", "A", sizeBytes = 10)
        cache.put(TextureKind.ATLAS, "b", "B", sizeBytes = 50)
        cache.put(TextureKind.ATLAS, "c", "C", sizeBytes = 50)

        // 全局最旧是 HEIGHT 的 a，但按类别口径只在最重的 ATLAS 内淘汰最旧的 b。
        assertEquals("A", cache.get(TextureKind.HEIGHT, "a"))
        assertNull(cache.get(TextureKind.ATLAS, "b"))
        assertEquals("C", cache.get(TextureKind.ATLAS, "c"))
    }

    @Test
    fun `单类别计费与清空正确`() {
        val cache = TextureCache<String>(maxBytes = 100)
        cache.put(TextureKind.ATLAS, "a", "A", sizeBytes = 30)
        cache.put(TextureKind.HEIGHT, "h", "H", sizeBytes = 40)

        assertEquals(30, cache.sizeForKind(TextureKind.ATLAS))
        assertEquals(40, cache.sizeForKind(TextureKind.HEIGHT))

        cache.clear()
        assertEquals(0, cache.entryCount)
        assertTrue(cache.sizeBytes == 0L)
    }
}
