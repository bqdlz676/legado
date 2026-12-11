package io.legado.app.core.a2.i18n2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * i18n2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言回退链与复数口径。
 */
class I18n2Test {

    private fun bundle(key: String, vararg pairs: Pair<String, String>) =
        LocalizedBundle(key, pairs.toMap())

    // 正常：请求语言直接命中，标记 ASSUMED。
    @Test
    fun directLocaleHit() {
        val bundles = mapOf("greeting" to bundle("greeting", "zh" to "你好", "en" to "Hello"))
        val result = I18nResolver.resolve(bundles, "greeting", "zh")
        assertEquals("你好", result.text)
        assertEquals(ResolveTier.DIRECT, result.tier)
        assertEquals(EntryTag.ASSUMED, result.tag)
    }

    // 正常：缺请求语言时经中文回退命中。
    @Test
    fun missingLocaleFallsBackZh() {
        val bundles = mapOf("title" to bundle("title", "zh" to "标题"))
        val result = I18nResolver.resolve(bundles, "title", "fr")
        assertEquals("标题", result.text)
        assertEquals(ResolveTier.ZH_FALLBACK, result.tier)
    }

    // 正常：中文也缺时经英文回退命中。
    @Test
    fun missingZhFallsBackEn() {
        val bundles = mapOf("title" to bundle("title", "en" to "Title"))
        val result = I18nResolver.resolve(bundles, "title", "fr")
        assertEquals("Title", result.text)
        assertEquals(ResolveTier.EN_FALLBACK, result.tier)
    }

    // 边界：zh、en 都缺，收口到键名。
    @Test
    fun allMissingFallsBackKey() {
        val bundles = mapOf("only" to bundle("only"))
        val result = I18nResolver.resolve(bundles, "only", "zh")
        assertEquals("only", result.text)
        assertEquals(ResolveTier.KEY_FALLBACK, result.tier)
    }

    // 非法：空语言标识按非法 locale 收口到键名，标记 INVALID。
    @Test
    fun invalidBlankLocaleClosesToKey() {
        val bundles = mapOf("k" to bundle("k", "zh" to "值"))
        val result = I18nResolver.resolve(bundles, "k", "  ")
        assertEquals("k", result.text)
        assertEquals(ResolveTier.INVALID_LOCALE, result.tier)
        assertEquals(EntryTag.INVALID, result.tag)
    }

    // 正常：数量为 1 归 ONE 类别，其余归 OTHER。
    @Test
    fun pluralRuleSplitsOneAndOther() {
        assertEquals(PluralCategory.ONE, DefaultPluralRule.select(1))
        assertEquals(PluralCategory.OTHER, DefaultPluralRule.select(5))
    }

    // 边界：缺 ONE 表单时复数取值回落 OTHER。
    @Test
    fun pluralFormMissingCategoryFallsBackOther() {
        val text = pluralForm(mapOf(PluralCategory.OTHER to "条"), PluralCategory.ONE)
        assertEquals("条", text)
    }

    // 边界：整表缺该键，返回键名本身。
    @Test
    fun unknownKeyReturnsKey() {
        val result = I18nResolver.resolve(emptyMap(), "missing", "zh")
        assertEquals("missing", result.text)
        assertEquals(ResolveTier.KEY_FALLBACK, result.tier)
    }

    // 正常：语言标识去空白、转小写归一后命中。
    @Test
    fun localeNormalizedTrimLowercase() {
        val bundles = mapOf("k" to bundle("k", "en" to "Hi"))
        val result = I18nResolver.resolve(bundles, "k", " EN ")
        assertEquals("Hi", result.text)
        assertEquals(ResolveTier.DIRECT, result.tier)
    }

    // 正常：合法语言标识校验通过；畸形标识判 MALFORMED 不进直接命中。
    @Test
    fun localeTagClassifiesValidAndMalformed() {
        assertEquals(LocaleClass.VALID, LocaleTag.classify("zh-CN"))
        assertEquals(LocaleClass.MALFORMED, LocaleTag.classify("zh_CN!"))
        assertNull(I18nResolver.bestMatch("zh_CN!", setOf("zh", "en")))
    }

    // 正常：最匹配先取精确相等，再取同语言地区。
    @Test
    fun bestMatchExactThenRegion() {
        val available = setOf("zh", "en-GB")
        assertEquals("en-GB", I18nResolver.bestMatch("en-GB", available))
        assertEquals("zh", I18nResolver.bestMatch("zh-TW", available))
    }

    // 正常：文案包叠加，override 同键覆盖且不丢 base 其余键。
    @Test
    fun overlayOverridesPerKeyKeepsBase() {
        val base = mapOf("a" to bundle("a", "zh" to "甲"), "b" to bundle("b", "zh" to "乙"))
        val override = mapOf("a" to bundle("a", "en" to "A"))
        val merged = I18nResolver.overlay(base, override)
        assertEquals("甲", merged.getValue("a").values.getValue("zh"))
        assertEquals("A", merged.getValue("a").values.getValue("en"))
        assertEquals("乙", merged.getValue("b").values.getValue("zh"))
    }

    // 边界：空文案包解析收口到键名；两类齐全时按类别取对应文案。
    @Test
    fun emptyBundleAndPluralMatchingCategory() {
        val bundles = mapOf("k" to bundle("k"))
        assertEquals("k", I18nResolver.resolve(bundles, "k", "en").text)
        val forms = mapOf(PluralCategory.ONE to "1 条", PluralCategory.OTHER to "%d 条")
        assertEquals("1 条", pluralForm(forms, PluralCategory.ONE))
        assertTrue(pluralForm(forms, PluralCategory.OTHER).contains("条"))
    }

    // 正常：记录仪按档位与标记分别留痕。
    @Test
    fun statsRecorderTracksTiers() {
        val recorder = I18nStatsRecorder()
        recorder.recordDirect()
        recorder.recordZhFallback()
        recorder.recordEnFallback()
        recorder.recordKeyFallback()
        recorder.recordInvalidLocale()
        val snap = recorder.snapshot()
        assertEquals(1, snap.direct)
        assertEquals(1, snap.zhFallback)
        assertEquals(1, snap.enFallback)
        assertEquals(1, snap.keyFallback)
        assertEquals(1, snap.invalidLocale)
        assertEquals(1, snap.tagDistribution["ASSUMED"])
    }
}
