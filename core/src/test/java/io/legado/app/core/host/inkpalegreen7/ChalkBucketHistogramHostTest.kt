package io.legado.app.core.host.inkpalegreen7

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen7 粉笔色桶直方图状态机纯 JVM 单测。
 *
 * 判据回源 W622 §B：chalk [0,9]；bucket = chalk / 2（0..4，共 5 桶）；
 * scoreMilli = round(10000.0 * Σ(i * c_i) / (4 * totalCount))，全空取 0；
 * modeBucket 取计数最大桶，并列取下标最小者，全空取 0。
 * 断言按计数向量、总数、众数、得分逐项全等比对，改坏即红。
 */
class ChalkBucketHistogramHostTest {

    private fun vector(host: ChalkBucketHistogramHost): List<Int> {
        val snap = host.snapshot()
        return listOf(
            snap["bucket0Count"]!!,
            snap["bucket1Count"]!!,
            snap["bucket2Count"]!!,
            snap["bucket3Count"]!!,
            snap["bucket4Count"]!!,
        )
    }

    // 空态：总数 0，众数 0，得分 0，键序与快照声明一致。
    @Test
    fun `ip7 empty state zero and keys`() {
        val host = ChalkBucketHistogramHost()
        assertEquals(0, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(
            listOf(
                "bucket0Count", "bucket1Count", "bucket2Count",
                "bucket3Count", "bucket4Count",
                "totalCount", "modeBucket", "scoreMilli",
            ),
            host.snapshot().keys.toList(),
        )
    }

    // 单点落桶：9 落桶 4，总数 1，众数 4，得分 10000。
    @Test
    fun `ip7 single push nine lands bucket four`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        assertEquals(listOf(0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(4, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 单点落桶：0 落桶 0，得分 0，众数 0。
    @Test
    fun `ip7 single push zero lands bucket zero score zero`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(0))
        assertEquals(listOf(1, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 并列 mode 取小下标：9 与 4 各落桶 4、桶 2，计数并列，众数取 2。
    @Test
    fun `ip7 tie mode picks smaller index`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        assertEquals(listOf(0, 0, 1, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 全桶均匀：0/2/4/6/9 各落一桶，每桶 1，众数 0，得分 5000。
    @Test
    fun `ip7 all buckets uniform`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(0))
        host.dispatch(ChalkBucketHistogramEvent.Push(2))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        host.dispatch(ChalkBucketHistogramEvent.Push(6))
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        assertEquals(listOf(1, 1, 1, 1, 1), vector(host))
        assertEquals(5, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 只落最大桶：两次 9 都落桶 4，得分恒为 10000。
    @Test
    fun `ip7 only max bucket score ten thousand`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        assertEquals(listOf(0, 0, 0, 0, 2), vector(host))
        assertEquals(4, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 只落 0 桶：两次 0 都落桶 0，得分恒为 0。
    @Test
    fun `ip7 only zero bucket score zero`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(0))
        host.dispatch(ChalkBucketHistogramEvent.Push(0))
        assertEquals(listOf(2, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 1 步：9。
    @Test
    fun `ip7 baseline seq1 step one`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        assertEquals(listOf(0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(4, host.snapshot()["modeBucket"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 步：9, 4。
    @Test
    fun `ip7 baseline seq1 step two`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        assertEquals(listOf(0, 0, 1, 0, 1), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 步：9, 4, 1。
    @Test
    fun `ip7 baseline seq1 step three`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        host.dispatch(ChalkBucketHistogramEvent.Push(1))
        assertEquals(listOf(1, 0, 1, 0, 1), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 4 步：9, 4, 1, 7。
    @Test
    fun `ip7 baseline seq1 step four`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        host.dispatch(ChalkBucketHistogramEvent.Push(1))
        host.dispatch(ChalkBucketHistogramEvent.Push(7))
        assertEquals(listOf(1, 0, 1, 1, 1), vector(host))
        assertEquals(4, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5625, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 5 步终态：9, 4, 1, 7, 2。
    @Test
    fun `ip7 baseline seq1 step five final`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        host.dispatch(ChalkBucketHistogramEvent.Push(1))
        host.dispatch(ChalkBucketHistogramEvent.Push(7))
        host.dispatch(ChalkBucketHistogramEvent.Push(2))
        assertEquals(listOf(1, 1, 1, 1, 1), vector(host))
        assertEquals(5, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 1 步：5。
    @Test
    fun `ip7 baseline seq2 step one`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(5))
        assertEquals(listOf(0, 0, 1, 0, 0), vector(host))
        assertEquals(1, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 2 步：5, 5。
    @Test
    fun `ip7 baseline seq2 step two`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(5))
        host.dispatch(ChalkBucketHistogramEvent.Push(5))
        assertEquals(listOf(0, 0, 2, 0, 0), vector(host))
        assertEquals(2, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 3 步终态：5, 5, 6。
    @Test
    fun `ip7 baseline seq2 step three final`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(5))
        host.dispatch(ChalkBucketHistogramEvent.Push(5))
        host.dispatch(ChalkBucketHistogramEvent.Push(6))
        assertEquals(listOf(0, 0, 2, 1, 0), vector(host))
        assertEquals(3, host.snapshot()["totalCount"])
        assertEquals(2, host.snapshot()["modeBucket"])
        assertEquals(5833, host.snapshot()["scoreMilli"])
    }

    // 越界上界：99 钳到 9，落桶 4，chalkClampCount +1，原始值不落桶。
    @Test
    fun `ip7 clamp upper bound`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(99))
        assertEquals(9, host.state().chalk)
        assertEquals(listOf(0, 0, 0, 0, 1), vector(host))
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 越界下界：-3 钳到 0，落桶 0，chalkClampCount +1。
    @Test
    fun `ip7 clamp lower bound`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(listOf(1, 0, 0, 0, 0), vector(host))
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // Reset 全清：投递若干后 Reset，五桶与总数归零，众数 0，得分 0。
    @Test
    fun `ip7 reset clears buckets and total`() {
        val host = ChalkBucketHistogramHost()
        host.dispatch(ChalkBucketHistogramEvent.Push(9))
        host.dispatch(ChalkBucketHistogramEvent.Push(4))
        host.dispatch(ChalkBucketHistogramEvent.Push(7))
        host.dispatch(ChalkBucketHistogramEvent.Reset)
        assertEquals(listOf(0, 0, 0, 0, 0), vector(host))
        assertEquals(0, host.snapshot()["totalCount"])
        assertEquals(0, host.snapshot()["modeBucket"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().chalk)
    }
}
