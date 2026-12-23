package io.legado.app.core.host.shelfcartouche

/**
 * 卷花饰纯数据模型（为什么这样做：把外框长宽与卷曲圈数折算成中心聚拢指数与是否挤压的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 卷花饰规格（不可变，外部只读）。
 *
 * @property frameWidthMm 外框宽（毫米），钳到 [10, 300]（判据①）。
 * @property frameHeightMm 外框高（毫米），钳到 [10, 300]（判据②）。
 * @property curlTurns 卷曲圈数，钳到 [1, 8]（判据③）。
 */
data class CartoucheSpec(
    val frameWidthMm: Float,
    val frameHeightMm: Float,
    val curlTurns: Int,
)

/**
 * 卷花饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前卷花饰规格；未设外框宽时宽高恒 10、圈数恒 1（判据⑦ Empty 口径）。
 * @property focus 中心聚拢指数，按判据④折算并钳到 [0, 1]。
 * @property crushed 外框高严格小于宽的 0.4 倍时判为挤压（判据⑤）。
 */
data class CartoucheState(
    val spec: CartoucheSpec,
    val focus: Float,
    val crushed: Boolean,
)

/** 事件封闭集合：卷花饰发动作，宽 / 高 / 圈数规则收口在 [ShelfcartoucheHost]。 */
sealed interface ShelfcartoucheEvent {

    /** 设外框宽（毫米）；越界钳到 [10, 300]，连续同宽同高同圈幂等（判据①⑥）。 */
    data class SetWidth(val v: Float) : ShelfcartoucheEvent

    /** 设外框高（毫米）；越界钳到 [10, 300]，连续同宽同高同圈幂等（判据②⑥）。 */
    data class SetHeight(val v: Float) : ShelfcartoucheEvent

    /** 设卷曲圈数；越界钳到 [1, 8]，连续同宽同高同圈幂等（判据③⑥）。 */
    data class SetCurls(val n: Int) : ShelfcartoucheEvent

    /** 复位到未设外框态；累计统计不清零。 */
    data object Reset : ShelfcartoucheEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 挤压 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcartoucheMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 宽、高或圈数越界被钳回区间。 */
    CLAMPED,

    /** 外框高 < 宽 × 0.4，判为挤压。 */
    CRUSHED,

    /** 连续同宽同高同圈，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crushed）/ Empty（未设外框宽）/ Failed。 */
enum class ShelfcartoucheStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
