package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕文件结构解析状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：标准 SRT 三段、VTT 头识别、VTT 短时间格式、坏时间格式容错带行号、缺箭头容错、结束早于开始
 * 剔除该条继续其余、无可识别 cue 整体拒绝、超条数上限截断、空文件拒绝、单条 cue、多行文本合并、CRLF/LF
 * 混排、序号不连续、时间跨小时、幂等、结果序稳定、整轨倒挂拒绝、行数超限截断、文件过大拒绝、VTT 标识符行、
 * VTT 位置设置剥离。断言全部针对真实解析结果。
 */
class SubtitleCueParserTest {

    private fun block(
        seq: Int?,
        start: String,
        end: String,
        vararg text: String,
    ): String {
        val lines = mutableListOf<String>()
        if (seq != null) lines += seq.toString()
        lines += "$start --> $end"
        lines += text.toList()
        return lines.joinToString("\n")
    }

    @Test
    fun `standardSrtThreeCues_doneWithThreeCuesInSourceOrder`() {
        val source = buildString {
            append(block(1, "00:00:01,000", "00:00:03,000", "第一句"))
            append("\n\n")
            append(block(2, "00:00:04,000", "00:00:06,500", "第二句"))
            append("\n\n")
            append(block(3, "00:00:07,000", "00:00:09,000", "第三句"))
        }

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(3, done.cueCount)
        assertEquals(3, done.cues.size)
        assertEquals(1_000L, done.firstStartMs)
        assertEquals(9_000L, done.lastEndMs)
        assertFalse(done.capped)
        assertEquals(listOf("第一句", "第二句", "第三句"), done.cues.map { it.text })
    }

    @Test
    fun `vttHeaderRecognized_withDotSeparatedTimestamps`() {
        val source = buildString {
            append("WEBVTT\n\n")
            append(block(null, "00:00:01.000", "00:00:03.000", "VTT 首条"))
            append("\n\n")
            append(block(null, "00:00:04.500", "00:00:06.000", "VTT 次条"))
        }

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(2, done.cueCount)
        assertEquals(1_000L, done.cues.first().startMs)
        assertEquals(6_000L, done.cues.last().endMs)
        assertEquals("VTT 首条", done.cues.first().text)
    }

    @Test
    fun `vttShortTimeFormat_minuteSecondParsedWithoutHours`() {
        val source = "WEBVTT\n\n${block(null, "03:05.500", "04:10.000", "短格式")}"

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(1, done.cues.size)
        assertEquals(3 * 60_000L + 5 * 1_000L + 500L, done.cues.first().startMs)
        assertEquals(4 * 60_000L + 10 * 1_000L, done.cues.first().endMs)
    }

    @Test
    fun `badTimeFormat_faultRecordedWithLineNoAndOtherCueSurvives`() {
        val source = buildString {
            append("1\n00:00:0x,000 --> 00:00:03,000\n坏时间行")
            append("\n\n")
            append(block(2, "00:00:04,000", "00:00:06,000", "幸存句"))
        }

        val state = SubtitleCueParser.parse(source)
        val partial = state as SubtitleParseState.Partial
        assertEquals(1, partial.cues.size)
        assertEquals("幸存句", partial.cues.first().text)
        assertEquals(1, partial.faults.size)
        val fault = partial.faults.first()
        assertEquals(2, fault.lineNo)
        assertTrue(fault.reason is SubtitleFaultReason.BadTimeFormat)
    }

    @Test
    fun `missingArrow_faultRecordedWithLineNo`() {
        val source = buildString {
            append("1\n这一行没有箭头也不是时间轴")
            append("\n\n")
            append(block(2, "00:00:04,000", "00:00:06,000", "后段句"))
        }

        val state = SubtitleCueParser.parse(source)
        val partial = state as SubtitleParseState.Partial
        assertEquals(1, partial.cues.size)
        assertEquals(1, partial.faults.size)
        val fault = partial.faults.first()
        assertEquals(2, fault.lineNo)
        assertTrue(fault.reason is SubtitleFaultReason.MissingArrow)
    }

    @Test
    fun `endBeforeStart_rejectsThatCueButContinuesParsingOthers`() {
        val source = buildString {
            append(block(1, "00:00:05,000", "00:00:02,000", "倒挂句"))
            append("\n\n")
            append(block(2, "00:00:07,000", "00:00:09,000", "正常句"))
        }

        val state = SubtitleCueParser.parse(source)
        val partial = state as SubtitleParseState.Partial
        assertEquals(1, partial.cues.size)
        assertEquals("正常句", partial.cues.first().text)
        assertEquals(1, partial.faults.size)
        val reason = partial.faults.first().reason as SubtitleFaultReason.EndBeforeStart
        assertEquals(5_000L, reason.startMs)
        assertEquals(2_000L, reason.endMs)
    }

    @Test
    fun `plainProseWithoutTimeline_rejectedUnrecognizedFormat`() {
        val source = "这是一段普通文字\n没有任何时间轴与箭头"

        val state = SubtitleCueParser.parse(source)
        val rejected = state as SubtitleParseState.Rejected
        assertTrue(rejected.reason is SubtitleRejectReason.UnrecognizedFormat)
    }

    @Test
    fun `arrowsPresentButMalformed_rejectedNoCueRecognized`() {
        val source = "1\n00:00:01,00 --> abc --> 00:00:02,00\n残句"

        val state = SubtitleCueParser.parse(source)
        val rejected = state as SubtitleParseState.Rejected
        assertTrue(rejected.reason is SubtitleRejectReason.NoCueRecognized)
    }

    @Test
    fun `cueCountOverLimit_truncatedAndMarkedCapped`() {
        val total = SubtitleParsePolicy.MAX_CUES + 1
        val source = (1..total).joinToString("\n\n") { n ->
            val sec = n % 10
            block(n, "00:0$sec:00,000", "00:0$sec:05,500", "行 $n")
        }

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(SubtitleParsePolicy.MAX_CUES, done.cues.size)
        assertTrue(done.capped)
    }

    @Test
    fun `emptySource_rejectedEmptyFile`() {
        val blank = "   \n\t\n"

        val state = SubtitleCueParser.parse(blank)
        val rejected = state as SubtitleParseState.Rejected
        assertTrue(rejected.reason is SubtitleRejectReason.EmptyFile)
    }

    @Test
    fun `singleCue_parsedWithAutoIndexWhenNoSequenceLine`() {
        val source = block(null, "00:00:01,000", "00:00:02,500", "唯一一句")

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(1, done.cues.size)
        assertEquals(1, done.cues.first().index)
        assertEquals("唯一一句", done.cues.first().text)
    }

    @Test
    fun `multiLineText_mergedIntoLineListAndJoinedText`() {
        val source = block(1, "00:00:01,000", "00:00:04,000", "第一行台词", "第二行台词")

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        val cue = done.cues.first()
        assertEquals(listOf("第一行台词", "第二行台词"), cue.lines)
        assertEquals("第一行台词\n第二行台词", cue.text)
    }

    @Test
    fun `crlfAndLfMixed_parsedConsistently`() {
        val first = block(1, "00:00:01,000", "00:00:03,000", "句一")
        val second = block(2, "00:00:04,000", "00:00:06,000", "句二")
        val source = "$first\r\n\r\n$second\n"

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(2, done.cues.size)
        assertEquals(listOf("句一", "句二"), done.cues.map { it.text })
    }

    @Test
    fun `nonConsecutiveSequenceNumbers_preservedInParsedCues`() {
        val source = buildString {
            append(block(1, "00:00:01,000", "00:00:02,000", "甲"))
            append("\n\n")
            append(block(5, "00:00:03,000", "00:00:04,000", "乙"))
            append("\n\n")
            append(block(9, "00:00:05,000", "00:00:06,000", "丙"))
        }

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(listOf(1, 5, 9), done.cues.map { it.index })
    }

    @Test
    fun `timestampAcrossHours_parsedToMilliseconds`() {
        val source = block(1, "01:23:45,678", "01:24:00,000", "跨小时")

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        val expectedStart = 3_600_000L + 23 * 60_000L + 45 * 1_000L + 678L
        assertEquals(expectedStart, done.cues.first().startMs)
    }

    @Test
    fun `parseIdempotent_sameSourceRepeatedReturnsEqualResult`() {
        val source = buildString {
            append(block(1, "00:00:01,000", "00:00:03,000", "幂等一"))
            append("\n\n")
            append(block(2, "00:00:04,000", "00:00:06,000", "幂等二"))
        }

        val first = SubtitleCueParser.parse(source)
        val second = SubtitleCueParser.parse(source)
        assertEquals(first, second)
    }

    @Test
    fun `resultOrderStable_followsSourceOrderNotTimeSort`() {
        // 第二条时间轴晚于第三条，故意打乱时序；解析结果必须保留原文出现顺序。
        val source = buildString {
            append(block(1, "00:00:09,000", "00:00:10,000", "时序最先写"))
            append("\n\n")
            append(block(2, "00:00:05,000", "00:00:06,000", "时序中间写"))
            append("\n\n")
            append(block(3, "00:00:01,000", "00:00:02,000", "时序最后写"))
        }

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(listOf("时序最先写", "时序中间写", "时序最后写"), done.cues.map { it.text })
    }

    @Test
    fun `allCuesInverted_trackRejectedDurationInverted`() {
        val source = buildString {
            append(block(1, "00:00:05,000", "00:00:03,000", "倒挂一"))
            append("\n\n")
            append(block(2, "00:00:08,000", "00:00:04,000", "倒挂二"))
        }

        val state = SubtitleCueParser.parse(source)
        val rejected = state as SubtitleParseState.Rejected
        assertTrue(rejected.reason is SubtitleRejectReason.DurationInverted)
    }

    @Test
    fun `oversizeTextLines_truncatedToLimitAndFaulted`() {
        val source = block(1, "00:00:01,000", "00:00:05,000", "行1", "行2", "行3", "行4", "行5")

        val state = SubtitleCueParser.parse(source)
        val partial = state as SubtitleParseState.Partial
        assertEquals(1, partial.cues.size)
        assertEquals(SubtitleParsePolicy.MAX_TEXT_LINES, partial.cues.first().lines.size)
        val reason = partial.faults.first().reason as SubtitleFaultReason.OversizeTextLines
        assertEquals(5, reason.actualLines)
        assertEquals(SubtitleParsePolicy.MAX_TEXT_LINES, reason.limitLines)
    }

    @Test
    fun `vttIdentifierLine_beforeTimingIsIgnored`() {
        val source = "WEBVTT\n\nchapter-alice\n00:00:01.000 --> 00:00:03.000\n标识符行后正文"

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(1, done.cues.size)
        assertEquals("标识符行后正文", done.cues.first().text)
    }

    @Test
    fun `vttPositionSettingsAfterTimestamp_strippedFromEndTime`() {
        val source = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000 align:start position:0%\n带设置的正文"

        val state = SubtitleCueParser.parse(source)
        val done = state as SubtitleParseState.Done
        assertEquals(3_000L, done.cues.first().endMs)
        assertEquals("带设置的正文", done.cues.first().text)
    }

    @Test
    fun `sourceOverByteLimit_rejectedFileTooLarge`() {
        val source = "x".repeat(SubtitleParsePolicy.MAX_BYTES + 1)

        val state = SubtitleCueParser.parse(source)
        val rejected = state as SubtitleParseState.Rejected
        val reason = rejected.reason as SubtitleRejectReason.FileTooLarge
        assertEquals(SubtitleParsePolicy.MAX_BYTES + 1, reason.actualBytes)
        assertEquals(SubtitleParsePolicy.MAX_BYTES, reason.limitBytes)
    }
}
