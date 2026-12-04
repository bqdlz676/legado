package io.legado.app.core.text.layout.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 条目数 LRU 单测：容量逐出、命中提序、指纹失效、章间隔离、零容量退化。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class PageCacheTest {

    private fun fingerprint(vertical: Boolean = false): String = LayoutFingerprint(
        fontSizePx = 18,
        lineSpacing = 1.2f,
        contentWidth = 360,
        contentHeight = 640,
        columnCount = 1,
        vertical = vertical,
    ).toFingerprint()

    private fun key(ch: Int, ord: Int, fp: String = fingerprint()) =
        PageKey(chapterIndex = ch, pageOrdinal = ord, layoutFingerprint = fp)

    /** ① LRU 上限满后逐出最旧条目；返回值即被逐出条目。 */
    @Test
    fun `lru evicts oldest when capacity full`() {
        val cache = PageCache<String>(capacity = 2)
        cache.put(key(0, 0), "A")
        cache.put(key(0, 1), "B")

        val evicted = cache.put(key(0, 2), "C")

        assertEquals("A", evicted)
        assertNull(cache.get(key(0, 0)))
        assertEquals("B", cache.get(key(0, 1)))
        assertEquals("C", cache.get(key(0, 2)))
        assertEquals(2, cache.size)
    }

    /** ② 命中把条目提到最前，再逐出时不先淘汰它；被淘汰的是未被回访的 B。 */
    @Test
    fun `hit promotes entry so it survives next eviction`() {
        val cache = PageCache<String>(capacity = 2)
        cache.put(key(0, 0), "A")
        cache.put(key(0, 1), "B")
        assertEquals("A", cache.get(key(0, 0)))

        cache.put(key(0, 2), "C")

        assertEquals("A", cache.get(key(0, 0)))
        assertNull(cache.get(key(0, 1)))
        assertEquals("C", cache.get(key(0, 2)))
    }

    /** ③ 改指纹后旧条目全失效；现行指纹条目保留，只摘旧指纹条目。 */
    @Test
    fun `fingerprint change invalidates all old entries`() {
        val oldFp = fingerprint(vertical = false)
        val newFp = fingerprint(vertical = true)
        val cache = PageCache<String>(capacity = 4)
        cache.put(key(0, 0, oldFp), "a")
        cache.put(key(1, 0, oldFp), "b")
        cache.put(key(2, 0, newFp), "c")

        val removed = cache.invalidateFingerprint(newFp)

        assertEquals(2, removed.size)
        assertEquals(1, cache.size)
        assertNull(cache.get(key(0, 0, oldFp)))
        assertNull(cache.get(key(1, 0, oldFp)))
        assertEquals("c", cache.get(key(2, 0, newFp)))
    }

    /** ④ 同指纹不同章互不影响：现行指纹下两章条目都保留，查一章不误伤另一章。 */
    @Test
    fun `same fingerprint different chapters stay independent`() {
        val fp = fingerprint()
        val cache = PageCache<String>(capacity = 4)
        cache.put(key(0, 0, fp), "ch0")
        cache.put(key(1, 3, fp), "ch1")

        val removed = cache.invalidateFingerprint(fp)

        assertTrue(removed.isEmpty())
        assertEquals(2, cache.size)
        assertEquals("ch0", cache.get(key(0, 0, fp)))
        assertEquals("ch1", cache.get(key(1, 3, fp)))
        assertFalse(cache.containsRef(PageRef(2, 0)))
    }

    /** ⑩ 零上限不抛异常：写入不落库，读取全部 miss，缓存引用集为空。 */
    @Test
    fun `zero capacity never throws and every read misses`() {
        val cache = PageCache<String>(capacity = 0)
        cache.put(key(0, 0), "A")
        cache.put(key(0, 1), "B")

        assertEquals(0, cache.size)
        assertNull(cache.get(key(0, 0)))
        assertNull(cache.get(key(0, 1)))
        assertTrue(cache.cachedRefs().isEmpty())
    }
}
