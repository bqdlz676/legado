package io.legado.app.core.notifyqueue.deliver

/**
 * 投递留痕原因枚举：四相 + 回队 / 废弃 + 空输入 / 非法任务。纯标签枚举。
 *
 * 为什么相位与回队分列：相位回答「现在能不能投」，回队回答「失败后还排不排」，
 * 是两个独立决策；回放统计需要分别统计迟到投递占比与废弃占比。
 */
enum class DeliverReason {

    /** 未到期，等待到期。 */
    UPCOMING,

    /** 到期且未超宽限，可投递。 */
    DUE,

    /** 已超到期点但仍在宽限窗内，迟到可投。 */
    IN_GRACE,

    /** 超过宽限窗，不可投递。 */
    EXPIRED,

    /** 失败后未达上限，按退避重排队列。 */
    RETRY_QUEUED,

    /** 失败次数达上限，判废弃不再回队。 */
    GIVEN_UP,

    /** 输入为空：无任务可分相，留痕一条空输入说明。 */
    EMPTY_INPUT,

    /** 任务标识空白或当前时间非正：整版拒绝。 */
    INVALID_TASK,
}

/**
 * 回队处置状态：重排 / 废弃。
 *
 * 为什么独立于 [DeliverReason]：回队回执需要状态字段参与接线层分流（重排进队 / 清出队列），
 * 留痕枚举面向回放统计，两者消费方不同。
 */
enum class RetryStatus {

    /** 未达失败上限，按退避延时后重排。 */
    RETRY_QUEUED,

    /** 达失败上限，废弃出队。 */
    GIVEN_UP,
}

/**
 * 单条投递留痕。纯 JVM 只读数据。
 *
 * @param key 任务标识；空输入支路为占位键 `__empty__`
 * @param reason 口径支路，见 [DeliverReason]
 * @param detail 说明文字，恒非空白
 */
data class DeliverTraceEntry(
    val key: String,
    val reason: DeliverReason,
    val detail: String,
) {
    init {
        // 留痕说明必须可回源；空白 detail 等于丢失分支记录，构造期即拒。
        require(detail.isNotBlank()) { "DeliverTraceEntry.detail 禁空白" }
    }
}

/**
 * 可投递条目：原任务 + 判定相位。纯 JVM 只读数据。
 *
 * @param task 原任务。
 * @param phase 判定相位，见 [DeliverPhase]。
 */
data class DeliverableItem(
    val task: DeliverTask,
    val phase: DeliverPhase,
)

/**
 * 失败回队处置回执。纯 JVM 只读数据。
 *
 * @param status 回队 / 废弃状态。
 * @param nextTask 重排后的新任务（attempts 已 +1）；废弃时为 null。
 * @param backoffMs 重排退避延时（毫秒）；废弃时为 0。
 * @param attempts 处置后的失败次数。
 * @param reasonText 人读原因说明，供日志 / 回源核对，不参与判定分支。
 */
data class RetryOutcome(
    val status: RetryStatus,
    val nextTask: DeliverTask?,
    val backoffMs: Long,
    val attempts: Int,
    val reasonText: String,
)

/**
 * 批量分相封闭结果：正常批次态 + 两类边界态，穷尽无遗漏。
 *
 * 为什么 sealed：边界不写进类型就会漏成 `null` 或静默降级；接线层按分支穷尽处理。
 */
sealed class DeliverResult {

    /**
     * 正常批次回执。
     *
     * @param items 可投递条目（未到期 / 到期 / 宽限内），按 key 升序确定性落位。
     * @param expiredKeys 已过期任务键清单，单列供接线层清理。
     * @param trace 逐条口径留痕。
     */
    data class Batch(
        val items: List<DeliverableItem>,
        val expiredKeys: List<String>,
        val trace: List<DeliverTraceEntry>,
    ) : DeliverResult()

    /** 空输入：任务列表为空；不产批次结论。 */
    data class EmptyInput(val trace: List<DeliverTraceEntry>) : DeliverResult()

    /** 非法任务：存在空白 key，或当前时间非正；整版拒绝交接线层补参。 */
    data class InvalidTask(val reason: String) : DeliverResult()
}
