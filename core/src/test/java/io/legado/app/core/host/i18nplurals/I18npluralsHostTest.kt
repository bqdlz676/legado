package io.legado.app.core.host.i18nplurals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** i18nplurals 复数档纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class I18npluralsHostTest {

    @Test
    fun `chinese always lands other despite count one`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "zh", mapOf(PluralCategory.OTHER to "{count} 本书"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.OTHER, h.state.entry.category)
        assertEquals(PluralStage.Ready, h.stage)
        assertEquals("1 本书", h.state.entry.text)
    }

    @Test
    fun `english count one picks one`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "en", mapOf(PluralCategory.ONE to "{count} book", PluralCategory.OTHER to "{count} books"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.ONE, h.state.entry.category)
        assertEquals("1 book", h.state.entry.text)
        assertEquals(PluralStage.Ready, h.stage)
    }

    @Test
    fun `english count two picks other`() {
        val h = I18npluralsHost()
        val req = PluralRequest(2L, "en", mapOf(PluralCategory.ONE to "{count} book", PluralCategory.OTHER to "{count} books"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.OTHER, h.state.entry.category)
        assertEquals("2 books", h.state.entry.text)
    }

    @Test
    fun `russian count one picks one`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "ru", mapOf(PluralCategory.ONE to "{count} книга"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.ONE, h.state.entry.category)
    }

    @Test
    fun `russian twenty one picks one`() {
        val h = I18npluralsHost()
        val req = PluralRequest(21L, "ru", mapOf(PluralCategory.ONE to "{count} книга"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.ONE, h.state.entry.category)
    }

    @Test
    fun `russian eleven picks many not one`() {
        val h = I18npluralsHost()
        val req = PluralRequest(11L, "ru", mapOf(PluralCategory.MANY to "{count} книг"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.MANY, h.state.entry.category)
    }

    @Test
    fun `russian two picks few`() {
        val h = I18npluralsHost()
        val req = PluralRequest(2L, "ru", mapOf(PluralCategory.FEW to "{count} книги"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.FEW, h.state.entry.category)
    }

    @Test
    fun `russian twelve picks many not few`() {
        val h = I18npluralsHost()
        val req = PluralRequest(12L, "ru", mapOf(PluralCategory.MANY to "{count} книг"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.MANY, h.state.entry.category)
    }

    @Test
    fun `russian five picks many`() {
        val h = I18npluralsHost()
        val req = PluralRequest(5L, "ru", mapOf(PluralCategory.MANY to "{count} книг"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralCategory.MANY, h.state.entry.category)
    }

    @Test
    fun `missing chosen bucket falls back to other and degrades`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "en", mapOf(PluralCategory.OTHER to "{count} items"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertTrue(h.state.entry.fallback)
        assertEquals(PluralStage.Degraded, h.stage)
        assertEquals("1 items", h.state.entry.text)
        assertEquals(PluralMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `negative count fails`() {
        val h = I18npluralsHost()
        val req = PluralRequest(-1L, "en", mapOf(PluralCategory.OTHER to "{count}"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `blank language fails`() {
        val h = I18npluralsHost()
        val req = PluralRequest(3L, "  ", mapOf(PluralCategory.OTHER to "{count}"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralStage.Failed, h.stage)
    }

    @Test
    fun `empty templates lands empty`() {
        val h = I18npluralsHost()
        val req = PluralRequest(3L, "en", emptyMap())
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralStage.Empty, h.stage)
        assertFalse(h.state.entry.fallback)
    }

    @Test
    fun `neither chosen nor other template fails`() {
        val h = I18npluralsHost()
        val req = PluralRequest(2L, "ru", mapOf(PluralCategory.ONE to "x"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals(PluralStage.Failed, h.stage)
    }

    @Test
    fun `n placeholder replaced alongside count`() {
        val h = I18npluralsHost()
        val req = PluralRequest(8L, "zh", mapOf(PluralCategory.OTHER to "共 {count} 页，每页 {n} 行"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        assertEquals("共 8 页，每页 8 行", h.state.entry.text)
    }

    @Test
    fun `reset returns to empty and keeps stats`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "en", mapOf(PluralCategory.ONE to "{count}"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        h.dispatch(I18npluralsEvent.Reset)
        assertEquals(PluralStage.Empty, h.stage)
        assertEquals(0L, h.state.nowMs)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = I18npluralsHost()
        val req = PluralRequest(1L, "en", mapOf(PluralCategory.OTHER to "{count}"))
        h.dispatch(I18npluralsEvent.Resolve(req, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fallbackCount"])
        assertTrue(PluralStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later resolve`() {
        val h = I18npluralsHost()
        h.dispatch(I18npluralsEvent.Resolve(PluralRequest(-1L, "en", mapOf(PluralCategory.OTHER to "{count}")), 1000L))
        val before = h.stats.rejectedCount
        h.dispatch(
            I18npluralsEvent.Resolve(
                PluralRequest(1L, "en", mapOf(PluralCategory.ONE to "{count} book")),
                2000L,
            ),
        )
        assertEquals(PluralStage.Failed, h.stage)
        assertEquals(PluralMark.FAILED, h.lastMark)
        assertEquals(before + 1, h.stats.rejectedCount)
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `empty templates then resolve recovers ready`() {
        val h = I18npluralsHost()
        h.dispatch(I18npluralsEvent.Resolve(PluralRequest(3L, "en", emptyMap()), 1000L))
        h.dispatch(
            I18npluralsEvent.Resolve(
                PluralRequest(1L, "en", mapOf(PluralCategory.ONE to "{count} book")),
                2000L,
            ),
        )
        assertEquals(PluralStage.Ready, h.stage)
        assertEquals("1 book", h.state.entry.text)
        assertEquals(2000L, h.state.nowMs)
    }
}
