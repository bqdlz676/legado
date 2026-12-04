package io.legado.app.core.a2.recall2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 召回打分过滤统计单测：锁定三因子加权、zeroScore 留标、黑名单与已读去重、
 * allFiltered 留痕、统计对账与空集归零。纯 JVM，仅 junit 与同包类型。
 */
class Recall2Test {

    @Test
    fun `weighted score combines three factors`() {
        // 断言①：三因子非零，总分按 0.5/0.3/0.2 加权，zeroScore 为 false。
        val result = RecallScorer.score(ScoreFactors(frequency = 0.8, position = 0.5, freshness = 0.2))
        val expected = 0.5 * 0.8 + 0.3 * 0.5 + 0.2 * 0.2
        assertEquals(expected, result.score, 1e-9)
        assertFalse(result.zeroScore)
    }

    @Test
    fun `all zero factors marked zeroScore`() {
        // 断言②：三因子全零判 zeroScore，得分恒为 0。
        val result = RecallScorer.score(ScoreFactors(0.0, 0.0, 0.0))
        assertTrue(result.zeroScore)
        assertEquals(0.0, result.score, 1e-9)
    }

    @Test
    fun `negative factors are clamped to zero`() {
        // 断言③：脏输入负因子按 0 计，总分不被拉成负数。
        val result = RecallScorer.score(ScoreFactors(-0.4, -0.1, 0.0))
        assertEquals(0.0, result.score, 1e-9)
        assertFalse(result.zeroScore)
    }

    @Test
    fun `weights sum to one`() {
        // 断言④：三权之和为 1，保证分数可在同口径候选间横向比较。
        val sum = RecallScorer.WEIGHT_FREQUENCY +
            RecallScorer.WEIGHT_POSITION +
            RecallScorer.WEIGHT_FRESHNESS
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun `blacklist source is removed`() {
        // 断言⑤：来源命中黑名单直接剔除，不计入已读去重。
        val result = RecallFilter.filter(
            listOf(RecallItem("1", "野站", false, "野书")),
            blacklist = setOf("野站"),
            readIds = emptySet(),
        )
        assertTrue(result.kept.isEmpty())
        assertEquals(1, result.removedBlacklist)
        assertEquals(0, result.removedRead)
    }

    @Test
    fun `read flagged item is deduped`() {
        // 断言⑥：候选自身 read 标记为真，按已读去重剔除。
        val result = RecallFilter.filter(
            listOf(RecallItem("2", "正站", true, "旧书")),
            blacklist = emptySet(),
            readIds = emptySet(),
        )
        assertTrue(result.kept.isEmpty())
        assertEquals(1, result.removedRead)
    }

    @Test
    fun `read id set dedupes`() {
        // 断言⑦：候选 ID 落在已读集合中，同样按已读去重剔除。
        val result = RecallFilter.filter(
            listOf(RecallItem("3", "正站", false, "旧书")),
            blacklist = emptySet(),
            readIds = setOf("3"),
        )
        assertTrue(result.kept.isEmpty())
        assertEquals(1, result.removedRead)
    }

    @Test
    fun `kept items preserve input order`() {
        // 断言⑧：通过过滤的候选保持入参先后次序，不做重排。
        val items = listOf(
            RecallItem("a", "甲站", false, "甲"),
            RecallItem("b", "乙站", false, "乙"),
            RecallItem("c", "丙站", false, "丙"),
        )
        val result = RecallFilter.filter(items, emptySet(), emptySet())
        assertEquals(listOf("a", "b", "c"), result.kept.map { it.id })
    }

    @Test
    fun `all removed yields allFiltered with trace`() {
        // 断言⑨：入参非空但一条没留下，标 allFiltered，两类剔除条数同时留痕。
        val items = listOf(
            RecallItem("1", "野站", false, "野书"),
            RecallItem("2", "黑站", true, "黑书"),
        )
        val result = RecallFilter.filter(items, blacklist = setOf("野站"), readIds = emptySet())
        assertTrue(result.allFiltered)
        assertEquals(1, result.removedBlacklist)
        assertEquals(1, result.removedRead)
    }

    @Test
    fun `empty input is not allFiltered`() {
        // 断言⑩：空入参是「没召回」，不算「全过滤」；allFiltered 必须 false。
        val result = RecallFilter.filter(emptyList(), emptySet(), emptySet())
        assertFalse(result.allFiltered)
        assertTrue(result.kept.isEmpty())
    }

    @Test
    fun `blacklist takes precedence over read dedupe`() {
        // 断言⑪：同一候选既在黑名单又已读，只计先命中的黑名单，剔除条数不双算。
        val result = RecallFilter.filter(
            listOf(RecallItem("9", "野站", true, "野书")),
            blacklist = setOf("野站"),
            readIds = setOf("9"),
        )
        assertEquals(1, result.removedBlacklist)
        assertEquals(0, result.removedRead)
    }

    @Test
    fun `recorder reconciles zeroScore allFiltered and average hits`() {
        // 断言⑫：一轮零分候选 + 一轮全过滤 + 一轮正常命中，三类计数与平均命中对账。
        val recorder = RecallStatsRecorder()
        recorder.addQuery(RecallScorer.score(ScoreFactors(0.0, 0.0, 0.0)), null)
        recorder.addQuery(null, RecallFilter.filter(
            listOf(RecallItem("1", "野站", false, "野")),
            blacklist = setOf("野站"),
            readIds = emptySet(),
        ))
        recorder.addQuery(
            RecallScorer.score(ScoreFactors(1.0, 1.0, 1.0)),
            RecallFilter.filter(
                listOf(RecallItem("2", "正站", false, "正")),
                blacklist = emptySet(),
                readIds = emptySet(),
            ),
        )
        val stats = recorder.snapshot()
        assertEquals(3, stats.queryCount)
        assertEquals(1, stats.zeroScoreCount)
        assertEquals(1, stats.allFilteredCount)
        assertEquals(1.0 / 3.0, stats.avgHits, 1e-9)
    }

    @Test
    fun `empty recorder snapshot is zero without division`() {
        // 断言⑬：空累加器快照全归零；无查询时均值为 0，不走除法。
        val stats = RecallStatsRecorder().snapshot()
        assertEquals(RecallStats.Empty, stats)
        assertEquals(0, stats.queryCount)
        assertEquals(0.0, stats.avgHits, 1e-9)
    }

    @Test
    fun `partial filter keeps survivors and counts removals`() {
        // 断言⑭：部分过滤时存活数、黑名单剔除数、已读剔除数逐项对账。
        val items = listOf(
            RecallItem("a", "甲站", false, "甲"),
            RecallItem("b", "野站", false, "乙"),
            RecallItem("c", "甲站", true, "丙"),
            RecallItem("d", "乙站", false, "丁"),
        )
        val result = RecallFilter.filter(items, blacklist = setOf("野站"), readIds = setOf("c"))
        assertEquals(listOf("a", "d"), result.kept.map { it.id })
        assertEquals(1, result.removedBlacklist)
        assertEquals(1, result.removedRead)
        assertFalse(result.allFiltered)
    }
}
