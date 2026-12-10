package io.legado.app.core.a2.tz2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * tz2 三件（TzKernel2 / Model / TzStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：固定偏移 ±18:00 合法带；未知时区 / 不可解析标 INVALID；
 * 空白兜底标 ASSUMED；越界钳回端点标 CLAMPED；跨夏令时转换点标 ASSUMED；换算 utc = local - offset。
 */
class Tz2Test {

    private fun epoch(iso: String): Long = Instant.parse(iso).epochSecond

    /** 正例：`+08:00` 解析为东八区 28800 秒，标签归一化。 */
    @Test
    fun parsePlusEightColon() {
        val off = TzKernel2.parseFixed("+08:00")
        assertEquals(28800, off.totalSeconds)
        assertEquals("+08:00", off.label)
        assertEquals(TzMark2.PLAIN, off.mark)
    }

    /** 正例：`-05:30` 解析为西五半区 -19800 秒。 */
    @Test
    fun parseMinusFiveThirty() {
        val off = TzKernel2.parseFixed("-05:30")
        assertEquals(-19800, off.totalSeconds)
        assertEquals("-05:30", off.label)
        assertEquals(TzMark2.PLAIN, off.mark)
    }

    /** 边界：紧凑写法 `+0530` 同样解析为 19800 秒。 */
    @Test
    fun parseCompactOffset() {
        val off = TzKernel2.parseFixed("+0530")
        assertEquals(19800, off.totalSeconds)
        assertEquals("+05:30", off.label)
        assertEquals(TzMark2.PLAIN, off.mark)
    }

    /** 正例：`Z` 与 `UTC` 均为零偏移 PLAIN。 */
    @Test
    fun parseZPlain() {
        assertEquals(0, TzKernel2.parseFixed("Z").totalSeconds)
        assertEquals(TzMark2.PLAIN, TzKernel2.parseFixed("UTC").mark)
        assertEquals("Z", TzKernel2.parseFixed("z").label)
    }

    /** 兜底：空白输入按 UTC 零偏移推定，标 ASSUMED。 */
    @Test
    fun parseBlankAssumed() {
        val off = TzKernel2.parseFixed("   ")
        assertEquals(0, off.totalSeconds)
        assertEquals("UTC+00:00", off.label)
        assertEquals(TzMark2.ASSUMED, off.mark)
    }

    /** 非法：小时超出 18 点带，标 INVALID，秒数回 0。 */
    @Test
    fun parseHoursOutOfRangeInvalid() {
        val off = TzKernel2.parseFixed("+25:00")
        assertEquals(0, off.totalSeconds)
        assertEquals(TzMark2.INVALID, off.mark)
    }

    /** 非法：分钟超出 59，标 INVALID。 */
    @Test
    fun parseMinutesOutOfRangeInvalid() {
        val off = TzKernel2.parseFixed("+08:70")
        assertEquals(TzMark2.INVALID, off.mark)
    }

    /** 非法：完全不可解析的文本标 INVALID，标签回写原文。 */
    @Test
    fun parseUnparseableInvalid() {
        val off = TzKernel2.parseFixed("Mars/Olympus")
        assertEquals(TzMark2.INVALID, off.mark)
        assertEquals("Mars/Olympus", off.label)
    }

    /** 钳制：偏移秒数越界夹回 ±18:00 端点，标 CLAMPED。 */
    @Test
    fun normalizeOffsetClamped() {
        val high = TzKernel2.normalizeOffset(72000)
        assertEquals(64800, high.totalSeconds)
        assertEquals(TzMark2.CLAMPED, high.mark)
        val low = TzKernel2.normalizeOffset(-72000)
        assertEquals(-64800, low.totalSeconds)
        assertEquals(TzMark2.CLAMPED, low.mark)
        val plain = TzKernel2.normalizeOffset(28800)
        assertEquals(TzMark2.PLAIN, plain.mark)
    }

    /** 正例：上海冬季偏移 +08:00，无夏令时。 */
    @Test
    fun zoneShanghaiOffset() {
        val stamp = TzKernel2.zoneOffset("Asia/Shanghai", epoch("2024-01-15T12:00:00Z"))
        assertEquals(28800, stamp.offsetSeconds)
        assertFalse(stamp.dst)
        assertEquals(TzMark2.PLAIN, stamp.mark)
    }

    /** 正例：纽约冬季 EST 偏移 -05:00，非夏令时。 */
    @Test
    fun zoneNewYorkWinterEst() {
        val stamp = TzKernel2.zoneOffset("America/New_York", epoch("2024-01-15T12:00:00Z"))
        assertEquals(-18000, stamp.offsetSeconds)
        assertFalse(stamp.dst)
        assertEquals(TzMark2.PLAIN, stamp.mark)
    }

    /** 正例：纽约夏季 EDT 偏移 -04:00，处于夏令时。 */
    @Test
    fun zoneNewYorkSummerEdt() {
        val stamp = TzKernel2.zoneOffset("America/New_York", epoch("2024-07-15T12:00:00Z"))
        assertEquals(-14400, stamp.offsetSeconds)
        assertTrue(stamp.dst)
        assertEquals(TzMark2.PLAIN, stamp.mark)
    }

    /** 非法：未知时区标识标 INVALID，偏移回 0。 */
    @Test
    fun zoneUnknownInvalid() {
        val stamp = TzKernel2.zoneOffset("Mars/Olympus", epoch("2024-01-15T12:00:00Z"))
        assertEquals(0, stamp.offsetSeconds)
        assertFalse(stamp.dst)
        assertEquals(TzMark2.INVALID, stamp.mark)
    }

    /** 换算：UTC→本地加偏移、本地→UTC 减偏移，往返一致；非法偏移回执标 INVALID。 */
    @Test
    fun convertRoundTripAndInvalidOffset() {
        val local = TzKernel2.utcToLocal(0, 28800)
        assertEquals(28800, local.wallEpochSecond)
        assertEquals(0, local.utcEpochSecond)
        assertEquals(TzMark2.PLAIN, local.mark)

        val back = TzKernel2.localToUtc(28800, 28800)
        assertEquals(0, back.utcEpochSecond)
        assertEquals(28800, back.wallEpochSecond)

        val bad = TzKernel2.utcToLocal(1000, 70000)
        assertEquals(TzMark2.INVALID, bad.mark)
        assertEquals(0, bad.offsetSeconds)
        assertEquals(1000, bad.wallEpochSecond)
    }

    /** 跨夏令时区间：纽约 2024-03-10 当天两端偏移不同，标 ASSUMED；统计快照三态分桶对账。 */
    @Test
    fun spanCrossesDstAssumedAndSnapshot() {
        val crossed = TzKernel2.describeSpan(
            "America/New_York",
            epoch("2024-03-10T00:00:00Z"),
            epoch("2024-03-10T12:00:00Z"),
        )
        assertTrue(crossed.crossedDst)
        assertEquals(-18000, crossed.startOffset)
        assertEquals(-14400, crossed.endOffset)
        assertEquals(TzMark2.ASSUMED, crossed.mark)

        val quiet = TzKernel2.describeSpan(
            "Asia/Shanghai",
            epoch("2024-01-15T00:00:00Z"),
            epoch("2024-01-15T12:00:00Z"),
        )
        assertFalse(quiet.crossedDst)
        assertEquals(TzMark2.PLAIN, quiet.mark)

        val reversed = TzKernel2.describeSpan(
            "America/New_York",
            epoch("2024-03-10T12:00:00Z"),
            epoch("2024-03-10T00:00:00Z"),
        )
        assertEquals(TzMark2.INVALID, reversed.mark)

        val recorder = TzStats2Recorder()
        recorder.recordParse(TzKernel2.parseFixed("+08:00"))
        recorder.recordParse(TzKernel2.parseFixed("   "))
        recorder.recordParse(TzKernel2.parseFixed("+25:00"))
        recorder.recordParse(TzKernel2.normalizeOffset(72000))
        recorder.recordZone(TzKernel2.zoneOffset("Asia/Shanghai", epoch("2024-01-15T12:00:00Z")))
        recorder.recordZone(TzKernel2.zoneOffset("Mars/Olympus", epoch("2024-01-15T12:00:00Z")))
        recorder.recordConvert(TzKernel2.utcToLocal(0, 28800))
        recorder.recordSpan(crossed)
        recorder.recordSpan(quiet)
        recorder.recordSpan(reversed)
        val snap = recorder.snapshot()
        assertEquals(10, snap.rounds)
        assertEquals(4, snap.parseCount)
        assertEquals(2, snap.zoneCount)
        assertEquals(1, snap.convertCount)
        assertEquals(3, snap.spanCount)
        assertEquals(2, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(3, snap.invalidCount)
    }
}
