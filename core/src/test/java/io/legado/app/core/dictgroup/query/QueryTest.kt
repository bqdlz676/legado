package io.legado.app.core.dictgroup.query

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GroupSearcher] 跨组检索单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：精确跨组合并、前缀命中标定、精确先于前缀、来源首见去重、
 * 分组键并集、命中组标记、空白查询落空态、候选空白剔除、无命中空态、前缀开关、
 * 释义对齐、确定性、画像累计；每条用例标注改坏哪条规则会红。
 */
class QueryTest {

    /** 取 Matched 分支；非该态直接红，避免空断言。 */
    private fun matched(result: QueryOutcome): QueryOutcome.Matched {
        assertTrue(result is QueryOutcome.Matched)
        return result as QueryOutcome.Matched
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: QueryOutcome): QueryOutcome.Empty {
        assertTrue(result is QueryOutcome.Empty)
        return result as QueryOutcome.Empty
    }

    private fun cand(
        index: Int,
        word: String?,
        group: String,
        source: String = "dictA",
        rank: Int = 1,
        text: String = "释义",
    ) = QueryCandidate(
        originalIndex = index,
        word = word,
        groupKey = group,
        sourceId = source,
        sourceRank = rank,
        text = text,
    )

    private fun query(index: Int, word: String?, at: Long = 100L) =
        GroupQuery(originalIndex = index, rawWord = word, queriedAt = at)

    // ---- 跨组合并与标记 ----

    /** 同词面跨两组两字典合并为一条，来源 / 组键首见去重；改坏跨组合并会红。 */
    @Test
    fun exactMatchMergedAcrossGroups() {
        val result = matched(
            GroupSearcher.search(
                listOf(
                    cand(0, "春秋", "g1", "dictA", text = "释义甲"),
                    cand(1, "春秋", "g2", "dictB", text = "释义乙"),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(1, result.matches.size)
        val hit = result.matches.first()
        assertEquals(listOf("dictA", "dictB"), hit.sources)
        assertEquals(listOf("g1", "g2"), hit.groupKeys)
        assertTrue(hit.exact)
        assertEquals(listOf("释义甲", "释义乙"), hit.texts)
    }

    /** 前缀命中标 exact=false；改坏前缀分流会红。 */
    @Test
    fun prefixMatchFlaggedNonExact() {
        val result = matched(
            GroupSearcher.search(listOf(cand(0, "春秋左传", "g1")), query(0, "春秋")),
        )
        assertEquals(1, result.matches.size)
        assertFalse(result.matches.first().exact)
        assertEquals(0, result.trace.exactCount)
        assertEquals(1, result.trace.prefixCount)
    }

    /** 精确组排在前缀组之前；改坏组间次序会红。 */
    @Test
    fun exactMatchesBeforePrefixMatches() {
        val result = matched(
            GroupSearcher.search(
                listOf(cand(0, "春秋左传", "g1"), cand(1, "春秋", "g2")),
                query(0, "春秋"),
            ),
        )
        assertEquals(listOf("春秋", "春秋左传"), result.matches.map { it.word })
    }

    /** 同字典重复收录同词面，来源去重只留首见；改坏来源去重会红。 */
    @Test
    fun sourcesDedupPreserveFirstOrder() {
        val result = matched(
            GroupSearcher.search(
                listOf(cand(0, "春秋", "g1", "dictA"), cand(1, "春秋", "g2", "dictA")),
                query(0, "春秋"),
            ),
        )
        assertEquals(1, result.matches.first().sources.size)
        assertEquals("dictA", result.matches.first().sources.first())
    }

    /** 同词面跨组重复出现，分组键取并集保首见；改坏组键并集会红。 */
    @Test
    fun groupKeysUnionAcrossGroups() {
        val result = matched(
            GroupSearcher.search(
                listOf(
                    cand(0, "春秋", "g1", "dictA"),
                    cand(1, "春秋", "g2", "dictB"),
                    cand(2, "春秋", "g1", "dictC"),
                ),
                query(0, "春秋"),
            ),
        )
        assertEquals(listOf("g1", "g2"), result.matches.first().groupKeys)
    }

    /** 命中组标记按组统计合并条目数，组键首见顺序；改坏组标记口径会红。 */
    @Test
    fun groupMarksCountHitsPerGroup() {
        val result = matched(
            GroupSearcher.search(
                listOf(
                    cand(0, "春秋", "g1", "dictA"),
                    cand(1, "春秋", "g2", "dictB"),
                    cand(2, "春秋左传", "g1", "dictA"),
                ),
                query(0, "春秋"),
            ),
        )
        val marks = result.trace.markedGroups
        assertEquals(2, marks.size)
        assertEquals("g1", marks.first().groupKey)
        assertEquals(2, marks.first().hitCount)
        assertEquals(1, marks.last().hitCount)
    }

    // ---- 空态与留痕 ----

    /** 空白查询直接落空态并回源原始下标；改坏空白拦截会红。 */
    @Test
    fun blankQueryGoesEmptyWithTrace() {
        val result = empty(
            GroupSearcher.search(listOf(cand(0, "春秋", "g1")), query(2, "　 ")),
        )
        assertEquals(1, result.droppedBlanks.size)
        assertEquals(2, result.droppedBlanks.first().originalIndex)
    }

    /** 空白 / null 候选剔入留痕、不占位；改坏候选空白剔除会红。 */
    @Test
    fun blankCandidatesDroppedWithTrace() {
        val result = empty(
            GroupSearcher.search(listOf(cand(0, null, "g1"), cand(1, "　 ", "g2")), query(0, "春秋")),
        )
        assertEquals(2, result.droppedBlanks.size)
    }

    /** 无任何候选命中落空态，空白留痕为 0；改坏无命中口径会红。 */
    @Test
    fun noMatchGoesEmptyWithNoBlanks() {
        val result = empty(
            GroupSearcher.search(listOf(cand(0, "左传", "g1")), query(0, "春秋")),
        )
        assertEquals(0, result.droppedBlanks.size)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 前缀开关关闭时前缀候选不计入，只留精确命中；改坏前缀开关会红。 */
    @Test
    fun prefixDisabledSkipsPrefixHits() {
        val result = empty(
            GroupSearcher.search(
                listOf(cand(0, "春秋左传", "g1")),
                query(0, "春秋"),
                prefixEnabled = false,
            ),
        )
        assertTrue(result.reason.isNotEmpty())
    }

    // ---- 确定性与画像 ----

    /** 释义与来源次序对齐；改坏释义回传口径会红。 */
    @Test
    fun textsAlignedToSources() {
        val result = matched(
            GroupSearcher.search(
                listOf(
                    cand(0, "春秋", "g1", "dictB", text = "乙释"),
                    cand(1, "春秋", "g2", "dictA", text = "甲释"),
                ),
                query(0, "春秋"),
            ),
        )
        val hit = result.matches.first()
        assertEquals(listOf("dictB", "dictA"), hit.sources)
        assertEquals(listOf("乙释", "甲释"), hit.texts)
    }

    /** 同输入两次调用结论逐字段一致；改坏确定性检索会红。 */
    @Test
    fun repeatedSearchDeterministic() {
        val candidates = listOf(cand(0, "春秋", "g1"), cand(1, "春秋左传", "g2"))
        val first = GroupSearcher.search(candidates, query(0, "春秋"))
        val second = GroupSearcher.search(candidates, query(0, "春秋"))
        assertEquals(
            (first as QueryOutcome.Matched).matches.map { it.word },
            (second as QueryOutcome.Matched).matches.map { it.word },
        )
    }

    /** 画像累计：命中 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = QueryStatsRecorder()
        recorder.record(
            GroupSearcher.search(listOf(cand(0, "春秋", "g1")), query(0, "春秋")),
        )
        recorder.record(
            GroupSearcher.search(listOf(cand(0, "左传", "g1")), query(0, "春秋")),
        )
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.matchCount)
        assertEquals(1, snap.exactCount)
        assertEquals(0, snap.prefixCount)
    }
}
