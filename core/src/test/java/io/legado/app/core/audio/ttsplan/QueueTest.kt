package io.legado.app.core.audio.ttsplan

import io.legado.app.core.audio.ttsplan.queue.PlaybackQueue
import io.legado.app.core.audio.ttsplan.queue.QueueItem
import io.legado.app.core.audio.ttsplan.queue.QueueMode
import io.legado.app.core.audio.ttsplan.queue.QueueVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PlaybackQueue] 朗读播放队列单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：入队去重、当前项被删后下一项选择、顺序 / 单曲 / 列表三态、
 * 空队列明确空态、非法入参拒绝、删除不错位；每条用例标注改坏哪条会红。
 */
class QueueTest {

    /** 夹具快捷构造队列项；addedAtMs 由入队时统一盖戳。 */
    private fun item(id: String, title: String = id): QueueItem = QueueItem(id, title, 0L)

    @Test
    fun `空队列导航返回空态不崩溃`() {
        // 红点：空队列 next / previous 抛异常或返回 null 结论。
        val queue = PlaybackQueue()
        assertTrue(queue.next() is QueueVerdict.EmptyQueue)
        assertTrue(queue.previous() is QueueVerdict.EmptyQueue)
    }

    @Test
    fun `空队列删除返回空态`() {
        val queue = PlaybackQueue()
        assertTrue(queue.remove("any") is QueueVerdict.EmptyQueue)
    }

    @Test
    fun `首项入队后自动选为当前项`() {
        // 红点：入队后 current 为 null，播报起点落空。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a", "甲")), 1000L)
        assertEquals("a", queue.current()?.id)
        assertEquals(1, queue.snapshot().size)
    }

    @Test
    fun `重复 id 入队去重并留痕跳过`() {
        // 红点：同 id 占两个队列位，或跳过不留痕。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a")), 1000L)
        val verdict = queue.enqueue(listOf(item("a"), item("b")), 1000L)
        val enqueued = verdict as QueueVerdict.Enqueued
        assertEquals(2, enqueued.items.size)
        assertEquals(1, enqueued.duplicatesSkipped.size)
        assertEquals("a", enqueued.duplicatesSkipped.single())
    }

    @Test
    fun `顺序模式 next 推进到下一项`() {
        // 红点：顺序模式不推进，或跳到错项。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        val verdict = queue.next() as QueueVerdict.Navigated
        assertEquals("b", verdict.next?.id)
        assertEquals(QueueMode.SEQUENTIAL, verdict.mode)
    }

    @Test
    fun `顺序模式队尾再 next 无下一项`() {
        // 红点：队尾继续回绕，或 next 穿空崩溃。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        queue.next()
        val verdict = queue.next() as QueueVerdict.Navigated
        assertNull(verdict.next)
        assertTrue(verdict.reason.contains("队尾"))
    }

    @Test
    fun `列表循环队尾 next 回绕队首`() {
        // 红点：列表循环到队尾停住，不回绕。
        val queue = PlaybackQueue(QueueMode.LIST_LOOP)
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        queue.next()
        val verdict = queue.next() as QueueVerdict.Navigated
        assertEquals("a", verdict.next?.id)
    }

    @Test
    fun `单曲循环 next 重复当前项不推进`() {
        // 红点：单曲循环跳到下一项，或重复时换了实例。
        val queue = PlaybackQueue(QueueMode.SINGLE_LOOP)
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        val verdict = queue.next() as QueueVerdict.Navigated
        assertEquals(verdict.current?.id, verdict.next?.id)
        assertEquals("a", verdict.next?.id)
    }

    @Test
    fun `删除当前项后顺序模式选中原下一项`() {
        // 红点：删当前项后选中落空 / 选到错项。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a", "甲"), item("b", "乙")), 1000L)
        val verdict = queue.remove("a") as QueueVerdict.Removed
        assertEquals("b", verdict.next?.id)
        assertEquals(1, verdict.items.size)
    }

    @Test
    fun `删除不存在的 id 判不可受理`() {
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a")), 1000L)
        assertTrue(queue.remove("missing") is QueueVerdict.Rejected)
    }

    @Test
    fun `删除最后一项后队列清空下一项为空`() {
        // 红点：删空后残留旧下标，current 指向悬空项。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a")), 1000L)
        val verdict = queue.remove("a") as QueueVerdict.Removed
        assertNull(verdict.next)
        assertTrue(verdict.items.isEmpty())
        assertNull(queue.current())
    }

    @Test
    fun `删除非当前项其后下标前移当前项不错位`() {
        // 红点：删中间项后当前项被挤走，或下标错位指向邻居。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a"), item("b"), item("c")), 1000L)
        queue.remove("b")
        assertEquals("a", queue.current()?.id)
        assertEquals(listOf("a", "c"), queue.snapshot().map { it.id })
    }

    @Test
    fun `顺序模式队首 previous 无上一项`() {
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        val verdict = queue.previous() as QueueVerdict.Navigated
        assertNull(verdict.next)
        assertTrue(verdict.reason.contains("队首"))
    }

    @Test
    fun `空 id 入队判不可受理`() {
        // 红点：空 id 项进队列，去重锚点失效。
        val queue = PlaybackQueue()
        val verdict = queue.enqueue(listOf(item("", "无名")), 1000L)
        assertTrue(verdict is QueueVerdict.Rejected)
    }

    @Test
    fun `模式切换后按新模式裁决`() {
        // 红点：setMode 不生效，导航仍走旧模式分支。
        val queue = PlaybackQueue()
        queue.enqueue(listOf(item("a"), item("b")), 1000L)
        queue.setMode(QueueMode.LIST_LOOP)
        assertEquals(QueueMode.LIST_LOOP, queue.currentMode())
        queue.next()
        val verdict = queue.next() as QueueVerdict.Navigated
        assertEquals("a", verdict.next?.id)
    }
}
