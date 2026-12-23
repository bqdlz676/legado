package io.legado.app.core.host.shelfseat

/**
 * 书架座凳纯数据模型（为什么这样做：把座面高与凳宽折算的久坐舒适度、是否需加靠背
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 座凳规格（不可变，外部只读）。
 *
 * @property seatHeightMm 座面高 mm，钳到 [350, 520]，越界计 clamped（判据①）。
 * @property seatWidthMm 凳宽 mm，钳到 [280, 600]，越界计 clamped（判据②）。
 */
data class SeatSpec(
    val seatHeightMm: Float,
    val seatWidthMm: Float,
)

/**
 * 座凳状态快照（不可变，外部只读）。
 *
 * @property spec 当前座凳规格；未设座面高时两维取下限（判据⑥ Empty）。
 * @property comfort 久坐舒适度，钳到 [0, 1]（判据③）。
 * @property needsBack 舒适度 < 0.3 时为 true，计 needsBack（判据④）。
 */
data class SeatState(
    val spec: SeatSpec,
    val comfort: Float,
    val needsBack: Boolean,
)

/** 事件封闭集合：排版侧发动作，座高 / 凳宽钳制与靠背判定规则收口在 [ShelfseatHost]。 */
sealed interface ShelfseatEvent {

    /** 设座面高 mm；钳到 [350, 520]，同高同宽幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfseatEvent

    /** 设凳宽 mm；钳到 [280, 600]，同高同宽幂等（判据②⑤）。 */
    data class SetWidth(val w: Float) : ShelfseatEvent

    /** 复位到未设座面高态；累计统计不清零。 */
    data object Reset : ShelfseatEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需加靠背 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfseatMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座高或凳宽越界被钳回。 */
    CLAMPED,

    /** 舒适度过低，需加靠背。 */
    NEEDSBACK,

    /** 连续同高同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsBack）/ Empty（未设座面高）/ Failed。 */
enum class ShelfseatStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
