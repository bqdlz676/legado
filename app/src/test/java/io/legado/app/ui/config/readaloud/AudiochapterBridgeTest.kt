package io.legado.app.ui.config.readaloud

import io.legado.app.core.host.audiochapter.ChapterMark
import io.legado.app.core.host.audiochapter.ChapterStage
import io.legado.app.ui.config.readaloud.bridge.AudiochapterBridge
import io.legado.app.ui.config.readaloud.bridge.chapterSpanText
import io.legado.app.ui.config.readaloud.bridge.chapterStateSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节切分桥单测：经 [AudiochapterBridge] 对 core `audiochapter` Host 做断言，
 * 覆盖初始空态 / 整除均分 / 余数前置 / 非法参数降级 / 复位清空。
 * 断言对象为 core 切片快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class AudiochapterBridgeTest {

    private fun bridge() = AudiochapterBridge()

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertTrue(view.spans.isEmpty())
        assertEquals(0L, view.totalMs)
        assertEquals(0, view.chapterCount)
        assertEquals(ChapterStage.Empty, view.stage)
        assertEquals(ChapterMark.PLAIN, view.lastMark)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `split even total divides evenly into spans`() {
        val bridge = bridge()
        bridge.split(totalMs = 10_000L, chapterCount = 4)
        val view = bridge.snapshot()
        assertEquals(4, view.spans.size)
        assertEquals(10_000L, view.totalMs)
        view.spans.forEach { span ->
            assertEquals(2_500L, span.lengthMs)
        }
        assertEquals(10_000L, view.spans.last().endMs)
        assertEquals(ChapterStage.Ready, view.stage)
        assertEquals(ChapterMark.EVEN, view.lastMark)
        assertEquals(1, view.stats.evenCount)
        assertEquals(1, view.stats.survivorsCount)
    }

    @Test
    fun `split with remainder puts extra ms on leading chapters`() {
        val bridge = bridge()
        bridge.split(totalMs = 10_001L, chapterCount = 4)
        val view = bridge.snapshot()
        assertEquals(4, view.spans.size)
        assertEquals(2_501L, view.spans[0].lengthMs)
        assertEquals(2_500L, view.spans[1].lengthMs)
        assertEquals(2_500L, view.spans[2].lengthMs)
        assertEquals(2_500L, view.spans[3].lengthMs)
        assertEquals(10_001L, view.spans.last().endMs)
        assertEquals(ChapterStage.Degraded, view.stage)
        assertEquals(ChapterMark.REMAINDER, view.lastMark)
        assertEquals(1, view.stats.remainderCount)
    }

    @Test
    fun `invalid split fails and keeps previous spans`() {
        val bridge = bridge()
        bridge.split(totalMs = 10_000L, chapterCount = 2)
        val before = bridge.snapshot()
        assertEquals(2, before.spans.size)

        bridge.split(totalMs = -1L, chapterCount = 4)
        val view = bridge.snapshot()
        assertEquals(ChapterStage.Failed, view.stage)
        assertTrue(!view.reason.isNullOrBlank())
        assertEquals(ChapterMark.INVALID, view.lastMark)
        assertEquals(1, view.stats.invalidCount)
        // 非法切片不改既有切片：保留上一帧两条。
        assertEquals(2, view.spans.size)
    }

    @Test
    fun `reset clears spans back to empty`() {
        val bridge = bridge()
        bridge.split(totalMs = 10_000L, chapterCount = 4)
        bridge.reset()
        val view = bridge.snapshot()
        assertTrue(view.spans.isEmpty())
        assertEquals(ChapterStage.Empty, view.stage)
        assertEquals(ChapterMark.PLAIN, view.lastMark)
    }

    @Test
    fun `summary and span text pure functions map state`() {
        val bridge = bridge()
        bridge.split(totalMs = 10_000L, chapterCount = 4)
        val view = bridge.snapshot()
        val summary = chapterStateSummary(
            io.legado.app.core.host.audiochapter.ChapterState(view.spans, view.totalMs, view.chapterCount),
        )
        assertEquals("4 章 · 10000 ms", summary)
        assertEquals("第 1 章：0–2500（2500 ms）", chapterSpanText(view.spans.first()))
    }
}
