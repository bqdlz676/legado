package io.legado.app.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB314 · 分享摘要裁剪与省略号判定单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：空文本拒绝、上限为 0 / 负数拒绝、上限短于省略号拒绝、上限等于省略号长度确定序、
 * 纯空白（空格 / 制表换行）回退占位、省略号空 / 纯空白拒绝、未超上限完整态、恰等于上限完整态、
 * 超上限截断尾补省略号、保留 / 截掉码点数留痕、代理对整体保留、代理对在边界不被切开、
 * 无孤立代理项、同输入确定性、占位态保留原文、截断态原文不改写、CJK 整字保留、
 * 截断摘要码点不超上限、多字符省略号占预算、默认省略号常量。断言全部针对真实裁决结果，不断言恒真。
 */
class ShareExcerptFitterTest {

    private fun fit(text: String, limit: Int, ellipsis: String = ShareExcerptFitter.DEFAULT_ELLIPSIS): ShareExcerptState =
        ShareExcerptFitter.fit(text, limit, ellipsis)

    private fun intactOf(state: ShareExcerptState): ShareExcerptState.Intact {
        assertTrue("应落完整态，实际 $state", state is ShareExcerptState.Intact)
        return state as ShareExcerptState.Intact
    }

    private fun truncatedOf(state: ShareExcerptState): ShareExcerptState.Truncated {
        assertTrue("应落截断态，实际 $state", state is ShareExcerptState.Truncated)
        return state as ShareExcerptState.Truncated
    }

    private fun placeholderOf(state: ShareExcerptState): ShareExcerptState.PlaceholderFallback {
        assertTrue("应落占位回退态，实际 $state", state is ShareExcerptState.PlaceholderFallback)
        return state as ShareExcerptState.PlaceholderFallback
    }

    private fun rejectedOf(state: ShareExcerptState): ShareExcerptState.Rejected {
        assertTrue("应落拒绝态，实际 $state", state is ShareExcerptState.Rejected)
        return state as ShareExcerptState.Rejected
    }

    /** 串内是否存在孤立代理项：高代理后无低代理，或低代理无前导高代理。 */
    private fun hasLoneSurrogate(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch.isHighSurrogate()) {
                if (index + 1 >= text.length || !text[index + 1].isLowSurrogate()) return true
                index += 2
            } else if (ch.isLowSurrogate()) {
                return true
            } else {
                index += 1
            }
        }
        return false
    }

    @Test
    fun `空文本落空输入拒绝态`() {
        val state = fit("", limit = 10)
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.EmptyInput)
    }

    @Test
    fun `上限为零落非正数拒绝态`() {
        val state = fit("abc", limit = 0)
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.LimitNonPositive)
    }

    @Test
    fun `负数上限落非正数拒绝态`() {
        val state = fit("abc", limit = -3)
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.LimitNonPositive)
    }

    @Test
    fun `上限短于省略号长度落拒绝态并回带两侧值`() {
        val state = fit("abcdef", limit = 1, ellipsis = "...")
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.LimitBelowEllipsis)
        val below = rejected as ShareExcerptState.Rejected.LimitBelowEllipsis
        assertEquals(1, below.limit)
        assertEquals(3, below.ellipsisChars)
    }

    @Test
    fun `上限等于省略号长度按确定序出空保留段加省略号`() {
        val state = fit("abc", limit = 1)
        val truncated = truncatedOf(state)
        assertEquals(ShareExcerptFitter.DEFAULT_ELLIPSIS, truncated.excerpt)
        assertEquals(0, truncated.keptChars)
        assertEquals(3, truncated.omittedChars)
    }

    @Test
    fun `纯空格文本回退占位`() {
        val state = fit("   ", limit = 10)
        val placeholder = placeholderOf(state)
        assertEquals(ShareExcerptFitter.FALLBACK_PLACEHOLDER, placeholder.placeholder)
    }

    @Test
    fun `制表换行混合空白文本回退占位`() {
        val state = fit("\t\n \r", limit = 10)
        val placeholder = placeholderOf(state)
        assertEquals(ShareExcerptFitter.FALLBACK_PLACEHOLDER, placeholder.placeholder)
    }

    @Test
    fun `空省略号串落非法省略号拒绝态`() {
        val state = fit("abc", limit = 5, ellipsis = "")
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.InvalidEllipsis)
    }

    @Test
    fun `纯空白省略号串落非法省略号拒绝态`() {
        val state = fit("abc", limit = 5, ellipsis = "  ")
        val rejected = rejectedOf(state)
        assertTrue(rejected is ShareExcerptState.Rejected.InvalidEllipsis)
    }

    @Test
    fun `未超上限落完整态且摘要等于原文`() {
        val state = fit("甲乙丙", limit = 6)
        val intact = intactOf(state)
        assertEquals("甲乙丙", intact.excerpt)
        assertEquals("甲乙丙", intact.originalText)
        assertEquals(3, intact.keptChars)
    }

    @Test
    fun `文本恰等于上限落完整态不补省略号`() {
        val state = fit("abc", limit = 3)
        val intact = intactOf(state)
        assertEquals("abc", intact.excerpt)
        assertEquals(3, intact.keptChars)
    }

    @Test
    fun `超上限截断态段尾拼省略号`() {
        val state = fit("abcdef", limit = 4)
        val truncated = truncatedOf(state)
        assertTrue(truncated.excerpt.endsWith(ShareExcerptFitter.DEFAULT_ELLIPSIS))
        assertEquals("abc…", truncated.excerpt)
    }

    @Test
    fun `截断态保留与截掉码点数留痕正确`() {
        val state = fit("abcdef", limit = 4)
        val truncated = truncatedOf(state)
        assertEquals(3, truncated.keptChars)
        assertEquals(3, truncated.omittedChars)
        assertEquals(6, truncated.keptChars + truncated.omittedChars)
    }

    @Test
    fun `截断态原文不被改写`() {
        val original = "床前明月光疑是地上霜"
        val state = fit(original, limit = 5)
        val truncated = truncatedOf(state)
        assertEquals(original, truncated.originalText)
    }

    @Test
    fun `占位回退态保留原文留痕`() {
        val original = "   \t"
        val state = fit(original, limit = 8)
        val placeholder = placeholderOf(state)
        assertEquals(original, placeholder.originalText)
    }

    @Test
    fun `代理对整体保留不被切开`() {
        val state = fit("a😀bc", limit = 3)
        val truncated = truncatedOf(state)
        assertTrue("摘要应保留完整 emoji 代理对，实际 ${truncated.excerpt}", truncated.excerpt.contains("😀"))
        assertFalse("摘要不得含孤立代理项", hasLoneSurrogate(truncated.excerpt))
        assertEquals("a😀…", truncated.excerpt)
    }

    @Test
    fun `代理对落在截断边界整体丢弃不切坏`() {
        val state = fit("😀😀x", limit = 2)
        val truncated = truncatedOf(state)
        assertFalse("摘要不得含孤立代理项", hasLoneSurrogate(truncated.excerpt))
        assertEquals("😀…", truncated.excerpt)
        assertEquals(1, truncated.keptChars)
        assertEquals(2, truncated.omittedChars)
    }

    @Test
    fun `CJK 截断按整字保留`() {
        val state = fit("天地玄黄宇宙洪荒", limit = 5)
        val truncated = truncatedOf(state)
        assertEquals("天地玄黄…", truncated.excerpt)
        assertEquals(4, truncated.keptChars)
    }

    @Test
    fun `截断摘要码点数不超上限`() {
        val state = fit("一二三四五六七八九十", limit = 6)
        val truncated = truncatedOf(state)
        val excerptChars = truncated.excerpt.codePointCount(0, truncated.excerpt.length)
        assertTrue("摘要码点数 $excerptChars 不应超上限 6", excerptChars <= 6)
    }

    @Test
    fun `多字符省略号占用预算计入保留段`() {
        val state = fit("abcdef", limit = 5, ellipsis = "...")
        val truncated = truncatedOf(state)
        assertEquals("ab...", truncated.excerpt)
        assertEquals(2, truncated.keptChars)
        assertEquals(4, truncated.omittedChars)
    }

    @Test
    fun `同一入参两次裁决结果逐字段一致`() {
        val first = fit("abcdef", limit = 4)
        val second = fit("abcdef", limit = 4)
        assertEquals(first, second)
    }

    @Test
    fun `默认省略号常量为省略号串`() {
        assertEquals("…", ShareExcerptFitter.DEFAULT_ELLIPSIS)
    }

    @Test
    fun `默认占位串非空`() {
        assertTrue(ShareExcerptFitter.FALLBACK_PLACEHOLDER.isNotBlank())
    }
}
