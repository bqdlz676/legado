package io.legado.app.core.a2.tone2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tone2 三件（Transcriptor2 / ToneKernel2 / ToneStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：数字 / 调号双向互转；上声叠用、一、不变调如实标注；
 * 缺失声调标 ASSUMED 不猜实调；越界数字钳到 4 标 CLAMPED；非法字符标 INVALID；
 * 轻声不标调号；空串返空；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Tone2Test {

    /** 正常：数字标法解析为三声，符号标法落位 a。 */
    @Test
    fun digitTonePlain() {
        val reading = ToneKernel2.annotate("hao3").readings.single()
        assertEquals("hao", reading.base)
        assertEquals(3, reading.originalTone)
        assertEquals(3, reading.tone)
        assertEquals("hao3", reading.digitForm)
        assertEquals("hǎo", reading.diacriticForm)
        assertEquals(ToneMark2.PLAIN, reading.mark)
    }

    /** 正常：轻声补 0，符号标法不标调号。 */
    @Test
    fun explicitNeutral() {
        val reading = ToneKernel2.annotate("ma0").readings.single()
        assertEquals(0, reading.tone)
        assertEquals("ma0", reading.digitForm)
        assertEquals("ma", reading.diacriticForm)
        assertEquals(ToneMark2.PLAIN, reading.mark)
    }

    /** 正常：符号标法反解出字母体与三声，再回写数字标法。 */
    @Test
    fun diacriticDecode() {
        val reading = ToneKernel2.annotate("hǎo").readings.single()
        assertEquals("hao", reading.base)
        assertEquals(3, reading.tone)
        assertEquals("hao3", reading.digitForm)
    }

    /** 正常：调号优先落 o（o 先于 u）。 */
    @Test
    fun diacriticVowelPriority() {
        val reading = ToneKernel2.annotate("guo2").readings.single()
        assertEquals("guó", reading.diacriticForm)
    }

    /** 变调：上声 + 上声，首字变二声并标 sandhi。 */
    @Test
    fun sandhiThirdToSecond() {
        val result = ToneKernel2.annotate("ni3 hao3")
        val first = result.readings[0]
        assertEquals(2, first.tone)
        assertTrue(first.sandhi)
        assertEquals("ni2", first.digitForm)
        assertEquals("ní", first.diacriticForm)
        assertEquals(3, result.readings[1].tone)
        assertFalse(result.readings[1].sandhi)
        assertEquals(1, result.sandhiCount)
    }

    /** 变调：「一」遇四声变二声。 */
    @Test
    fun yiBeforeFourthToSecond() {
        val reading = ToneKernel2.annotate("yi4 ge4").readings[0]
        assertEquals(2, reading.tone)
        assertTrue(reading.sandhi)
        assertEquals("yí", reading.diacriticForm)
    }

    /** 变调：「不」遇四声变二声。 */
    @Test
    fun buBeforeFourthToSecond() {
        val reading = ToneKernel2.annotate("bu4 qu4").readings[0]
        assertEquals(2, reading.tone)
        assertTrue(reading.sandhi)
        assertEquals("bú", reading.diacriticForm)
    }

    /** 变调：「一」遇非四声变四声。 */
    @Test
    fun yiBeforeLevelToFourth() {
        val reading = ToneKernel2.annotate("yi1 tian1").readings[0]
        assertEquals(4, reading.tone)
        assertTrue(reading.sandhi)
        assertEquals("yì", reading.diacriticForm)
    }

    /** 推定：未带声调标 ASSUMED，原始声调记 -1，不补实调值。 */
    @Test
    fun missingToneAssumed() {
        val reading = ToneKernel2.annotate("hao").readings.single()
        assertEquals(-1, reading.originalTone)
        assertEquals(-1, reading.tone)
        assertEquals(ToneMark2.ASSUMED, reading.mark)
        assertEquals("hao", reading.digitForm)
        assertEquals("hao", reading.diacriticForm)
    }

    /** 钳制：声调数字高于 4 钳到 4，标 CLAMPED。 */
    @Test
    fun overflowDigitClamped() {
        val reading = ToneKernel2.annotate("hao9").readings.single()
        assertEquals(4, reading.tone)
        assertEquals(ToneMark2.CLAMPED, reading.mark)
        assertEquals("hao4", reading.digitForm)
    }

    /** 边界：空串返回空结果，不产占位回执。 */
    @Test
    fun emptyStringReturnsEmpty() {
        val result = ToneKernel2.annotate("")
        assertTrue(result.readings.isEmpty())
        assertEquals(0, result.readingCount)
        assertEquals(0, result.assumedCount)
    }

    /** 边界：空白分隔音节，顺序与原串一致。 */
    @Test
    fun whitespaceSplitOrder() {
        val result = ToneKernel2.annotate("hao3 ma0")
        assertEquals(listOf("hao3", "ma0"), result.readings.map { it.digitForm })
    }

    /** 边界：轻声符号标法为原元音，不加调号。 */
    @Test
    fun neutralDiacriticPlainVowel() {
        val reading = ToneKernel2.annotate("ma0").readings.single()
        assertEquals("ma", reading.diacriticForm)
    }

    /** 非法：字母体含非拼音字符，标 INVALID，不渲染调号推定。 */
    @Test
    fun illegalLetterInvalid() {
        val reading = ToneKernel2.annotate("h@o3").readings.single()
        assertEquals(ToneMark2.INVALID, reading.mark)
        assertEquals("h@o", reading.base)
    }

    /** 对账：统计器计入轮次、三态分桶、轻声与变调；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = ToneStats2Recorder()
        recorder.recordResult(ToneKernel2.annotate("ni3 hao3"))
        recorder.recordResult(ToneKernel2.annotate("hao"))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.annotateCount)
        assertEquals(2L, stats.plainCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(1L, stats.sandhiCount)
        assertEquals(0L, stats.invalidCount)
        assertEquals(0L, stats.clampedCount)
        assertEquals(ToneStats2.Empty, ToneStats2Recorder().snapshot())
    }
}
