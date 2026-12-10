package io.legado.app.core.host.readingchartarium7

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingchartarium7 纸页桶直方图状态机纯 JVM 单测。
 *
 * 判据回源 W622 §C：sheets [0,40]；bucket = sheets / 8（0..5，共 6 桶）；
 * scoreMilli = round(10000.0 * Σ(i * c_i) / (5 * totalCount))，全空取 0；
 * modeBucket 取计数最大桶，并列取下标最小者，全空取 0。
 * 断言按计数向量、总数、众数、得分逐项全等比对，改坏即红。
 */
class SheetBucketHistogramHostTest {

    private fun vector(host: SheetBucketHistogramHost): List<Int> {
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
    fun `rc7 empty state zero and keys`() {
        val host = SheetBucketHistogramHost()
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

    // 单点落桶：40 落桶 5，总数 1，众数 5，得分 10000。
    @Test
    fun `rc7 single push forty lands bucket five`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 单点落桶：0 落桶 0，得分 0，众数 0。
    @Test
    fun `rc7 single push zero lands bucket zero score zero`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(0))
        assertEquals(listOf(1, 0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 并列 mode 取小下标：40 与 16 各落桶 5、桶 2，计数并列，众数取 2。
    @Test
    fun `rc7 tie mode picks smaller index`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        assertEquals(listOf(0, 0, 1, 0, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 全桶均匀：0/8/16/24/32/40 各落一桶，每桶 1，众数 0，得分 5000。
    @Test
    fun `rc7 all buckets uniform`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(0))
        host.dispatch(SheetBucketHistogramEvent.Push(8))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        host.dispatch(SheetBucketHistogramEvent.Push(24))
        host.dispatch(SheetBucketHistogramEvent.Push(32))
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        assertEquals(listOf(1, 1, 1, 1, 1, 1), vector(host))
        assertEquals(6, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 只落最大桶：两次 40 都落桶 5，得分恒为 10000。
    @Test
    fun `rc7 only max bucket score ten thousand`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        assertEquals(listOf(0, 0, 0, 0, 0, 2), vector(host))
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 只落 0 桶：两次 0 都落桶 0，得分恒为 0。
    @Test
    fun `rc7 only zero bucket score zero`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(0))
        host.dispatch(SheetBucketHistogramEvent.Push(0))
        assertEquals(listOf(2, 0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 1 步：40。
    @Test
    fun `rc7 baseline seq1 step one`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(5, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 步：40, 16。
    @Test
    fun `rc7 baseline seq1 step two`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        assertEquals(listOf(0, 0, 1, 0, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 步：40, 16, 8。
    @Test
    fun `rc7 baseline seq1 step three`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        host.dispatch(SheetBucketHistogramEvent.Push(8))
        assertEquals(listOf(0, 1, 1, 0, 0, 1), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(1, host.snapshot()["modeBucket"])
        assertEquals(5333, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 4 步：40, 16, 8, 32。
    @Test
    fun `rc7 baseline seq1 step four`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        host.dispatch(SheetBucketHistogramEvent.Push(8))
        host.dispatch(SheetBucketHistogramEvent.Push(32))
        assertEquals(listOf(0, 1, 1, 0, 1, 1), vector(host))
        assertEquals(4, host.snapshot()["totalCount"])
        assertEquals(1, host.snapshot()["modeBucket"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 5 步终态：40, 16, 8, 32, 24。
    @Test
    fun `rc7 baseline seq1 step five final`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        host.dispatch(SheetBucketHistogramEvent.Push(8))
        host.dispatch(SheetBucketHistogramEvent.Push(32))
        host.dispatch(SheetBucketHistogramEvent.Push(24))
        assertEquals(listOf(0, 1, 1, 1, 1, 1), vector(host))
        assertEquals(5, host.snapshot()["totalCount"])
        assertEquals(1, host.snapshot()["modeBucket"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 1 步：20。
    @Test
    fun `rc7 baseline seq2 step one`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(20))
        assertEquals(listOf(0, 0, 1, 0, 0, 0), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 2 步：20, 21。
    @Test
    fun `rc7 baseline seq2 step two`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(20))
        host.dispatch(SheetBucketHistogramEvent.Push(21))
        assertEquals(listOf(0, 0, 2, 0, 0, 0), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 3 步终态：20, 21, 22。
    @Test
    fun `rc7 baseline seq2 step three final`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(20))
        host.dispatch(SheetBucketHistogramEvent.Push(21))
        host.dispatch(SheetBucketHistogramEvent.Push(22))
        assertEquals(listOf(0, 0, 3, 0, 0, 0), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 越界上界：999 钳到 40，落桶 5，sheetsClampCount +1，原始值不落桶。
    @Test
    fun `rc7 clamp upper bound`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(999))
        assertEquals(40, host.state().sheets)
        assertEquals(listOf(0, 0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 越界下界：-7 钳到 0，落桶 0，sheetsClampCount +1。
    @Test
    fun `rc7 clamp lower bound`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(-7))
        assertEquals(0, host.state().sheets)
        assertEquals(listOf(1, 0, 0, 0, 0, 0), vector(host))
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // Reset 全清：投递若干后 Reset，六桶与总数归零，众数 0，得分 0。
    @Test
    fun `rc7 reset clears buckets and total`() {
        val host = SheetBucketHistogramHost()
        host.dispatch(SheetBucketHistogramEvent.Push(40))
        host.dispatch(SheetBucketHistogramEvent.Push(16))
        host.dispatch(SheetBucketHistogramEvent.Push(32))
        host.dispatch(SheetBucketHistogramEvent.Reset)
        assertEquals(listOf(0, 0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().sheets)
    }
}
