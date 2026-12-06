package io.legado.app.core.importer.runner

import io.legado.app.core.importer.model.ImportProgress
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState

/**
 * 批次导入汇总报告：完成数、失败清单（任务 id, 原因）、跳过数。
 *
 * @param done 完成数，取自进度快照。
 * @param failed 失败条目列表；按任务 id 升序排列，保证同输入两次报告逐位一致。
 * @param skipped 跳过数，取自进度快照。
 */
data class ImportReport(
    val done: Int,
    val failed: List<Pair<String, String>>,
    val skipped: Int,
) {

    companion object {

        /**
         * 由进度快照与任务清单汇总报告。
         *
         * 失败条目只收 [TaskState.Failed] 任务；原因为空时兜底「未知原因」，不外抛
         * `null`。排序键为任务 id（升序），不依赖入队序，结果确定可回放。
         */
        fun build(progress: ImportProgress, tasks: List<ImportTask>): ImportReport {
            val failed = tasks
                .filter { it.state is TaskState.Failed }
                .map { it.id to (it.error ?: "未知原因") }
                .sortedBy { it.first }
            return ImportReport(
                done = progress.done,
                failed = failed,
                skipped = progress.skipped,
            )
        }
    }
}
