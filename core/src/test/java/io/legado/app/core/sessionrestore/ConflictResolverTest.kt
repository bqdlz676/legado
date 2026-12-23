package io.legado.app.core.sessionrestore

import io.legado.app.core.sessionrestore.conflict.ConflictQuota
import io.legado.app.core.sessionrestore.conflict.ConflictReport
import io.legado.app.core.sessionrestore.conflict.ConflictResolver
import io.legado.app.core.sessionrestore.state.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

// 冲突裁决测试：时间新者胜、平手按设备字典序、描述格式与配额裁剪/不裁全覆盖
class ConflictResolverTest {

    private fun s(at: Long, dev: String, chapter: Int = 1, offset: Int = 10) =
        ReadingSession("book-x", chapter, offset, 0, at, dev)

    @Test
    fun localNewerWins() {
        val c = ConflictResolver.resolve(s(2000L, "a"), s(1000L, "b"))
        assertEquals("LOCAL_NEWER", c.reason)
        assertSame(c.local, c.winner)
    }

    @Test
    fun remoteNewerWins() {
        val c = ConflictResolver.resolve(s(1000L, "a"), s(3000L, "b"))
        assertEquals("REMOTE_NEWER", c.reason)
        assertSame(c.remote, c.winner)
    }

    @Test
    fun tieBrokenByDeviceTagRemoteWins() {
        val c = ConflictResolver.resolve(s(1000L, "ipad"), s(1000L, "phone"))
        assertEquals("TIE_DEVICE", c.reason)
        assertSame(c.remote, c.winner)
    }

    @Test
    fun tieBrokenByDeviceTagLocalWins() {
        val c = ConflictResolver.resolve(s(1000L, "z-phone"), s(1000L, "a-phone"))
        assertEquals("TIE_DEVICE", c.reason)
        assertSame(c.local, c.winner)
    }

    @Test
    fun describeFormat() {
        val c = ConflictResolver.resolve(s(1000L, "a", 3, 120), s(2000L, "b", 5, 30))
        assertEquals("胜 book-x 第5章 偏移30 (REMOTE_NEWER)", ConflictReport.describe(c))
    }

    @Test
    fun quotaSortsByWinnerTimeDesc() {
        val a = ConflictResolver.resolve(s(1000L, "a"), s(5000L, "b"))
        val b = ConflictResolver.resolve(s(3000L, "c"), s(2000L, "d"))
        val list = ConflictQuota.limit(listOf(a, b), 1)
        assertEquals(1, list.size)
        assertSame(a.winner, list.first().winner)
    }

    @Test
    fun quotaZeroKeepsAll() {
        val a = ConflictResolver.resolve(s(1000L, "a"), s(5000L, "b"))
        val b = ConflictResolver.resolve(s(3000L, "c"), s(2000L, "d"))
        val list = ConflictQuota.limit(listOf(a, b), 0)
        assertEquals(2, list.size)
    }

    @Test
    fun quotaNegativeKeepsAll() {
        val a = ConflictResolver.resolve(s(1000L, "a"), s(5000L, "b"))
        val list = ConflictQuota.limit(listOf(a), -3)
        assertEquals(1, list.size)
    }
}
