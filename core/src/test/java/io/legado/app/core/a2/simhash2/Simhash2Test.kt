package io.legado.app.core.a2.simhash2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 指纹与相似判定单测：锁定分词口径、指纹稳定性、空输入留标、阈值边界单独计数、
 * 统计对账与空集归零。纯 JVM，仅 junit 与同包类型。
 */
class Simhash2Test {

    @Test
    fun `identical text yields zero distance and similar`() {
        // 断言①：同一文本两次指纹一致，距离 0，判相似。
        val a = Fingerprinter.fingerprint("史记是我国第一部纪传体通史")
        val b = Fingerprinter.fingerprint("史记是我国第一部纪传体通史")
        assertEquals(a.fingerprint, b.fingerprint)
        val result = Similar.compare(a.fingerprint, b.fingerprint)
        assertEquals(0, result.distance)
        assertTrue(result.similar)
        assertFalse(result.boundary)
    }

    @Test
    fun `empty string is empty input with zero fingerprint`() {
        // 断言②：空串判 emptyInput，指纹约定为 0L。
        val result = Fingerprinter.fingerprint("")
        assertTrue(result.emptyInput)
        assertEquals(0L, result.fingerprint)
    }

    @Test
    fun `whitespace only is empty input`() {
        // 断言③：纯空白不产生任何分词，判 emptyInput。
        val result = Fingerprinter.fingerprint("  　\t ")
        assertTrue(result.emptyInput)
        assertEquals(0L, result.fingerprint)
    }

    @Test
    fun `single cjk char forms no bigram and is empty input`() {
        // 断言④：单字切不出二元组，也无英文词，按无有效分词判 emptyInput。
        val result = Fingerprinter.fingerprint("春")
        assertTrue(result.emptyInput)
    }

    @Test
    fun `cjk bigrams are tokenized`() {
        // 断言⑤：中文连续段按相邻二元组切分，顺序贴合原文。
        val tokens = Fingerprinter.tokenize("春秋")
        assertEquals(listOf("春秋"), tokens)
        val three = Fingerprinter.tokenize("左传")
        assertEquals(listOf("左传"), three)
    }

    @Test
    fun `english words are lowercased tokens`() {
        // 断言⑥：英文连续段收成一个单词并折小写；大小写差异不另立词形。
        val tokens = Fingerprinter.tokenize("Spring Spring")
        assertEquals(listOf("spring", "spring"), tokens)
    }

    @Test
    fun `mixed cjk and latin tokenized together`() {
        // 断言⑦：中英混排时两条分词通道各自生效，数字标点不入词。
        val tokens = Fingerprinter.tokenize("史记 Chapter 123 目录")
        assertTrue(tokens.contains("chapter"))
        assertTrue(tokens.contains("史记"))
        assertFalse(tokens.any { it == "123" })
    }

    @Test
    fun `distance exactly at threshold is boundary and still similar`() {
        // 断言⑧：距离正好等于阈值标 boundary；按口径距离 ≤ 阈值仍判相似。
        val threeBits = (1L shl 0) or (1L shl 20) or (1L shl 40)
        val result = Similar.compare(0L, threeBits)
        assertEquals(3, result.distance)
        assertTrue(result.boundary)
        assertTrue(result.similar)
    }

    @Test
    fun `distance above threshold is not similar`() {
        // 断言⑨：距离超过阈值判不相似，且不标 boundary。
        val fiveBits = (1L shl 0) or (1L shl 15) or (1L shl 30) or (1L shl 45) or (1L shl 60)
        val result = Similar.compare(0L, fiveBits)
        assertEquals(5, result.distance)
        assertFalse(result.similar)
        assertFalse(result.boundary)
    }

    @Test
    fun `distance below threshold is similar but not boundary`() {
        // 断言⑩：距离小于阈值判相似，边界标 false，临界带只留给等于阈值的样本。
        val result = Similar.compare(0L, 1L)
        assertEquals(1, result.distance)
        assertTrue(result.similar)
        assertFalse(result.boundary)
    }

    @Test
    fun `comparison is symmetric`() {
        // 断言⑪：距离与次序无关，a 比 b 与 b 比 a 结果一致。
        val a = Fingerprinter.fingerprint("汉书成书于东汉")
        val b = Fingerprinter.fingerprint("汉书写成于东汉时期")
        assertEquals(Similar.compare(a.fingerprint, b.fingerprint).distance,
            Similar.compare(b.fingerprint, a.fingerprint).distance)
    }

    @Test
    fun `recorder reconciles boundary empty and average`() {
        // 断言⑫：两次比对（一次临界、一次相似）加一个空输入指纹，计数与平均距离对账。
        val recorder = SimStatsRecorder()
        recorder.addSimilar(Similar.compare(0L, (1L shl 0) or (1L shl 20) or (1L shl 40)), emptyPair = false)
        recorder.addSimilar(Similar.compare(0L, 1L), emptyPair = true)
        recorder.addEmptyInput()
        val stats = recorder.snapshot()
        assertEquals(2, stats.computeCount)
        assertEquals(1, stats.boundaryCount)
        assertEquals(2, stats.emptyInputCount)
        assertEquals(2.0, stats.avgDistance, 1e-9)
    }

    @Test
    fun `empty recorder snapshot is zero without division`() {
        // 断言⑬：空累加器快照全归零；无比对时均值为 0，不走除法。
        val stats = SimStatsRecorder().snapshot()
        assertEquals(SimStats.Empty, stats)
        assertEquals(0, stats.computeCount)
        assertEquals(0.0, stats.avgDistance, 1e-9)
    }

    @Test
    fun `distinct texts do not collapse to identical fingerprint`() {
        // 断言⑭：题材不同的两篇文本指纹不应恒等；守住指纹区分度的下界。
        val a = Fingerprinter.fingerprint("天朗气清惠风和畅兰亭集序")
        val b = Fingerprinter.fingerprint("几何代数微积分方程讲义")
        assertFalse(a.fingerprint == b.fingerprint)
    }
}
