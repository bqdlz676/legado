package io.legado.app.core.notifyqueue.throttle

/**
 * 节流留痕原因枚举：直发 / 合并 / 静默抑制 / 上限抑制 / 跨日重置 / 空输入。纯标签枚举。
 *
 * 为什么跨日重置单列：日计数归零是状态迁移而非抑制支路，回放时需要单独统计
 * 「新一天首批可发额度」的占比，混在抑制原因里无法拆出。
 */
enum class ThrottleReason {

    /** 束通过判定，本次直发。 */
    SEND,

    /** 束由多条同型事件合并而成。 */
    MERGED,

    /** 当前处于静默时段，束被抑制待结束补发。 */
    SUPPRESSED_QUIET,

    /** 当日上限已满，束被抑制待余量释放。 */
    SUPPRESSED_CAP,

    /** 待发计数所属天与当前天不同，计数已跨日归零。 */
    DAY_RESET,

    /** 输入为空：无事件可判定，留痕一条空输入说明。 */
    EMPTY_INPUT,
}

/**
 * 束被抑制的机器可读原因：静默时段 / 超日上限。
 *
 * 为什么独立于 [ThrottleReason]：抑制束回执需要原因字段参与接线层分流，
 * 留痕枚举面向回放统计，两者消费方不同。
 */
enum class SuppressReason {

    /** 静默时段抑制，结束后补发。 */
    QUIET_HOURS,

    /** 日上限抑制，余量释放后再排。 */
    OVER_CAP,
}

/**
 * 单条节流留痕。纯 JVM 只读数据。
 *
 * @param type 事件类型；跨日 / 空输入支路为占位键 `__system__`
 * @param reason 口径支路，见 [ThrottleReason]
 * @param detail 说明文字，恒非空白
 */
data class ThrottleTraceEntry(
    val type: String,
    val reason: ThrottleReason,
    val detail: String,
) {
    init {
        // 留痕说明必须可回源；空白 detail 等于丢失分支记录，构造期即拒。
        require(detail.isNotBlank()) { "ThrottleTraceEntry.detail 禁空白" }
    }
}

/**
 * 被抑制的束：合并束 + 机器可读原因 + 人读原因留痕。
 *
 * @param bundle 被抑制的合并束。
 * @param reason 机器可读抑制原因。
 * @param reasonText 人读原因说明，供日志 / 回源核对，不参与判定分支。
 */
data class SuppressedBundle(
    val bundle: MergeWindow.MergedBundle,
    val reason: SuppressReason,
    val reasonText: String,
)

/**
 * 节流判定封闭结果：正常判定态 + 四类边界态，穷尽无遗漏。
 *
 * 为什么 sealed：边界不写进类型就会漏成 `null` 或静默降级；接线层按分支穷尽处理。
 */
sealed class ThrottleDecision {

    /**
     * 正常判定回执。
     *
     * @param send 本次可发束清单（按 type、束首时间戳升序）。
     * @param suppressed 被抑制束清单（各带原因）。
     * @param trace 逐条口径留痕。
     * @param dayReset 是否发生跨日计数重置。
     * @param pendingAfterReset 重置 / 沿用后的当日待发计数。
     */
    data class Decided(
        val send: List<MergeWindow.MergedBundle>,
        val suppressed: List<SuppressedBundle>,
        val trace: List<ThrottleTraceEntry>,
        val dayReset: Boolean,
        val pendingAfterReset: Int,
    ) : ThrottleDecision()

    /** 空输入：事件列表为空；不产任何束结论。 */
    data class EmptyInput(val trace: List<ThrottleTraceEntry>) : ThrottleDecision()

    /** 事件非法：类型 / 键空白、当前时间非正、事件时间倒流（晚于当前时间）。 */
    data class InvalidEvent(val reason: String) : ThrottleDecision()

    /** 上限非法：日上限 ≤ 0；阈值无正数意义，整版拒绝交接线层先配参。 */
    data class InvalidCap(val cap: Int, val reason: String) : ThrottleDecision()

    /** 窗口非法：合并窗为负数；零窗合法（不合并），负窗无时间轴意义。 */
    data class InvalidWindow(val windowMs: Long, val reason: String) : ThrottleDecision()

    /** 时段非法：起止分钟越界，或起 == 止；起 > 止 为合法跨夜。 */
    data class InvalidQuiet(
        val startMinute: Int,
        val endMinute: Int,
        val reason: String,
    ) : ThrottleDecision()
}
