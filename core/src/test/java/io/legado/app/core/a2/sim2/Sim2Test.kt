package io.legado.app.core.a2.sim2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sim2 三件（Model / Similarity2 / SimStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：单位 / 加权编辑距离、Jaro 匹配与换位折半、前缀提升、
 * 字符 n-gram 余弦、阈值分级；空白输入 INVALID、非法代价哨兵 -1；统计逐项对账。
 * 浮点比较一律给容差，不断言裸相等。
 */
class Sim2Test {

    /** 正例：两串完全相同，编辑距离为 0。 */
    @Test
    fun levenshteinIdenticalZero() {
        assertEquals(0, Similarity2.levenshtein("same", "same"))
    }

    /** 正例：kitten → sitting 经典编辑距离为 3。 */
    @Test
    fun levenshteinKittenSitting() {
        assertEquals(3, Similarity2.levenshtein("kitten", "sitting"))
    }

    /** 边界：flaw → lawn 删 f 插 n，距离为 2。 */
    @Test
    fun levenshteinFlawLawn() {
        assertEquals(2, Similarity2.levenshtein("flaw", "lawn"))
    }

    /** 正例：加权口径下替换代价 sub=3，abc → axc 一次替换计 3。 */
    @Test
    fun weightedLevenshteinSubstitution() {
        assertEquals(3, Similarity2.weightedLevenshtein("abc", "axc", ins = 2, del = 1, sub = 3))
    }

    /** 正例：完全相同串 Jaro 为 1.0。 */
    @Test
    fun jaroIdenticalOne() {
        assertEquals(1.0, Similarity2.jaro("same", "same"), 1e-12)
    }

    /** 正例：MARTHA / MARHTA 经典 Jaro ≈ 0.944444（一对换位折半）。 */
    @Test
    fun jaroMarthaMarhta() {
        assertEquals(0.944444, Similarity2.jaro("MARTHA", "MARHTA"), 1e-3)
    }

    /** 正例：公共前缀 MAR 三字符，Jaro-Winkler 在 Jaro 基础上按 0.1 系数提升 ≈ 0.961111。 */
    @Test
    fun jaroWinklerPrefixBoost() {
        assertEquals(0.961111, Similarity2.jaroWinkler("MARTHA", "MARHTA"), 1e-3)
    }

    /** 正例：完全相同串字符 n-gram 余弦为 1.0。 */
    @Test
    fun cosineIdenticalOne() {
        assertEquals(1.0, Similarity2.ngramCosine("night", "night"), 1e-12)
    }

    /** 边界：abcd / abce 共享 ab、bc 两个二元组，余弦 = 2/3 ≈ 0.666667。 */
    @Test
    fun cosineAbcdAbceTwoThirds() {
        assertEquals(2.0 / 3.0, Similarity2.ngramCosine("abcd", "abce"), 1e-12)
    }

    /** 正例：分级带切点——1.0 IDENTICAL、0.9 CLOSE、0.6 PARTIAL、0.2 DISTANT、负分 INVALID。 */
    @Test
    fun classifyBands() {
        assertEquals(SimBand2.IDENTICAL, Similarity2.classify(1.0))
        assertEquals(SimBand2.CLOSE, Similarity2.classify(0.9))
        assertEquals(SimBand2.PARTIAL, Similarity2.classify(0.6))
        assertEquals(SimBand2.DISTANT, Similarity2.classify(0.2))
        assertEquals(SimBand2.INVALID, Similarity2.classify(-0.1))
    }

    /** 非法：任一输入空白，综合比对返 INVALID 回执，加权距离哨兵 -1。 */
    @Test
    fun blankInputInvalid() {
        val outcome = Similarity2.compare("", "x")
        assertEquals(SimMark2.INVALID, outcome.mark)
        assertEquals(SimBand2.INVALID, outcome.band)
        assertEquals(-1, outcome.weighted)
        assertEquals(0.0, outcome.jaro, 1e-12)
    }

    /** 边界：两侧均单字符，余弦向量为空，标 ASSUMED 兜底；距离与 Jaro 照常计算。 */
    @Test
    fun singleCharPairAssumed() {
        val outcome = Similarity2.compare("a", "a")
        assertEquals(SimMark2.ASSUMED, outcome.mark)
        assertEquals(0, outcome.levenshtein)
        assertEquals(1.0, outcome.jaro, 1e-12)
        assertEquals(0.0, outcome.cosine, 1e-12)
    }

    /** 边界：字符二元组无交集，余弦为 0.0。 */
    @Test
    fun cosineDisjointZero() {
        assertEquals(0.0, Similarity2.ngramCosine("abc", "xyz"), 1e-12)
    }

    /** 非法：加权代价 <1 返回 -1 哨兵，不抛异常。 */
    @Test
    fun invalidWeightReturnsMinusOne() {
        assertEquals(-1, Similarity2.weightedLevenshtein("a", "b", ins = 0, del = 1, sub = 1))
        assertEquals(-1, Similarity2.weightedLevenshtein("a", "b", ins = 1, del = -2, sub = 1))
    }

    /** 对账：IDENTICAL / DISTANT / INVALID 分流计数；有效轮次进均值，空基线归零。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = SimStats2Recorder()
        recorder.record(Similarity2.compare("abc", "abc"))
        recorder.record(Similarity2.compare("abc", "xyz"))
        recorder.record(Similarity2.compare("", ""))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.comparisons)
        assertEquals(1L, stats.identical)
        assertEquals(1L, stats.distant)
        assertEquals(1L, stats.invalid)
        assertEquals(0.5, stats.avgScore, 1e-12)
        assertEquals(SimStats2.Empty, SimStats2Recorder().snapshot())
        assertTrue(SimStats2Recorder().snapshot().avgScore == 0.0)
    }
}
