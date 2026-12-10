package io.legado.app.core.host.i18nfallback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** i18nfallback 回退链纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class I18nfallbackHostTest {

    @Test
    fun `exact region locale lands ready`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en-US" to mapOf("title" to "Title"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("title", "en-US", bundles), 1000L))
        assertEquals(FallbackTier.EXACT, h.state.entry.tier)
        assertEquals("Title", h.state.entry.resolved)
        assertEquals(FallbackStage.Ready, h.stage)
    }

    @Test
    fun `missing region falls back to language tier`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en" to mapOf("title" to "English"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("title", "en-GB", bundles), 1000L))
        assertEquals(FallbackTier.LANGUAGE, h.state.entry.tier)
        assertEquals("English", h.state.entry.resolved)
        assertEquals(FallbackStage.Degraded, h.stage)
    }

    @Test
    fun `missing language falls back to zh cn`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("zh-CN" to mapOf("title" to "标题"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("title", "fr-FR", bundles), 1000L))
        assertEquals(FallbackTier.ZH_CN, h.state.entry.tier)
        assertEquals("标题", h.state.entry.resolved)
    }

    @Test
    fun `no bundle hits original key`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en" to mapOf("other" to "X"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("title", "de-DE", bundles), 1000L))
        assertEquals(FallbackTier.ORIGINAL, h.state.entry.tier)
        assertEquals("title", h.state.entry.resolved)
        assertEquals(FallbackStage.Degraded, h.stage)
    }

    @Test
    fun `blank key fails`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en" to mapOf("title" to "X"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("  ", "en", bundles), 1000L))
        assertEquals(FallbackStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `empty bundles lands empty`() {
        val h = I18nfallbackHost()
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("title", "en", emptyMap()), 1000L))
        assertEquals(FallbackStage.Empty, h.stage)
        assertTrue(h.state.entry.chain.isEmpty())
    }

    @Test
    fun `chain carries all four levels`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en" to mapOf("k" to "E"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en-US", bundles), 1000L))
        assertEquals(listOf("en-us", "en", "zh-cn", FallbackTier.ORIGINAL), h.state.entry.chain)
    }

    @Test
    fun `underscore locale normalized to dash`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en-US" to mapOf("k" to "Underscore"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en_US", bundles), 1000L))
        assertEquals(FallbackTier.EXACT, h.state.entry.tier)
        assertEquals("Underscore", h.state.entry.resolved)
    }

    @Test
    fun `zh cn exact locale lands ready`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("zh-CN" to mapOf("k" to "简中"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "zh-CN", bundles), 1000L))
        assertEquals(FallbackTier.EXACT, h.state.entry.tier)
        assertEquals(FallbackStage.Ready, h.stage)
    }

    @Test
    fun `bundle locale key matched case insensitively`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("EN-US" to mapOf("k" to "Case"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en-us", bundles), 1000L))
        assertEquals(FallbackTier.EXACT, h.state.entry.tier)
        assertEquals("Case", h.state.entry.resolved)
    }

    @Test
    fun `reset returns to empty and keeps stats`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en-US" to mapOf("k" to "X"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en-US", bundles), 1000L))
        h.dispatch(I18nfallbackEvent.Reset)
        assertEquals(FallbackStage.Empty, h.stage)
        assertEquals(0L, h.state.nowMs)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = I18nfallbackHost()
        val bundles = mapOf("en" to mapOf("k" to "E"))
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en-GB", bundles), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fallbackCount"])
        assertTrue(FallbackStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later resolve`() {
        val h = I18nfallbackHost()
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("  ", "en", emptyMap()), 1000L))
        val before = h.stats.rejectedCount
        h.dispatch(
            I18nfallbackEvent.Resolve(
                LocaleRequest("k", "en", mapOf("en" to mapOf("k" to "K"))),
                2000L,
            ),
        )
        assertEquals(FallbackStage.Failed, h.stage)
        assertEquals(before + 1, h.stats.rejectedCount)
        assertEquals(1000L, h.state.nowMs)
    }

    @Test
    fun `empty bundle then resolve recovers ready`() {
        val h = I18nfallbackHost()
        h.dispatch(I18nfallbackEvent.Resolve(LocaleRequest("k", "en", emptyMap()), 1000L))
        h.dispatch(
            I18nfallbackEvent.Resolve(
                LocaleRequest("k", "en", mapOf("en" to mapOf("k" to "K"))),
                2000L,
            ),
        )
        assertEquals(FallbackStage.Ready, h.stage)
        assertEquals("K", h.state.entry.resolved)
        assertEquals(2000L, h.state.nowMs)
    }
}
