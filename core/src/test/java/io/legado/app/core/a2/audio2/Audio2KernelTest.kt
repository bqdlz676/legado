package io.legado.app.core.a2.audio2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读分段 / 时间轴纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：句读断句、上限内合并、超长二次硬切标 resplit、空白空输入、
 * 语速非法回落默认、短段抬地板标 clamped、累计时刻递增、统计分桶归集。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class Audio2KernelTest {

    @Test
    fun `①句读边界各成一段`() {
        // 红点：句号 / 问号处没断开，或段序错位，断言会红。
        val seg = Segment.split("春眠不觉晓，处处闻啼鸟。夜来风雨声，花落知多少。")
        assertFalse(seg.emptyInput)
        assertEquals(2, seg.segments.size)
        assertEquals("春眠不觉晓，处处闻啼鸟。", seg.segments[0].text)
        assertEquals("夜来风雨声，花落知多少。", seg.segments[1].text)
    }

    @Test
    fun `②上限内相邻小句合并为一段`() {
        // 红点：可合并的短句被硬拆，段数偏多，断言会红。
        val seg = Segment.split("你好。世界。", maxChars = 20)
        assertFalse(seg.emptyInput)
        assertEquals(1, seg.segments.size)
        assertEquals("你好。世界。", seg.segments[0].text)
    }

    @Test
    fun `③单句超上限二次硬切且各片标 resplit`() {
        // 红点：超长句不切，或硬切片未标 resplit，断言会红。
        val seg = Segment.split("字".repeat(100), maxChars = 40)
        assertFalse(seg.emptyInput)
        assertEquals(3, seg.segments.size)
        assertTrue(seg.segments.all { it.resplit })
        assertEquals(40, seg.segments[0].text.length)
        assertEquals(20, seg.segments[2].text.length)
    }

    @Test
    fun `④纯空白文本判 emptyInput 且段表为空`() {
        // 红点：空白输入仍切出空段，或 emptyInput 未置位，断言会红。
        val seg = Segment.split("   \n\t ")
        assertTrue(seg.emptyInput)
        assertTrue(seg.segments.isEmpty())
    }

    @Test
    fun `⑤空字符串判 emptyInput`() {
        // 红点：空串走进分句循环出零长段，断言会红。
        val seg = Segment.split("")
        assertTrue(seg.emptyInput)
        assertEquals(0, seg.segments.size)
    }

    @Test
    fun `⑥字数上限非正回落默认上限`() {
        // 红点：非正上限把所有句判成超长，断言会红。
        val seg = Segment.split("短。短。", maxChars = 0)
        assertFalse(seg.emptyInput)
        assertEquals(1, seg.segments.size)
    }

    @Test
    fun `⑦时间轴累计时刻递增且段尾等于段首加时长`() {
        // 红点：时刻回退，或 endMs 与 durationMs 对不上，断言会红。
        val seg = Segment.split("春眠不觉晓，处处闻啼鸟。")
        val timeline = Timeline.timeline(seg.segments)
        assertEquals(0L, timeline.segments[0].startMs)
        assertEquals(timeline.segments[0].endMs, timeline.segments[0].startMs + timeline.segments[0].durationMs)
        assertTrue(timeline.segments.last().endMs >= timeline.segments[0].endMs)
        assertEquals(timeline.segments.last().endMs, timeline.totalMs)
    }

    @Test
    fun `⑧语速为零判 invalid 并回落默认语速`() {
        // 红点：非法语速仍按入参估算，或 invalid 未置位，断言会红。
        val seg = Segment.split("春眠不觉晓，处处闻啼鸟。")
        val timeline = Timeline.timeline(seg.segments, charsPerMin = 0)
        assertTrue(timeline.invalid)
        assertEquals(Timeline.DEFAULT_RATE, timeline.rate)
    }

    @Test
    fun `⑨短于可听地板的段被抬升并标 clamped`() {
        // 红点：短段留原始极短时长，或 clamped 未置位，断言会红。
        val seg = Segment.split("A")
        val timeline = Timeline.timeline(seg.segments)
        assertTrue(timeline.segments[0].clamped)
        assertEquals(Timeline.DEFAULT_MIN_AUDIBLE_MS, timeline.segments[0].durationMs)
    }

    @Test
    fun `⑩空分段时间轴总时长为零`() {
        // 红点：空轴累计时长留残值，断言会红。
        val timeline = Timeline.timeline(emptyList())
        assertEquals(0L, timeline.totalMs)
        assertTrue(timeline.segments.isEmpty())
        assertFalse(timeline.invalid)
    }

    @Test
    fun `⑪统计归集段数 resplit 与空输入`() {
        // 红点：计数串桶（resplit / emptyInput 混计），断言会红。
        val recorder = AudioStats.Recorder()
        val overlong = Segment.split("字".repeat(100), maxChars = 40)
        val plain = Segment.split("你好。世界。")
        val blank = Segment.split("")
        recorder.record(overlong)
        recorder.record(plain)
        recorder.record(blank)

        val s = recorder.snapshot()
        assertEquals(4, s.segmentCount)
        assertEquals(3, s.resplitCount)
        assertEquals(1, s.emptyInputCount)
    }

    @Test
    fun `⑫统计归集非法语速 抬地板与累计时长`() {
        // 红点：invalid / clamped 混桶，或时长不累计，断言会红。
        val recorder = AudioStats.Recorder()
        val plain = Segment.split("春眠不觉晓，处处闻啼鸟。")
        val short = Segment.split("A")
        recorder.record(Timeline.timeline(plain.segments, charsPerMin = -1))
        recorder.record(Timeline.timeline(short.segments))

        val s = recorder.snapshot()
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.clampedCount)
        assertTrue(s.totalMs > 0)
    }

    @Test
    fun `⑬resplit 标记随时间轴段保留`() {
        // 红点：时间轴段丢掉二次硬切标记，断言会红。
        val seg = Segment.split("字".repeat(100), maxChars = 40)
        val timeline = Timeline.timeline(seg.segments)
        assertTrue(timeline.segments.all { it.resplit })
        assertEquals(seg.segments.size, timeline.segments.size)
    }

    @Test
    fun `⑭空记录快照归零且等于 Empty`() {
        // 红点：无记录桶内留残值，或 Empty 口径与快照不一致，断言会红。
        val s = AudioStats.Recorder().snapshot()
        assertEquals(AudioStats.Empty, s)
        assertEquals(0, s.segmentCount)
        assertEquals(0L, s.totalMs)
    }
}
