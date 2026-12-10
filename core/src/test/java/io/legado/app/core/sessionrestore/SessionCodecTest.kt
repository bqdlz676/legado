package io.legado.app.core.sessionrestore

import io.legado.app.core.sessionrestore.state.ReadingSession
import io.legado.app.core.sessionrestore.state.SessionClock
import io.legado.app.core.sessionrestore.state.SessionCodec
import io.legado.app.core.sessionrestore.state.SessionSanitize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

// 编解码 + 时钟 + 清洗测试：覆盖成功路径、脏数据回 null、越界归零与空设备兜底
class SessionCodecTest {

    private fun sample(at: Long = 1000L, dev: String = "dev-a") =
        ReadingSession("book-1", 3, 120, 1, at, dev)

    @Test
    fun encodeFormat() {
        val raw = SessionCodec.encode(sample())
        assertEquals("bookId=book-1;chapter=3;offset=120;page=1;at=1000;dev=dev-a", raw)
    }

    @Test
    fun decodeSuccess() {
        val raw = SessionCodec.encode(sample())
        val s = SessionCodec.decode(raw)
        assertNotNull(s)
        val decoded = s ?: return
        assertEquals("book-1", decoded.bookId)
        assertEquals(3, decoded.chapterIndex)
        assertEquals(120, decoded.offsetInChapter)
        assertEquals(1, decoded.pageIndex)
        assertEquals(1000L, decoded.updatedAtMs)
        assertEquals("dev-a", decoded.deviceTag)
    }

    @Test
    fun decodeMissingFieldReturnsNull() {
        val raw = "bookId=book-1;chapter=3;offset=120;page=1;at=1000"
        assertNull(SessionCodec.decode(raw))
    }

    @Test
    fun decodeIllegalNumberReturnsNull() {
        val raw = "bookId=book-1;chapter=abc;offset=120;page=1;at=1000;dev=dev-a"
        assertNull(SessionCodec.decode(raw))
    }

    @Test
    fun decodeIllegalLongReturnsNull() {
        val raw = "bookId=book-1;chapter=3;offset=120;page=1;at=notlong;dev=dev-a"
        assertNull(SessionCodec.decode(raw))
    }

    @Test
    fun staleBeforeReturnsZero() {
        val s = sample(at = 5000L)
        assertEquals(0L, SessionClock.staleMs(s, 1000L))
    }

    @Test
    fun staleNormalElapsed() {
        val s = sample(at = 1000L)
        assertEquals(2500L, SessionClock.staleMs(s, 3500L))
    }

    @Test
    fun sanitizeNegativesToZero() {
        val dirty = ReadingSession("book-2", -2, -30, -1, 2000L, "dev-b")
        val clean = SessionSanitize.sanitize(dirty)
        assertEquals(0, clean.chapterIndex)
        assertEquals(0, clean.offsetInChapter)
        assertEquals(0, clean.pageIndex)
    }

    @Test
    fun sanitizeEmptyDeviceFallback() {
        val dirty = ReadingSession("book-2", 1, 5, 0, 2000L, "")
        val clean = SessionSanitize.sanitize(dirty)
        assertEquals("unknown", clean.deviceTag)
    }
}
