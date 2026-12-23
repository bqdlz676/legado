package io.legado.app.core.prefetch.plan

/** 预取预算：字节上限与任务条数上限；<=0 表示对应上限不限制 */
data class Budget(
    val maxBytes: Long,
    val maxTasks: Int
)
