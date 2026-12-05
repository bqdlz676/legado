package io.legado.app.core.a2.stem2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * stem2 三件（Model / Stemmer2 / StemStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：前缀 / 后缀长词缀优先剥离、双侧候选得分高于单侧、
 * 词干过短 ASSUMED、超长截断 CLAMPED、空白与非字母 INVALID；统计逐项对账。
 */
class Stem2Test {

    /** 正例：前缀 un 剥离，词干 happy。 */
    @Test
    fun stripPrefixUnhappy() {
        val outcome = Stemmer2.stem("unhappy")
        assertEquals("happy", outcome.chosen?.stem)
        assertEquals("un", outcome.strippedPrefix)
        assertEquals("", outcome.strippedSuffix)
        assertEquals(StemMark2.PLAIN, outcome.mark)
    }

    /** 正例：前缀 dis 剥离，词干 agree。 */
    @Test
    fun stripPrefixDisagree() {
        val outcome = Stemmer2.stem("disagree")
        assertEquals("agree", outcome.chosen?.stem)
        assertEquals("dis", outcome.strippedPrefix)
    }

    /** 正例：后缀 ing 剥离，词干 look。 */
    @Test
    fun stripSuffixLooking() {
        val outcome = Stemmer2.stem("looking")
        assertEquals("look", outcome.chosen?.stem)
        assertEquals("ing", outcome.strippedSuffix)
    }

    /** 正例：后缀 ness 剥离，词干 happy。 */
    @Test
    fun stripSuffixHappiness() {
        val outcome = Stemmer2.stem("happiness")
        assertEquals("happy", outcome.chosen?.stem)
        assertEquals("ness", outcome.strippedSuffix)
    }

    /** 正例：mis + ing 双侧剥离，词干 lead，双侧候选得分最高。 */
    @Test
    fun bothAffixMisleading() {
        val outcome = Stemmer2.stem("misleading")
        assertEquals("lead", outcome.chosen?.stem)
        assertEquals("mis", outcome.strippedPrefix)
        assertEquals("ing", outcome.strippedSuffix)
        assertEquals(26, outcome.chosen?.score)
    }

    /** 边界：un + ness 双侧剥离，词干 happy；长后缀 ness 优先于短后缀。 */
    @Test
    fun bothAffixUnhappiness() {
        val outcome = Stemmer2.stem("unhappiness")
        assertEquals("happy", outcome.chosen?.stem)
        assertEquals("un", outcome.strippedPrefix)
        assertEquals("ness", outcome.strippedSuffix)
    }

    /** 正例：前缀 re 直调剥离，词干 play。 */
    @Test
    fun stripPrefixReplay() {
        val result = Stemmer2.stripPrefix("replay")
        assertTrue(result.hit)
        assertEquals("play", result.stem)
        assertEquals("re", result.affix)
    }

    /** 正例：后缀 ly 直调剥离，词干 slow。 */
    @Test
    fun stripSuffixSlowly() {
        val result = Stemmer2.stripSuffix("slowly")
        assertTrue(result.hit)
        assertEquals("slow", result.stem)
        assertEquals("ly", result.affix)
    }

    /** 对账：候选排序双侧（26 分）排在两个单侧（13 分）之前。 */
    @Test
    fun rankBothAboveSingle() {
        val outcome = Stemmer2.stem("misleading")
        assertEquals(3, outcome.candidates.size)
        assertEquals("lead", outcome.candidates[0].stem)
        assertEquals(26, outcome.candidates[0].score)
        assertTrue(outcome.candidates[1].score < 26)
        assertTrue(outcome.candidates[2].score < 26)
    }

    /** 正例：词缀表外词原样保留，无候选，标 PLAIN。 */
    @Test
    fun unknownWordKeptPlain() {
        val outcome = Stemmer2.stem("zqxf")
        assertNull(outcome.chosen)
        assertTrue(outcome.candidates.isEmpty())
        assertEquals(StemMark2.PLAIN, outcome.mark)
    }

    /** 边界：复数后缀 s 剥离，词干 cat。 */
    @Test
    fun pluralSuffixCats() {
        val outcome = Stemmer2.stem("cats")
        assertEquals("cat", outcome.chosen?.stem)
        assertEquals("s", outcome.strippedSuffix)
    }

    /** 非法边界：命中前缀但剩余词干为空，候选全被过滤，标 ASSUMED 兜底。 */
    @Test
    fun remainderTooShortAssumed() {
        val outcome = Stemmer2.stem("un")
        assertNull(outcome.chosen)
        assertTrue(outcome.candidates.isEmpty())
        assertEquals(StemMark2.ASSUMED, outcome.mark)
    }

    /** 边界：词长超上限截断到 32，标 CLAMPED。 */
    @Test
    fun longWordClamped() {
        val outcome = Stemmer2.stem("a".repeat(40))
        assertEquals(StemMark2.CLAMPED, outcome.mark)
        assertEquals(40, outcome.original.length)
    }

    /** 非法：空白串与含数字 / 符号的词均判 INVALID，不产出候选。 */
    @Test
    fun blankAndDigitInvalid() {
        val blank = Stemmer2.stem("")
        assertEquals(StemMark2.INVALID, blank.mark)
        assertNull(blank.chosen)
        val digit = Stemmer2.stem("run123")
        assertEquals(StemMark2.INVALID, digit.mark)
        assertNull(digit.chosen)
    }

    /** 对账：PLAIN / ASSUMED / INVALID 分流计数；空基线各项归零、均值 0.0。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = StemStats2Recorder()
        recorder.record(Stemmer2.stem("happy"))
        recorder.record(Stemmer2.stem("un"))
        recorder.record(Stemmer2.stem("run123"))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.rounds)
        assertEquals(1L, stats.plainCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(StemStats2.Empty, StemStats2Recorder().snapshot())
        assertTrue(StemStats2Recorder().snapshot().avgStemLen == 0.0)
    }
}
