package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体预览采样选择器单测（WB108）。
 *
 * 覆盖：纯汉字 / 纯拉丁 / 混排取样、语种优先级（CJK > 拉丁 > 混排）、超长截断与截断位 /
 * 剩余字数回报、空语种集拒绝、字体 id 空白拒绝、长度上限非正拒绝、缺字回退标注不静默、
 * 幂等、同一字体重复调用稳定、空批量、批量保序、确定序不依赖集合顺序、大小写与地区后缀归一、
 * 恰好上限不截断。纯 JVM 驱动 [FontPreviewSelector]，不依赖 Robolectric 与 Android 框架。
 */
class FontPreviewSelectorTest {

    private fun request(
        id: String = "font-1",
        langs: List<String> = emptyList(),
        desired: String? = null,
    ): FontPreviewRequest = FontPreviewRequest(id, langs.toSet(), desired)

    private fun sampled(state: FontPreviewState) = state as FontPreviewState.Sampled

    private fun truncated(state: FontPreviewState) = state as FontPreviewState.Truncated

    private fun rejected(state: FontPreviewState) = state as FontPreviewState.Rejected

    // ---------- 按语种挑样例 ----------

    @Test
    fun `cjk font samples chinese text`() {
        val state = FontPreviewSelector.select(request(langs = listOf("zh")))

        assertTrue(state is FontPreviewState.Sampled)
        val sampled = sampled(state)
        assertEquals(PreviewLanguageClass.CJK, sampled.languageClass)
        assertEquals("zh", sampled.languageCode)
        assertEquals(FontPreviewSpec.CJK_SAMPLE, sampled.sampleText)
    }

    @Test
    fun `latin font samples latin text`() {
        val state = FontPreviewSelector.select(request(langs = listOf("en", "fr")))

        assertTrue(state is FontPreviewState.Sampled)
        val sampled = sampled(state)
        assertEquals(PreviewLanguageClass.LATIN, sampled.languageClass)
        assertEquals("en", sampled.languageCode)
        assertEquals(FontPreviewSpec.LATIN_SAMPLE, sampled.sampleText)
    }

    @Test
    fun `mixed font samples mixed text`() {
        val state = FontPreviewSelector.select(request(langs = listOf("mixed")))

        assertTrue(state is FontPreviewState.Sampled)
        val sampled = sampled(state)
        assertEquals(PreviewLanguageClass.MIXED, sampled.languageClass)
        assertEquals(FontPreviewSpec.MIXED_SAMPLE, sampled.sampleText)
    }

    @Test
    fun `single language priority cjk over latin`() {
        val state = FontPreviewSelector.select(request(langs = listOf("zh", "en")))

        val sampled = sampled(state)
        assertEquals(PreviewLanguageClass.CJK, sampled.languageClass)
        assertEquals("zh", sampled.languageCode)
    }

    @Test
    fun `mixed is lowest priority below latin`() {
        val state = FontPreviewSelector.select(request(langs = listOf("en", "mixed")))

        val sampled = sampled(state)
        assertEquals(PreviewLanguageClass.LATIN, sampled.languageClass)
    }

    // ---------- 超长截断 ----------

    @Test
    fun `overlong sample reports truncation state`() {
        val state = FontPreviewSelector.select(request(langs = listOf("zh")), sampleLimit = 6)

        assertTrue(state is FontPreviewState.Truncated)
        val truncated = truncated(state)
        assertEquals(FontPreviewSpec.CJK_SAMPLE.length, truncated.originalLength)
        assertEquals(6, truncated.keptChars)
        assertEquals(FontPreviewSpec.CJK_SAMPLE.length - 6, truncated.remainingChars)
        assertEquals(FontPreviewSpec.CJK_SAMPLE.take(6), truncated.sampleText)
    }

    @Test
    fun `truncation index and remaining chars are correct`() {
        val state = FontPreviewSelector.select(request(langs = listOf("zh")), sampleLimit = 3)

        val truncated = truncated(state)
        assertEquals(3, truncated.truncationIndex)
        assertEquals(3, truncated.keptChars)
        assertEquals(5, truncated.remainingChars)
        assertEquals(8, truncated.originalLength)
        assertEquals(FontPreviewSpec.CJK_SAMPLE.take(3), truncated.sampleText)
    }

    @Test
    fun `sample exactly at limit is not truncated`() {
        val state = FontPreviewSelector.select(
            request(langs = listOf("zh")),
            sampleLimit = FontPreviewSpec.CJK_SAMPLE.length,
        )

        assertTrue(state is FontPreviewState.Sampled)
        assertEquals(FontPreviewSpec.CJK_SAMPLE, sampled(state).sampleText)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty language set rejected`() {
        val state = FontPreviewSelector.select(request(langs = emptyList()))

        assertTrue(state is FontPreviewState.Rejected)
        assertEquals(PreviewRejectReason.EMPTY_LANGUAGE_SET, rejected(state).reason)
    }

    @Test
    fun `blank font id rejected`() {
        val blank = FontPreviewSelector.select(request(id = "   "))
        val empty = FontPreviewSelector.select(request(id = ""))

        assertEquals(PreviewRejectReason.BLANK_FONT_ID, rejected(blank).reason)
        assertEquals(PreviewRejectReason.BLANK_FONT_ID, rejected(empty).reason)
    }

    @Test
    fun `non positive sample limit rejected`() {
        val zero = FontPreviewSelector.select(request(langs = listOf("zh")), sampleLimit = 0)
        val negative = FontPreviewSelector.select(request(langs = listOf("zh")), sampleLimit = -3)

        assertEquals(PreviewRejectReason.NON_POSITIVE_SAMPLE_LIMIT, rejected(zero).reason)
        assertEquals(PreviewRejectReason.NON_POSITIVE_SAMPLE_LIMIT, rejected(negative).reason)
    }

    @Test
    fun `missing glyph carries fallback annotation and is not silent`() {
        val state = FontPreviewSelector.select(
            request(langs = listOf("en"), desired = "zh"),
        )

        assertTrue(state is FontPreviewState.Rejected)
        val rejected = rejected(state)
        assertEquals(PreviewRejectReason.MISSING_GLYPH_COVERAGE, rejected.reason)
        assertNotNull(rejected.fallbackAnnotation)
        assertFalse(rejected.fallbackAnnotation!!.isBlank())
        assertEquals(FontPreviewSpec.MISSING_GLYPH_FALLBACK, rejected.fallbackAnnotation)
    }

    // ---------- 幂等 / 确定序 ----------

    @Test
    fun `select is idempotent on repeated calls`() {
        val req = request(langs = listOf("zh", "en"))

        assertEquals(FontPreviewSelector.select(req), FontPreviewSelector.select(req))
    }

    @Test
    fun `same font repeated call stays stable`() {
        val req = request(id = "font-repeat", langs = listOf("ja", "ko"))

        val first = FontPreviewSelector.select(req)
        val second = FontPreviewSelector.select(req)
        val third = FontPreviewSelector.select(req)

        assertEquals(first, second)
        assertEquals(second, third)
    }

    @Test
    fun `result order deterministic independent of set iteration order`() {
        val forward = request(langs = listOf("en", "zh"))
        val reversed = request(langs = listOf("zh", "en"))

        assertEquals(FontPreviewSelector.select(forward), FontPreviewSelector.select(reversed))
    }

    @Test
    fun `language codes normalized case and region suffix`() {
        val upper = FontPreviewSelector.select(request(langs = listOf("ZH")))
        val region = FontPreviewSelector.select(request(langs = listOf("en-US")))
        val desiredMatch = FontPreviewSelector.select(
            request(langs = listOf("zh"), desired = "ZH"),
        )

        assertEquals(PreviewLanguageClass.CJK, sampled(upper).languageClass)
        assertEquals(PreviewLanguageClass.LATIN, sampled(region).languageClass)
        assertEquals("en", sampled(region).languageCode)
        assertEquals(PreviewLanguageClass.CJK, sampled(desiredMatch).languageClass)
    }

    // ---------- 批量 ----------

    @Test
    fun `empty batch returns empty list`() {
        assertEquals(emptyList<FontPreviewState>(), FontPreviewSelector.selectBatch(emptyList()))
    }

    @Test
    fun `batch preserves input order`() {
        val requests = listOf(
            request(id = "font-a", langs = listOf("zh")),
            request(id = "font-b", langs = listOf("en")),
            request(id = "font-c", langs = listOf("mixed")),
        )

        val states = FontPreviewSelector.selectBatch(requests)

        assertEquals(3, states.size)
        assertEquals("font-a", sampled(states[0]).id)
        assertEquals("font-b", sampled(states[1]).id)
        assertEquals("font-c", sampled(states[2]).id)
        assertEquals(PreviewLanguageClass.CJK, sampled(states[0]).languageClass)
        assertEquals(PreviewLanguageClass.LATIN, sampled(states[1]).languageClass)
        assertEquals(PreviewLanguageClass.MIXED, sampled(states[2]).languageClass)
    }
}
