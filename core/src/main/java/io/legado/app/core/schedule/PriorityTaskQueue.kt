package io.legado.app.core.schedule

/**
 * 优先级队列式任务编排（纯函数快照迁移，零线程、零全局状态）。
 *
 * 为什么归 core：入队去重、取消、按 deadline / 权重排序、并发上限限流都是纯规则，
 * 可在纯 JVM 下单测；真正的协程调度 / 线程池归接线层，本件只产出「下一批该跑谁」的方案。
 *
 * 〔并发上限口径〕最大并发数从构造参数 [maxConcurrency] 来，不写死在函数体里；
 * 传入 ≤ 0 时兜底为 1（零并发没有可执行语义，不抛异常）。
 *
 * 〔排序口径〕deadline 升序 → 权重降序 → id 升序（同刻同权重时按 id 稳定兜底，结果可复现）。
 * 本件只排序与限流，不判定任务「到没到点」；到点过滤归调用方结合节拍器 [BeatScheduler] 完成。
 */
class PriorityTaskQueue(
    maxConcurrency: Int,
) {

    /** 最大在跑任务数（构造参数归一后的值；≥1）。 */
    private val maxConcurrency: Int = maxConcurrency.coerceAtLeast(1)

    /**
     * 入队：同 id 或同 [QueueTask.dedupKey]（非空）的旧任务被新任务整体替换（去重覆盖，不堆叠）。
     *
     * @param current 当前待排快照（不可变；本函数不改入参）。
     * @param task 新任务。
     * @return 替换 / 追加后的新快照。
     */
    fun enqueue(current: List<QueueTask>, task: QueueTask): List<QueueTask> {
        val kept = current.filterNot { existing ->
            existing.id == task.id ||
                (task.dedupKey != null && existing.dedupKey == task.dedupKey)
        }
        return kept + task
    }

    /**
     * 取消：按 id 移出队列；id 不存在时原样返回（幂等），不抛异常。
     */
    fun cancel(current: List<QueueTask>, id: String): List<QueueTask> =
        current.filterNot { it.id == id }

    /**
     * 按优先级限流出批。
     *
     * @param current 当前待排快照。
     * @param activeCount 已在跑任务数；负值按 0，超过上限按上限夹取。
     * @return [DispatchPlan.ready] 本批可放行的任务（≤ 剩余并发额度）；[DispatchPlan.queued]
     *   排队等待的其余任务；[DispatchPlan.activeCount] 归一后的在跑数。
     */
    fun dispatch(current: List<QueueTask>, activeCount: Int): DispatchPlan {
        val active = activeCount.coerceIn(0, maxConcurrency)
        val sorted = current.sortedWith(
            compareBy({ it.deadline }, { -it.weight }, { it.id }),
        )
        val capacity = (maxConcurrency - active).coerceAtLeast(0)
        return DispatchPlan(
            ready = sorted.take(capacity),
            queued = sorted.drop(capacity),
            activeCount = active,
        )
    }
}

/**
 * 一条待排任务（不可变）。
 *
 * @param id 稳定标识；取消按 id 关联。
 * @param dedupKey 去重键；null = 不参与键去重，仅按 id 替换。
 * @param deadline 截止时刻（epoch 毫秒，参与升序排序；本件不判到点）。
 * @param weight 权重；同 deadline 时大者优先。
 * @param payload 透传负载（语义归调用方，core 不解析）。
 */
data class QueueTask(
    val id: String,
    val dedupKey: String?,
    val deadline: Long,
    val weight: Int,
    val payload: String,
)

/**
 * 一批调度方案（不可变）。
 *
 * @param ready 本批可放行任务（按优先级排序）。
 * @param queued 排队等待任务（同序）。
 * @param activeCount 归一后的在跑任务数。
 */
data class DispatchPlan(
    val ready: List<QueueTask>,
    val queued: List<QueueTask>,
    val activeCount: Int,
)
