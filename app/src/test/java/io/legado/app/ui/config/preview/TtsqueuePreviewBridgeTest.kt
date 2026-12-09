package io.legado.app.ui.config.preview

import io.legado.app.core.host.ttsqueue.QueueItem
import io.legado.app.core.host.ttsqueue.QueueMark
import io.legado.app.core.host.ttsqueue.QueueStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读队列桥单测：经 [TtsqueuePreviewBridge] 对 core `ttsqueue` Host 做断言，
 * 覆盖初始空态 / 出队顺序 / 打断挂起恢复 / 非法条目 / 空队取下一条 / 复位。
 * 断言对象为 core 队列快照、四态、处置标记与累计统计；改坏行为即变红，不做子串放宽。
 */
class TtsqueuePreviewBridgeTest {

    private fun bridge() = TtsqueuePreviewBridge()

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertEquals(QueueStage.Empty, view.stage)
        assertNull(view.current)
        assertNull(view.held)
        assertTrue(view.items.isEmpty())
        assertFalse(view.loaded)
        assertEquals(QueueMark.EMPTY, view.lastMark)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `load sample and next advances head in chapter offset order`() {
        val bridge = bridge()
        bridge.loadSample()
        bridge.next(nowMs = 0L)
        val first = bridge.snapshot()
        assertEquals("q1", requireNotNull(first.current).itemId)
        assertEquals(QueueMark.NEXT, first.lastMark)
        assertEquals(QueueStage.Ready, first.stage)
        assertEquals(2, first.items.size)

        bridge.next(nowMs = 0L)
        val second = bridge.snapshot()
        assertEquals("q2", requireNotNull(second.current).itemId)
        assertEquals(1, second.stats.finishedCount)
    }

    @Test
    fun `interrupt holds current and resume returns to held entry`() {
        val bridge = bridge()
        bridge.loadSample()
        bridge.next(nowMs = 0L)
        bridge.interrupt(nowMs = 1_000L)
        val held = bridge.snapshot()
        assertEquals("q1", requireNotNull(held.held).itemId)
        assertTrue(held.interrupted)
        assertEquals(QueueMark.INTERRUPTED, held.lastMark)

        bridge.resume(nowMs = 2_000L)
        val resumed = bridge.snapshot()
        assertEquals("q1", requireNotNull(resumed.current).itemId)
        assertFalse(resumed.interrupted)
        assertEquals(QueueMark.RESUMED, resumed.lastMark)
        assertEquals(QueueStage.Degraded, resumed.stage)
        assertEquals(1, resumed.stats.resumedCount)
    }

    @Test
    fun `blank text enqueue fails with reason and counts invalid`() {
        val bridge = bridge()
        bridge.enqueue(QueueItem(itemId = "x", chapterIndex = 0, offset = 0, text = ""))
        val view = bridge.snapshot()
        assertEquals(QueueStage.Failed, view.stage)
        assertEquals(QueueMark.INVALID, view.lastMark)
        assertTrue(view.reason?.isNotBlank() == true)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `next on empty queue stays empty with hint`() {
        val bridge = bridge()
        bridge.next(nowMs = 0L)
        val view = bridge.snapshot()
        assertEquals(QueueStage.Empty, view.stage)
        assertNull(view.current)
        assertEquals(QueueMark.EMPTY, view.lastMark)
        assertEquals("queue-empty", view.lastHint)
    }

    @Test
    fun `reset clears queue current and held`() {
        val bridge = bridge()
        bridge.loadSample()
        bridge.next(nowMs = 0L)
        bridge.reset()
        val view = bridge.snapshot()
        assertEquals(QueueStage.Empty, view.stage)
        assertNull(view.current)
        assertNull(view.held)
        assertTrue(view.items.isEmpty())
        assertFalse(view.loaded)
    }
}
