package io.legado.app.core.prefetch.plan

/** 规划护栏：保证规划结果绝不为空白态，空表兜底一条当前章任务 */
object PlanGuard {

    /**
     * 空表时回一条「当前章」任务（estimatedBytes 0），绝不留空白态。
     * 为什么兜底：上层渲染预取状态需要至少一个任务占位，空表会让界面与调度出现无定义分支。
     */
    fun ensure(tasks: List<PrefetchTask>, current: Int): List<PrefetchTask> {
        // 已有任务直接原样返回，避免额外插入重复的当前章任务
        if (tasks.isNotEmpty()) return tasks
        // 兜底任务：当前章、优先级 0、估算字节 0，表示就地占位不占预取预算
        return listOf(PrefetchTask(chapter = current, priority = 0, estimatedBytes = 0L))
    }
}
