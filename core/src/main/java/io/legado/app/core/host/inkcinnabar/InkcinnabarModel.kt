package io.legado.app.core.host.inkcinnabar

/**
 * 辰砂墨纯数据模型（为什么这样做：把辰砂纯度与研磨时长归一后的朱光明艳、发暗判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 辰砂墨规格（不可变，外部只读）。
 *
 * @property purityRatio 辰砂纯度，钳到 [0, 1]（判据①）。
 * @property grindMinutes 研磨时长（分钟），钳到 [0, 120]（判据②）。
 */
data class CinnabarSpec(
    val purityRatio: Float,
    val grindMinutes: Int,
)

/**
 * 辰砂墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设纯度时纯度取下限、时长取下限（判据⑥ Empty）。
 * @property luster 朱光明艳归一值，钳到 [0, 1]（判据③）。
 * @property darkened 是否发暗；纯度 < 0.4 为 true（判据④）。
 */
data class CinnabarState(
    val spec: CinnabarSpec,
    val luster: Float,
    val darkened: Boolean,
)

/** 事件封闭集合：排版侧发动作，辰砂规则收口在 [InkcinnabarHost]。 */
sealed interface InkcinnabarEvent {

    /** 设辰砂纯度；越界钳到 [0, 1]，同纯度同时长幂等（判据①⑤）。 */
    data class SetPurity(val p: Float) : InkcinnabarEvent

    /** 设研磨时长；越界钳到 [0, 120]，同纯度同时长幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkcinnabarEvent

    /** 复位到无纯度态；累计统计不清零。 */
    data object Reset : InkcinnabarEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class InkcinnabarMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或时长越界被钳回。 */
    CLAMPED,

    /** 纯度低于发暗闸门。 */
    DARKENED,

    /** 连续同纯度同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / darkened）/ Empty（未设纯度）/ Failed。 */
enum class InkcinnabarStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
