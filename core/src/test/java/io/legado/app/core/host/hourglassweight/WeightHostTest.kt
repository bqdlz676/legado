package io.legado.app.core.host.hourglassweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序测试：打分、方案切换、剔除、TopK 夹取、平局决胜与统计逐条覆盖。 */
class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStats()

    private fun sample() = listOf(
        WeightRecord("A", accuracyError = 1.0, durationHours = 10.0),
        WeightRecord("B", accuracyError = 2.0, durationHours = 20.0),
        WeightRecord("C", accuracyError = 1.0, durationHours = 30.0)
    )

    @Test
    fun normal_ranking_balanced_top_is_c() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.OK, conclusion.code)
        assertEquals("C", conclusion.topK.first().id)
    }

    @Test
    fun precision_first_top_is_c() {
        val conclusion = host.evaluate(sample(), WeightScheme.PRECISION_FIRST, 3)
        assertEquals("C", conclusion.topK.first().id)
        assertEquals(0.7, conclusion.precisionWeight, 1e-9)
        assertEquals(0.3, conclusion.durationWeight, 1e-9)
    }

    @Test
    fun balanced_weights_recorded() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals(0.5, conclusion.precisionWeight, 1e-9)
        assertEquals(0.5, conclusion.durationWeight, 1e-9)
    }

    @Test
    fun negative_error_dropped() {
        val records = listOf(WeightRecord("X", -1.0, 10.0))
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ALL_INVALID, conclusion.code)
        assertEquals(1, conclusion.dropped.size)
    }

    @Test
    fun blank_id_dropped() {
        val records = listOf(WeightRecord("  ", 1.0, 10.0))
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ALL_INVALID, conclusion.code)
    }

    @Test
    fun nan_duration_dropped() {
        val records = listOf(WeightRecord("Y", 1.0, Double.NaN))
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.ALL_INVALID, conclusion.code)
    }

    @Test
    fun all_invalid_keeps_dropped() {
        val records = listOf(
            WeightRecord("Z", Double.POSITIVE_INFINITY, 10.0),
            WeightRecord("", 1.0, -2.0)
        )
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 3)
        assertEquals(2, conclusion.dropped.size)
        assertTrue(conclusion.entries.isEmpty())
    }

    @Test
    fun empty_input_code() {
        val conclusion = host.evaluate(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightCode.EMPTY, conclusion.code)
    }

    @Test
    fun all_equal_precision_score_one() {
        val records = listOf(
            WeightRecord("A", 2.0, 5.0),
            WeightRecord("B", 2.0, 15.0)
        )
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 2)
        assertTrue(conclusion.entries.all { it.precisionScore == 1.0 })
    }

    @Test
    fun all_equal_duration_score_one() {
        val records = listOf(
            WeightRecord("A", 1.0, 10.0),
            WeightRecord("B", 3.0, 10.0)
        )
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 2)
        assertTrue(conclusion.entries.all { it.durationScore == 1.0 })
    }

    @Test
    fun topk_clamped_to_valid_size() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 999)
        assertEquals(3, conclusion.topK.size)
    }

    @Test
    fun topk_zero_gives_empty_list() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 0)
        assertTrue(conclusion.topK.isEmpty())
    }

    @Test
    fun contribution_shares_sum_to_one() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        for (entry in conclusion.entries) {
            assertEquals(1.0, entry.precisionShare + entry.durationShare, 1e-9)
        }
    }

    @Test
    fun tie_break_falls_back_to_id_asc() {
        val records = listOf(
            WeightRecord("b", 1.0, 10.0),
            WeightRecord("a", 1.0, 10.0)
        )
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 2)
        assertEquals("a", conclusion.entries.first().id)
    }

    @Test
    fun precision_first_prefers_accuracy_over_duration() {
        val records = listOf(
            WeightRecord("D", 1.0, 5.0),
            WeightRecord("E", 3.0, 30.0)
        )
        val balanced = host.evaluate(records, WeightScheme.BALANCED, 2)
        val precise = host.evaluate(records, WeightScheme.PRECISION_FIRST, 2)
        // 均衡方案两者总分打平；精度优先方案 D 靠精度取胜。
        assertEquals("D", precise.topK.first().id)
        assertTrue(balanced.entries.first().composite in 0.49..0.51)
    }

    @Test
    fun longer_duration_scores_higher_same_error() {
        val records = listOf(
            WeightRecord("S", 1.0, 10.0),
            WeightRecord("L", 1.0, 30.0)
        )
        val conclusion = host.evaluate(records, WeightScheme.BALANCED, 2)
        val long = conclusion.entries.first { it.id == "L" }
        val short = conclusion.entries.first { it.id == "S" }
        assertTrue(long.durationScore > short.durationScore)
    }

    @Test
    fun evaluate_idempotent() {
        val first = host.evaluate(sample(), WeightScheme.BALANCED, 2)
        val second = host.evaluate(sample(), WeightScheme.BALANCED, 2)
        assertEquals(first.topK.map { it.id }, second.topK.map { it.id })
    }

    @Test
    fun stats_mean_and_median() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        val report = stats.analyze(conclusion)
        assertEquals(3, report.count)
        assertTrue(report.meanComposite in 0.0..1.0)
        assertTrue(report.medianComposite in 0.0..1.0)
    }

    @Test
    fun stats_top_share() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        val report = stats.analyze(conclusion)
        assertTrue(report.topShare in 0.0..1.0)
        assertEquals("C", report.topEntryId)
    }

    @Test
    fun stats_leader_gap_positive_for_two() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        val report = stats.analyze(conclusion)
        assertTrue(report.leaderGap >= 0.0)
        assertTrue(report.scoreRange >= 0.0)
    }

    @Test
    fun stats_empty_report_zero() {
        val conclusion = host.evaluate(emptyList(), WeightScheme.BALANCED, 3)
        val report = stats.analyze(conclusion)
        assertEquals(0, report.count)
        assertEquals("", report.topEntryId)
    }

    // 对账 · 按标识回查条目；归一极值区间回查最小最大误差与时长。
    @Test
    fun `find by id and normal range bounds`() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        assertEquals("C", host.findById(conclusion.entries, "C")!!.id)
        val range = host.normalRange(sample())
        assertEquals(1.0, range.minError, 1e-9)
        assertEquals(2.0, range.maxError, 1e-9)
        assertEquals(10.0, range.minDuration, 1e-9)
        assertEquals(30.0, range.maxDuration, 1e-9)
    }

    // 对账 · 有效率与 TopK 容量：三条全有效、全量取回，比率均为一。
    @Test
    fun `validity rate and topk capacity full`() {
        val conclusion = host.evaluate(sample(), WeightScheme.BALANCED, 3)
        val report = stats.analyze(conclusion)
        assertEquals(1.0, report.validityRate, 1e-9)
        assertEquals(1.0, report.topKCapacity, 1e-9)
    }
}
