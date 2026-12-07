package io.legado.app.core.notifyqueue.queueitem

/**
 * 队列准备留痕原因枚举：保留 / 去重 / 取消 / 空输入 / 非法键。纯标签枚举。
 *
 * 为什么把取消与去重分列：回放统计时需要区分「被新态覆盖」与「被用户撤销」，
 * 混在同一原因里无法拆分两类队列损耗。
 */
enum class QueueReason {

    /** 合并后保留进活动队列。 */
    KEPT,

    /** 同键重复条目被去重覆盖，仅保留最新一条。 */
    DEDUPED,

    /** 条目带取消标记，剔出活动队列。 */
    CANCELED,

    /** 输入为空：无条目可排，留痕一条空输入说明。 */
    EMPTY_INPUT,

    /** 条目 key 空白：整版拒绝，留痕非法键。 */
    INVALID_KEY,
}

/**
 * 单条队列留痕。纯 JVM 只读数据。
 *
 * @param key 条目键；空输入支路为占位键 [QueueDedupe.EMPTY_KEY]
 * @param reason 口径支路，见 [QueueReason]
 * @param detail 说明文字，恒非空白
 */
data class QueueTraceEntry(
    val key: String,
    val reason: QueueReason,
    val detail: String,
) {
    init {
        // 留痕说明必须可回源；空白 detail 等于丢失分支记录，构造期即拒。
        require(detail.isNotBlank()) { "QueueTraceEntry.detail 禁空白" }
    }
}

/**
 * 队列准备封闭结果：正常准备态 + 两类边界态，穷尽无遗漏。
 *
 * 为什么 sealed：边界不写进类型就会漏成 `null` 或静默降级；接线层按分支穷尽处理。
 */
sealed class QueueResult {

    /**
     * 正常准备回执。
     *
     * @param items 活动队列，按复合序落位；已剔出去重旧态与取消条目。
     * @param dedupedCount 去重覆盖条数（原始条数 - 合并后键数）。
     * @param canceledCount 取消剔出条数。
     * @param trace 逐条口径留痕。
     */
    data class Prepared(
        val items: List<QueueItem>,
        val dedupedCount: Int,
        val canceledCount: Int,
        val trace: List<QueueTraceEntry>,
    ) : QueueResult()

    /** 空输入：条目列表为空；不产活动队列。 */
    data class EmptyInput(val trace: List<QueueTraceEntry>) : QueueResult()

    /** 非法键：存在空白 key；整版拒绝交接线层补标识。 */
    data class InvalidKey(val badKeys: List<String>, val reason: String) : QueueResult()
}
