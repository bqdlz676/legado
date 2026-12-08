package io.legado.app.core.host.skintoken

import io.legado.app.core.host.skintoken.SkintokenHost
import io.legado.app.core.host.skintoken.SkintokenStats
import io.legado.app.core.host.skintoken.TokenEvent
import io.legado.app.core.host.skintoken.TokenKind
import io.legado.app.core.host.skintoken.TokenMark
import io.legado.app.core.host.skintoken.TokenSource
import io.legado.app.core.host.skintoken.TokenStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 皮肤令牌单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SkintokenHostTest {

    private fun resolve(kind: TokenKind, override: Int?): SkintokenHost {
        val h = SkintokenHost()
        h.dispatch(TokenEvent.Resolve(kind = kind, overrideColor = override, nowMs = 1L))
        return h
    }

    @Test
    fun `fresh host starts empty with no tokens`() {
        val h = SkintokenHost()
        assertEquals(TokenStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.resolved)
    }

    @Test
    fun `paper resolves to default rice paper color`() {
        val h = resolve(TokenKind.PAPER, null)
        val e = h.state.entries[0]
        assertEquals(0xF5EFE0, e.color)
        assertEquals(TokenSource.DEFAULT, e.source)
        assertTrue(e.fallback)
    }

    @Test
    fun `ink resolves to default ink color`() {
        val h = resolve(TokenKind.INK, null)
        assertEquals(0x2B2620, h.state.entries[0].color)
    }

    @Test
    fun `gold resolves to default warm gold color`() {
        val h = resolve(TokenKind.GOLD, null)
        assertEquals(0xC9A24B, h.state.entries[0].color)
    }

    @Test
    fun `vermilion resolves to default vermilion color`() {
        val h = resolve(TokenKind.VERMILION, null)
        assertEquals(0xB03A2E, h.state.entries[0].color)
    }

    @Test
    fun `valid override replaces default with override source`() {
        val h = resolve(TokenKind.PAPER, 0x123456)
        val e = h.state.entries[0]
        assertEquals(0x123456, e.color)
        assertEquals(TokenSource.OVERRIDE, e.source)
        assertTrue(!e.fallback)
        assertEquals(1, h.stats.overrideCount)
    }

    @Test
    fun `null override falls back and degrades`() {
        val h = resolve(TokenKind.INK, null)
        assertEquals(TokenMark.FALLBACK, h.lastMark)
        assertEquals(TokenStage.Degraded, h.stage)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `invalid override is rejected but entry still lands on default`() {
        val h = resolve(TokenKind.GOLD, -1)
        assertEquals(1, h.stats.rejectedCount)
        val e = h.state.entries[0]
        assertEquals(0xC9A24B, e.color)
        assertTrue(e.fallback)
    }

    @Test
    fun `resolve all applies partial overrides and falls back the rest`() {
        val h = SkintokenHost()
        h.dispatch(TokenEvent.ResolveAll(overrides = mapOf(TokenKind.PAPER to 0x010203), nowMs = 1L))
        assertEquals(4, h.state.resolved)
        assertEquals(1, h.stats.overrideCount)
        assertEquals(3, h.stats.fallbackCount)
        assertEquals(TokenStage.Degraded, h.stage)
    }

    @Test
    fun `entries are ordered by token kind declaration`() {
        val h = SkintokenHost()
        h.dispatch(TokenEvent.ResolveAll(overrides = emptyMap(), nowMs = 1L))
        val kinds = h.state.entries.map { it.kind }
        assertEquals(
            listOf(TokenKind.PAPER, TokenKind.INK, TokenKind.GOLD, TokenKind.VERMILION),
            kinds,
        )
    }

    @Test
    fun `second resolve replaces prior fallback entry`() {
        val h = SkintokenHost()
        h.dispatch(TokenEvent.Resolve(kind = TokenKind.INK, overrideColor = null, nowMs = 1L))
        h.dispatch(TokenEvent.Resolve(kind = TokenKind.INK, overrideColor = 0x0A0B0C, nowMs = 2L))
        assertEquals(1, h.state.resolved)
        assertEquals(0x0A0B0C, h.state.entries[0].color)
        assertEquals(TokenSource.OVERRIDE, h.state.entries[0].source)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = resolve(TokenKind.GOLD, null)
        h.dispatch(TokenEvent.Reset)
        assertEquals(TokenStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = resolve(TokenKind.VERMILION, null)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fallbackCount"])
        val emptySnap = SkintokenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：覆盖色 0x000000 为打包色下限等号合法，落 OVERRIDE，不走回退。
    @Test
    fun `black zero lower bound override accepted`() {
        val h = resolve(TokenKind.PAPER, 0x000000)
        val e = h.state.entries[0]
        assertEquals(0, e.color)
        assertEquals(TokenSource.OVERRIDE, e.source)
        assertTrue(!e.fallback)
        assertEquals(0, h.stats.rejectedCount)
    }

    // 边界：覆盖色 0xFFFFFF 为打包色上限等号合法，落 OVERRIDE，不走回退。
    @Test
    fun `white upper bound override accepted`() {
        val h = resolve(TokenKind.INK, 0xFFFFFF)
        val e = h.state.entries[0]
        assertEquals(0xFFFFFF, e.color)
        assertEquals(TokenSource.OVERRIDE, e.source)
        assertTrue(!e.fallback)
        assertEquals(0, h.stats.rejectedCount)
    }
}
