package io.legado.app.ui.rss

/**
 * RSS 订阅源刷新并发排队纯函数机器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 调度口径（自上而下，上层闸不过即终结，不再进入下一分支）：
 * 1. 守卫闸：并发上限 ≤ 0 → 拒绝；队列上限 ≤ 0 → 拒绝；源 id 空白 → 拒绝；
 *    源已在途 / 在队 → 重复拒绝。
 * 2. 名额判定：在途数小于并发上限 → 直接出队启动；否则进等待队列。
 * 3. 排队次序：优先级档高者先出；同档按入队先后 FIFO；次序由入参列表下标与插入位置决定，
 *    不依赖 Set / Map 的 hash 序或遍历稳定性。
 * 4. 队列满拒绝：等待队列达队列上限时，本次源显式回报为未入队源，既有台账原样保留，不静默丢弃。
 * 5. 完成补位：在途源完成后释放名额；队列非空时取队首补位出队，队列空则留在空闲台账。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致
 * （幂等）；出队次序严格按优先级档 + 入队下标排定。
 */
object RefreshQueueScheduler {

    /**
     * 建机入口：空台账（零在途、零等待）；阈值守卫在此先行校验，非法阈值落拒绝态。
     *
     * @param maxConcurrent 并发上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @param maxQueued 队列上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @return 空台账已入队态（计数为零）/ 拒绝态之一
     */
    fun create(
        maxConcurrent: Int = RefreshQueueLimits.DEFAULT_MAX_CONCURRENT,
        maxQueued: Int = RefreshQueueLimits.DEFAULT_MAX_QUEUED,
    ): RefreshQueueState {
        validateLimits(maxConcurrent, maxQueued)?.let { return it }
        return RefreshQueueState.Queued(
            queuedCount = 0,
            inFlightCount = 0,
            inFlight = emptyList(),
            waiting = emptyList(),
        )
    }

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态
     * @param event 入队 / 完成事件
     * @param maxConcurrent 并发上限；默认回源 [RefreshQueueLimits.DEFAULT_MAX_CONCURRENT]
     * @param maxQueued 队列上限；默认回源 [RefreshQueueLimits.DEFAULT_MAX_QUEUED]
     * @return 迁移后的状态；拒绝态为终态，后续事件原样吸收；队列满态携带台账，可继续被完成 / 入队事件推进
     */
    fun reduce(
        state: RefreshQueueState,
        event: RefreshQueueEvent,
        maxConcurrent: Int = RefreshQueueLimits.DEFAULT_MAX_CONCURRENT,
        maxQueued: Int = RefreshQueueLimits.DEFAULT_MAX_QUEUED,
    ): RefreshQueueState {
        if (state is RefreshQueueState.Rejected) {
            return state
        }
        validateLimits(maxConcurrent, maxQueued)?.let { return it }
        return when (event) {
            is RefreshQueueEvent.Enqueue -> onEnqueue(state, event.task, maxConcurrent, maxQueued)
            is RefreshQueueEvent.Complete -> onComplete(state, event.sourceId)
        }
    }

    /**
     * 守卫闸：并发上限非正 / 队列上限非正依次挡回；全过返回 `null`。
     * 非法阈值下台账为空集，拒绝态不携带脏配置推出的在途 / 在队结论。
     */
    private fun validateLimits(
        maxConcurrent: Int,
        maxQueued: Int,
    ): RefreshQueueState.Rejected? {
        if (maxConcurrent <= 0) {
            return RefreshQueueState.Rejected(
                reason = RefreshRejectReason.NON_POSITIVE_CONCURRENCY_LIMIT,
                reasonText = "并发上限 $maxConcurrent 非正，任何源都出不了队，整批未落地",
                inFlight = emptyList(),
                waiting = emptyList(),
            )
        }
        if (maxQueued <= 0) {
            return RefreshQueueState.Rejected(
                reason = RefreshRejectReason.NON_POSITIVE_QUEUE_LIMIT,
                reasonText = "队列上限 $maxQueued 非正，名额满即无处可排，整批未落地",
                inFlight = emptyList(),
                waiting = emptyList(),
            )
        }
        return null
    }

    /**
     * 入队迁移：空白 / 重复依次挡回；名额未满直接出队，名额满则按优先级入队，
     * 队列满回报未入队源且台账不变。
     */
    private fun onEnqueue(
        state: RefreshQueueState,
        task: RefreshTask,
        maxConcurrent: Int,
        maxQueued: Int,
    ): RefreshQueueState {
        val (inFlight, waiting) = snapshotOf(state)
        val sourceId = task.sourceId

        if (sourceId.isBlank()) {
            return RefreshQueueState.Rejected(
                reason = RefreshRejectReason.BLANK_SOURCE_ID,
                reasonText = "源 id 为空白，无标识可去重与回报，本次刷新未入队",
                inFlight = inFlight,
                waiting = waiting,
            )
        }
        if (inFlight.contains(sourceId) || waiting.any { it.sourceId == sourceId }) {
            return RefreshQueueState.Rejected(
                reason = RefreshRejectReason.DUPLICATE_SOURCE_ID,
                reasonText = "源「$sourceId」已在途或已在等待队列，重复入队被拒绝",
                inFlight = inFlight,
                waiting = waiting,
            )
        }

        if (inFlight.size < maxConcurrent) {
            val newInFlight = inFlight + sourceId
            return RefreshQueueState.Dispatched(
                startedSourceId = sourceId,
                inFlightCount = newInFlight.size,
                queuedCount = waiting.size,
                inFlight = newInFlight,
                waiting = waiting,
            )
        }

        if (waiting.size >= maxQueued) {
            return RefreshQueueState.QueueFull(
                queueLimit = maxQueued,
                rejectedSource = task,
                queuedCount = waiting.size,
                inFlightCount = inFlight.size,
                inFlight = inFlight,
                waiting = waiting,
            )
        }

        val newWaiting = insertByPriority(waiting, task)
        return RefreshQueueState.Queued(
            queuedCount = newWaiting.size,
            inFlightCount = inFlight.size,
            inFlight = inFlight,
            waiting = newWaiting,
        )
    }

    /**
     * 完成迁移：释放在途名额；队列非空取队首（高优先档先出，同档先入先出）补位出队，
     * 队列空则留在空闲台账。完成不在途的源 id 时事件原样吸收，台账不变。
     */
    private fun onComplete(
        state: RefreshQueueState,
        sourceId: String,
    ): RefreshQueueState {
        val (inFlight, waiting) = snapshotOf(state)
        if (!inFlight.contains(sourceId)) {
            return state
        }

        val remaining = inFlight - sourceId
        if (waiting.isEmpty()) {
            return RefreshQueueState.Queued(
                queuedCount = 0,
                inFlightCount = remaining.size,
                inFlight = remaining,
                waiting = emptyList(),
            )
        }

        val head = waiting.first()
        val newWaiting = waiting.drop(1)
        val newInFlight = remaining + head.sourceId
        return RefreshQueueState.Dispatched(
            startedSourceId = head.sourceId,
            inFlightCount = newInFlight.size,
            queuedCount = newWaiting.size,
            inFlight = newInFlight,
            waiting = newWaiting,
        )
    }

    /**
     * 按优先级档插入等待队列：档秩小者在前；同档保持入队先后。合并后按下标稳定排序，
     * 不依赖原列表或集合的 hash 序。
     */
    private fun insertByPriority(
        waiting: List<RefreshTask>,
        task: RefreshTask,
    ): List<RefreshTask> {
        val combined = waiting + task
        return combined
            .mapIndexed { index, candidate -> index to candidate }
            .sortedWith(compareBy({ it.second.priority.rank }, { it.first }))
            .map { it.second }
    }

    /** 取当前台账：在途源 id 列表与等待任务列表；拒绝态 / 队列满态 / 各出口态均原样带出。 */
    private fun snapshotOf(
        state: RefreshQueueState,
    ): Pair<List<String>, List<RefreshTask>> = when (state) {
        is RefreshQueueState.Dispatched -> state.inFlight to state.waiting
        is RefreshQueueState.Queued -> state.inFlight to state.waiting
        is RefreshQueueState.QueueFull -> state.inFlight to state.waiting
        is RefreshQueueState.Rejected -> state.inFlight to state.waiting
    }
}
