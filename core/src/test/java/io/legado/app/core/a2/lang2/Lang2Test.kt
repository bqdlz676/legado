package io.legado.app.core.a2.lang2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lang2 三包件（Tag / Matcher / LangProfiler）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：主语言小写、区域大写、脚本首字母大写；格式非法判 invalid；
 * 匹配按精确→主语言→默认→兜底降级，无匹配标 fallback。
 */
class Lang2Test {

    /** 正常：纯主语言标签归一为小写。 */
    @Test
    fun primaryLowercased() {
        val result = Tag.parse("EN")
        assertEquals(TagStatus.VALID, result.status)
        assertEquals("en", result.tag!!.primary)
        assertEquals("en", result.tag!!.normalized)
        assertNull(result.tag!!.region)
    }

    /** 正常：区域子段归一为大写。 */
    @Test
    fun regionUppercased() {
        val result = Tag.parse("zh-cn")
        assertEquals(TagStatus.VALID, result.status)
        assertEquals("CN", result.tag!!.region)
        assertEquals("zh-CN", result.tag!!.normalized)
    }

    /** 正常：脚本子段首字母大写其余小写，三段顺序保持。 */
    @Test
    fun scriptTitleCased() {
        val result = Tag.parse("zh-hans-cn")
        assertEquals(TagStatus.VALID, result.status)
        assertEquals("Hans", result.tag!!.script)
        assertEquals("zh-Hans-CN", result.tag!!.normalized)
    }

    /** 边界：下划线分隔符归一为连字符。 */
    @Test
    fun underscoreNormalizedToDash() {
        val result = Tag.parse("zh_CN")
        assertEquals(TagStatus.VALID, result.status)
        assertEquals("zh-CN", result.tag!!.normalized)
    }

    /** 非法：空白标签判 invalid。 */
    @Test
    fun blankInvalid() {
        val result = Tag.parse("")
        assertEquals(TagStatus.INVALID, result.status)
        assertNull(result.tag)
    }

    /** 非法：主语言含数字判 invalid。 */
    @Test
    fun digitInPrimaryInvalid() {
        val result = Tag.parse("zh2-CN")
        assertEquals(TagStatus.INVALID, result.status)
    }

    /** 非法：主语言四字母超长判 invalid。 */
    @Test
    fun primaryTooLongInvalid() {
        val result = Tag.parse("engl")
        assertEquals(TagStatus.INVALID, result.status)
    }

    /** 非法：三段里区域子段长度不对判 invalid。 */
    @Test
    fun badRegionLengthInvalid() {
        val result = Tag.parse("zh-Hans-USA")
        assertEquals(TagStatus.INVALID, result.status)
    }

    /** 非法：超过三个子段判 invalid。 */
    @Test
    fun tooManyPartsInvalid() {
        val result = Tag.parse("zh-Hans-CN-x-extra")
        assertEquals(TagStatus.INVALID, result.status)
    }

    /** 正常：规范化全等命中 EXACT 层级。 */
    @Test
    fun exactMatchTier() {
        val available = listOf(Tag.parse("zh-CN").tag!!)
        val result = Matcher.match(Tag.parse("zh-cn").tag!!, available, default = null)
        assertEquals(MatchTier.EXACT, result.tier)
        assertEquals("zh-CN", result.chosen!!.normalized)
    }

    /** 边界：区域不同但主语言相同命中 PRIMARY 层级。 */
    @Test
    fun primaryMatchTier() {
        val available = listOf(Tag.parse("zh-CN").tag!!)
        val result = Matcher.match(Tag.parse("zh-TW").tag!!, available, default = null)
        assertEquals(MatchTier.PRIMARY, result.tier)
        assertEquals("zh-CN", result.chosen!!.normalized)
    }

    /** 边界：精确与主语言都不中，回落 DEFAULT 层级。 */
    @Test
    fun defaultTierWhenNoMatch() {
        val available = listOf(Tag.parse("fr-FR").tag!!)
        val fallback = Tag.parse("en").tag!!
        val result = Matcher.match(Tag.parse("de").tag!!, available, default = fallback)
        assertEquals(MatchTier.DEFAULT, result.tier)
        assertEquals("en", result.chosen!!.normalized)
    }

    /** 非法：解析失败的用户标签直接走默认；无默认且无可用项标 FALLBACK，chosen 为 null。 */
    @Test
    fun fallbackWhenNothingAvailable() {
        val noDefault = Matcher.match(null, emptyList(), default = null)
        assertEquals(MatchTier.FALLBACK, noDefault.tier)
        assertNull(noDefault.chosen)
        val withDefault = Matcher.match(null, emptyList(), default = Tag.parse("en").tag!!)
        assertEquals(MatchTier.DEFAULT, withDefault.tier)
    }

    /** 统计：解析合法/非法并入分布，fallback 单独计数；空基线占比不除零。 */
    @Test
    fun profilerAccumulates() {
        val profiler = LangProfiler()
        profiler.recordParse(Tag.parse("zh-CN"))
        profiler.recordParse(Tag.parse("zh-TW"))
        profiler.recordParse(Tag.parse("!!"))
        profiler.recordMatch(Matcher.match(null, emptyList(), default = null))
        val stats = profiler.snapshot()
        assertEquals(3L, stats.parsed)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.fallback)
        assertEquals(1, stats.distinctLanguages)
        assertEquals(2L, stats.distribution["zh"])
        assertEquals(0.0, LangStats.Empty.invalidRatio, 1e-9)
        assertTrue(stats.invalidRatio > 0.0)
    }
}
