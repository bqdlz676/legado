package io.legado.app.core.a2.bucket2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bucket2 三件（Model / Bucket2 / Bucket2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：等宽按区间、等频按位次；分位线性插值；IQR 栅栏判离群；
 * 空样本 INVALID，全等退化 ASSUMED，箱数 ≤0 兜底 10，箱数超样本量 CLAMPED 到样本量。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Bucket2Test {

    /** 正常：等宽五箱各收一点，边界线数为箱数 +1，全 PLAIN。 */
    @Test
    fun widthPlainFiveBuckets() {
        val r = Bucket2.equalWidth(listOf(1.0, 2.0, 3.0, 4.0, 5.0), bins = 5)
        assertEquals(BinMode2.EQUAL_WIDTH, r.mode)
        assertEquals(5, r.buckets.size)
        assertEquals(6, r.edges.size)
        assertTrue(r.buckets.all { it.count == 1L })
        assertEquals(1.0, r.min, 1e-9)
        assertEquals(5.0, r.max, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：等宽两点落前箱、两点落后箱，末点端点误差夹回末箱。 */
    @Test
    fun widthBucketAssignment() {
        val r = Bucket2.equalWidth(listOf(1.0, 2.0, 3.0, 4.0), bins = 2)
        assertEquals(2, r.buckets.size)
        assertEquals(2L, r.buckets[0].count)
        assertEquals(2L, r.buckets[1].count)
    }

    /** 正常：等频三箱各收两点，区间按排序位次对齐。 */
    @Test
    fun frequencyBalancedSplit() {
        val r = Bucket2.equalFrequency(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0), bins = 3)
        assertEquals(3, r.buckets.size)
        assertTrue(r.buckets.all { it.count == 2L })
        assertEquals(1.0, r.buckets[0].lo, 1e-9)
        assertEquals(2.0, r.buckets[0].hi, 1e-9)
        assertEquals(5.0, r.buckets[2].lo, 1e-9)
        assertEquals(6.0, r.buckets[2].hi, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 边界：奇数样本等频两箱计数 2 / 3，差不超过 1。 */
    @Test
    fun frequencyUnevenSplitCounts() {
        val r = Bucket2.equalFrequency(listOf(1.0, 2.0, 3.0, 4.0, 5.0), bins = 2)
        assertEquals(2, r.buckets.size)
        assertEquals(2L, r.buckets[0].count)
        assertEquals(3L, r.buckets[1].count)
    }

    /** 正常：固定三档 P50 / P90 / P99 线性插值对账。 */
    @Test
    fun quantilesFixedThreePoints() {
        val q = Bucket2.quantiles(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0))
        assertEquals(3, q.size)
        assertEquals(0.50, q[0].p, 1e-9)
        assertEquals(5.5, q[0].value, 1e-9)
        assertEquals(0.90, q[1].p, 1e-9)
        assertEquals(9.1, q[1].value, 1e-9)
        assertEquals(0.99, q[2].p, 1e-9)
        assertEquals(9.91, q[2].value, 1e-9)
        assertTrue(q.all { it.mark == Mark2.PLAIN })
    }

    /** 正常：p=0 取最小、p=1 取最大，不插值。 */
    @Test
    fun quantileEndpointsTakeExtremes() {
        val samples = listOf(2.0, 4.0, 6.0)
        assertEquals(2.0, Bucket2.percentile(samples, 0.0).value, 1e-9)
        assertEquals(6.0, Bucket2.percentile(samples, 1.0).value, 1e-9)
    }

    /** 正常：IQR 栅栏把高值离群点（下标 6）标出，其余保留。 */
    @Test
    fun outlierFlagsHighValue() {
        val samples = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 100.0)
        val r = Bucket2.outliersIqr(samples)
        assertEquals(3.0, r.iqr, 1e-9)
        assertEquals(-2.0, r.lowFence, 1e-9)
        assertEquals(10.0, r.highFence, 1e-9)
        assertEquals(listOf(6), r.indices)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：紧凑序列无越界点，离群下标为空。 */
    @Test
    fun outlierNoneInTightSeries() {
        val r = Bucket2.outliersIqr(listOf(10.0, 11.0, 12.0, 13.0, 14.0))
        assertTrue(r.indices.isEmpty())
        assertEquals(2.0, r.iqr, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 边界：全等样本退化为单箱，全部入一箱，标 ASSUMED。 */
    @Test
    fun degenerateSingleBucket() {
        val r = Bucket2.equalWidth(listOf(3.0, 3.0, 3.0), bins = 4)
        assertEquals(1, r.buckets.size)
        assertEquals(3L, r.buckets[0].count)
        assertEquals(2, r.edges.size)
        assertEquals(Mark2.ASSUMED, r.mark)
    }

    /** 边界：等频箱数大于样本量，夹回样本量并标 CLAMPED。 */
    @Test
    fun frequencyClampedBinsToSampleCount() {
        val r = Bucket2.equalFrequency(listOf(1.0, 2.0, 3.0), bins = 10)
        assertEquals(3, r.buckets.size)
        assertTrue(r.buckets.all { it.count == 1L })
        assertEquals(Mark2.CLAMPED, r.mark)
    }

    /** 边界：分位概率越界夹回端点，标 CLAMPED，不取越界插值。 */
    @Test
    fun quantileProbabilityClamped() {
        val up = Bucket2.percentile(listOf(1.0, 2.0, 3.0), 1.5)
        assertEquals(Mark2.CLAMPED, up.mark)
        assertEquals(3.0, up.value, 1e-9)
        val down = Bucket2.percentile(listOf(1.0, 2.0, 3.0), -0.2)
        assertEquals(Mark2.CLAMPED, down.mark)
        assertEquals(1.0, down.value, 1e-9)
    }

    /** 正常：画像累加器对账轮次 / 样本 / 箱数 / 离群条数，三态分桶归零。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Bucket2Stats2Recorder()
        recorder.recordHistogram(Bucket2.equalWidth(listOf(1.0, 2.0, 3.0, 4.0), bins = 2))
        recorder.recordOutliers(Bucket2.outliersIqr(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 100.0)))
        recorder.recordQuantile(Bucket2.percentile(listOf(1.0, 2.0, 3.0), 0.5))
        val s = recorder.snapshot()
        assertEquals(3L, s.rounds)
        assertEquals(4L, s.sampleCount)
        assertEquals(2L, s.bucketCount)
        assertEquals(1L, s.outlierCount)
        assertEquals(0L, s.assumedCount)
        assertEquals(0L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        val fresh = Bucket2Stats2Recorder().snapshot()
        assertEquals(Bucket2Stats2.Empty, fresh)
    }

    /** 非法：空样本分桶返空结构，标 INVALID，不抛异常、不除零。 */
    @Test
    fun emptyWidthInvalid() {
        val r = Bucket2.equalWidth(emptyList(), bins = 5)
        assertTrue(r.buckets.isEmpty())
        assertTrue(r.edges.isEmpty())
        assertEquals(0, r.total)
        assertTrue(r.min.isNaN())
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 非法：箱数 ≤0 判 INVALID，兜底取 10 箱；负值同样兜底。 */
    @Test
    fun invalidBinsFallbackTen() {
        val zero = Bucket2.equalWidth(listOf(1.0, 2.0, 3.0), bins = 0)
        assertEquals(Mark2.INVALID, zero.mark)
        assertEquals(10, zero.buckets.size)
        val neg = Bucket2.equalFrequency(listOf(1.0, 2.0, 3.0), bins = -2)
        assertEquals(Mark2.INVALID, neg.mark)
        assertEquals(10, neg.buckets.size)
    }

    /** 非法：空样本分位返 NaN 占位标 INVALID；空序列离群标 INVALID，两点样本不足标 ASSUMED。 */
    @Test
    fun emptyQuantileAndOutliersInvalid() {
        val q = Bucket2.percentile(emptyList(), 0.5)
        assertTrue(q.value.isNaN())
        assertEquals(Mark2.INVALID, q.mark)
        val emptyOut = Bucket2.outliersIqr(emptyList())
        assertTrue(emptyOut.indices.isEmpty())
        assertTrue(emptyOut.lowFence.isNaN())
        assertEquals(Mark2.INVALID, emptyOut.mark)
        val two = Bucket2.outliersIqr(listOf(1.0, 2.0))
        assertEquals(Mark2.ASSUMED, two.mark)
        assertFalse(two.indices.isNotEmpty())
    }
}
