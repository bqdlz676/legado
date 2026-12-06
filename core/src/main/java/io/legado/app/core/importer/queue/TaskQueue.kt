package io.legado.app.core.importer.queue

import io.legado.app.core.importer.model.ImportProgress
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState

/**
 * 导入任务队列：入队、出队、状态落账与进度计数的纯内存裁决结构。
 *
 * 为什么纯内存：队列只维护任务快照与流转规则，不读文件、不睡眠、不发起外部动作；
 * 真实执行走 runner 端口。内部以可变列表承载，状态变更一律替换副本，对外不暴露
 * 可变集合引用。
 */
class TaskQueue {

    private val tasks = mutableListOf<ImportTask>()

    /**
     * 入队。同一 uri 已存在且旧任务未失败时，新任务直接落 [TaskState.Skipped]，
     * 不重复排队；旧任务已是失败态（可重试）时允许再次入队。
     */
    fun enqueue(task: ImportTask) {
        val existing = tasks.firstOrNull { it.source.uri == task.source.uri }
        if (existing != null && existing.state !is TaskState.Failed) {
            tasks += task.copy(state = TaskState.Skipped)
            return
        }
        tasks += task
    }

    /** 按入队序取第一条非终态任务；终态（Done / Failed / Skipped）不再出队。空队返回 `null`。 */
    fun next(): ImportTask? = tasks.firstOrNull { !isTerminal(it.state) }

    /** 落运行态。 */
    fun markRunning(id: String) = replace(id) { it.copy(state = TaskState.Running) }

    /** 落完成态并写入 bookId；清掉历史失败原因。 */
    fun markDone(id: String, bookId: String) = replace(id) {
        it.copy(state = TaskState.Done(bookId), error = null)
    }

    /** 落失败态并记录原因；尝试次数由编排引擎经 [bumpAttempts] 记账。 */
    fun markFailed(id: String, reason: String) = replace(id) {
        it.copy(state = TaskState.Failed, error = reason)
    }

    /** 失败尝试次数 +1；与 [markFailed] 分开，便于引擎按重试策略统一裁决。 */
    fun bumpAttempts(id: String) = replace(id) { it.copy(attempts = it.attempts + 1) }

    /** 进度快照：total 为队列总长，终态计数互斥不重叠。 */
    fun progress(): ImportProgress = ImportProgress(
        total = tasks.size,
        done = tasks.count { it.state is TaskState.Done },
        failed = tasks.count { it.state is TaskState.Failed },
        skipped = tasks.count { it.state is TaskState.Skipped },
    )

    /** 可重试任务：失败且尝试次数低于 [MAX_RETRYABLE_ATTEMPTS]；按入队序返回。 */
    fun retryable(): List<ImportTask> = tasks
        .filter { it.state is TaskState.Failed && it.attempts < MAX_RETRYABLE_ATTEMPTS }
        .toList()

    /** 任务快照只读副本；供报告汇总与外层回读，不暴露内部可变集合。 */
    fun snapshot(): List<ImportTask> = tasks.toList()

    /** 按 id 替换任务快照；id 不存在时静默不动作（编排层不依赖异常控制流）。 */
    private fun replace(id: String, transform: (ImportTask) -> ImportTask) {
        val index = tasks.indexOfFirst { it.id == id }
        if (index >= 0) tasks[index] = transform(tasks[index])
    }

    private fun isTerminal(state: TaskState): Boolean = when (state) {
        TaskState.Pending, TaskState.Running -> false
        is TaskState.Done, TaskState.Failed, TaskState.Skipped -> true
    }

    companion object {
        /** 失败次数低于此值仍可重试；达到即转终态失败，交上层人工裁决。与默认退避档对齐。 */
        const val MAX_RETRYABLE_ATTEMPTS: Int = 3
    }
}
