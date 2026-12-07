package io.legado.app.core.notifyqueue.deliver

/**
 * 投递相位四态：未到期 / 到期 / 宽限内 / 已过期。
 *
 * 为什么宽限内单列：宽限是「迟到但仍可投」的缓冲带，与准点到期的投递优先级不同，
 * 接线层可对宽限内条目降权提醒；混在到期态里无法区分。
 */
enum class DeliverPhase {

    /** 未到期：当前时间早于到期点。 */
    UPCOMING,

    /** 到期：到达到期点，未超宽限。 */
    DUE,

    /** 宽限内：已超到期点但仍在宽限窗内，迟到可投。 */
    IN_GRACE,

    /** 已过期：超过宽限窗，不可投递。 */
    EXPIRED,

    /** 是否仍可投递；仅已过期不可投递，宽限内属于「迟到但可投」。 */
    fun deliverable(): Boolean = this != EXPIRED,
}

/**
 * 到期判定纯计算：nowMs 与 dueMs / dueMs+graceMs 两个边界比较出相位；并提供批量分相。纯函数。
 *
 * 〔口径〕
 * 1. now < dueMs → UPCOMING；
 * 2. dueMs ≤ now ≤ dueMs+graceMs：graceMs > 0 且 now > dueMs → IN_GRACE，否则 DUE；
 * 3. now > dueMs+graceMs → EXPIRED；
 * 4. 边界时刻归闭区间（等于 dueMs 为 DUE，等于宽限终点仍算宽限内）；nowMs ≤ 0 由批量闸拒绝。
 */
object DeliverState {

    /** 空输入留痕占位键；与真实任务 key 命名空间隔离。 */
    private const val EMPTY_KEY: String = "__empty__"

    /**
     * 判定单任务相位。
     *
     * @param task 待判定任务；数值阈值已在构造期验过。
     * @param nowMs 当前时间戳（毫秒，必须 > 0）；由调用方注入，本件不读系统时钟。
     */
    fun evaluate(task: DeliverTask, nowMs: Long): DeliverPhase {
        return when {
            nowMs < task.dueMs -> DeliverPhase.UPCOMING
            nowMs > task.dueMs + task.graceMs -> DeliverPhase.EXPIRED
            task.graceMs > 0L && nowMs > task.dueMs -> DeliverPhase.IN_GRACE
            else -> DeliverPhase.DUE
        }
    }

    /**
     * 批量分相：可投递条目与过期键清单分开，逐条留痕。
     *
     * @param tasks 任务清单；顺序即到达顺序。
     * @param nowMs 当前时间戳（毫秒，必须 > 0）。
     * @return 封闭批次结果，见 [DeliverResult]。
     */
    fun sweep(tasks: List<DeliverTask>, nowMs: Long): DeliverResult {
        if (tasks.isEmpty()) {
            return DeliverResult.EmptyInput(
                trace = listOf(
                    DeliverTraceEntry(EMPTY_KEY, DeliverReason.EMPTY_INPUT, "任务为空，投递分相无队列可排"),
                ),
            )
        }

        if (nowMs <= 0L || tasks.any { it.key.isBlank() }) {
            return DeliverResult.InvalidTask(
                reason = "当前时间非正，或存在空白任务 key；时间轴 / 回源标识不可信，拒绝分相",
            )
        }

        val items = mutableListOf<DeliverableItem>()
        val expiredKeys = mutableListOf<String>()
        val trace = mutableListOf<DeliverTraceEntry>()

        for (task in tasks) {
            val phase = evaluate(task, nowMs)
            val reason = when (phase) {
                DeliverPhase.UPCOMING -> DeliverReason.UPCOMING
                DeliverPhase.DUE -> DeliverReason.DUE
                DeliverPhase.IN_GRACE -> DeliverReason.IN_GRACE
                DeliverPhase.EXPIRED -> DeliverReason.EXPIRED
            }
            trace.add(
                DeliverTraceEntry(
                    task.key,
                    reason,
                    when (phase) {
                        DeliverPhase.UPCOMING -> "未到期，等待到期点 ${task.dueMs}"
                        DeliverPhase.DUE -> "到期可投递"
                        DeliverPhase.IN_GRACE -> "超到期点但仍在宽限窗内，迟到可投"
                        DeliverPhase.EXPIRED -> "超过宽限窗，不可投递"
                    },
                ),
            )
            if (phase.deliverable()) {
                items += DeliverableItem(task = task, phase = phase)
            } else {
                expiredKeys += task.key
            }
        }

        return DeliverResult.Batch(
            items = items.sortedBy { it.task.key },
            expiredKeys = expiredKeys.sorted(),
            trace = trace.toList(),
        )
    }
}
