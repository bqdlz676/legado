package io.legado.app.core.text.sentence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SentenceStats] 单趟统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：统计结果与逐句长度逐项一致（句数 / 总字符 / 平均句长 / 最长句区间）；
 * 空片段落 [SentenceStats.Empty]，不除零、不造占位区间。
 */
class SentenceStatsTest {

    private val source = "短一点的句子。中等长度的句子啊。最长的那一句确实要更长一些。"

    @Test
    fun `single pass stats match per-sentence lengths`() {
        val sentences = SentenceSplitter().split(source)
        val stats = SentenceStatsAnalyzer().analyze(source)

        assertEquals(sentences.size, stats.sentenceCount)

        val expectedTotal = sentences.sumOf { it.length }
        assertEquals(expectedTotal, stats.totalContentChars)
        assertEquals(expectedTotal.toDouble() / sentences.size, stats.averageLength, 1e-9)

        val expectedLongest = sentences.maxBy { it.length }
        assertEquals(expectedLongest.start, stats.longestStart)
        assertEquals(expectedLongest.end, stats.longestEnd)
        assertEquals(expectedLongest.length, stats.longestLength)
    }

    @Test
    fun `empty source yields empty stats without division by zero`() {
        val stats = SentenceStatsAnalyzer().analyze("")

        assertEquals(0, stats.sentenceCount)
        assertEquals(0, stats.totalContentChars)
        assertEquals(0.0, stats.averageLength, 1e-9)
        assertEquals(-1, stats.longestStart)
        assertEquals(-1, stats.longestEnd)
        assertTrue(stats === SentenceStats.Empty)
    }
}
