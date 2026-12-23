package io.legado.app.core.reading.pagecache.key

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * key 子包单测（纯 JVM，只用 org.junit）：非法页键无效化、串化往返、全序比较与去重、
 * 跨章区间包含与长度、窗口章内夹取不回绕。
 */
class PageKeyTest {

    @Test
    fun `负章序无效化`() {
        val key = PageKey.of(-1, 3)
        assertFalse(key.isValid)
        assertEquals(-1, key.chapter)
    }

    @Test
    fun `负页序无效化`() {
        val key = PageKey.of(2, -7)
        assertFalse(key.isValid)
    }

    @Test
    fun `合法键有效`() {
        assertTrue(PageKey.of(0, 0).isValid)
        assertTrue(PageKey.of(4, 9).isValid)
    }

    @Test
    fun `串化往返相等`() {
        val key = PageKey.of(2, 5)
        assertEquals(key, PageKey.parse(key.encode()))
    }

    @Test
    fun `非法键串化返空串`() {
        assertEquals("", PageKey.Invalid.encode())
    }

    @Test
    fun `非数字串反解返 null`() {
        assertNull(PageKey.parse("2:x"))
    }

    @Test
    fun `缺段串反解返 null`() {
        assertNull(PageKey.parse("2"))
        assertNull(PageKey.parse(""))
        assertNull(PageKey.parse(null))
    }

    @Test
    fun `负值段反解返 null`() {
        assertNull(PageKey.parse("-1:3"))
        assertNull(PageKey.parse("2:-3"))
    }

    @Test
    fun `全序先章后页`() {
        assertTrue(KeyOrder.isBefore(PageKey.of(1, 9), PageKey.of(2, 0)))
        assertTrue(KeyOrder.isAfter(PageKey.of(2, 0), PageKey.of(1, 9)))
    }

    @Test
    fun `同章全序比页`() {
        assertTrue(KeyOrder.isBefore(PageKey.of(0, 2), PageKey.of(0, 5)))
        assertFalse(KeyOrder.same(PageKey.of(0, 2), PageKey.of(0, 5)))
        assertTrue(KeyOrder.same(PageKey.of(0, 2), PageKey.of(0, 2)))
    }

    @Test
    fun `乱序键排序回正序`() {
        val sorted = KeyOrder.sorted(
            listOf(
                PageKey.of(2, 1),
                PageKey.of(0, 4),
                PageKey.of(1, 0),
                PageKey.of(0, 1),
            ),
        )
        assertEquals(PageKey.of(0, 1), sorted[0])
        assertEquals(PageKey.of(0, 4), sorted[1])
        assertEquals(PageKey.of(1, 0), sorted[2])
        assertEquals(PageKey.of(2, 1), sorted[3])
    }

    @Test
    fun `排序后相邻去重`() {
        val distinct = KeyOrder.distinct(
            listOf(PageKey.of(1, 2), PageKey.of(1, 2), PageKey.of(0, 0)),
        )
        assertEquals(2, distinct.size)
        assertEquals(PageKey.of(0, 0), distinct[0])
        assertEquals(PageKey.of(1, 2), distinct[1])
    }

    @Test
    fun `跨章区间含两端点`() {
        val span = PageSpan.of(PageKey.of(1, 2), PageKey.of(3, 0))
        assertTrue(span.contains(PageKey.of(1, 2)))
        assertTrue(span.contains(PageKey.of(3, 0)))
        assertTrue(span.contains(PageKey.of(2, 8)))
    }

    @Test
    fun `区间不含端点外页`() {
        val span = PageSpan.of(PageKey.of(1, 2), PageKey.of(3, 0))
        assertFalse(span.contains(PageKey.of(1, 1)))
        assertFalse(span.contains(PageKey.of(3, 1)))
        assertFalse(span.contains(PageKey.of(0, 9)))
    }

    @Test
    fun `起晚于止自动交换`() {
        val span = PageSpan.of(PageKey.of(3, 0), PageKey.of(1, 2))
        assertEquals(PageKey.of(1, 2), span.start)
        assertEquals(PageKey.of(3, 0), span.end)
        assertTrue(span.contains(PageKey.of(2, 0)))
    }

    @Test
    fun `同章区间长度计页`() {
        val span = PageSpan.of(PageKey.of(0, 2), PageKey.of(0, 5))
        assertEquals(4, span.length)
    }

    @Test
    fun `跨章区间长度计章`() {
        val span = PageSpan.of(PageKey.of(1, 0), PageKey.of(3, 4))
        assertEquals(3, span.length)
    }

    @Test
    fun `非法键组装区间返无效`() {
        val span = PageSpan.of(PageKey.Invalid, PageKey.of(1, 1))
        assertFalse(span.valid)
        assertEquals(0, span.length)
        assertFalse(span.contains(PageKey.of(1, 1)))
    }

    @Test
    fun `窗口居中展开前后各 N`() {
        val window = PageWindow.of(PageKey.of(0, 3), 2, 2, 10)
        assertEquals(5, window.size)
        assertEquals(PageKey.of(0, 1), window.first())
        assertEquals(PageKey.of(0, 5), window.last())
    }

    @Test
    fun `章首窗口夹取不回绕`() {
        val window = PageWindow.of(PageKey.of(0, 1), 3, 2, 10)
        assertEquals(0, window.first().page)
        assertEquals(3, window.last().page)
        assertEquals(4, window.size)
    }

    @Test
    fun `章尾窗口夹取不回绕`() {
        val window = PageWindow.of(PageKey.of(0, 8), 2, 3, 10)
        assertEquals(6, window.first().page)
        assertEquals(9, window.last().page)
        assertEquals(4, window.size)
    }

    @Test
    fun `空拓扑与非法中心返空表`() {
        assertTrue(PageWindow.of(PageKey.of(0, 0), 2, 2, 0).isEmpty())
        assertTrue(PageWindow.of(PageKey.Invalid, 2, 2, 10).isEmpty())
    }
}
