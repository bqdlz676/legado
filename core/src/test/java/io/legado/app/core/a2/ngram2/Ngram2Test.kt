package io.legado.app.core.a2.ngram2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ngram2 三件（Model / NgramModel2 / NgramStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：切词小写化、元组计数排序、加一平滑概率、困惑度兜底、
 * 词表裁剪门槛与容量；三态 PLAIN / ASSUMED / CLAMPED / INVALID 分流；统计逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Ngram2Test {

    /** 正例：标点与感叹号切开，英文小写化，空段丢弃。 */
    @Test
    fun tokenizeSplitsPunctuationAndLowercases() {
        val tokens = NgramModel2.tokenize("Hello, World! hello")
        assertEquals(listOf("hello", "world", "hello"), tokens)
    }

    /** 正例：unigram 计数 a 出现 2 次、b 出现 1 次，按次数降序排列。 */
    @Test
    fun countUnigrams() {
        val outcome = NgramModel2.count(listOf("a", "b", "a"), order = 1)
        assertEquals(NgramMark2.PLAIN, outcome.mark)
        assertEquals(2, outcome.grams.size)
        assertEquals("a", outcome.grams[0].gram.first())
        assertEquals(2, outcome.grams[0].count)
        assertEquals("b", outcome.grams[1].gram.first())
        assertEquals(1, outcome.grams[1].count)
        assertEquals(setOf("a", "b"), outcome.vocabulary)
    }

    /** 正例：bigram 两个有序元组各计 1 次。 */
    @Test
    fun countBigrams() {
        val outcome = NgramModel2.count(listOf("a", "b", "a"), order = 2)
        assertEquals(NgramMark2.PLAIN, outcome.mark)
        assertEquals(2, outcome.grams.size)
        assertEquals(listOf("a", "b"), outcome.grams[0].gram)
        assertEquals(listOf("b", "a"), outcome.grams[1].gram)
    }

    /** 正例：unigram 加一平滑，P(a)=(2+1)/(3+2)=0.6。 */
    @Test
    fun addOneProbabilityKnownUnigram() {
        val gramCounts = mapOf(listOf("a") to 2, listOf("b") to 1)
        val contextTotals = mapOf(emptyList<String>() to 3)
        val p = NgramModel2.addOneProbability(emptyList(), "a", gramCounts, contextTotals, vocabSize = 2)
        assertEquals(0.6, p, 1e-12)
    }

    /** 边界：未见元组按加一兜底，P(未见)=1/(3+2)=0.2，不出 0 概率。 */
    @Test
    fun addOneProbabilityUnknownToken() {
        val gramCounts = mapOf(listOf("a") to 2, listOf("b") to 1)
        val contextTotals = mapOf(emptyList<String>() to 3)
        val p = NgramModel2.addOneProbability(emptyList(), "c", gramCounts, contextTotals, vocabSize = 2)
        assertEquals(0.2, p, 1e-12)
    }

    /** 正例：bigram 加一平滑，P(b|a)=(1+1)/(1+2)=2/3。 */
    @Test
    fun addOneProbabilityBigram() {
        val gramCounts = mapOf(listOf("a", "b") to 1, listOf("b", "a") to 1)
        val contextTotals = mapOf(listOf("a") to 1, listOf("b") to 1)
        val p = NgramModel2.addOneProbability(listOf("a"), "b", gramCounts, contextTotals, vocabSize = 2)
        assertEquals(2.0 / 3.0, p, 1e-12)
    }

    /** 正例：全重复序列在加一口径下概率恒 1，困惑度为 1.0。 */
    @Test
    fun perplexityRepeatsIsOne() {
        val gramCounts = mapOf(listOf("x") to 3)
        val contextTotals = mapOf(emptyList<String>() to 3)
        val pp = NgramModel2.perplexity(listOf("x", "x", "x"), gramCounts, contextTotals, vocabSize = 1, order = 1)
        assertEquals(1.0, pp, 1e-12)
    }

    /** 正例：裁剪按次数降序保留前 2 个，被裁 1 个。 */
    @Test
    fun pruneVocabKeepsTopByCount() {
        val result = NgramModel2.pruneVocab(mapOf("a" to 5, "b" to 3, "c" to 1), minCount = 2, maxSize = 2)
        assertEquals(listOf("a", "b"), result.kept)
        assertEquals(1, result.dropped)
        assertEquals(NgramMark2.PLAIN, result.mark)
    }

    /** 边界：低于次数门槛的词先被滤掉，不进保留序。 */
    @Test
    fun pruneVocabAppliesMinCount() {
        val result = NgramModel2.pruneVocab(mapOf("a" to 5, "b" to 3, "c" to 1), minCount = 3, maxSize = 10)
        assertEquals(listOf("a", "b"), result.kept)
        assertEquals(1, result.dropped)
    }

    /** 边界：阶数超上限钳到 MAX_ORDER；token 充足时标记 CLAMPED。 */
    @Test
    fun orderClampedToMaxOrder() {
        val tokens = listOf("t1", "t2", "t3", "t4", "t5", "t6")
        val outcome = NgramModel2.count(tokens, order = 9)
        assertEquals(NgramModel2.MAX_ORDER, outcome.order)
        assertEquals(NgramMark2.CLAMPED, outcome.mark)
        assertTrue(outcome.grams.isNotEmpty())
    }

    /** 边界：token 数少于阶数，凑不出完整元组，标 ASSUMED，元组表为空。 */
    @Test
    fun tokensShorterThanOrderAssumed() {
        val outcome = NgramModel2.count(listOf("a"), order = 2)
        assertEquals(NgramMark2.ASSUMED, outcome.mark)
        assertTrue(outcome.grams.isEmpty())
        assertEquals(setOf("a"), outcome.vocabulary)
    }

    /** 非法：空 token 流与阶数 <1 均判 INVALID，不产出元组。 */
    @Test
    fun emptyTokensAndZeroOrderInvalid() {
        val empty = NgramModel2.count(emptyList(), order = 1)
        assertEquals(NgramMark2.INVALID, empty.mark)
        assertTrue(empty.grams.isEmpty())
        val zeroOrder = NgramModel2.count(listOf("a", "b"), order = 0)
        assertEquals(NgramMark2.INVALID, zeroOrder.mark)
        assertTrue(zeroOrder.grams.isEmpty())
    }

    /** 非法：裁剪空计数表判 INVALID，保留表为空、裁除数为 0。 */
    @Test
    fun pruneEmptyInputInvalid() {
        val result = NgramModel2.pruneVocab(emptyMap(), minCount = 1, maxSize = 5)
        assertEquals(NgramMark2.INVALID, result.mark)
        assertTrue(result.kept.isEmpty())
        assertEquals(0, result.dropped)
    }

    /** 边界：负次数门槛钳到 0，标 CLAMPED；容量为负同样钳到 0。 */
    @Test
    fun pruneNegativeFloorClamped() {
        val result = NgramModel2.pruneVocab(mapOf("a" to 2, "b" to 1), minCount = -2, maxSize = -1)
        assertEquals(NgramMark2.CLAMPED, result.mark)
        assertTrue(result.kept.isEmpty())
        assertEquals(2, result.dropped)
    }

    /** 对账：PLAIN / ASSUMED / INVALID 分流计数；空基线各项归零、均值 0.0。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = NgramStats2Recorder()
        recorder.record(NgramModel2.count(listOf("a", "b", "a"), order = 1))
        recorder.record(NgramModel2.count(emptyList(), order = 1))
        recorder.record(NgramModel2.count(listOf("a"), order = 2))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.rounds)
        assertEquals(1L, stats.plainCount)
        assertEquals(1L, stats.assumedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(NgramStats2.Empty, NgramStats2Recorder().snapshot())
        assertTrue(NgramStats2Recorder().snapshot().avgGramCount == 0.0)
    }
}
