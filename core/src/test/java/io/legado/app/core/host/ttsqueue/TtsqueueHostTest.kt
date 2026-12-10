package io.legado.app.core.host.ttsqueue

import io.legado.app.core.host.ttsqueue.QueueEvent
import io.legado.app.core.host.ttsqueue.QueueItem
import io.legado.app.core.host.ttsqueue.QueueMark
import io.legado.app.core.host.ttsqueue.QueueStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读队列纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtsqueueHostTest {

    private fun host() = TtsqueueHost()

    private fun item(id: String, chapter: Int, offset: Int, text: String) =
        QueueItem(itemId = id, chapterIndex = chapter, offset = offset, text = text)

    @Test
    fun `initial stage empty with no items`() {
        val h = host()
        assertEquals(0, h.state.items.size)
        assertNull(h.state.current)
        assertFalse(h.state.interrupted)
        assertEquals(QueueStage.Empty, h.stage)
    }

    @Test
    fun `enqueue one item lands ready`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        assertEquals(1, h.state.items.size)
        assertEquals("a", h.state.items[0].itemId)
        assertEquals(QueueStage.Ready, h.stage)
    }

    @Test
    fun `enqueued items sort by chapter then offset`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("c", 1, 5, "第三章首段")))
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 30, "章一后段")))
        h.dispatch(QueueEvent.Enqueue(item("b", 0, 10, "章一前段")))
        assertEquals(listOf("b", "a", "c"), h.state.items.map { it.itemId })
    }

    @Test
    fun `next pops head and leaves remaining items`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Enqueue(item("b", 0, 30, "第二段")))
        h.dispatch(QueueEvent.Next(2000L))
        assertEquals("a", h.state.current?.itemId)
        assertEquals(1, h.state.items.size)
        assertEquals("b", h.state.items[0].itemId)
        assertEquals(QueueMark.NEXT, h.lastMark)
    }

    @Test
    fun `next within same chapter marks plain next and counts finished`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Enqueue(item("b", 0, 30, "第二段")))
        h.dispatch(QueueEvent.Next(2001L))
        h.dispatch(QueueEvent.Next(2002L))
        assertEquals("b", h.state.current?.itemId)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(QueueMark.NEXT, h.lastMark)
    }

    @Test
    fun `next across chapter marks advanced and counts finished`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "章一")))
        h.dispatch(QueueEvent.Enqueue(item("c", 1, 5, "章二")))
        h.dispatch(QueueEvent.Next(2003L))
        h.dispatch(QueueEvent.Next(2004L))
        assertEquals("c", h.state.current?.itemId)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(QueueMark.ADVANCED, h.lastMark)
    }

    @Test
    fun `interrupt holds current entry and marks interrupted`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Next(2005L))
        h.dispatch(QueueEvent.Interrupt(2006L))
        assertTrue(h.state.interrupted)
        assertEquals("a", h.state.held?.itemId)
        assertEquals("a", h.state.current?.itemId)
        assertEquals(1, h.stats.interruptedCount)
        assertEquals(QueueMark.INTERRUPTED, h.lastMark)
        assertEquals(QueueStage.Degraded, h.stage)
    }

    @Test
    fun `resume returns to held entry and counts resumed`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Next(2007L))
        h.dispatch(QueueEvent.Interrupt(2008L))
        h.dispatch(QueueEvent.Resume(2009L))
        assertFalse(h.state.interrupted)
        assertNull(h.state.held)
        assertEquals("a", h.state.current?.itemId)
        assertEquals(1, h.stats.resumedCount)
        assertEquals(QueueMark.RESUMED, h.lastMark)
    }

    @Test
    fun `resume with nothing held stays empty marked`() {
        val h = host()
        h.dispatch(QueueEvent.Resume(2010L))
        assertEquals(QueueMark.EMPTY, h.lastMark)
        assertNull(h.state.held)
    }

    @Test
    fun `next on empty queue stays empty marked`() {
        val h = host()
        h.dispatch(QueueEvent.Next(2011L))
        assertEquals(QueueMark.EMPTY, h.lastMark)
        assertNull(h.state.current)
        assertEquals(QueueStage.Empty, h.stage)
    }

    @Test
    fun `interrupt with no current stays empty marked`() {
        val h = host()
        h.dispatch(QueueEvent.Interrupt(2012L))
        assertEquals(QueueMark.EMPTY, h.lastMark)
        assertNull(h.state.held)
    }

    @Test
    fun `negative chapter index fails and counts invalid`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", -1, 10, "段落")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(QueueMark.INVALID, h.lastMark)
        assertEquals(QueueStage.Failed, h.stage)
    }

    @Test
    fun `blank text fails and counts invalid`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "   ")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(QueueStage.Failed, h.stage)
    }

    @Test
    fun `duplicate item id fails and counts invalid`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 20, "重复段")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("item id already queued", h.reason)
        assertEquals(QueueStage.Failed, h.stage)
    }

    @Test
    fun `reset clears queue current and held`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Next(2013L))
        h.dispatch(QueueEvent.Reset)
        assertEquals(0, h.state.items.size)
        assertNull(h.state.current)
        assertNull(h.state.held)
        assertFalse(h.state.interrupted)
        assertEquals(QueueStage.Empty, h.stage)
    }

    // 主路径：章下标 0、偏移 0 等号为非负下限，合法入队。
    @Test
    fun `zero chapter and offset accepted lower bound`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("z", 0, 0, "首段")))
        assertEquals(QueueStage.Ready, h.stage)
        assertEquals(1, h.state.items.size)
    }

    // 边界：事件时刻 0L 等号为非负下限，合法落账，快照时刻落零。
    @Test
    fun `zero event ms accepted lower bound`() {
        val h = host()
        h.dispatch(QueueEvent.Enqueue(item("a", 0, 10, "第一段")))
        h.dispatch(QueueEvent.Next(0L))
        assertEquals("a", h.state.current?.itemId)
        assertEquals(0L, h.state.lastEventMs)
    }
}
