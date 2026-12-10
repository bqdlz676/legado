package io.legado.app.core.dict.historyglue

import io.legado.app.core.dict.historyglue.fuzzy.FuzzyMatcher
import io.legado.app.core.dict.historyglue.fuzzy.FuzzyOutcome
import io.legado.app.core.dict.historyglue.fuzzy.FuzzyStatsRecorder
import io.legado.app.core.dict.historyglue.fuzzy.FuzzyTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FuzzyMatcher] 模糊近词召回单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：门槛内召回、越界剔除留痕、距离 → 词频 → 字典序三级排序、
 * 负门槛钳 0、超大门槛钳上限、空查询空表留痕、空词表合法空态、编辑距离基本值、
 * 空白候选剔除、同词面保最高词频、重复调用确定性、负词频钳 0、画像累计；
 * 每条用例标注改坏哪条规则会红。
 */
class FuzzyTest {

    /** 取 Hits 分支；非该态直接红，避免空断言。 */
    private fun hits(result: FuzzyOutcome): FuzzyOutcome.Hits {
        assertEquals(true, result is FuzzyOutcome.Hits)
        return result as FuzzyOutcome.Hits
    }

    /** 取 NoMatch 分支；非该态直接红。 */
    private fun noMatch(result: FuzzyOutcome): FuzzyOutcome.NoMatch {
        assertEquals(true, result is FuzzyOutcome.NoMatch)
        return result as FuzzyOutcome.NoMatch
    }

    // ---- 召回与过滤 ----

    /** 门槛内近词全部召回，距离按升序；改坏距离过滤会红。 */
    @Test
    fun withinThresholdRecalled() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(FuzzyTerm("春秋", 5), FuzzyTerm("春钓", 3)),
                threshold = 2,
            ),
        )
        assertEquals(2, result.hits.size)
        assertEquals(listOf(0, 1), result.hits.map { it.distance })
    }

    /** 距离超出门槛者剔除，越界条数进留痕；改坏越界闸会红。 */
    @Test
    fun beyondThresholdExcluded() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(FuzzyTerm("春秋", 5), FuzzyTerm("四书", 1)),
                threshold = 1,
            ),
        )
        assertEquals(1, result.hits.size)
        assertEquals(1, result.trace.outOfThreshold)
    }

    /** 三级排序：距离升序 → 同距离词频降序 → 同频字典序升序；改坏任一级会红。 */
    @Test
    fun sortByDistanceFrequencyThenLexicographic() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(
                    FuzzyTerm("春钓", 5),
                    FuzzyTerm("春秋", 1),
                    FuzzyTerm("春仇", 5),
                    FuzzyTerm("春愁", 9),
                ),
                threshold = 2,
            ),
        )
        assertEquals(listOf("春秋", "春愁", "春仇", "春钓"), result.hits.map { it.word })
    }

    // ---- 门槛钳制 ----

    /** 负门槛钳到 0，只留零距离命中，并置钳制标记；改坏负向钳制会红。 */
    @Test
    fun negativeThresholdClampedToZero() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(FuzzyTerm("春秋", 5), FuzzyTerm("春钓", 3)),
                threshold = -2,
            ),
        )
        assertEquals(1, result.hits.size)
        assertEquals(true, result.clamped)
    }

    /** 超大门槛钳到 [FuzzyMatcher.MAX_THRESHOLD]；改坏上限钳制会红。 */
    @Test
    fun overLargeThresholdClamped() {
        val result = hits(
            FuzzyMatcher.recall("春秋", listOf(FuzzyTerm("春秋", 5)), threshold = 99),
        )
        assertEquals(FuzzyMatcher.MAX_THRESHOLD, result.threshold)
        assertEquals(true, result.clamped)
    }

    // ---- 空输入兜底 ----

    /** 空白查询回空表留痕，合法不崩；改坏空查询兜底会红。 */
    @Test
    fun blankQueryReturnsEmptyTableWithTrace() {
        val result = noMatch(
            FuzzyMatcher.recall("　", listOf(FuzzyTerm("春秋", 1), FuzzyTerm("左传", 2))),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(0, result.trace.blankCandidates)
    }

    /** 空候选词表走合法空表态，留痕为 0；改坏空表兜底会红。 */
    @Test
    fun emptyTermTableNoMatch() {
        val result = noMatch(FuzzyMatcher.recall("春秋", emptyList()))
        assertEquals(0, result.trace.outOfThreshold)
    }

    // ---- 距离度量 ----

    /** 编辑距离基本值：全等 0、删字 1、替字 1；改坏距离算法会红。 */
    @Test
    fun levenshteinBasicDistances() {
        assertEquals(0, FuzzyMatcher.levenshtein("春", "春"))
        assertEquals(1, FuzzyMatcher.levenshtein("ab", "a"))
        assertEquals(1, FuzzyMatcher.levenshtein("abc", "axc"))
    }

    // ---- 候选口径 ----

    /** 空白候选剔入留痕、不参与距离计算；改坏候选空白判定会红。 */
    @Test
    fun blankCandidateDropped() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(FuzzyTerm("", 1), FuzzyTerm("　", 2), FuzzyTerm("春秋", 3)),
                threshold = 2,
            ),
        )
        assertEquals(2, result.trace.blankCandidates)
        assertEquals(1, result.hits.size)
    }

    /** 同词面候选合并：保留词频最高者；改坏同词面合并会红。 */
    @Test
    fun duplicateTermKeepsMaxFrequency() {
        val result = hits(
            FuzzyMatcher.recall(
                "春秋",
                listOf(FuzzyTerm("春秋", 2), FuzzyTerm("春秋", 9)),
                threshold = 2,
            ),
        )
        assertEquals(1, result.hits.size)
        assertEquals(9, result.hits.first().frequency)
    }

    /** 负词频钳到 0；改坏词频防御会红。 */
    @Test
    fun negativeFrequencyClampedToZero() {
        val result = hits(
            FuzzyMatcher.recall("春秋", listOf(FuzzyTerm("春秋", -5)), threshold = 2),
        )
        assertEquals(0, result.hits.first().frequency)
    }

    // ---- 确定性 ----

    /** 同输入两次调用结论逐字段一致；引入随机 / 可变状态会红。 */
    @Test
    fun repeatedCallDeterministic() {
        val terms = listOf(FuzzyTerm("春秋", 3), FuzzyTerm("春愁", 1), FuzzyTerm("四书", 2))
        val first = FuzzyMatcher.recall("春秋", terms, threshold = 2)
        val second = FuzzyMatcher.recall("春秋", terms, threshold = 2)
        assertEquals(first, second)
    }

    // ---- 画像累计 ----

    /** 累计器逐轮入账：轮次与命中数与手动核算一致；改坏累计口径会红。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = FuzzyStatsRecorder()
        recorder.record(
            FuzzyMatcher.recall("春秋", listOf(FuzzyTerm("春秋", 1), FuzzyTerm("春愁", 2)), threshold = 2),
            termCount = 2,
        )
        recorder.record(FuzzyMatcher.recall("", emptyList()), termCount = 0)
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(2, stats.hitCount)
    }
}
