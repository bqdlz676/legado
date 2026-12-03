package io.legado.app.ui.download

/**
 * 离线下载优先级与并发占用纯函数规划器（裁决内核，零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：名额余量判定、优先级出队排序、同键去重合并、守卫闸拒绝都是纯规则，可在
 * 纯 JVM 下单测；真正的协程调度 / 线程池 / 网络 IO / 磁盘写归接线层，本件只产出
 * 「下一批谁放行、谁排队、谁并入、谁被挡回」的裁决方案。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不抛运行时异常、不就地改动入参；同一输入两次
 * 裁决结果逐项一致（幂等）。本件不挂任何视图对象、实体或源引用。
 *
 * 〔分域边界〕本件只管排队裁决：下载执行归 `service/DownloadService`，失败退避归同包
 * `DownloadRetryPlanner`，槽位排队台账归同包 `DownloadQueuePlanner`；各域同义机器
 * 各自独立，禁止在本件内复用其台账类型。
 */
object DownloadPriorityPlanner {

    /**
     * 裁决入口：纯函数，按固定守卫次序给出放行 / 排队 / 合并 / 拒绝之一。
     *
     * 守卫次序固定：空白标识 → 优先级越界 → 并发上限零 / 负 → 队列上限非正 → 在飞数为负
     * → 同键合并 → 名额判定 → 队列容量判定。前一条命中即出拒绝分支，不再继续后续判定。
     *
     * @param snapshot 当前队列快照（不可变；本函数不改入参）
     * @param inFlightCount 当前在途占用数（必须 ≥ 0；负值按口径异常拒绝）
     * @param candidate 新入队候选任务
     * @param maxSlots 并发槽位上限（≤ 0 整批拒绝，不静默夹取默认值）
     * @param maxQueued 等待队列上限（≤ 0 整批拒绝）
     * @return 四类裁决分支之一；拒绝分支带细分码与可展示原因
     */
    fun decide(
        snapshot: DownloadPrioritySnapshot,
        inFlightCount: Int,
        candidate: DownloadPriorityTask,
        maxSlots: Int,
        maxQueued: Int,
    ): DownloadPriorityDecision {
        if (candidate.taskId.isBlank()) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.BLANK_TASK_ID,
                reasonText = "任务 id 为空白，无标识可去重与回报，本次下载未入队",
            )
        }
        if (candidate.priority < DownloadPriorityLimits.MIN_PRIORITY ||
            candidate.priority > DownloadPriorityLimits.MAX_PRIORITY
        ) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.PRIORITY_OUT_OF_RANGE,
                reasonText = "优先级 ${candidate.priority} 越界，须落在 " +
                    "[${DownloadPriorityLimits.MIN_PRIORITY}, ${DownloadPriorityLimits.MAX_PRIORITY}]，本次下载未入队",
            )
        }
        if (maxSlots == 0) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.SLOT_LIMIT_ZERO,
                reasonText = "并发上限为 0，任何任务都出不了队，整批未落地",
            )
        }
        if (maxSlots < 0) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.SLOT_LIMIT_NEGATIVE,
                reasonText = "并发上限 $maxSlots 为负，切不出占用口径，整批未落地",
            )
        }
        if (maxQueued <= 0) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.NON_POSITIVE_QUEUE_LIMIT,
                reasonText = "队列上限 $maxQueued 非正，名额满即无处可排，整批未落地",
            )
        }
        if (inFlightCount < 0) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.NEGATIVE_IN_FLIGHT_COUNT,
                reasonText = "在飞占用数 $inFlightCount 为负，占用口径异常，本次下载未入队",
            )
        }

        val existing = snapshot.inFlight.firstOrNull { it.taskId == candidate.taskId }
            ?: snapshot.waiting.firstOrNull { it.taskId == candidate.taskId }
        if (existing != null) {
            return DownloadPriorityDecision.Merge(
                mergedTaskId = candidate.taskId,
                previousPriority = existing.priority,
                newPriority = candidate.priority,
                queuedCount = snapshot.waiting.size,
                inFlightCount = snapshot.inFlight.size,
            )
        }

        if (inFlightCount < maxSlots) {
            return DownloadPriorityDecision.Admit(
                startedTaskId = candidate.taskId,
                queuedCount = snapshot.waiting.size,
                inFlightCount = inFlightCount + 1,
            )
        }
        if (snapshot.waiting.size >= maxQueued) {
            return DownloadPriorityDecision.Reject(
                reason = DownloadPriorityRejectReason.QUEUE_OVER_CAPACITY,
                reasonText = "等待队列已达上限 $maxQueued，任务「${candidate.taskId}」未入队",
            )
        }
        return DownloadPriorityDecision.Queue(
            queuedTaskId = candidate.taskId,
            queuedCount = snapshot.waiting.size + 1,
            inFlightCount = inFlightCount,
        )
    }

    /**
     * 出队序：等待队列按优先级降序；同优先级按入队序号升序（FIFO 稳定兜底）。
     *
     * 本函数只排定次序，不改台账、不判名额；返回新列表，入参快照保持原样。
     *
     * @param snapshot 当前队列快照
     * @return 按「优先级降序、序号升序」排定后的等待任务列表
     */
    fun orderedWaiting(snapshot: DownloadPrioritySnapshot): List<DownloadPriorityTask> =
        snapshot.waiting.sortedWith(
            compareByDescending<DownloadPriorityTask> { it.priority }
                .thenBy { it.ordinal },
        )
}
