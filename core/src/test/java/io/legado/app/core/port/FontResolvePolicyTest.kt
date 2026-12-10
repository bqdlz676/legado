package io.legado.app.core.port

import io.legado.app.core.port.FontResolvePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontResolvePolicy] 纯函数单测：回退顺序、缺字命中、全网无字形兜底、重复声明去重、
 * 空首选与空可用集边界。零 android import，纯 JVM 跑通。
 */
class FontResolvePolicyTest {

    @Test
    fun `preferred available heads chain then fallback order then system fallback`() {
        // 回退顺序：首选命中在链首，其后按 fallbackOrder 优先级排可用项，链尾恒为系统兜底。
        val chain = FontResolvePolicy.resolve(
            preferred = "NotoSerifSC-Regular.otf",
            fallbackOrder = listOf("SourceHanSerifSC-Regular.otf", "system-serif"),
            available = setOf("NotoSerifSC-Regular.otf", "SourceHanSerifSC-Regular.otf"),
        )
        assertEquals(
            listOf("NotoSerifSC-Regular.otf", "SourceHanSerifSC-Regular.otf", "system-serif"),
            chain.ordered,
        )
        assertEquals(0, chain.conflicts.size)
        assertEquals("NotoSerifSC-Regular.otf", chain.chosen)
    }

    @Test
    fun `preferred missing from available flags conflict and still tails system fallback`() {
        // 缺字命中：首选不在可用集 → 记 PREFERRED_MISSING，链首保留首选尝试位，链尾仍落系统兜底。
        val chain = FontResolvePolicy.resolve(
            preferred = "GhostFont.otf",
            fallbackOrder = listOf("SourceHanSerifSC-Regular.otf"),
            available = setOf("SourceHanSerifSC-Regular.otf"),
        )
        assertEquals("GhostFont.otf", chain.chosen)
        assertTrue(chain.conflicts.contains(FontResolvePolicy.Conflict.PREFERRED_MISSING))
        assertEquals(FontResolvePolicy.SYSTEM_FALLBACK, chain.ordered.last())
    }

    @Test
    fun `no glyph anywhere falls back to system fallback tail`() {
        // 全网无字形：首选与回退候选均不在可用集 → 链上只剩首选尝试位 + 系统兜底，记回退空缺冲突。
        val chain = FontResolvePolicy.resolve(
            preferred = "GhostFont.otf",
            fallbackOrder = listOf("OtherMissing.otf"),
            available = setOf("Unrelated.ttf"),
        )
        assertEquals(listOf("GhostFont.otf", "system-serif"), chain.ordered)
        assertTrue(chain.conflicts.contains(FontResolvePolicy.Conflict.CHAIN_EMPTY_BEFORE_FALLBACK))
        assertEquals(FontResolvePolicy.SYSTEM_FALLBACK, chain.ordered.last())
    }

    @Test
    fun `duplicate declarations are deduped keeping first occurrence`() {
        // 重复声明去重：回退候选重复出现只保留首次位置，并记 DUPLICATE_DECLARATION。
        val chain = FontResolvePolicy.resolve(
            preferred = "Body.otf",
            fallbackOrder = listOf("A.otf", "A.otf", "B.otf"),
            available = setOf("Body.otf", "A.otf", "B.otf"),
        )
        assertEquals(listOf("Body.otf", "A.otf", "B.otf", "system-serif"), chain.ordered)
        assertTrue(chain.conflicts.contains(FontResolvePolicy.Conflict.DUPLICATE_DECLARATION))
        assertEquals(1, chain.ordered.count { it == "A.otf" })
    }

    @Test
    fun `blank preferred flags conflict and resolves from fallback chain`() {
        // 空首选：记 PREFERRED_BLANK，链首从回退候选起排，链尾仍带系统兜底。
        val chain = FontResolvePolicy.resolve(
            preferred = "   ",
            fallbackOrder = listOf("A.otf"),
            available = setOf("A.otf"),
        )
        assertTrue(chain.conflicts.contains(FontResolvePolicy.Conflict.PREFERRED_BLANK))
        assertEquals(listOf("A.otf", "system-serif"), chain.ordered)
    }

    @Test
    fun `unknown availability keeps all fallback candidates`() {
        // 可用集未知 / 不可读（空集口径）：不过滤回退候选，沿用老 resolveFontChain 的空集兜底口径。
        val chain = FontResolvePolicy.resolve(
            preferred = "Body.otf",
            fallbackOrder = listOf("A.otf", "B.otf"),
            available = emptySet(),
        )
        assertEquals(listOf("Body.otf", "A.otf", "B.otf", "system-serif"), chain.ordered)
        assertEquals(0, chain.conflicts.size)
    }

    @Test
    fun `shouldFallback follows old glyph-missing rule`() {
        // 缺字判定：无缺字不回退；有名有缺字回退；空名有缺字回退。
        assertFalse(FontResolvePolicy.shouldFallback("Body.otf", missingGlyphCount = 0))
        assertEquals(true, FontResolvePolicy.shouldFallback("Body.otf", missingGlyphCount = 3))
        assertEquals(true, FontResolvePolicy.shouldFallback("", missingGlyphCount = 1))
    }
}
