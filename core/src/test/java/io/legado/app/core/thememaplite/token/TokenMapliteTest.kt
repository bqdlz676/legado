package io.legado.app.core.thememaplite.token

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 令牌层单测（纯 JVM，只用 org.junit）。
 * 覆盖：枚举父子链、别名解析、直命中、父级回退、链空落默认、高位掩码、留痕计数、批量次序。
 */
class TokenMapliteTest {

    private val bg = 0xFFF6F1E6.toInt()
    private val surface = 0xFFFCF8EF.toInt()
    private val ink = 0xFF221D15.toInt()
    private val accent = 0xFFA8823C.toInt()
    private val warn = 0xFFB86432.toInt()

    // —— 枚举父子链 ——

    @Test
    fun `enum exposes all nine tokens`() {
        assertEquals(9, SemanticToken.ALL.size)
    }

    @Test
    fun `background is root without parent`() {
        assertNull(SemanticToken.BACKGROUND.parent)
    }

    @Test
    fun `surface falls back to background`() {
        assertEquals(SemanticToken.BACKGROUND, SemanticToken.SURFACE.parent)
    }

    @Test
    fun `surface higher chain orders nearest first`() {
        val chain = SemanticToken.SURFACE_HIGHER.fallbackChain()
        assertEquals(3, chain.size)
        assertEquals(SemanticToken.SURFACE_HIGHER, chain[0])
        assertEquals(SemanticToken.SURFACE, chain[1])
        assertEquals(SemanticToken.BACKGROUND, chain[2])
    }

    @Test
    fun `secondary text and stroke hang on primary`() {
        assertEquals(SemanticToken.TEXT_PRIMARY, SemanticToken.TEXT_SECONDARY.parent)
        assertEquals(SemanticToken.TEXT_PRIMARY, SemanticToken.STROKE.parent)
    }

    @Test
    fun `link hangs on accent`() {
        assertEquals(SemanticToken.ACCENT, SemanticToken.LINK.parent)
    }

    // —— 别名解析 ——

    @Test
    fun `fromKey resolves chinese aliases`() {
        assertEquals(SemanticToken.TEXT_PRIMARY, SemanticToken.fromKey("主文"))
        assertEquals(SemanticToken.ACCENT, SemanticToken.fromKey("强调"))
        assertEquals(SemanticToken.WARN, SemanticToken.fromKey("警示"))
    }

    @Test
    fun `fromKey rejects blank and unknown`() {
        assertNull(SemanticToken.fromKey(""))
        assertNull(SemanticToken.fromKey("   "))
        assertNull(SemanticToken.fromKey("zzz-unknown"))
    }

    // —— 查表与回退 ——

    @Test
    fun `direct hit returns own color with zero hops`() {
        val table = TokenArgbTable.of(SemanticToken.BACKGROUND to bg)
        val resolved = TokenResolver.resolve(SemanticToken.BACKGROUND, table, warn)
        assertEquals(bg, resolved.argb)
        assertEquals(0, resolved.hops)
        assertFalse(resolved.fellBack)
        assertFalse(resolved.fromDefault)
        assertEquals(SemanticToken.BACKGROUND, resolved.source)
    }

    @Test
    fun `missing child falls back to parent ancestor`() {
        val table = TokenArgbTable.of(SemanticToken.BACKGROUND to bg)
        val resolved = TokenResolver.resolve(SemanticToken.SURFACE, table, warn)
        assertEquals(bg, resolved.argb)
        assertEquals(1, resolved.hops)
        assertTrue(resolved.fellBack)
        assertFalse(resolved.fromDefault)
        assertEquals(SemanticToken.BACKGROUND, resolved.source)
    }

    @Test
    fun `two level hop from surface higher to background`() {
        val table = TokenArgbTable.of(SemanticToken.BACKGROUND to bg)
        val resolved = TokenResolver.resolve(SemanticToken.SURFACE_HIGHER, table, warn)
        assertEquals(bg, resolved.argb)
        assertEquals(2, resolved.hops)
        assertEquals(SemanticToken.BACKGROUND, resolved.source)
    }

    @Test
    fun `chain fully missing falls back to literal default`() {
        val table = TokenArgbTable.empty()
        val resolved = TokenResolver.resolve(SemanticToken.WARN, table, warn)
        assertEquals(warn, resolved.argb)
        assertNull(resolved.source)
        assertTrue(resolved.fellBack)
        assertTrue(resolved.fromDefault)
    }

    @Test
    fun `mask strips high dirty bits`() {
        val dirty = 0x1234A8823C.toInt()
        val table = TokenArgbTable.of(SemanticToken.ACCENT to dirty)
        assertEquals(0x34A8823C.toInt(), table.colorOf(SemanticToken.ACCENT))
    }

    // —— 留痕与批量 ——

    @Test
    fun `trace counts direct fallback and default`() {
        val table = TokenArgbTable.of(
            SemanticToken.BACKGROUND to bg,
            SemanticToken.TEXT_PRIMARY to ink,
        )
        val results = TokenResolver.resolveAll(
            listOf(
                SemanticToken.BACKGROUND, // 直命中
                SemanticToken.SURFACE, // 父级回退
                SemanticToken.WARN, // 链空落默认
            ),
            table,
            warn,
        )
        val trace = TokenResolver.trace(results)
        assertEquals(3, trace.requested)
        assertEquals(1, trace.directHits)
        assertEquals(1, trace.fallbackHits)
        assertEquals(1, trace.defaultUsed)
    }

    @Test
    fun `resolveAll preserves input order`() {
        val table = TokenArgbTable.of(SemanticToken.ACCENT to accent)
        val results = TokenResolver.resolveAll(
            listOf(SemanticToken.LINK, SemanticToken.ACCENT, SemanticToken.WARN),
            table,
            warn,
        )
        assertEquals(SemanticToken.LINK, results[0].token)
        assertEquals(SemanticToken.ACCENT, results[1].token)
        assertEquals(SemanticToken.WARN, results[2].token)
    }

    @Test
    fun `empty table resolve all uses default for every token`() {
        val results = TokenResolver.resolveAll(
            listOf(SemanticToken.SURFACE, SemanticToken.STROKE),
            TokenArgbTable.empty(),
            surface,
        )
        assertEquals(2, results.size)
        assertTrue(results.all { it.fromDefault })
    }
}
