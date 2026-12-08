package io.legado.app.core.host.exportname

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件名生成单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 框架仅用 org.junit 4，未引入内置测试断言库。
 */
class ExportnameHostTest {

    private fun host() = ExportnameHost()

    private fun compose(
        h: ExportnameHost,
        title: String = "庄子",
        nowMs: Long = 0L,
        sequence: Int = 1,
        suffix: String = "md",
    ) = h.dispatch(NameEvent.Compose(NameRequest(bookTitle = title, nowMs = nowMs, sequence = sequence, suffix = suffix)))

    @Test
    fun `plain name joins title date sequence and suffix`() {
        val h = host()
        val r = compose(h, title = "庄子", nowMs = 0L, sequence = 1, suffix = "md")
        assertEquals("庄子-1970-01-01-001.md", r.fileName)
        assertEquals(NameStage.Ready, h.stage)
        assertEquals(NameVerdict.PLAIN, h.lastMark)
    }

    @Test
    fun `illegal file characters are replaced with underscore`() {
        val h = host()
        val r = compose(h, title = "篇/名:带*问号?", suffix = "txt")
        assertEquals("篇_名_带_问号_-1970-01-01-001.txt", r.fileName)
        assertEquals(NameStage.Degraded, h.stage)
        assertEquals(NameVerdict.SANITIZED, h.lastMark)
    }

    @Test
    fun `blank title falls back to default book title`() {
        val h = host()
        val r = compose(h, title = "   ")
        assertEquals(FALLBACK_TITLE, r.sanitizedTitle)
        assertTrue(r.fallback)
        assertEquals("未命名-1970-01-01-001.md", r.fileName)
        assertEquals(NameVerdict.FALLBACK, h.lastMark)
    }

    @Test
    fun `overlong title is truncated to max title length`() {
        val h = host()
        val longTitle = "金" + "石".repeat(45)
        val r = compose(h, title = longTitle)
        assertEquals(MAX_TITLE_LEN, r.sanitizedTitle.length)
        assertTrue(r.truncated)
        assertEquals(NameVerdict.TRUNCATED, h.lastMark)
    }

    @Test
    fun `negative sequence is clamped to zero`() {
        val h = host()
        val r = compose(h, sequence = -7)
        assertEquals(0, r.sequence)
        // compose helper 默认后缀 md；负序号钳到 0 补三位 000
        assertEquals("庄子-1970-01-01-000.md", r.fileName)
    }

    @Test
    fun `blank suffix falls back to default suffix`() {
        val h = host()
        val r = compose(h, suffix = "  ")
        assertEquals(DEFAULT_SUFFIX, r.fileName.substringAfterLast('.'))
    }

    @Test
    fun `leading dot in suffix is stripped`() {
        val h = host()
        val r = compose(h, suffix = ".epub")
        assertEquals("epub", r.fileName.substringAfterLast('.'))
    }

    @Test
    fun `date stamp derives from nowMs without calendar api`() {
        val h = host()
        val r = compose(h, nowMs = 86_400_000L)
        assertEquals("庄子-1970-01-02-001.md", r.fileName)
    }

    @Test
    fun `sequence is zero padded to three digits`() {
        val h = host()
        val r = compose(h, sequence = 9)
        assertEquals("009", r.fileName.substringAfterLast('-').substringBefore('.'))
    }

    @Test
    fun `sanitized counter increments when illegal chars replaced`() {
        val h = host()
        compose(h, title = "a/b")
        assertEquals(1, h.stats.snapshot().sanitized)
        assertFalse(h.result.fallback)
    }

    @Test
    fun `truncated and fallback counters recorded separately`() {
        var s = ExportnameStats.Empty
        s = s.bumpComposed(2).bumpTruncated(1).bumpFallback(1)
        val snap = s.snapshot()
        assertEquals(2, snap.composed)
        assertEquals(1, snap.truncated)
        assertEquals(1, snap.fallbackUsed)
    }

    @Test
    fun `data missing lands in failed stage with reason`() {
        val h = host()
        h.dispatch(NameEvent.DataMissing("书目库不可读"))
        assertEquals(NameStage.Failed, h.stage)
        assertEquals("书目库不可读", h.reason)
        assertEquals("", h.result.fileName)
    }

    @Test
    fun `reset clears composed result back to empty`() {
        val h = host()
        compose(h)
        h.dispatch(NameEvent.Reset)
        assertEquals(NameStage.Empty, h.stage)
        assertEquals("", h.result.fileName)
        assertEquals(0, h.result.sequence)
    }

    @Test
    fun `stats counters bump independently and snapshot stays immutable`() {
        var s = ExportnameStats.Empty
        s = s.bumpEvent(2).bumpComposed(2).bumpSanitized(1).bumpTruncated(1).bumpFallback(1)
        val snap = s.snapshot()
        assertEquals(2, snap.eventTotal)
        assertEquals(2, snap.composed)
        assertEquals(1, snap.sanitized)
        assertEquals(1, snap.truncated)
        assertEquals(1, snap.fallbackUsed)
        s = s.bumpComposed(3)
        assertEquals(2, snap.composed)
        assertEquals(5, s.snapshot().composed)
    }

    @Test
    fun `reset retains composed sanitized counters`() {
        val h = host()
        compose(h, title = "庄子")
        compose(h, title = "a/b")
        h.dispatch(NameEvent.Reset)
        assertEquals(2, h.stats.snapshot().composed)
        assertEquals(1, h.stats.snapshot().sanitized)
        assertEquals("", h.result.fileName)
        assertEquals(NameStage.Empty, h.stage)
    }

    @Test
    fun `data missing empty reason falls back to source missing`() {
        val h = host()
        h.dispatch(NameEvent.DataMissing(""))
        assertEquals(NameStage.Failed, h.stage)
        assertEquals("source-missing", h.reason)
        assertEquals("", h.result.fileName)
    }

    @Test
    fun `stats merge fieldwise and empty baseline zero`() {
        val a = ExportnameStats.Empty.bumpComposed(2).bumpSanitized(1)
        val b = ExportnameStats.Empty.bumpComposed(3).bumpFallback(1)
        val merged = a.merge(b)
        assertEquals(5, merged.snapshot().composed)
        assertEquals(1, merged.snapshot().sanitized)
        assertEquals(1, merged.snapshot().fallbackUsed)
        assertTrue(ExportnameStats.Empty.snapshot().eventTotal == 0)
    }

    @Test
    fun `mixed batch event total and composed tally`() {
        val h = host()
        compose(h)
        compose(h, title = "a/b")
        h.dispatch(NameEvent.DataMissing("断了"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap.eventTotal)
        assertEquals(2, snap.composed)
    }
}
