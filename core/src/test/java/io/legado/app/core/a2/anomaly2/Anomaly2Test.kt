package io.legado.app.core.a2.anomaly2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 离群检测 / 稳健 z 分数 / 统计对账单测：锁定均值标准差判定、阈值非法兜底、
 * 样本不足不判定、MAD 退化兜底、阈值判离群与快照对账。纯 JVM，仅 junit 与同包类型。
 */
class Anomaly2Test {

    @Test
    fun `in-range value is not outlier`() {
        // 断言①：落在均值附近的待判值不判离群，偏差计入统计。
        val result = OutlierDetect.detect(listOf(1.0, 2.0, 3.0, 4.0, 5.0), value = 3.0, k = 3.0)
        assertFalse(result.outlier)
        assertFalse(result.sparse)
        assertFalse(result.invalid)
        assertEquals(0.0, result.deviation, 1e-9)
    }

    @Test
    fun `far away value is flagged outlier`() {
        // 断言②：偏离均值超过 3 倍标准差判离群。
        val result = OutlierDetect.detect(listOf(1.0, 2.0, 3.0, 4.0, 5.0), value = 10.0, k = 3.0)
        assertTrue(result.outlier)
        assertEquals(7.0, result.deviation, 1e-9)
    }

    @Test
    fun `k below zero is invalid and falls back to default`() {
        // 断言③：k ≤0 判 invalid，阈值退回默认 3 倍，仍完成一次检测。
        val result = OutlierDetect.detect(listOf(1.0, 2.0, 3.0, 4.0, 5.0), value = 10.0, k = -2.0)
        assertTrue(result.invalid)
        assertEquals(OutlierDetect.DEFAULT_K, result.appliedK, 1e-9)
    }

    @Test
    fun `fewer than three samples is sparse and not judged`() {
        // 断言④：样本数 <3 标 sparse，不做离群判定，outlier 恒 false。
        val result = OutlierDetect.detect(listOf(1.0, 2.0), value = 100.0, k = 3.0)
        assertTrue(result.sparse)
        assertFalse(result.outlier)
    }

    @Test
    fun `empty samples are sparse without crash`() {
        // 断言⑤：空样本集标 sparse，偏差按与自身差值 0 计，不除零、不抛异常。
        val result = OutlierDetect.detect(emptyList(), value = 4.0, k = 3.0)
        assertTrue(result.sparse)
        assertFalse(result.outlier)
        assertEquals(0.0, result.deviation, 1e-9)
    }

    @Test
    fun `zero stddev equal value is not outlier`() {
        // 断言⑥：全体样本同值、待判值相同，标准差为 0 不除零，不判离群。
        val result = OutlierDetect.detect(listOf(5.0, 5.0, 5.0), value = 5.0, k = 3.0)
        assertFalse(result.outlier)
        val different = OutlierDetect.detect(listOf(5.0, 5.0, 5.0), value = 6.0, k = 3.0)
        assertTrue(different.outlier)
    }

    @Test
    fun `robust z near median is near zero`() {
        // 断言⑦：待判值等于中位数，稳健 z 分数接近 0，不标 degenerate。
        val result = RobustZ.score(listOf(1.0, 2.0, 3.0, 4.0, 5.0), value = 3.0, threshold = 3.0)
        assertEquals(0.0, result.z, 1e-9)
        assertFalse(result.degenerate)
        assertFalse(result.outlier)
    }

    @Test
    fun `zero mad is degenerate with zero score`() {
        // 断言⑧：MAD 为 0（样本无离散度）判 degenerate，z 记 0，不除零。
        val result = RobustZ.score(listOf(7.0, 7.0, 7.0), value = 7.0, threshold = 3.0)
        assertTrue(result.degenerate)
        assertEquals(0.0, result.z, 1e-9)
        assertFalse(result.outlier)
    }

    @Test
    fun `robust z over threshold is outlier`() {
        // 断言⑨：稳健 z 绝对值超阈值判离群。
        val result = RobustZ.score(listOf(1.0, 2.0, 3.0, 4.0, 5.0), value = 100.0, threshold = 3.0)
        assertTrue(result.outlier)
        assertFalse(result.degenerate)
    }

    @Test
    fun `stats reconcile counts average deviation and ratio`() {
        // 断言⑩：一轮正常、一轮离群、一轮样本不足、一轮 MAD 退化，四类计数、
        // 平均偏差与异常比例逐项对账。
        val recorder = AnomalyStatsRecorder()
        recorder.recordDetect(OutlierDetect.detect(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 3.0, 3.0))
        recorder.recordDetect(OutlierDetect.detect(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 10.0, 3.0))
        recorder.recordDetect(OutlierDetect.detect(listOf(1.0, 2.0), 99.0, 3.0))
        recorder.recordZ(RobustZ.score(listOf(7.0, 7.0, 7.0), 7.0, 3.0), deviation = 0.0)
        val stats = recorder.snapshot()
        assertEquals(4, stats.detectCount)
        assertEquals(1, stats.outlierCount)
        assertEquals(1, stats.sparseCount)
        assertEquals(1, stats.degenerateCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(104.5 / 4.0, stats.avgDeviation, 1e-9)
        assertEquals(1.0 / 4.0, stats.anomalyRatio, 1e-9)
    }

    @Test
    fun `empty recorder snapshot is zero`() {
        // 断言⑪：空累加器快照全归零；无检测时平均偏差与比例为 0，不走除法。
        val stats = AnomalyStatsRecorder().snapshot()
        assertEquals(AnomalyStats.Empty, stats)
        assertEquals(0, stats.detectCount)
        assertEquals(0.0, stats.avgDeviation, 1e-9)
        assertEquals(0.0, stats.anomalyRatio, 1e-9)
    }

    @Test
    fun `even length median averages two middle values`() {
        // 断言⑫：偶数条样本中位数取中间两值平均，待判值居中时 z 为 0。
        val result = RobustZ.score(listOf(1.0, 2.0, 3.0, 4.0), value = 2.5, threshold = 3.0)
        assertEquals(0.0, result.z, 1e-9)
        assertFalse(result.outlier)
    }

    @Test
    fun `invalid k still counts as a detect call`() {
        // 断言⑬：阈值非法的检测同样计入检测次数，invalid 计数 +1，不丢一轮。
        val recorder = AnomalyStatsRecorder()
        recorder.recordDetect(OutlierDetect.detect(listOf(1.0, 2.0, 3.0), 3.0, k = 0.0))
        val stats = recorder.snapshot()
        assertEquals(1, stats.detectCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `negative samples are handled symmetrically`() {
        // 断言⑭：负样本基线对称工作，居中待判值偏差为 0，不判离群。
        val result = OutlierDetect.detect(listOf(-5.0, -4.0, -3.0, -2.0, -1.0), value = -3.0, k = 3.0)
        assertFalse(result.outlier)
        assertEquals(0.0, result.deviation, 1e-9)
    }
}
