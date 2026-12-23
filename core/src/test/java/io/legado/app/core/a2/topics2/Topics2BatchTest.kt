package io.legado.app.core.a2.topics2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * topics2 三件（TopicAssigner / TopicMerger / TopicAggregateStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：条目按匹配分选最佳专题、阈值分桶；空条目集落 invalid
 * 空桶表；阈值与信号分越界落 clamped 夹值；同名专题按规范名合并；未归属条目冷启动
 * 兜底成单一桶；统计条目、桶、合并、未归属与平均分逐项对账。
 */
class Topics2BatchTest {

    /** 正常：标题命中专题名且信号分足够，进对应桶。 */
    @Test
    fun matchedItemLandsInBucket() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "红楼梦读后感", 0.6)),
            topicLabels = listOf("红楼梦"),
            threshold = 0.5,
        )
        assertTrue(outcome is AssignOutcome.Assumed)
        val assumed = outcome as AssignOutcome.Assumed
        assertEquals(1, assumed.buckets.size)
        assertEquals("红楼梦", assumed.buckets.first().label)
        assertTrue(assumed.unassigned.isEmpty())
    }

    /** 正常：匹配分低于阈值，条目进未归属清单。 */
    @Test
    fun lowScoreGoesUnassigned() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "无关标题", 0.2)),
            topicLabels = listOf("红楼梦"),
            threshold = 0.5,
        )
        val assumed = outcome as AssignOutcome.Assumed
        assertTrue(assumed.buckets.isEmpty())
        assertEquals(1, assumed.unassigned.size)
    }

    /** 边界：没有候选专题时条目全部未归属，桶表为空，落 Assumed。 */
    @Test
    fun emptyLabelsLeaveAllUnassigned() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "标题", 0.8)),
            topicLabels = emptyList(),
            threshold = 0.5,
        )
        val assumed = outcome as AssignOutcome.Assumed
        assertTrue(assumed.buckets.isEmpty())
        assertEquals(1, assumed.unassigned.size)
    }

    /** 非法：空条目集落 Invalid，回退桶表为空，不抛异常。 */
    @Test
    fun emptyItemSetIsInvalid() {
        val outcome = TopicAssigner.assign(emptyList(), listOf("甲"), threshold = 0.5)
        assertTrue(outcome is AssignOutcome.Invalid)
        assertTrue((outcome as AssignOutcome.Invalid).fallbackBuckets.isEmpty())
    }

    /** 边界：阈值大于 1 夹到 1 并落 Clamped。 */
    @Test
    fun thresholdAboveOneClamped() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "标题", 0.9)),
            topicLabels = listOf("甲"),
            threshold = 1.7,
        )
        assertTrue(outcome is AssignOutcome.Clamped)
        assertTrue((outcome as AssignOutcome.Clamped).reason.contains("阈值"))
    }

    /** 边界：阈值小于 0 夹到 0 并落 Clamped。 */
    @Test
    fun thresholdBelowZeroClamped() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "标题", 0.2)),
            topicLabels = listOf("甲"),
            threshold = -0.4,
        )
        assertTrue(outcome is AssignOutcome.Clamped)
    }

    /** 边界：阈值为 NaN 按 0 记账并落 Clamped。 */
    @Test
    fun nanThresholdClampedToZero() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "标题", 0.2)),
            topicLabels = listOf("甲"),
            threshold = Double.NaN,
        )
        assertTrue(outcome is AssignOutcome.Clamped)
    }

    /** 边界：信号分超 1 夹到 1 并落 Clamped，条目仍参与归属。 */
    @Test
    fun highSignalScoreClampedToOne() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "甲主题", 1.8)),
            topicLabels = listOf("甲"),
            threshold = 0.5,
        )
        assertTrue(outcome is AssignOutcome.Clamped)
        val clamped = outcome as AssignOutcome.Clamped
        assertEquals(1, clamped.buckets.size)
    }

    /** 边界：信号分非有限按 0 记账并落 Clamped。 */
    @Test
    fun nanSignalScoreClampedToZero() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "标题", Double.NaN)),
            topicLabels = listOf("甲"),
            threshold = 0.1,
        )
        assertTrue(outcome is AssignOutcome.Clamped)
        assertTrue((outcome as AssignOutcome.Clamped).unassigned.size == 1)
    }

    /** 正常：多个候选时取匹配分更高的专题。 */
    @Test
    fun bestLabelWins() {
        val outcome = TopicAssigner.assign(
            items = listOf(TopicItem("i1", "水浒人物", 0.4)),
            topicLabels = listOf("红楼梦", "水浒"),
            threshold = 0.3,
        )
        val assumed = outcome as AssignOutcome.Assumed
        assertEquals("水浒", assumed.buckets.first().label)
    }

    /** 辅助件：标题命中加奖励分，总分封顶 1.0。 */
    @Test
    fun matchScoreBonusCapsAtOne() {
        val item = TopicItem("i1", "甲乙", 0.9)
        assertEquals(1.0, TopicAssigner.matchScore(item, "甲乙"), 1e-9)
        // 标题不含「丙」无奖励分，回信号分原值 0.9（KDoc：信号分 + 标题奖励，封顶 1.0）。
        assertEquals(0.9, TopicAssigner.matchScore(item, "丙"), 1e-9)
    }

    /** 正常：同名桶按规范名合并，成员拼接，合并原桶数记 2。 */
    @Test
    fun duplicateBucketsMerged() {
        val buckets = listOf(
            TopicBucket(" 红楼梦 ", listOf(TopicItem("i1", "甲", 0.6)), 0.6),
            TopicBucket("红楼梦", listOf(TopicItem("i2", "乙", 0.5)), 0.5),
        )
        val merged = TopicMerger.mergeDuplicates(buckets)
        assertEquals(1, merged.size)
        assertEquals(2, merged.first().mergedCount)
        assertEquals(2, merged.first().members.size)
    }

    /** 辅助件：规范名去空白转小写；空名回退「未命名」。 */
    @Test
    fun normalizeLabelTrimsLowercases() {
        assertEquals("红楼", TopicMerger.normalizeLabel(" 红楼 "))
        assertEquals("未命名", TopicMerger.normalizeLabel("   "))
    }

    /** 正常：冷启动把未归属条目收进兜底桶；空成员也出桶，分数为 0。 */
    @Test
    fun coldStartBucketHoldsUnassigned() {
        val bucket = TopicMerger.coldStart(listOf(TopicItem("i9", "散条目", 0.1)))
        assertEquals(TopicMerger.COLD_START_LABEL, bucket.label)
        assertEquals(1, bucket.members.size)
        assertEquals(0.0, bucket.score, 1e-9)

        val empty = TopicMerger.coldStart(emptyList())
        assertTrue(empty.members.isEmpty())
    }

    /** 对账：条目、桶、合并、未归属计数与平均分逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordAssignedBucketMergedUnassignedAndAverage() {
        val recorder = TopicAggregateStatsRecorder()
        recorder.recordAssigned(0.8)
        recorder.recordAssigned(0.4)
        recorder.recordBucket()
        recorder.recordMerged(2)
        recorder.recordUnassigned()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.itemCount)
        assertEquals(1L, stats.bucketCount)
        assertEquals(2L, stats.mergedCount)
        assertEquals(1L, stats.unassignedCount)
        assertEquals(0.6, stats.averageScore, 1e-9)

        assertEquals(0L, TopicAggregateStats.EMPTY.itemCount)
        assertEquals(0.0, TopicAggregateStats.EMPTY.averageScore, 1e-9)
        assertEquals(0.0, TopicAggregateStatsRecorder().snapshot().averageScore, 1e-9)
    }
}
