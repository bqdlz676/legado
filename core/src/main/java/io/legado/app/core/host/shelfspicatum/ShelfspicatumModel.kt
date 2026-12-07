package io.legado.app.core.host.shelfspicatum

/**
 * 麦穗饰（spicatum）纯数据模型。
 * 为什么这样做：把穗数与秆长（毫米）收口成不可变快照，丰茂度与稀疏判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 麦穗饰规格（不可变，外部只读）。
 *
 * @property ears 穗数，钳到 [1, 16]，越界计 clamped（判据①）。
 * @property stalkMm 秆长毫米数，钳到 [100, 800]，越界计 clamped（判据②）。
 */
data class SpicatumSpec(
    val ears: Int,
    val stalkMm: Int,
)

/**
 * 麦穗饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前穗数与秆长；未设穗数时为 Empty（判据⑥）。
 * @property fullness 丰茂度 = min(1, 穗数/16×0.7 + 秆长/800×0.3)，钳到 [0,1]（判据③）。
 * @property sparse 是否稀疏；穗数严格小于 4 时为 true（判据④）。
 */
data class SpicatumState(
    val spec: SpicatumSpec,
    val fullness: Float,
    val sparse: Boolean,
)

/** 事件封闭集合：设穗数 / 设秆长 / 复位；钳制、稀疏与幂等规则收口在 [ShelfspicatumHost]。 */
sealed interface ShelfspicatumEvent {

    /** 设穗数；钳到 [1, 16]，越界计 clamped（判据①）。 */
    data class SetEars(val n: Int) : ShelfspicatumEvent

    /** 设秆长毫米数；钳到 [100, 800]，越界计 clamped（判据②）。 */
    data class SetStalk(val mm: Int) : ShelfspicatumEvent

    /** 复位到未设穗数态；累计统计不清零。 */
    data object Reset : ShelfspicatumEvent
}

/** 本包内收口标记：常规接受 / 穗数或秆长钳制 / 稀疏触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfspicatumMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 穗数或秆长越界被钳回区间。 */
    CLAMPED,

    /** 穗数严格小于 4，麦穗稀疏不茂。 */
    SPARSE,

    /** 连续相同 (ears, stalkMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sparse）/ Empty（未设穗数）/ Failed。 */
enum class ShelfspicatumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
