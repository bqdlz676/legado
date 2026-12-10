package io.legado.app.core.importer

import io.legado.app.core.importer.model.ImportFormat
import io.legado.app.core.importer.model.ImportSource
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.ImportProgress
import io.legado.app.core.importer.model.TaskState
import io.legado.app.core.importer.queue.RetryPolicy
import io.legado.app.core.importer.queue.TaskQueue
import io.legado.app.core.importer.runner.ImportEngine
import io.legado.app.core.importer.runner.ImportReport
import io.legado.app.core.importer.runner.ImportRunner
import io.legado.app.core.importer.runner.plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * runner 包单测：假执行器全成功、部分失败重试、超限置 Failed 带原因、runAll 防死循环、
 * 报告排序确定、plan 编排规则。纯 JVM，只用 org.junit。
 */
class ImportEngineTest {

    /** 永远成功的假执行器。 */
    private class SuccessRunner : ImportRunner {
        override fun run(task: ImportTask): TaskState = TaskState.Done("book-${task.id}")
    }

    /** 前 [failTimes] 次失败，之后成功；调用次数自计数。 */
    private class FlakyRunner(private val failTimes: Int) : ImportRunner {
        var calls = 0
        override fun run(task: ImportTask): TaskState {
            calls++
            return if (calls <= failTimes) TaskState.Failed else TaskState.Done("book-${task.id}")
        }
    }

    /** 永远失败的假执行器，用于超限终态裁决。 */
    private class AlwaysFailRunner : ImportRunner {
        override fun run(task: ImportTask): TaskState = TaskState.Failed
    }

    /** 一直挂起在 Running 态，用于验证 maxSteps 截断防死循环。 */
    private class HangRunner : ImportRunner {
        var calls = 0
        override fun run(task: ImportTask): TaskState {
            calls++
            return TaskState.Running
        }
    }

    private fun source(uri: String, name: String = "书", size: Long = 100L, mime: String = "") =
        ImportSource(uri, name, size, mime)

    private fun pending(id: String, uri: String = "file:///$id") =
        ImportTask(id, source(uri), ImportFormat.Unknown, TaskState.Pending, 0, null)

    private fun newEngine(
        runner: ImportRunner,
        policy: RetryPolicy = RetryPolicy(),
    ): Pair<TaskQueue, ImportEngine> {
        val queue = TaskQueue()
        return queue to ImportEngine(queue, runner, policy)
    }

    // ---- 主路径 ----

    @Test
    fun `假执行器全成功落 Done 进度全完成`() {
        val (queue, engine) = newEngine(SuccessRunner())
        queue.enqueue(pending("a"))
        queue.enqueue(pending("b"))
        val progress = engine.runAll(nowMs = 0L)
        assertEquals(2, progress.total)
        assertEquals(2, progress.done)
        assertEquals(0, progress.failed)
    }

    @Test
    fun `单次失败后重试成功`() {
        val (queue, engine) = newEngine(FlakyRunner(failTimes = 1))
        queue.enqueue(pending("a"))
        val progress = engine.runAll(nowMs = 0L)
        assertEquals(1, progress.done)
        assertEquals(0, progress.failed)
    }

    @Test
    fun `失败未超限仍在可重试清单`() {
        val (queue, engine) = newEngine(FlakyRunner(failTimes = 2))
        queue.enqueue(pending("a"))
        engine.step(nowMs = 0L)
        assertEquals(1, queue.retryable().size)
        assertEquals(1, queue.snapshot().first().attempts)
    }

    @Test
    fun `超限后置终态 Failed 且带原因`() {
        val (queue, engine) = newEngine(AlwaysFailRunner(), RetryPolicy(maxAttempts = 3))
        queue.enqueue(pending("a"))
        engine.runAll(nowMs = 0L)
        val task = queue.snapshot().first()
        assertEquals(TaskState.Failed, task.state)
        assertEquals(3, task.attempts)
        assertNotNull(task.error)
        assertFalse(task.error.isNullOrBlank())
        assertEquals(0, queue.retryable().size)
    }

    @Test
    fun `runAll 排空队列返回最终进度`() {
        val (queue, engine) = newEngine(SuccessRunner())
        queue.enqueue(pending("a"))
        queue.enqueue(pending("b"))
        queue.enqueue(pending("c"))
        val progress = engine.runAll(nowMs = 0L)
        assertEquals(3, progress.total)
        assertEquals(3, progress.done)
    }

    @Test
    fun `runAll 达到 maxSteps 截断防死循环`() {
        // 红点：无步进上限时挂起态任务会把循环跑死；这里调用次数必须被截在 maxSteps。
        val hang = HangRunner()
        val (queue, engine) = newEngine(hang)
        queue.enqueue(pending("a"))
        val progress = engine.runAll(nowMs = 0L, maxSteps = 5)
        assertEquals(5, hang.calls)
        assertEquals(1, progress.total)
        assertEquals(0, progress.done)
    }

    // ---- 报告汇总 ----

    @Test
    fun `报告失败清单按 id 排序确定`() {
        // 红点：失败清单依赖入队序，两次构造顺序不同结果就分叉；排序断言会红。
        val tasks = listOf(
            ImportTask("imp-b", source("b"), ImportFormat.Unknown, TaskState.Failed, 3, "原因 B"),
            ImportTask("imp-a", source("a"), ImportFormat.Unknown, TaskState.Failed, 2, "原因 A"),
        )
        val report = ImportReport.build(ImportProgress(total = 2, done = 0, failed = 2, skipped = 0), tasks)
        assertEquals(listOf("imp-a" to "原因 A", "imp-b" to "原因 B"), report.failed)
    }

    @Test
    fun `报告完成与跳过数取自进度快照`() {
        val report = ImportReport.build(
            ImportProgress(total = 5, done = 2, failed = 1, skipped = 2),
            emptyList(),
        )
        assertEquals(2, report.done)
        assertEquals(2, report.skipped)
    }

    @Test
    fun `step 有活返回 true 排空后返回 false`() {
        val (queue, engine) = newEngine(SuccessRunner())
        queue.enqueue(pending("a"))
        assertTrue(engine.step(nowMs = 0L))
        assertFalse(engine.step(nowMs = 0L))
    }

    @Test
    fun `Done 的 bookId 回写到任务快照`() {
        val (queue, engine) = newEngine(SuccessRunner())
        queue.enqueue(pending("a"))
        engine.step(nowMs = 0L)
        val done = queue.snapshot().first().state as TaskState.Done
        assertEquals("book-a", done.bookId)
    }

    // ---- plan 编排 ----

    @Test
    fun `plan 按入参顺序生成 Pending 任务`() {
        val tasks = plan(listOf(source("a.txt", name = "甲书"), source("b.txt", name = "乙书")), emptyList())
        assertEquals(listOf("imp-0", "imp-1"), tasks.map { it.id })
        // 两来源默认同名「书」同 100L，属本批次内重复：首条 Pending，第二条判重落 Skipped（ImportPlan:13/:22-23）。
        assertEquals(listOf(TaskState.Pending, TaskState.Skipped), tasks.map { it.state })
    }

    @Test
    fun `plan 命中账本判重落 Skipped`() {
        val tasks = plan(
            listOf(source("a.txt", name = "长恨歌", size = 100L)),
            listOf("长恨歌" to 100L),
        )
        assertEquals(TaskState.Skipped, tasks.first().state)
    }

    @Test
    fun `plan 识别格式写进任务`() {
        val tasks = plan(listOf(source("a.epub")), emptyList())
        assertEquals(ImportFormat.Epub, tasks.first().format)
    }

    @Test
    fun `plan 同批次内重复来源第二个落 Skipped`() {
        val same = source("a.txt", name = "长恨歌", size = 100L)
        val tasks = plan(listOf(same, same), emptyList())
        assertEquals(TaskState.Pending, tasks.first().state)
        assertEquals(TaskState.Skipped, tasks[1].state)
    }
}
