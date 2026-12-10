package io.legado.app.core.a2.pinyin2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pinyin2 三件（Syllable / Convert / PinyinStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：合法拼合判 valid；非法组合标 invalid 不猜读音；声调越界
 * 钳回 [0,4] 标 clamped；多音字取首选标 polyphone；表外汉字原样回落标 unmapped；
 * 非汉字透传不计 unmapped；空串返空；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Pinyin2Test {

    /** 正常：常用字落到首选读音，非多音字。 */
    @Test
    fun commonCharMapsToPreferredReading() {
        val result = PinyinConverter.convert("大")
        val entry = result.entries.single()
        assertEquals("da", entry.pinyin)
        assertFalse(entry.polyphone)
        assertFalse(entry.unmapped)
    }

    /** 正常：多音字取首选读音并打 polyphone 标记。 */
    @Test
    fun polyphoneKeepsPreferredReading() {
        val result = PinyinConverter.convert("行")
        val entry = result.entries.single()
        assertEquals("xing", entry.pinyin)
        assertTrue(entry.polyphone)
        assertFalse(entry.unmapped)
    }

    /** 边界：空串返回空结果，不产占位音节。 */
    @Test
    fun emptyStringReturnsEmptyResult() {
        val result = PinyinConverter.convert("")
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.charCount)
        assertEquals(0, result.syllableCount)
    }

    /** 边界：非汉字字符透传原样，不计 unmapped。 */
    @Test
    fun nonCjkPassesThroughUnmappedOff() {
        val result = PinyinConverter.convert("A，.")
        assertEquals(3, result.entries.size)
        assertTrue(result.entries.all { !it.unmapped && !it.polyphone })
        assertEquals("A", result.entries[0].pinyin)
    }

    /** 非法（表外）：CJK 生僻字查无读音，原样回落并标 unmapped。 */
    @Test
    fun unmappedCjkCharPreservedAndMarked() {
        val result = PinyinConverter.convert("龘")
        val entry = result.entries.single()
        assertTrue(entry.unmapped)
        assertEquals("龘", entry.pinyin)
    }

    /** 正常：整串逐字顺序与原串一致。 */
    @Test
    fun multiCharOrderPreserved() {
        val result = PinyinConverter.convert("山水")
        assertEquals(listOf("shan", "shui"), result.entries.map { it.pinyin })
    }

    /** 边界：音节位只计真正落到拼音的字，表外与透传不占音节。 */
    @Test
    fun syllableCountCountsMappedOnly() {
        val result = PinyinConverter.convert("大龘A")
        assertEquals(3, result.charCount)
        assertEquals(1, result.syllableCount)
    }

    /** 正常：合法声母韵母拼合判 valid。 */
    @Test
    fun validOnsetFinalComboIsValid() {
        val outcome = SyllableValidator.validate("zh", "ang", 1)
        assertTrue(outcome.valid)
        assertFalse(outcome.invalid)
        assertEquals(1, outcome.tone)
    }

    /** 非法：声母韵母拼合规则不兼容（k 不接 i 韵），标 invalid。 */
    @Test
    fun incompatibleComboIsInvalid() {
        val outcome = SyllableValidator.validate("k", "i", 3)
        assertFalse(outcome.valid)
        assertTrue(outcome.invalid)
    }

    /** 非法：韵母不在本表，标 invalid。 */
    @Test
    fun unknownFinalIsInvalid() {
        val outcome = SyllableValidator.validate("b", "xyz", 2)
        assertTrue(outcome.invalid)
    }

    /** 边界：声调低于 0 钳到 0，标 clamped。 */
    @Test
    fun negativeToneClampedToZero() {
        val outcome = SyllableValidator.validate("b", "a", -2)
        assertEquals(0, outcome.tone)
        assertTrue(outcome.clamped)
    }

    /** 边界：声调高于 4 钳到 4，标 clamped。 */
    @Test
    fun overflowToneClampedToFour() {
        val outcome = SyllableValidator.validate("b", "a", 9)
        assertEquals(4, outcome.tone)
        assertTrue(outcome.clamped)
    }

    /** 正常：带尾调数字的拼音串解析为合法音节。 */
    @Test
    fun parsePinyinWithToneDigit() {
        val outcome = SyllableValidator.parse("zhong1")
        assertTrue(outcome.valid)
        assertEquals(1, outcome.tone)
    }

    /** 非法：解析出的拼合不兼容，标 invalid。 */
    @Test
    fun parseIllegalSyllableIsInvalid() {
        val outcome = SyllableValidator.parse("ki3")
        assertTrue(outcome.invalid)
    }

    /** 边界：空串解析判 invalid，不抛异常。 */
    @Test
    fun parseEmptyStringIsInvalid() {
        val outcome = SyllableValidator.parse("")
        assertTrue(outcome.invalid)
        assertEquals(0, outcome.tone)
    }

    /** 对账：统计器计入转换轮次、polyphone、unmapped、invalid、clamped 与音节摊算。 */
    @Test
    fun statsCountEachBreakdown() {
        val recorder = PinyinStatsRecorder()
        recorder.recordConvert(PinyinConverter.convert("大行龘"))
        recorder.recordSyllable(SyllableValidator.validate("k", "i", 3))
        recorder.recordSyllable(SyllableValidator.validate("b", "a", -1))
        val stats = recorder.snapshot()
        assertEquals(1L, stats.convertCount)
        assertEquals(1L, stats.polyphoneCount)
        assertEquals(1L, stats.unmappedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(3L, stats.totalChars)
        assertEquals(2L, stats.totalSyllables)
    }

    /** 兜底：空基线各项归零、均值为 0。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = PinyinStatsRecorder().snapshot()
        assertEquals(PinyinStats.Empty, stats)
        assertEquals(0.0, stats.avgSyllablesPerChar, 1e-9)
    }
}
