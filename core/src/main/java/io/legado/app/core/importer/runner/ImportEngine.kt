package io.legado.app.core.importer.runner

import io.legado.app.core.importer.model.ImportProgress
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState
import io.legado.app.core.importer.queue.RetryPolicy
import io.legado.app.core.importer.queue.TaskQueue

/**
 * 导入编排引擎：排队步进、状态流转、失败重试与超限终态裁决。
 *
 * 本类不碰文件、网络，也不做时钟睡眠；唯一外部动作走 [ImportRunner] 端口注入。
 * 失败按 [RetryPolicy] 记尝试次数：未超限留作可重试失败，超限落终态失败并带原因，
 * 不静默丢弃。
 *
 * @param queue 任务队列（状态落账与进度计数）。
 * @param runner 执行器端口，由上层注入真实实现。
 * @param policy 重试策略；默认 3 次、1s/5s/15s 阶梯退避。
 */
class ImportEngine(
    private val queue: TaskQueue,
    private val runner: ImportRunner,
    private val policy: RetryPolicy = RetryPolicy(),
) {

    /**
     * 取一个可跑任务执行一次并落状态；返回是否还有活（待跑或可重试）。
     *
     * @param nowMs 注入的时钟锚点，为后续按退避时长调度预留；纯编排阶段不阻塞等待。
     * @return `true` 表示本步进取到并执行了一条任务；队列为空取不到任务时返回 `false`。
     */
    fun step(nowMs: Long): Boolean {
        val task = pick() ?: return false
        val outcome = runner.run(task)
        when (outcome) {
            is TaskState.Done -> queue.markDone(task.id, outcome.bookId)
            TaskState.Failed -> applyFailure(task)
            TaskState.Running -> queue.markRunning(task.id)
            TaskState.Pending, TaskState.Skipped -> Unit
        }
        // 本步进已取到并执行过一条任务即视为「还有活刚被处理」；排空后下次 step 取空才返 false。
        return true
    }

    /**
     * 步进循环排空队列；[maxSteps] 是硬上限，防止执行器一直返回未完成态导致死循环。
     *
     * @param nowMs 时钟锚点，透传给 [step]。
     * @param maxSteps 最大步进次数，默认 1000；达到即截断并返回当前进度。
     * @return 步进结束后的队列进度快照。
     */
    fun runAll(nowMs: Long, maxSteps: Int = 1_000): ImportProgress {
        var steps = 0
        while (steps < maxSteps && step(nowMs)) {
            steps++
        }
        return queue.progress()
    }

    /** 失败记账：尝试次数 +1；达到上限落终态失败，否则留作可重试失败。 */
    private fun applyFailure(task: ImportTask) {
        queue.bumpAttempts(task.id)
        val attempts = task.attempts + 1
        val reason = if (attempts >= policy.maxAttempts) {
            "重试 ${policy.maxAttempts} 次仍失败：转人工介入"
        } else {
            "执行器回报失败（第 $attempts 次尝试）"
        }
        queue.markFailed(task.id, reason)
    }

    /** 先取待跑任务；待跑空了再取可重试失败任务，保证重试不被饿死。 */
    private fun pick(): ImportTask? = queue.next() ?: queue.retryable().firstOrNull()
}
