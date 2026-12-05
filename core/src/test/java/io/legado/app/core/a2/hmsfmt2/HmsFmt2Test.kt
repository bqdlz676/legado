package io.legado.app.core.a2.hmsfmt2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hmsfmt2 四件（Model / HmsRules2 / HmsCore2 / HmsFmtStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：ss / mm:ss / hh:mm:ss / d:hh:mm:ss 互转；空白 / 符号推定；
 * 分秒越界夹回 0..59；空串、非数字段、冒号形态错误判 INVALID；负时长总秒数留负；
 * 统计分项对账。
 */
class HmsFmt2Test {

    /** 正例：秒档 45 → 总秒 45，PLAIN。 */
    @Test
    fun parseSecondsPlain() {
        val out = HmsCore2.parse("45")
        assertEquals(45L, out.totalSeconds)
        assertEquals(45, out.seconds)
        assertEquals("45", out.text)
        assertEquals(HmsMark2.PLAIN, out.mark)
    }

    /** 正例：03:25 → 3 分 25 秒，总秒 205。 */
    @Test
    fun parseMinuteSecondPlain() {
        val out = HmsCore2.parse("03:25")
        assertEquals(3, out.minutes)
        assertEquals(25, out.seconds)
        assertEquals(205L, out.totalSeconds)
        assertEquals("03:25", out.text)
        assertEquals(HmsMark2.PLAIN, out.mark)
    }

    /** 正例：01:02:03 → 1 时 2 分 3 秒，总秒 3723。 */
    @Test
    fun parseHourMinuteSecondPlain() {
        val out = HmsCore2.parse("01:02:03")
        assertEquals(1, out.hours)
        assertEquals(2, out.minutes)
        assertEquals(3, out.seconds)
        assertEquals(3723L, out.totalSeconds)
        assertEquals("01:02:03", out.text)
    }

    /** 正例：2:01:02:03 → 2 天 1 时 2 分 3 秒，总秒 176523。 */
    @Test
    fun parseDayHourMinuteSecond() {
        val out = HmsCore2.parse("2:01:02:03")
        assertEquals(2, out.days)
        assertEquals(1, out.hours)
        assertEquals(2, out.minutes)
        assertEquals(3, out.seconds)
        assertEquals(176523L, out.totalSeconds)
        assertEquals("2:01:02:03", out.text)
    }

    /** 推定：首尾空白推定剥离，标 ASSUMED，总秒 750。 */
    @Test
    fun parseSurroundingWhitespaceAssumed() {
        val out = HmsCore2.parse(" 12:30 ")
        assertEquals(12, out.minutes)
        assertEquals(30, out.seconds)
        assertEquals(750L, out.totalSeconds)
        assertEquals("12:30", out.text)
        assertEquals(HmsMark2.ASSUMED, out.mark)
    }

    /** 边界：负时长 -02:03，总秒 -123，negative 留真，标 ASSUMED。 */
    @Test
    fun parseNegativeDuration() {
        val out = HmsCore2.parse("-02:03")
        assertTrue(out.negative)
        assertEquals(-123L, out.totalSeconds)
        assertEquals("-02:03", out.text)
        assertEquals(HmsMark2.ASSUMED, out.mark)
    }

    /** 钳制：秒段 75 越界夹回 59，总秒 59，标 CLAMPED。 */
    @Test
    fun clampSecondsOverflow() {
        val out = HmsCore2.parse("00:75")
        assertEquals(59, out.seconds)
        assertEquals(59L, out.totalSeconds)
        assertEquals(HmsMark2.CLAMPED, out.mark)
        assertEquals(HmsIssueKind2.BAD_RANGE, out.issue?.kind)
    }

    /** 钳制：分段 61 越界夹回 59，总秒 3540，标 CLAMPED。 */
    @Test
    fun clampMinutesOverflow() {
        val out = HmsCore2.parse("61:00")
        assertEquals(59, out.minutes)
        assertEquals(3540L, out.totalSeconds)
        assertEquals(HmsMark2.CLAMPED, out.mark)
    }

    /** 推定：显式正号 +01:10 按推定接受，总秒 70，标 ASSUMED。 */
    @Test
    fun parsePlusSignAssumed() {
        val out = HmsCore2.parse("+01:10")
        assertEquals(1, out.minutes)
        assertEquals(10, out.seconds)
        assertEquals(70L, out.totalSeconds)
        assertEquals("01:10", out.text)
        assertEquals(HmsMark2.ASSUMED, out.mark)
    }

    /** 生成：45 秒 AUTO 选秒档，零填位 "45"，PLAIN。 */
    @Test
    fun formatSecondsAuto() {
        val out = HmsCore2.format(45)
        assertEquals("45", out.text)
        assertEquals(45L, out.totalSeconds)
        assertEquals(HmsMark2.PLAIN, out.mark)
    }

    /** 生成：205 秒显式 mm:ss 档 → "03:25"。 */
    @Test
    fun formatMinuteSecond() {
        val out = HmsCore2.format(205, HmsStyle2.MM_SS)
        assertEquals("03:25", out.text)
        assertEquals(205L, out.totalSeconds)
    }

    /** 生成：3723 秒显式 hh:mm:ss 档 → "01:02:03"。 */
    @Test
    fun formatHourMinuteSecond() {
        val out = HmsCore2.format(3723, HmsStyle2.HH_MM_SS)
        assertEquals("01:02:03", out.text)
        assertEquals(3723L, out.totalSeconds)
    }

    /** 生成：176523 秒显式 d:hh:mm:ss 档 → "2:01:02:03"。 */
    @Test
    fun formatDayHourMinuteSecond() {
        val out = HmsCore2.format(176523, HmsStyle2.D_HH_MM_SS)
        assertEquals("2:01:02:03", out.text)
        assertEquals(176523L, out.totalSeconds)
    }

    /** 非法：空串、非数字段、段数越界、空时间段均判 INVALID 并留痕。 */
    @Test
    fun illegalShapesInvalid() {
        val empty = HmsCore2.parse("")
        assertTrue(empty.totalSeconds == null)
        assertEquals(HmsMark2.INVALID, empty.mark)
        assertEquals(HmsIssueKind2.EMPTY, empty.issue?.kind)

        val letter = HmsCore2.parse("ab:cd")
        assertEquals(HmsMark2.INVALID, letter.mark)
        assertEquals(HmsIssueKind2.ILLEGAL_CHAR, letter.issue?.kind)
        assertEquals(0, letter.issue?.at)

        val tooMany = HmsCore2.parse("12:30:45:66:77")
        assertEquals(HmsMark2.INVALID, tooMany.mark)
        assertEquals(HmsIssueKind2.BAD_SHAPE, tooMany.issue?.kind)

        val trailing = HmsCore2.parse("12:")
        assertEquals(HmsMark2.INVALID, trailing.mark)
        assertEquals(HmsIssueKind2.BAD_SHAPE, trailing.issue?.kind)

        assertTrue(!HmsCore2.isValid("ab:cd"))
    }

    /** 计数：累加器对账轮次 / 解析 / 生成与三态分桶；Empty 全零；生成→解析往返一致。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = HmsFmtStats2Recorder()
        val plain = HmsCore2.parse("01:02:03")
        val assumed = HmsCore2.parse("-02:03")
        val clamped = HmsCore2.parse("00:75")
        val invalid = HmsCore2.parse("")
        val formatted = HmsCore2.format(205, HmsStyle2.MM_SS)
        recorder.recordParse(plain)
        recorder.recordParse(assumed)
        recorder.recordParse(clamped)
        recorder.recordParse(invalid)
        recorder.recordFormat(formatted)

        val stats = recorder.snapshot()
        assertEquals(5, stats.rounds)
        assertEquals(4, stats.parseCount)
        assertEquals(1, stats.formatCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, HmsFmtStats2.Empty.assumedCount)

        val roundTrip = HmsCore2.parse(formatted.text!!)
        assertEquals(205L, roundTrip.totalSeconds)
    }
}
