package io.legado.app.core.searchexpand

import io.legado.app.core.searchexpand.queryplan.PlanQuery
import io.legado.app.core.searchexpand.queryplan.PlanOutcome
import io.legado.app.core.searchexpand.queryplan.QueryPlanStatsRecorder
import io.legado.app.core.searchexpand.queryplan.QueryPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QueryPlanner] 查询规划单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：CJK / 拉丁切分、停用词剔除标记、拉丁小写折叠查表原形回传、
 * 正常规划存活词、全停用词回落全通过、空白查询落空态、仅标点落空态、位置保序、
 * 停用词计数留痕、确定性、画像累计、数字词元保留；每条用例标注改坏哪条规则会红。
 */
class QueryPlanTest {

    /** 取 Planned 分支；非该态直接红，避免空断言。 */
    private fun planned(result: PlanOutcome): PlanOutcome.Planned {
        assertTrue(result is PlanOutcome.Planned)
        return result as PlanOutcome.Planned
    }

    /** 取 PassAll 分支；非该态直接红。 */
    private fun passAll(result: PlanOutcome): PlanOutcome.PassAll {
        assertTrue(result is PlanOutcome.PassAll)
        return result as PlanOutcome.PassAll
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: PlanOutcome): PlanOutcome.Empty {
        assertTrue(result is PlanOutcome.Empty)
        return result as PlanOutcome.Empty
    }

    private fun query(index: Int, text: String?, at: Long = 100L) =
        PlanQuery(originalIndex = index, rawText = text, plannedAt = at)

    // ---- 切分与停用词 ----

    /** 连续汉字与拉丁词分别成词元，位置按切分次序排列；改坏切分规则会红。 */
    @Test
    fun splitsCjkAndLatinRuns() {
        val result = planned(QueryPlanner.plan(query(0, "春秋 the 左传")))
        assertEquals(listOf("春秋", "the", "左传"), result.tokens.map { it.text })
        assertEquals(listOf(0, 1, 2), result.tokens.map { it.position })
    }

    /** CJK 停用词标 kept=false、reason=stopword；改坏停用词剔除会红。 */
    @Test
    fun cjkStopwordMarkedDropped() {
        val result = planned(QueryPlanner.plan(query(0, "的 春秋")))
        val stop = result.tokens.first { it.text == "的" }
        assertFalse(stop.kept)
        assertEquals("stopword", stop.reason)
        assertEquals(1, result.trace.stopwordCount)
    }

    /** 拉丁停用词小写折叠后查表，原形（大小写）回传不改写；改坏小写折叠口径会红。 */
    @Test
    fun latinStopwordMatchedCaseInsensitive() {
        val result = planned(QueryPlanner.plan(query(0, "The 春秋")))
        val stop = result.tokens.first { it.text == "The" }
        assertFalse(stop.kept)
        assertEquals("stopword", stop.reason)
    }

    /** 数字串作为词元保留；改坏拉丁 / 数字切分会红。 */
    @Test
    fun digitRunKeptAsToken() {
        val result = planned(QueryPlanner.plan(query(0, "春秋 123")))
        assertEquals(2, result.tokens.size)
        assertTrue(result.tokens.last().kept)
    }

    /** 正常规划态：剔除停用词后仍有存活词，回落标记为 false；改坏规划分流会红。 */
    @Test
    fun plannedOutcomeKeepsAliveTokens() {
        val result = planned(QueryPlanner.plan(query(0, "是 在 春秋")))
        assertTrue(result.tokens.count { it.kept } >= 1)
        assertFalse(result.trace.fallbackPassAll)
        assertEquals(2, result.trace.stopwordCount)
        assertEquals(3, result.trace.tokenCount)
    }

    // ---- 回落全通过 ----

    /** 全停用词剔除后无存活词，回落全通过：片段全部放行、标 passAll；改坏回落口径会红。 */
    @Test
    fun allStopwordsFallBackToPassAll() {
        val result = passAll(QueryPlanner.plan(query(0, "的 了")))
        assertEquals(2, result.tokens.size)
        assertTrue(result.tokens.all { it.kept })
        assertTrue(result.tokens.all { it.reason == "passAll" })
        assertTrue(result.trace.fallbackPassAll)
        assertEquals(2, result.trace.stopwordCount)
    }

    // ---- 空态 ----

    /** 空白 / null 查询落空态并回源原始下标；改坏空白拦截会红。 */
    @Test
    fun blankQueryGoesEmptyWithTrace() {
        val result = empty(QueryPlanner.plan(query(3, "　 ")))
        assertTrue(result.reason.isNotEmpty())
        assertEquals(1, result.droppedBlanks.size)
        assertEquals(3, result.droppedBlanks.first().originalIndex)
    }

    /** 仅标点符号切不出有效词元，落空态；改坏纯标点兜底会红。 */
    @Test
    fun punctuationOnlyGoesEmpty() {
        val result = empty(QueryPlanner.plan(query(0, "，。！？")))
        assertEquals(1, result.droppedBlanks.size)
    }

    // ---- 确定性与画像 ----

    /** 同输入两次调用结论逐字段一致；改坏确定性会红。 */
    @Test
    fun repeatedPlanDeterministic() {
        val q = query(0, "春秋 the 左传")
        val first = QueryPlanner.plan(q)
        val second = QueryPlanner.plan(q)
        val f = first as PlanOutcome.Planned
        val s = second as PlanOutcome.Planned
        assertEquals(f.tokens.map { it.text }, s.tokens.map { it.text })
        assertEquals(f.tokens.map { it.kept }, s.tokens.map { it.kept })
    }

    /** 画像累计：规划 / 回落 / 空态三轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = QueryPlanStatsRecorder()
        recorder.record(QueryPlanner.plan(query(0, "春秋 the")))
        recorder.record(QueryPlanner.plan(query(1, "的 了")))
        recorder.record(QueryPlanner.plan(query(2, null)))
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(4, snap.tokenCount)
        assertEquals(3, snap.stopwordCount)
        assertEquals(1, snap.passAllRounds)
        assertEquals(1, snap.blankCount)
    }

    /** 混合链路：保留词与停用词同轮并存，位置与计数对齐；改坏混合口径会红。 */
    @Test
    fun mixedChainKeptAndStopwordAligned() {
        val result = planned(QueryPlanner.plan(query(0, "the 春秋 of 左传")))
        assertEquals(listOf("the", "春秋", "of", "左传"), result.tokens.map { it.text })
        assertEquals(listOf(false, true, false, true), result.tokens.map { it.kept })
        assertEquals(2, result.trace.stopwordCount)
    }
}
