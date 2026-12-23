package io.legado.app.core.prefetch.plan

import kotlin.math.abs

/** 规划器：按离当前章的距离排序，在预算内装填预取任务 */
object Planner {

    /**
     * priority=|chapter-current|，越小越高，按优先级升序装填直到任一上限用尽。
     * maxBytes/maxTasks<=0 视为不限；单章超预算但尚无任务时仍装入 1 个防饿死。
     */
    fun plan(
        window: List<Int>,
        current: Int,
        budget: Budget,
        sizes: Map<Int, Long>
    ): List<PrefetchTask> {
        // 窗口为空则无可规划章节，直接空表兜底，避免空集合继续向下推导
        if (window.isEmpty()) return emptyList()
        // 优先级 = 与当前章的绝对距离；距离越小越优先，升序即高优先级在前，稳定排序保留同距相对顺序
        val ordered = window.distinct().sortedBy { abs(it - current) }
        val tasks = mutableListOf<PrefetchTask>()
        var usedBytes = 0L
        for (chapter in ordered) {
            val size = sizes[chapter] ?: 0L
            val priority = abs(chapter - current)
            // 条数上限：<=0 不限；达到上限后停止装填，避免任务数失控
            val taskLimit = budget.maxTasks
            if (taskLimit > 0 && tasks.size >= taskLimit) break
            // 字节上限：<=0 不限；已用字节加本章估算超出上限时跳过，除非一个任务都还没装（防饿死）
            val byteLimit = budget.maxBytes
            val exceedsBytes = byteLimit > 0 && usedBytes + size > byteLimit
            if (exceedsBytes && tasks.isNotEmpty()) continue
            tasks.add(PrefetchTask(chapter = chapter, priority = priority, estimatedBytes = size))
            usedBytes += size
        }
        return tasks
    }
}
