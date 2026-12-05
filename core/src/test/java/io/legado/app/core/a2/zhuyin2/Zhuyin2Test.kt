package io.legado.app.core.a2.zhuyin2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * zhuyin2 三件（ZhuTable2 / ZhuMapper2 / ZhuStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：双向表内命中 PLAIN；声调缺失挂 ASSUMED；越界数字钳到
 * 边界标 CLAMPED；表外组合标 INVALID 不猜读音；调号缀在注音符号之后；一声不标；
 * 双向往返一致；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Zhuyin2Test {

    /** 正常：拼音三声映射到注音，调号 ˇ 缀在符号后。 */
    @Test
    fun pinyinToZhuyinPlain() {
        val pair = ZhuMapper2.toZhuyin("ni", 3)
        assertEquals("ㄋㄧ", pair.zhuyin)
        assertEquals("ㄋㄧˇ", pair.mapped)
        assertEquals(3, pair.tone)
        assertEquals(ZhuMark2.PLAIN, pair.mark)
    }

    /** 正常：二声调号 ˊ 落位。 */
    @Test
    fun pinyinToZhuyinSecondTone() {
        val pair = ZhuMapper2.toZhuyin("guo", 2)
        assertEquals("ㄍㄨㄛˊ", pair.mapped)
    }

    /** 正常：轻声调号 · 缀在符号后。 */
    @Test
    fun pinyinToZhuyinNeutral() {
        val pair = ZhuMapper2.toZhuyin("ma", 0)
        assertEquals("ㄇㄚ·", pair.mapped)
        assertEquals(0, pair.tone)
    }

    /** 正常：零声母音节命中表内。 */
    @Test
    fun zeroOnsetMapping() {
        val pair = ZhuMapper2.toZhuyin("ye", 4)
        assertEquals("ㄧㄝˋ", pair.mapped)
    }

    /** 正常：注音反查拼音，尾调数字回写。 */
    @Test
    fun reverseZhuyinToPinyin() {
        val pair = ZhuMapper2.toPinyin("ㄋㄧˇ")
        assertEquals("ni", pair.pinyin)
        assertEquals("ni3", pair.mapped)
        assertEquals(3, pair.tone)
        assertEquals(ZhuMark2.PLAIN, pair.mark)
    }

    /** 正常：轻声注音反查补 0。 */
    @Test
    fun reverseNeutral() {
        val pair = ZhuMapper2.toPinyin("ㄇㄚ·")
        assertEquals("ma0", pair.mapped)
        assertEquals(0, pair.tone)
    }

    /** 往返：注音 → 拼音 → 注音结果一致。 */
    @Test
    fun reverseRoundTrip() {
        val pinyin = ZhuMapper2.toPinyin("ㄏㄠˇ")
        assertEquals("hao3", pinyin.mapped)
        val back = ZhuMapper2.toZhuyin("hao", 3)
        assertEquals("ㄏㄠˇ", back.mapped)
    }

    /** 推定：拼音缺声调，按缺失挂接，不标调号。 */
    @Test
    fun missingToneAssumed() {
        val pair = ZhuMapper2.toZhuyin("ma", -1)
        assertEquals(ZhuMark2.ASSUMED, pair.mark)
        assertEquals("ㄇㄚ", pair.mapped)
        assertEquals(-1, pair.tone)
    }

    /** 推定：注音未带调号反查，记 ASSUMED。 */
    @Test
    fun reverseMissingAssumed() {
        val pair = ZhuMapper2.toPinyin("ㄇㄚ")
        assertEquals(ZhuMark2.ASSUMED, pair.mark)
        assertEquals("ma", pair.mapped)
    }

    /** 非法：拼合不上的注音组合与表外拼音音节均判 INVALID。 */
    @Test
    fun invalidComboInvalid() {
        val reverse = ZhuMapper2.toPinyin("ㄅㄩ")
        assertEquals(ZhuMark2.INVALID, reverse.mark)
        assertTrue(reverse.zhuyin.isNotEmpty())
        val forward = ZhuMapper2.toZhuyin("biu", 1)
        assertEquals(ZhuMark2.INVALID, forward.mark)
        assertEquals("biu", forward.mapped)
    }

    /** 钳制：声调数字高于 4 钳到 4，标 CLAMPED。 */
    @Test
    fun overflowToneClamped() {
        val pair = ZhuMapper2.toZhuyin("ma", 9)
        assertEquals(4, pair.tone)
        assertEquals(ZhuMark2.CLAMPED, pair.mark)
        assertEquals("ㄇㄚˋ", pair.mapped)
    }

    /** 边界：整串拼音 → 注音，顺序与原串一致。 */
    @Test
    fun sentenceMappingOrder() {
        val result = ZhuMapper2.mapSentence("ni3 hao3", toZhuyin = true)
        assertEquals(listOf("ㄋㄧˇ", "ㄏㄠˇ"), result.pairs.map { it.mapped })
        assertEquals(2, result.pairCount)
    }

    /** 边界：整串注音 → 拼音，尾调数字回写。 */
    @Test
    fun reverseSentence() {
        val result = ZhuMapper2.mapSentence("ㄋㄧˇ ㄏㄠˇ", toZhuyin = false)
        assertEquals(listOf("ni3", "hao3"), result.pairs.map { it.mapped })
    }

    /** 边界：一声不标调号，缀符为空。 */
    @Test
    fun firstToneNoMark() {
        val pair = ZhuMapper2.toZhuyin("ma", 1)
        assertEquals("ㄇㄚ", pair.mapped)
        assertFalse(pair.mapped.endsWith("ˊ"))
    }

    /** 对账：统计器计入轮次、条目与三态分桶；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = ZhuStats2Recorder()
        recorder.recordResult(ZhuMapper2.mapSentence("ni3 hao3", toZhuyin = true))
        recorder.recordResult(ZhuMapper2.mapSentence("ma", toZhuyin = true))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.mapCount)
        assertEquals(3L, stats.pairCount)
        assertEquals(2L, stats.plainCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(0L, stats.invalidCount)
        assertEquals(0L, stats.clampedCount)
        assertEquals(ZhuStats2.Empty, ZhuStats2Recorder().snapshot())
    }
}
