package io.legado.app.core.host.shelfmeniscus7

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfmeniscus7 跨距桶直方图状态机纯 JVM 单测。
 *
 * 判据回源 W622 §A：span [0,20]；bucket = span / 4（0..5，共 6 桶）；
 * scoreMilli = round(10000.0 * Σ(i * c_i) / (5 * totalCount))，全空取 0；
 * modeBucket 取计数最大桶，并列取下标最小者，全空取 0。
 * 断言按计数向量、总数、众数、得分逐项全等比对，改坏即红。
 */
class SpanBucketHistogramHostTest {

    private fun vector(host: SpanBucketHistogramHost): List<Int> {
        val snap = host.snapshot()
        return listOf(
            snap["bucket0Count"]!!,
            snap["bucket1Count"]!!,
            snap["bucket2Count"]!!,
            snap["bucket3Count"]!!,
            snap["bucket4Count"]!!,
            snap["bucket5Count"]!!,
        )
    }

    // 空态：总数 0，众数 0，得分 0，键序与快照声明一致。
    @Test
    fun `sm7 empty state zero and keys`() {
        val host = SpanBucketHistogramHost()
        assertEquals(0, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(
            listOf(
                "bucket0Count", "bucket1Count", "bucket2Count",
                "bucket3Count", "bucket4Count", "bucket5Count",
                "totalCount", "modeBucket", "scoreMilli",
            ),
            host.snapshot().keys.toList(),
        )
    }

    // 单点落桶：20 落桶 5，总数 1，众数 5，得分 10000。
    @Test
    fun `sm7 single push twenty lands bucket five`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 单点落桶：0 落桶 0，得分 0，众数 0。
    @Test
    fun `sm7 single push zero lands bucket zero score zero`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        assertEquals(listOf(1, 0, 0, 0, 0, 0), vector(host))
        // 依生产件 KDoc：众数取计数最大桶下标，单点落桶 0 → modeBucket=0。
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 并列 mode 取小下标：20 与 8 各落桶 5、桶 2，计数并列，众数取 2。
    @Test
    fun `sm7 tie mode picks smaller index`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        assertEquals(listOf(0, 0, 1, 0, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 全桶均匀：0/4/8/12/16/20 各落一桶，每桶 1，众数 0，得分 5000。
    @Test
    fun `sm7 all buckets uniform`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        host.dispatch(SpanBucketHistogramEvent.Push(4))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        host.dispatch(SpanBucketHistogramEvent.Push(16))
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        assertEquals(listOf(1, 1, 1, 1, 1, 1), vector(host))
        assertEquals(6, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 只落最大桶：两次 20 都落桶 5，得分恒为 10000。
    @Test
    fun `sm7 only max bucket score ten thousand`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        assertEquals(listOf(0, 0, 0, 0, 0, 2), vector(host))
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 只落 0 桶：两次 0 都落桶 0，得分恒为 0。
    @Test
    fun `sm7 only zero bucket score zero`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        assertEquals(listOf(2, 0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 1 步：20。
    @Test
    fun `sm7 baseline seq1 step one`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 步：20, 8。
    @Test
    fun `sm7 baseline seq1 step two`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        assertEquals(listOf(0, 0, 1, 0, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 步：20, 8, 0。
    @Test
    fun `sm7 baseline seq1 step three`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        assertEquals(listOf(1, 0, 1, 0, 0, 1), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(4667, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 4 步：20, 8, 0, 16。
    @Test
    fun `sm7 baseline seq1 step four`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        host.dispatch(SpanBucketHistogramEvent.Push(16))
        assertEquals(listOf(1, 0, 1, 0, 1, 1), vector(host))
        assertEquals(4, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5500, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 5 步终态：20, 8, 0, 16, 4。
    @Test
    fun `sm7 baseline seq1 step five final`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        host.dispatch(SpanBucketHistogramEvent.Push(0))
        host.dispatch(SpanBucketHistogramEvent.Push(16))
        host.dispatch(SpanBucketHistogramEvent.Push(4))
        assertEquals(listOf(1, 1, 1, 0, 1, 1), vector(host))
        assertEquals(5, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(4800, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 1 步：12。
    @Test
    fun `sm7 baseline seq2 step one`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        assertEquals(listOf(0, 0, 0, 1, 0, 0), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(3, host.snapshot()["modeBucket"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 2 步：12, 12。
    @Test
    fun `sm7 baseline seq2 step two`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        assertEquals(listOf(0, 0, 0, 2, 0, 0), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(3, host.snapshot()["modeBucket"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 3 步终态：12, 12, 13。
    @Test
    fun `sm7 baseline seq2 step three final`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        host.dispatch(SpanBucketHistogramEvent.Push(12))
        host.dispatch(SpanBucketHistogramEvent.Push(13))
        assertEquals(listOf(0, 0, 0, 3, 0, 0), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(3, host.snapshot()["modeBucket"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 越界上界：200 钳到 20，落桶 5，spanClampCount +1，原始值不落桶。
    @Test
    fun `sm7 clamp upper bound`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(200))
        assertEquals(20, host.state().span)
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 越界下界：-5 钳到 0，落桶 0，spanClampCount +1。
    @Test
    fun `sm7 clamp lower bound`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(-5))
        assertEquals(0, host.state().span)
        assertEquals(listOf(1, 0, 0, 0, 0, 0), vector(host))
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // Reset 全清：投递若干后 Reset，六桶与总数归零，众数 0，得分 0。
    @Test
    fun `sm7 reset clears buckets and total`() {
        val host = SpanBucketHistogramHost()
        host.dispatch(SpanBucketHistogramEvent.Push(20))
        host.dispatch(SpanBucketHistogramEvent.Push(8))
        host.dispatch(SpanBucketHistogramEvent.Push(16))
        host.dispatch(SpanBucketHistogramEvent.Reset)
        assertEquals(listOf(0, 0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().span)
    }
}
