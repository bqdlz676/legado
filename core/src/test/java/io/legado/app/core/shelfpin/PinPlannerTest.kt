package io.legado.app.core.shelfpin

import io.legado.app.core.shelfpin.pin.PinEntry
import io.legado.app.core.shelfpin.pin.PinPlanner
import io.legado.app.core.shelfpin.pin.PinQuota
import io.legado.app.core.shelfpin.pin.PinRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPlannerTest {

    private fun entry(bookId: String, pinnedAtMs: Long, slot: Int = 0) =
        PinEntry(bookId, pinnedAtMs, slot)

    @Test
    fun `新固定的书置顶且 slot 从 0 起编号`() {
        val result = PinPlanner.place(emptyList(), "b1", 1000L, 5)
        assertEquals(1, result.size)
        assertEquals("b1", result[0].bookId)
        assertEquals(1000L, result[0].pinnedAtMs)
        assertEquals(0, result[0].slot)
    }

    @Test
    fun `已在位书籍先移除再置顶，不重复占位`() {
        val existing = listOf(entry("b1", 1000), entry("b2", 2000), entry("b3", 3000))
        val result = PinPlanner.place(existing, "b2", 4000L, 5)
        assertEquals(3, result.size)
        assertEquals("b2", result[0].bookId)
        assertEquals("b1", result[1].bookId)
        assertEquals("b3", result[2].bookId)
        assertEquals(1, result.count { it.bookId == "b2" })
    }

    @Test
    fun `超 maxSlots 淘汰 pinnedAtMs 最旧者`() {
        val existing = listOf(entry("old", 100L), entry("mid", 500L), entry("new", 900L))
        val result = PinPlanner.place(existing, "fresh", 2000L, 3)
        assertEquals(3, result.size)
        assertFalse(result.any { it.bookId == "old" })
        assertTrue(result.any { it.bookId == "fresh" })
        assertTrue(result.any { it.bookId == "mid" })
        assertTrue(result.any { it.bookId == "new" })
    }

    @Test
    fun `maxSlots 小于等于 0 视为不限，不淘汰`() {
        val existing = listOf(entry("a", 100L), entry("b", 200L), entry("c", 300L))
        val zero = PinPlanner.place(existing, "d", 4000L, 0)
        assertEquals(4, zero.size)
        val negative = PinPlanner.place(existing, "e", 5000L, -3)
        assertEquals(4, negative.size)
    }

    @Test
    fun `quota 判定：未达上限允许，达到上限拒绝，不限恒真`() {
        assertTrue(PinQuota.allows(0, 5))
        assertTrue(PinQuota.allows(4, 5))
        assertFalse(PinQuota.allows(5, 5))
        assertFalse(PinQuota.allows(6, 5))
        assertTrue(PinQuota.allows(100, 0))
        assertTrue(PinQuota.allows(100, -1))
    }

    @Test
    fun `移除不存在的 bookId 原样返回且顺序不变`() {
        val existing = listOf(entry("a", 100L), entry("b", 200L))
        val removed = PinRelease.remove(existing, "missing")
        assertEquals(existing.size, removed.size)
        assertEquals("a", removed[0].bookId)
        assertEquals("b", removed[1].bookId)
        assertEquals(100L, removed[0].pinnedAtMs)
    }

    @Test
    fun `移除存在的 bookId 后其余保持相对顺序`() {
        val existing = listOf(entry("a", 100L), entry("b", 200L), entry("c", 300L))
        val removed = PinRelease.remove(existing, "b")
        assertEquals(2, removed.size)
        assertEquals("a", removed[0].bookId)
        assertEquals("c", removed[1].bookId)
    }

    @Test
    fun `淘汰后 slot 连续重排不留空洞`() {
        val existing = listOf(entry("x", 100L), entry("y", 200L), entry("z", 300L))
        val result = PinPlanner.place(existing, "w", 4000L, 2)
        assertEquals(2, result.size)
        assertEquals(0, result[0].slot)
        assertEquals(1, result[1].slot)
    }
}
