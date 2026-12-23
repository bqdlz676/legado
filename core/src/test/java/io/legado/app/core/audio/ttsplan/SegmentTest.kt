package io.legado.app.core.audio.ttsplan

import io.legado.app.core.audio.ttsplan.segment.SegmentPolicy
import io.legado.app.core.audio.ttsplan.segment.SegmentReport
import io.legado.app.core.audio.ttsplan.segment.TtsSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TtsSegmenter] 朗读分段单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：句末标点收口、引号内不断句、超长强切留痕、空白剔除、
 * 常规上限空白收口、非法参数拒绝、确定性；每条用例标注改坏哪条会红。
 */
class SegmentTest {

    /** 夹具快捷切分。 */
    private fun split(text: String, policy: SegmentPolicy = SegmentPolicy()): SegmentReport =
        TtsSegmenter.split(text, policy)

    @Test
    fun `空文本返回空报告并留痕`() {
        // 红点：空串出空段或抛异常。
        val report = split("")
        assertEquals(0, report.size)
        assertEquals(0, report.droppedBlankCount)
        assertTrue(report.notes.isNotEmpty())
    }

    @Test
    fun `按句号问号叹号切分成句且标点随段保留`() {
        // 红点：标点被剥掉、句末标点不收口或多切。
        val report = split("你好。世界？再见！")
        assertEquals(3, report.size)
        assertEquals("你好。", report.segments[0].text)
        assertEquals("世界？", report.segments[1].text)
        assertEquals("再见！", report.segments[2].text)
    }

    @Test
    fun `引号内句末标点不断句`() {
        // 红点：对话引号内的 ！。 被当成断句点，把引语劈成两截。
        val report = split("他说：「站住！别跑。」然后走了。")
        assertEquals(1, report.size)
        assertTrue(report.segments[0].text.contains("站住！"))
        assertFalse(report.segments[0].forcedBreak)
    }

    @Test
    fun `直双引号配对内部同样不断句`() {
        // 红点：直双引号内的叹号被误切。
        val report = split("\"站住！\" 他说。")
        assertEquals(1, report.size)
        assertTrue(report.segments[0].text.contains("站住！"))
    }

    @Test
    fun `超长无标点强切并在留痕下标`() {
        // 红点：超长段不硬切撑爆单段，或强切段不留痕 / 标记错段。
        val report = split("字".repeat(130))
        assertEquals(2, report.size)
        assertEquals(1, report.forcedBreakIndexes.size)
        assertTrue(report.segments[0].forcedBreak)
        assertEquals(120, report.segments[0].charCount)
        assertEquals(0, report.forcedBreakIndexes[0])
    }

    @Test
    fun `段尾纯空白被剔除并计数`() {
        // 红点：空白段进播报队列，或剔除计数漏记。
        val report = split("第一句。   ")
        assertEquals(1, report.size)
        assertEquals(1, report.droppedBlankCount)
    }

    @Test
    fun `分号计入句末标点`() {
        // 红点：分号不收口，两句并成一段。
        val report = split("甲；乙；")
        assertEquals(2, report.size)
        assertEquals("甲；", report.segments[0].text)
    }

    @Test
    fun `达常规上限在空白处收口不劈词`() {
        // 红点：上限处硬劈单词，或错过空白继续长膨胀。
        val policy = SegmentPolicy(maxCharsPerSegment = 5, hardBreakChars = 120)
        val report = split("abcde fghij", policy)
        assertEquals(2, report.size)
        assertEquals("abcde", report.segments[0].text)
        assertEquals("fghij", report.segments[1].text)
    }

    @Test
    fun `非法参数回空报告并写明原因`() {
        // 红点：非法口径被兜底照算，或 notes 无留痕。
        val policy = SegmentPolicy(maxCharsPerSegment = 0)
        val report = split("任何文本。", policy)
        assertEquals(0, report.size)
        assertTrue(report.notes.any { it.contains("参数非法") })
    }

    @Test
    fun `各段文本不含首尾空白`() {
        // 红点：收口时 trim 没生效，段首 / 段尾残留空白。
        val report = split("  首句。  次句。  ")
        report.segments.forEach { seg ->
            assertEquals(seg.text, seg.text.trim())
        }
        assertEquals(2, report.size)
    }

    @Test
    fun `同输入两次切分结果逐字段一致`() {
        // 红点：纯函数被随机量 / 时钟污染，两次结果漂移。
        val text = "引言「别动！」开篇。第二句较长，没有标点，一路写到超过上限再看收口。收尾。"
        val first = split(text)
        val second = split(text)
        assertEquals(first.segments.toString(), second.segments.toString())
        assertEquals(first.droppedBlankCount, second.droppedBlankCount)
        assertEquals(first.forcedBreakIndexes, second.forcedBreakIndexes)
    }

    @Test
    fun `强切段下标与成段一一对应`() {
        // 红点：留痕下标指向非强切段，或强切段没进留痕表。
        val report = split("字".repeat(130))
        report.forcedBreakIndexes.forEach { idx ->
            assertTrue(report.segments[idx].forcedBreak)
        }
        assertTrue(report.segments.none { !it.forcedBreak && report.forcedBreakIndexes.contains(it.index) })
    }
}
