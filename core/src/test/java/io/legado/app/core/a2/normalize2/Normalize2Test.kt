package io.legado.app.core.a2.normalize2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * normalize2 三件（Width / Kana / NormStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：半全角仅映射 ASCII 可打印区段，区间外原样；方向码无法
 * 识别判 invalid 原串回落；假名罗马字按五十音互转，促音双写辅音、长音重复元音；
 * 表外字符单列 unmapped；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Normalize2Test {

    /** 正常：半角字母转全角。 */
    @Test
    fun halfToFullAsciiLetter() {
        val outcome = WidthNormalizer.convert("A", WidthDirection.HALF_TO_FULL)
        assertEquals("Ａ", outcome.text)
        assertFalse(outcome.invalid)
    }

    /** 正常：半角空格单独对到全角空格。 */
    @Test
    fun halfSpaceToFullSpace() {
        val outcome = WidthNormalizer.convert(" ", WidthDirection.HALF_TO_FULL)
        assertEquals("　", outcome.text)
    }

    /** 正常：全角字母转回半角。 */
    @Test
    fun fullToHalfAsciiLetter() {
        val outcome = WidthNormalizer.convert("Ａ", WidthDirection.FULL_TO_HALF)
        assertEquals("A", outcome.text)
    }

    /** 正常：全角空格转回半角空格。 */
    @Test
    fun fullSpaceToHalfSpace() {
        val outcome = WidthNormalizer.convert("　", WidthDirection.FULL_TO_HALF)
        assertEquals(" ", outcome.text)
    }

    /** 边界：ASCII 区段外字符原样透传，不做映射。 */
    @Test
    fun outsideAsciiRangePassesThrough() {
        val outcome = WidthNormalizer.convert("中文Ａ", WidthDirection.HALF_TO_FULL)
        assertEquals("中文Ａ", outcome.text)
    }

    /** 非法：方向码无法识别，判 invalid，原串回落。 */
    @Test
    fun unknownDirectionCodeIsInvalid() {
        val outcome = WidthNormalizer.convert("A", "sideways")
        assertEquals("A", outcome.text)
        assertTrue(outcome.invalid)
    }

    /** 正常：平假名转罗马字。 */
    @Test
    fun hiraganaToRomaji() {
        val outcome = KanaConverter.toRomaji("か")
        assertEquals("ka", outcome.text)
        assertTrue(outcome.unmapped.isEmpty())
    }

    /** 正常：促音在下一辅音双写（きっと → kitto）。 */
    @Test
    fun sokuonDoublesNextConsonant() {
        val outcome = KanaConverter.toRomaji("きっと")
        assertEquals("kitto", outcome.text)
    }

    /** 正常：长音符号重复前一个元音（コーヒー → koohii）。 */
    @Test
    fun choonpuRepeatsPreviousVowel() {
        val outcome = KanaConverter.toRomaji("コーヒー")
        assertEquals("koohii", outcome.text)
    }

    /** 正常：罗马字转平假名与片假名两文种分流。 */
    @Test
    fun romajiToKanaBothScripts() {
        assertEquals("か", KanaConverter.toKana("ka", KanaScript.HIRAGANA).text)
        assertEquals("カ", KanaConverter.toKana("ka", KanaScript.KATAKANA).text)
    }

    /** 正常：罗马字促音转回促音符号（kitto → きっと）。 */
    @Test
    fun romajiGeminateBackToSokuon() {
        val outcome = KanaConverter.toKana("kitto", KanaScript.HIRAGANA)
        assertEquals("きっと", outcome.text)
    }

    /** 边界：表外字符进入 unmapped 列表，不并入转换结果。 */
    @Test
    fun unmappedCharListedSeparately() {
        val outcome = KanaConverter.toRomaji("あx")
        assertEquals("a", outcome.text)
        assertEquals(listOf('x'), outcome.unmapped)
    }

    /** 对账：统计器计入各向次数、unmapped 与 invalid。 */
    @Test
    fun statsCountEachDirection() {
        val recorder = NormStatsRecorder()
        recorder.recordWidth(WidthNormalizer.convert("A", WidthDirection.HALF_TO_FULL), WidthDirection.HALF_TO_FULL)
        recorder.recordWidth(WidthNormalizer.convert("A", "sideways"), null)
        recorder.recordKana(KanaConverter.toRomaji("あx"), toRomaji = true)
        recorder.recordKana(KanaConverter.toKana("ka", KanaScript.KATAKANA), toRomaji = false)
        val stats = recorder.snapshot()
        assertEquals(4L, stats.convertCount)
        assertEquals(1L, stats.halfToFullCount)
        assertEquals(1L, stats.kanaToRomajiCount)
        assertEquals(1L, stats.romajiToKanaCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.unmappedCount)
    }

    /** 兜底：空基线各项归零。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = NormStatsRecorder().snapshot()
        assertEquals(NormStats.Empty, stats)
        assertEquals(0L, stats.convertCount)
    }
}
