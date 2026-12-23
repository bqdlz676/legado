package io.legado.app.core.importer.runner

import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState

/**
 * 执行器端口：编排层唯一的外部动作出口。
 *
 * 为什么做成端口（接口注入）：本编排层只负责排队、状态流转、重试与汇总，不直接读文件、
 * 不调解析器、不落库；真实动作由上层实现并注入。这样编排规则可在纯 JVM 单测里用假
 * 执行器跑通，外部故障（断网、解析失败、文件损坏）也能被确定性地模拟，而不必依赖
 * 真实环境。端口实现不得抛出异常打断调度；失败一律以 [TaskState.Failed] 回报。
 */
interface ImportRunner {

    /**
     * 执行一次任务，返回执行后的状态：完成带 bookId，或失败。
     *
     * @param task 待执行任务快照；实现不得改写入参。
     * @return [TaskState.Done] 成功落库；[TaskState.Failed] 失败待重试或转人工；
     *         其余状态仅作回写留痕。
     */
    fun run(task: ImportTask): TaskState
}
