package io.legado.app.core.a2.seq2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * seq2 三件（SeqKernel2 / Model / SeqStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：前缀 + 补零序号 + 后缀；负序号 INVALID；宽度为负 CLAMPED；
 * 断号记闭区间；重号记入表位置；回落重启标 ASSUMED；空序列 PLAIN 基线。
 */
class Seq2Test {

    private fun rule(prefix: String = "", suffix: String = "", width: Int = 3): SeqRule2 =
        SeqRule2(prefix = prefix, suffix = suffix, width = width, start = 1)

    /** 正例：第 7 章按宽度 3 补零，拼「第007章」，PLAIN。 */
    @Test
    fun formatPaddedChapter() {
        val entry = SeqKernel2.format(7, rule("第", "章", 3))
        assertEquals("第007章", entry.label)
        assertEquals(7, entry.index)
        assertEquals(SeqMark2.PLAIN, entry.mark)
    }

    /** 边界：位数恰好等于宽度，不补零。 */
    @Test
    fun formatExactWidth() {
        assertEquals("123", SeqKernel2.format(123, rule(width = 3)).label)
    }

    /** 边界：宽度 0 表示不补零，序号原样转串。 */
    @Test
    fun formatWidthZero() {
        assertEquals("7", SeqKernel2.format(7, rule(width = 0)).label)
    }

    /** 非法：负序号标 INVALID，标签回空串。 */
    @Test
    fun formatNegativeInvalid() {
        val entry = SeqKernel2.format(-1, rule())
        assertEquals(SeqMark2.INVALID, entry.mark)
        assertEquals("", entry.label)
        assertEquals(0, entry.index)
    }

    /** 钳制：规则宽度为负夹回不补零，标 CLAMPED。 */
    @Test
    fun formatNegativeWidthClamped() {
        val entry = SeqKernel2.format(7, rule(width = -2))
        assertEquals(SeqMark2.CLAMPED, entry.mark)
        assertEquals("7", entry.label)
    }

    /** 正例：宽度估算按十进制位数，0 记 1 位。 */
    @Test
    fun widthForDigits() {
        assertEquals(3, SeqKernel2.widthFor(999))
        assertEquals(1, SeqKernel2.widthFor(0))
        assertEquals(4, SeqKernel2.widthFor(1000))
    }

    /** 正例：连续序列无断号、无重号、无重启，PLAIN。 */
    @Test
    fun analyzePlainSequence() {
        val report = SeqKernel2.analyze(listOf(1, 2, 3))
        assertTrue(report.gaps.isEmpty())
        assertTrue(report.duplicates.isEmpty())
        assertTrue(report.resets.isEmpty())
        assertEquals(SeqMark2.PLAIN, report.mark)
    }

    /** 断号：1 与 3 之间缺 2，记闭区间 2..2。 */
    @Test
    fun analyzeGap() {
        val report = SeqKernel2.analyze(listOf(1, 3))
        assertEquals(listOf(LongRange(2, 2)), report.gaps)
    }

    /** 重号：序号 2 两次出现，记入表位置 [0, 1]。 */
    @Test
    fun analyzeDuplicate() {
        val report = SeqKernel2.analyze(listOf(2, 2))
        assertEquals(listOf(0, 1), report.duplicates[2L])
        assertEquals(1, report.duplicates.size)
    }

    /** 重启：9 之后回落 1，记位置 1，回执 ASSUMED。 */
    @Test
    fun analyzeReset() {
        val report = SeqKernel2.analyze(listOf(9, 1))
        assertEquals(listOf(1), report.resets)
        assertEquals(SeqMark2.ASSUMED, report.mark)
    }

    /** 混合：1,2,2,4,9,1 —— 断号 3 与 5..8，重号 2，重启位置 5。 */
    @Test
    fun analyzeMixed() {
        val report = SeqKernel2.analyze(listOf(1, 2, 2, 4, 9, 1))
        assertEquals(listOf(LongRange(3, 3), LongRange(5, 8)), report.gaps)
        assertEquals(listOf(1, 2), report.duplicates[2L])
        assertEquals(listOf(5), report.resets)
        assertEquals(SeqMark2.ASSUMED, report.mark)
        assertEquals(6, report.entries.size)
    }

    /** 边界：空序列回执全空，PLAIN 基线。 */
    @Test
    fun analyzeEmpty() {
        val report = SeqKernel2.analyze(emptyList())
        assertTrue(report.entries.isEmpty())
        assertTrue(report.gaps.isEmpty())
        assertTrue(report.duplicates.isEmpty())
        assertTrue(report.resets.isEmpty())
        assertEquals(SeqMark2.PLAIN, report.mark)
    }

    /** 正例：prev 8 的下一序号为 9，宽度 3 补零成「009」。 */
    @Test
    fun nextLabelAfter() {
        val entry = SeqKernel2.nextLabel(8, rule(width = 3))
        assertEquals(9, entry.index)
        assertEquals("009", entry.label)
    }

    /** 正例：前缀后缀皆空时只输出补零序号。 */
    @Test
    fun prefixSuffixEmpty() {
        assertEquals("05", SeqKernel2.format(5, rule("", "", 2)).label)
    }

    /** 统计快照三态分桶对账：断号 / 重号 / 重启照计，非法条目不参与序列统计。 */
    @Test
    fun snapshotBuckets() {
        val recorder = SeqStats2Recorder()
        recorder.recordFormat(SeqKernel2.format(7, rule("第", "章", 3)))
        recorder.recordFormat(SeqKernel2.format(7, rule(width = -2)))
        recorder.recordFormat(SeqKernel2.format(-1, rule()))
        recorder.recordReport(SeqKernel2.analyze(listOf(1, 2, 3)))
        recorder.recordReport(SeqKernel2.analyze(listOf(1, 2, 2, 4, 9, 1)))
        recorder.recordReport(SeqKernel2.analyze(listOf(-1)))
        val snap = recorder.snapshot()
        assertEquals(6, snap.rounds)
        assertEquals(3, snap.formatCount)
        assertEquals(3, snap.analyzeCount)
        assertEquals(2, snap.gapCount)
        assertEquals(2, snap.duplicateCount)
        assertEquals(1, snap.resetCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(2, snap.invalidCount)
    }
}
