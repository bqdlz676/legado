package io.legado.app.core.prefetch.plan

/** 单个预取任务：章节下标、优先级、估算字节数；优先级数值越小越靠前 */
data class PrefetchTask(
    val chapter: Int,
    val priority: Int,
    val estimatedBytes: Long
)
