package io.legado.app.core.importer.runner

import io.legado.app.core.importer.model.ImportSource
import io.legado.app.core.importer.model.ImportTask
import io.legado.app.core.importer.model.TaskState
import io.legado.app.core.importer.model.detect
import io.legado.app.core.importer.queue.Deduplicator

/**
 * 批量导入编排：来源清单 → 格式识别 → 判重 → Pending / Skipped 任务序列。
 *
 * 输出顺序与入参一致；任务 id 按序号确定性生成（不依赖随机 / 时钟），便于回放与对账。
 * 命中账本或本批次内重复的来源落 [TaskState.Skipped]，其余落 [TaskState.Pending]。
 *
 * @param sources 待导入来源清单，顺序保留。
 * @param known 上层账本：(展示名, 字节大小)，用于跨批次判重。
 * @return 与 [sources] 等长的任务列表，顺序一一对应。
 */
fun plan(sources: List<ImportSource>, known: List<Pair<String, Long>>): List<ImportTask> {
    val dedup = Deduplicator()
    return sources.mapIndexed { index, src ->
        val duplicate = dedup.isDuplicate(src, known)
        if (!duplicate) dedup.remember(src)
        ImportTask(
            id = "imp-$index",
            source = src,
            format = detect(src),
            state = if (duplicate) TaskState.Skipped else TaskState.Pending,
            attempts = 0,
            error = null,
        )
    }
}
