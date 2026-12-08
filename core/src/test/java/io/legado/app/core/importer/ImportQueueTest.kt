package io.legado.app.core.importer

import io.legado.app.core.importer.model.ImportFormat
import io.legado.app.core.importer.model.ImportSource
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState
import io.legado.app.core.importer.queue.Deduplicator
import io.legado.app.core.importer.queue.ImportStats
import io.legado.app.core.importer.queue.RetryPolicy
import io.legado.app.core.importer.queue.TaskQueue
import io.legado.app.core.importer.queue.delayFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * queue 包单测：重复入队变 Skipped、next 跳过终态、retryable 上限 3、进度计数、
 * 判重同名校大小口径、统计 monoid、退避策略。纯 JVM，只用 org.junit。
 */
class ImportQueueTest {

    /** 夹具快捷构造任务。 */
    private fun task(id: String, uri: String = "file:///$id", state: TaskState = TaskState.Pending) =
        ImportTask(id, ImportSource(uri, id, 100L, ""), ImportFormat.Unknown, state, 0, null)

    // ---- 入队与出队 ----

    @Test
    fun `入队后 next 按入队序取出`() {
        // 红点：出队序与入队序不一致，首元素断言会红。
        val queue = TaskQueue()
        queue.enqueue(task("a"))
        queue.enqueue(task("b"))
        assertEquals("a", queue.next()?.id)
    }

    @Test
    fun `同 uri 再次入队且未失败则新任务标 Skipped`() {
        // 红点：重复 uri 未被判重挡下，或旧任务被改写，状态 / 出队断言会红。
        val queue = TaskQueue()
        queue.enqueue(task("a"))
        queue.enqueue(task("b", uri = "file:///a"))
        val second = queue.progress()
        assertEquals(2, second.total)
        assertEquals(1, second.skipped)
        assertEquals("a", queue.next()?.id)
    }

    @Test
    fun `next 跳过 Done 终态`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Done("book-a")))
        queue.enqueue(task("b"))
        assertEquals("b", queue.next()?.id)
    }

    @Test
    fun `next 跳过 Skipped 终态`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Skipped))
        queue.enqueue(task("b"))
        assertEquals("b", queue.next()?.id)
    }

    @Test
    fun `next 跳过 Failed 终态`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Failed))
        queue.enqueue(task("b"))
        assertEquals("b", queue.next()?.id)
    }

    // ---- 状态落账 ----

    @Test
    fun `markRunning 置 Running 态`() {
        val queue = TaskQueue()
        queue.enqueue(task("a"))
        queue.markRunning("a")
        assertEquals(TaskState.Running, queue.next()?.state)
    }

    @Test
    fun `markDone 落完成态计入 done 进度`() {
        val queue = TaskQueue()
        queue.enqueue(task("a"))
        queue.markDone("a", "book-9")
        assertEquals(1, queue.progress().done)
        // Done 为终态，next 不再取出。
        assertNull(queue.next())
    }

    @Test
    fun `markFailed 记录失败原因`() {
        val queue = TaskQueue()
        queue.enqueue(task("a"))
        queue.markFailed("a", "解析损坏")
        assertEquals("解析损坏", queue.retryable().firstOrNull()?.error)
    }

    // ---- 可重试清单 ----

    @Test
    fun `retryable 列出 Failed 且次数低于上限`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Failed).copy(attempts = 1))
        val retryable = queue.retryable()
        assertEquals(1, retryable.size)
        assertEquals("a", retryable.first().id)
    }

    @Test
    fun `retryable 不含次数达到三的失败任务`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Failed).copy(attempts = 3))
        queue.enqueue(task("b", state = TaskState.Failed).copy(attempts = 2))
        assertEquals(listOf("b"), queue.retryable().map { it.id })
    }

    // ---- 进度计数 ----

    @Test
    fun `progress 计数 total done failed skipped`() {
        val queue = TaskQueue()
        queue.enqueue(task("a", state = TaskState.Done("book-a")))
        queue.enqueue(task("b", state = TaskState.Failed))
        queue.enqueue(task("c", state = TaskState.Skipped))
        val progress = queue.progress()
        assertEquals(3, progress.total)
        assertEquals(1, progress.done)
        assertEquals(1, progress.failed)
        assertEquals(1, progress.skipped)
    }

    // ---- 判重器 ----

    @Test
    fun `判重同名同大小视为重复`() {
        val dedup = Deduplicator()
        val source = ImportSource("file:///书.txt", "长恨歌", 100L, "")
        assertTrue(dedup.isDuplicate(source, listOf("长恨歌" to 100L)))
    }

    @Test
    fun `同名不同大小视为不同版本不判重`() {
        // 红点：只看名字挡掉新版本，判重断言会红。
        val dedup = Deduplicator()
        val source = ImportSource("file:///书.txt", "长恨歌", 200L, "")
        assertFalse(dedup.isDuplicate(source, listOf("长恨歌" to 100L)))
    }

    @Test
    fun `remember 后再遇同源判重`() {
        val dedup = Deduplicator()
        val source = ImportSource("file:///书.txt", "长恨歌", 100L, "")
        dedup.remember(source)
        assertTrue(dedup.isDuplicate(source, emptyList()))
    }

    // ---- 统计 monoid ----

    @Test
    fun `统计 bump 后对应分量加一其余不动`() {
        val stats = ImportStats.ZERO.bump(ImportStats.Metric.Done)
        assertEquals(1, stats.done)
        assertEquals(0, stats.enqueued)
        assertEquals(0, stats.failed)
        assertEquals(0, stats.skipped)
    }

    @Test
    fun `统计 merge 逐位相加且满足结合律`() {
        // 红点：合并顺序影响终值，结合律断言会红。
        val a = ImportStats(enqueued = 1, done = 2, failed = 3, skipped = 4)
        val b = ImportStats(enqueued = 5, done = 6, failed = 7, skipped = 8)
        val c = ImportStats(enqueued = 9, done = 10, failed = 11, skipped = 12)
        val left = (a.merge(b)).merge(c)
        val right = a.merge(b.merge(c))
        assertEquals(left, right)
        // merge 逐位相加：done = 2 + 6 + 10 = 18（ImportStats 合并口径）。
        assertEquals(18, left.done)
    }

    // ---- 退避策略 ----

    @Test
    fun `退避时长按次数阶梯返回`() {
        val policy = RetryPolicy()
        assertEquals(1_000L, delayFor(1, policy))
        assertEquals(5_000L, delayFor(2, policy))
        assertEquals(15_000L, delayFor(3, policy))
    }

    @Test
    fun `退避表短于次数表末档顺延复用`() {
        // 红点：次数超出表长返回 null，或取下一档空值；末档应顺延复用。
        val policy = RetryPolicy(maxAttempts = 4, backoffMs = listOf(1_000L, 5_000L))
        assertEquals(1_000L, delayFor(1, policy))
        assertEquals(5_000L, delayFor(2, policy))
        assertEquals(5_000L, delayFor(3, policy))
        assertEquals(5_000L, delayFor(4, policy))
    }

    @Test
    fun `超过最大尝试次数退避返回 null`() {
        val policy = RetryPolicy(maxAttempts = 3)
        assertNull(delayFor(4, policy))
        assertNull(delayFor(0, policy))
    }
}
