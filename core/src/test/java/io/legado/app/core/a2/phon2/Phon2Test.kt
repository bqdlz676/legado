package io.legado.app.core.a2.phon2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * phon2 三件（Normalizer2 / Splitter2 / PhonStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：最长前缀命中 PLAIN；j/q/x/y 后 u 推定 ü 标 ASSUMED；
 * 缺字母体的数字占位标 CLAMPED；拼不上的字符落 INVALID 不猜读音；隔音符强制前界；
 * v 确定性转写 ü；空串返空；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Phon2Test {

    /** 正常：单音节命中，声母韵母拆对，PLAIN。 */
    @Test
    fun singleSyllablePlain() {
        val result = Splitter2.split("zhong")
        val syllable = result.syllables.single()
        assertEquals("zh", syllable.onset)
        assertEquals("ong", syllable.final)
        assertEquals("zhong", syllable.normalized)
        assertEquals(PhonMark2.PLAIN, syllable.mark)
        assertFalse(syllable.vowelInferred)
    }

    /** 正常：连续串按最长前缀切成两个音节，顺序不变。 */
    @Test
    fun twoSyllablesGreedy() {
        val result = Splitter2.split("zhongguo")
        assertEquals(listOf("zhong", "guo"), result.syllables.map { it.normalized })
        assertEquals(2, result.segmentCount)
    }

    /** 正常：隔音符强制前界，后一音节记 afterApostrophe。 */
    @Test
    fun apostropheForcesBoundary() {
        val result = Splitter2.split("xi'an")
        assertEquals(listOf("xi", "an"), result.syllables.map { it.normalized })
        assertEquals(1, result.apostropheCount)
        assertFalse(result.syllables[0].afterApostrophe)
        assertTrue(result.syllables[1].afterApostrophe)
    }

    /** 正常：v 确定性转写 ü，不记推定。 */
    @Test
    fun vNormalizedToUmlaut() {
        val result = Splitter2.split("nv")
        val syllable = result.syllables.single()
        assertEquals("nü", syllable.normalized)
        assertEquals(PhonMark2.PLAIN, syllable.mark)
        assertFalse(syllable.vowelInferred)
    }

    /** 推定：j 后书写 u 按 ü 推定归一，标 ASSUMED。 */
    @Test
    fun uAfterJInferredUmlaut() {
        val result = Splitter2.split("ju")
        val syllable = result.syllables.single()
        assertEquals("jü", syllable.normalized)
        assertEquals(PhonMark2.ASSUMED, syllable.mark)
        assertTrue(syllable.vowelInferred)
        assertEquals(1, result.inferredCount)
    }

    /** 正常：字面 ü 原样保留，判 PLAIN。 */
    @Test
    fun literalUmlautKept() {
        val result = Splitter2.split("nü")
        assertEquals("nü", result.syllables.single().normalized)
        assertEquals(PhonMark2.PLAIN, result.syllables.single().mark)
    }

    /** 正常：翘舌声母 sh 与韵母 ui 正确拆分。 */
    @Test
    fun onsetFinalDecompose() {
        val result = Splitter2.split("shui")
        val syllable = result.syllables.single()
        assertEquals("sh", syllable.onset)
        assertEquals("ui", syllable.final)
    }

    /** 边界：空串返回空结果，不产占位音节。 */
    @Test
    fun emptyStringReturnsEmpty() {
        val result = Splitter2.split("")
        assertTrue(result.syllables.isEmpty())
        assertEquals(0, result.segmentCount)
        assertEquals(0, result.invalidCount)
    }

    /** 边界：尾调数字保留在 raw，不参与字母体匹配。 */
    @Test
    fun trailingDigitRetainedInRaw() {
        val result = Splitter2.split("zhong1")
        val syllable = result.syllables.single()
        assertEquals("zhong1", syllable.raw)
        assertEquals("zhong", syllable.normalized)
    }

    /** 边界：大小写不敏感，归一到小写。 */
    @Test
    fun caseInsensitive() {
        val result = Splitter2.split("ZHONG")
        assertEquals("zhong", result.syllables.single().normalized)
    }

    /** 边界：首尾空白剥离后再切分。 */
    @Test
    fun whitespaceTrimmed() {
        val result = Splitter2.split("  ma  ")
        assertEquals("ma", result.syllables.single().normalized)
    }

    /** 边界：纯隔音符只记边界，不产音节。 */
    @Test
    fun apostropheOnlyCountsBoundary() {
        val result = Splitter2.split("'")
        assertTrue(result.syllables.isEmpty())
        assertEquals(1, result.apostropheCount)
    }

    /** 钳制：只有尾调数字、缺字母体，数字占位标 CLAMPED。 */
    @Test
    fun digitOnlyClamped() {
        val result = Splitter2.split("3")
        val syllable = result.syllables.single()
        assertEquals(PhonMark2.CLAMPED, syllable.mark)
        assertEquals("3", syllable.raw)
    }

    /** 非法：拼不上的起首字符落 INVALID，后续合法音节照常命中。 */
    @Test
    fun unknownLettersInvalidThenRecover() {
        val result = Splitter2.split("kxi")
        assertEquals(2, result.syllables.size)
        assertEquals(PhonMark2.INVALID, result.syllables[0].mark)
        assertEquals("k", result.syllables[0].raw)
        assertEquals("xi", result.syllables[1].normalized)
        assertEquals(PhonMark2.PLAIN, result.syllables[1].mark)
        assertEquals(1, result.invalidCount)
    }

    /** 对账：统计器计入轮次、音节、非法、隔音符、推定与钳制；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = PhonStats2Recorder()
        recorder.recordSplit(Splitter2.split("xi'an ju"))
        recorder.recordSplit(Splitter2.split("3"))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.splitCount)
        assertEquals(4L, stats.syllableCount)
        assertEquals(1L, stats.apostropheCount)
        assertEquals(1L, stats.inferredCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(PhonStats2.Empty, PhonStats2Recorder().snapshot())
    }
}
