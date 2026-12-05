package io.legado.app.core.a2.syllable2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * syllable2 四件（Model / SyllableRules2 / SyllableCore2 / Syllable2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：元音簇成节；静音 e 脱落元音峰但拼写保留；
 * VCV 归后、VCCV 前后各一；词尾 le 收口；成音节辅音救节；超长词夹取；
 * 空串 / 非字母 / 无元音判非法。
 */
class Syllable2Test {

    /** 正例：banana 三峰，单辅音各归后一峰 → ba·na·na，PLAIN。 */
    @Test
    fun plainBananaThreeSyllables() {
        val out = SyllableCore2.split("banana")
        assertEquals(listOf("ba", "na", "na"), out.syllables)
        assertEquals(3, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：apple 双 p 前后各一，词尾 le 收口 → ap·ple，PLAIN。 */
    @Test
    fun plainAppleLeSuffix() {
        val out = SyllableCore2.split("apple")
        assertEquals(listOf("ap", "ple"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：table 词尾辅音 + le → ta·ble，PLAIN。 */
    @Test
    fun plainTableLeSuffix() {
        val out = SyllableCore2.split("table")
        assertEquals(listOf("ta", "ble"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：people 元音簇 eo 共峰，le 收口 → peo·ple，PLAIN。 */
    @Test
    fun plainPeopleVowelCluster() {
        val out = SyllableCore2.split("people")
        assertEquals(listOf("peo", "ple"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：button 双 t 前后各一 → but·ton，PLAIN。 */
    @Test
    fun plainButtonDoubleConsonant() {
        val out = SyllableCore2.split("button")
        assertEquals(listOf("but", "ton"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：单峰短词整词一节 → cat，PLAIN。 */
    @Test
    fun plainSingleSyllableCat() {
        val out = SyllableCore2.split("cat")
        assertEquals(listOf("cat"), out.syllables)
        assertEquals(1, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 边界：静音 e 退出元音峰，拼写保留，整词一节 → cake。 */
    @Test
    fun silentERetainedInSpelling() {
        val out = SyllableCore2.split("cake")
        assertEquals(listOf("cake"), out.syllables)
        assertEquals(1, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 正例：相邻元音并入同一簇 → rain 一节，PLAIN。 */
    @Test
    fun vowelClusterRain() {
        val out = SyllableCore2.split("rain")
        assertEquals(listOf("rain"), out.syllables)
        assertEquals(1, out.count)
        assertEquals(SyllMark2.PLAIN, out.mark)
    }

    /** 推定：词中 y 作元音峰 → hap·py，ASSUMED。 */
    @Test
    fun assumedYAsVowelHappy() {
        val out = SyllableCore2.split("happy")
        assertEquals(listOf("hap", "py"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.ASSUMED, out.mark)
    }

    /** 推定：词尾成音节辅音 m 无元音峰救节 → pris·m，ASSUMED。 */
    @Test
    fun assumedSyllabicConsonantPrism() {
        val out = SyllableCore2.split("prism")
        assertEquals(listOf("pris", "m"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.ASSUMED, out.mark)
    }

    /** 边界：超长词前缀夹取到 5 字符，回执 CLAMPED 且留痕。 */
    @Test
    fun clampedOverlongWordPrefix() {
        val out = SyllableCore2.split("banana", maxLength = 5)
        assertEquals(listOf("ba", "nan"), out.syllables)
        assertEquals(2, out.count)
        assertEquals(SyllMark2.CLAMPED, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：空串回执空音节，INVALID。 */
    @Test
    fun invalidBlankWord() {
        val out = SyllableCore2.split("   ")
        assertEquals(emptyList<String>(), out.syllables)
        assertEquals(0, out.count)
        assertEquals(SyllMark2.INVALID, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：含数字 / 非字母字符，INVALID。 */
    @Test
    fun invalidNonLetterChar() {
        val out = SyllableCore2.split("cat123")
        assertEquals(emptyList<String>(), out.syllables)
        assertEquals(SyllMark2.INVALID, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：整词无可识别元音，INVALID。 */
    @Test
    fun invalidNoVowel() {
        val out = SyllableCore2.split("bcdf")
        assertEquals(emptyList<String>(), out.syllables)
        assertEquals(SyllMark2.INVALID, out.mark)
        assertNotNull(out.issue)
    }

    /** 统计：直出 / 推定 / 夹取 / 非法四条支路分项对账；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = Syllable2Stats2Recorder()
        recorder.record(SyllableCore2.split("banana"))
        recorder.record(SyllableCore2.split("happy"))
        recorder.record(SyllableCore2.split(""))
        recorder.record(SyllableCore2.split("banana", maxLength = 5))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.splitCount)
        assertEquals(7, stats.syllableTotal)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, Syllable2Stats2.Empty.rounds)
        assertEquals(0, Syllable2Stats2.Empty.syllableTotal)
    }
}
