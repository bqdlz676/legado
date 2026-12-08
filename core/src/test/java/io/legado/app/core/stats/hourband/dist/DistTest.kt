package io.legado.app.core.stats.hourband.dist

import io.legado.app.core.stats.hourband.slot.HourSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dist 子包单测：同格累加、负读数钳 0、24 格补零、并列峰谷取靠前、全零占比不除零。
 * 纯 JVM；只写不跑，编译留待云端 CI。偏移 0，毫秒即 UTC 时刻。
 */
class DistTest {

    private fun entry(hour: Int, seconds: Long) =
        HourHistogram.Entry(hour.toLong() * 3_600_000L, seconds)

    /** 主分布：9 点 300+120+(-50 钳 0)，21 点 600，3 点 100；共 5 笔 1120 秒。 */
    private fun mainHistogram(): HourHistogram = HourHistogram.build(
        listOf(
            entry(9, 300),
            entry(9, 120),
            entry(9, -50),
            entry(21, 600),
            entry(3, 100),
        ),
        0,
    )

    // —— 同格累加与负读数 ——

    @Test
    fun `同格累加秒数负读数钳 0 笔数照记`() {
        val hist = mainHistogram()
        val bucket9 = hist.buckets[9]
        assertEquals(420, bucket9.seconds)
        assertEquals(3, bucket9.count)
        assertEquals(600, hist.buckets[21].seconds)
        assertEquals(100, hist.buckets[3].seconds)
    }

    @Test
    fun `24 格齐全按序补零`() {
        val hist = mainHistogram()
        assertEquals(HourSlot.SIZE, hist.buckets.size)
        assertEquals(0, hist.buckets[0].hour)
        assertEquals(23, hist.buckets[23].hour)
        assertEquals(0, hist.buckets[0].seconds)
        assertEquals(0, hist.buckets[0].count)
    }

    @Test
    fun `总秒与总笔合计丢弃为零`() {
        val hist = mainHistogram()
        assertEquals(1120, hist.totalSeconds)
        assertEquals(5, hist.totalEntries)
        assertEquals(0, hist.discarded)
    }

    // —— 峰谷：并列取靠前小时 ——

    @Test
    fun `峰值格取最大秒数`() {
        val peak = requireNotNull(HourPeak.analyze(mainHistogram()).peak) { "峰值格应在场" }
        assertEquals(21, peak.hour)
        assertEquals(600, peak.seconds)
    }

    @Test
    fun `并列峰值取靠前小时`() {
        val hist = HourHistogram.build(
            listOf(entry(5, 500), entry(18, 500)),
            0,
        )
        val peak = requireNotNull(HourPeak.analyze(hist).peak) { "峰值格应在场" }
        assertEquals(5, peak.hour)
    }

    @Test
    fun `谷值取最小含零格`() {
        val trough = requireNotNull(HourPeak.analyze(mainHistogram()).trough) { "谷值格应在场" }
        assertEquals(0, trough.hour)
        assertEquals(0, trough.seconds)
    }

    @Test
    fun `并列谷值取靠前小时`() {
        // 直方图按 24 格补零，无阅读的小时读数为 0，本身就是最小格；
        // 因此「谷」落在最早的空小时（此处 0 点），并列时同样取小时号小的那一格。
        val hist = HourHistogram.build(
            listOf(entry(10, 200), entry(15, 200), entry(20, 500)),
            0,
        )
        val trough = requireNotNull(HourPeak.analyze(hist).trough) { "谷值格应在场" }
        assertEquals(0, trough.hour)
        assertEquals(0L, trough.seconds)
    }

    @Test
    fun `全零直方图峰谷为空语义`() {
        val empty = HourHistogram.build(emptyList(), 0)
        val result = HourPeak.analyze(empty)
        assertNull(result.peak)
        assertNull(result.trough)
    }

    // —— 占比：全零不除零 ——

    @Test
    fun `全零占比全 0 不出 NaN`() {
        val empty = HourHistogram.build(emptyList(), 0)
        val shares = HourShare.of(empty)
        assertEquals(HourSlot.SIZE, shares.size)
        assertTrue(shares.all { it.share == 0.0 })
    }

    @Test
    fun `非全零占比落在 0 到 1 合计趋近 1`() {
        val shares = HourShare.of(mainHistogram())
        val sum = shares.sumOf { it.share }
        assertTrue(Math.abs(sum - 1.0) < 1e-9)
        assertTrue(shares.all { it.share in 0.0..1.0 })
    }

    @Test
    fun `单格占比等于秒数除总量`() {
        val shares = HourShare.of(mainHistogram())
        assertEquals(600.0 / 1120.0, shares[21].share, 1e-12)
        assertEquals(420.0 / 1120.0, shares[9].share, 1e-12)
    }
}
