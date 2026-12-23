package io.legado.app.core.host.shelfprothyrum

/**
 * 门廊前柱纯数据模型（为什么这样做：把柱距、前挑深度与折算出入口开敞度 / 是否过窄收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 门廊前柱规格（不可变，外部只读）。
 *
 * @property columnSpacingMm 柱距 mm，钳到 [300, 4000]，越界计 clamped（判据①）。
 * @property projectionMm 前挑深度 mm，钳到 [100, 2500]，越界计 clamped（判据②）。
 */
data class ProthyrumSpec(
    val columnSpacingMm: Float,
    val projectionMm: Float,
)

/**
 * 门廊前柱状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property openness 开敞度 = 柱距/4000×0.5 + 前挑/2500×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cramped 是否过窄；柱距 < 600mm 时 cramped=true，计 cramped（判据④）。
 */
data class ProthyrumState(
    val spec: ProthyrumSpec,
    val openness: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：门廊侧发动作，钳制、过窄与幂等校验规则收口在 [ShelfprothyrumHost]。 */
sealed interface ShelfprothyrumEvent {

    /** 设柱距 mm；钳到 [300, 4000]，越界计 clamped（判据①）。 */
    data class SetSpacing(val v: Float) : ShelfprothyrumEvent

    /** 设前挑深度 mm；钳到 [100, 2500]，越界计 clamped（判据②）。 */
    data class SetProjection(val v: Float) : ShelfprothyrumEvent

    /** 复位到未设柱距态；累计统计不清零。 */
    data object Reset : ShelfprothyrumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 过窄 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfprothyrumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱距或前挑越界被钳回区间。 */
    CLAMPED,

    /** 柱距 < 600mm，入口过窄。 */
    CRAMPED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柱距 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设柱距）/ Failed。 */
enum class ShelfprothyrumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
