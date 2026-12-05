package io.legado.app.core.host.readingnook

/**
 * 读书角落纯数据模型（为什么这样做：把角宽与家具有效占宽折算成舒适度与是否偏挤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 角落规格（不可变，外部只读）。
 *
 * @property nookWidthDp 读书角宽度（dp），钳到 [160, 900]（判据①）。
 * @property furnitureDp 家具有效占宽（dp），钳到 [100, 800]（判据②）。
 */
data class NookSpec(
    val nookWidthDp: Float,
    val furnitureDp: Float,
)

/**
 * 角落状态快照（不可变，外部只读）。
 *
 * @property spec 当前角落规格；未设角宽时角宽恒 0、家具占宽 0（判据⑥ Empty 口径）。
 * @property comfort 舒适度归一值，钳到 [0, 1]，负数钳 0（判据③）。
 * @property tight 舒适度 < 0.25 判为偏挤（判据④）。
 */
data class NookState(
    val spec: NookSpec,
    val comfort: Float,
    val tight: Boolean,
)

/** 事件封闭集合：读书角发动作，角落规则收口在 [ReadingnookHost]。 */
sealed interface ReadingnookEvent {

    /** 设角宽；越界钳到 [160, 900]，连续同角宽同家具宽幂等（判据①⑤）。 */
    data class SetNook(val w: Float) : ReadingnookEvent

    /** 上报家具占宽；越界钳到 [100, 800]，连续同家具宽同角宽幂等（判据②⑤）。 */
    data class SetFurniture(val w: Float) : ReadingnookEvent

    /** 复位到未设角宽态；累计统计不清零。 */
    data object Reset : ReadingnookEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 偏挤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingnookMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 角宽或家具宽越界被钳回。 */
    CLAMPED,

    /** 舒适度不足，角落偏挤。 */
    TIGHT,

    /** 连续同角宽同家具宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tight）/ Empty（未设角宽）/ Failed。 */
enum class ReadingnookStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
