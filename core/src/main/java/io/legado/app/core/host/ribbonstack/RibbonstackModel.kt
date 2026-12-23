package io.legado.app.core.host.ribbonstack

/**
 * 同页多书签叠放纯数据模型（为什么这样做：把层叠顺序、横向偏移与每层可见比例收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，只做整数排序与比例折算，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 单条叠放书签（不可变，外部只读）。
 *
 * @property index 条目在当前列表中的序号。
 * @property layer 插入序层号；0 为最前层（判据③）。
 * @property offsetX 横向层叠偏移 = layer × [STEP_X]（判据③）。
 * @property visiblePermille 可见比例（千分比 0–1000）= 1000 − layer × 200，钳到 [0, 1000]（判据④）。
 * @property sourcePos 归一后的书签纵向位置。
 */
data class StackEntry(
    val index: Int,
    val layer: Int,
    val offsetX: Int,
    val visiblePermille: Int,
    val sourcePos: Int,
)

/**
 * 叠放快照（不可变，外部只读）。
 *
 * @property entries 当前叠放条目；列表为空时为 Empty（判据⑥）。
 * @property pageH 当前绑定页高；未绑定或 <= 0 时不参与排版。
 */
data class StackState(
    val entries: List<StackEntry>,
    val pageH: Int,
)

/** 事件封闭集合：绑页高 / 追加书签 / 按序号移除 / 清空 / 复位；钳位与拒入规则收口在 [RibbonstackHost]。 */
sealed interface RibbonstackEvent {

    /** 绑定当前页高；pageH <= 0 判非法输入进 Failed（判据①）。 */
    data class Bind(val pageH: Int, val nowMs: Long) : RibbonstackEvent

    /** 追加一条书签；posY 钳到 [0, pageH]（判据②）。 */
    data class Add(val posY: Int, val nowMs: Long) : RibbonstackEvent

    /** 按条目序号移除；越界序号被挡回（判据⑤）。 */
    data class Remove(val index: Int, val nowMs: Long) : RibbonstackEvent

    /** 清空全部条目；本来就空则幂等（判据⑤）。 */
    data class Clear(val nowMs: Long) : RibbonstackEvent

    /** 复位到未绑页、无条目态；累计统计不清零。 */
    data object Reset : RibbonstackEvent
}

/** 本包内收口标记：常规接受 / 位置钳制 / 非法输入 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbonstackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 书签位置越界被钳回。 */
    CLAMPED,

    /** 序号越界或页高非法被拒。 */
    INVALID,

    /** 空列表再次清空，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 页高非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped）/ Empty（无条目）/ Failed。 */
enum class RibbonstackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
