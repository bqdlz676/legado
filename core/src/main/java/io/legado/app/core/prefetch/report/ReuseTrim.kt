package io.legado.app.core.prefetch.report

import io.legado.app.core.prefetch.plan.PrefetchTask

/** 复用裁剪：剔除已在缓存中的章节，返回剩余待预取任务 */
object ReuseTrim {

    /**
     * 已在缓存集合中的章节剔除，返回剩余任务；保序保留未命中任务。
     * 为什么保序：裁剪不改变剩余任务的优先级先后，避免打乱规划器已排好的顺序。
     */
    fun drop(tasks: List<PrefetchTask>, cached: Set<Int>): List<PrefetchTask> =
        tasks.filter { it.chapter !in cached }
}
