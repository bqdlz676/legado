package io.legado.app.core.host.shelvespline

/**
 * 书架花键纯数据模型（为什么这样做：把按键槽数与键宽折算成传动平稳度与是否打滑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 花键规格（不可变，外部只读）。
 *
 * @property splineCount 键槽数，钳到 [2, 16]（判据①）。
 * @property keyWidthMm 键宽（mm），钳到 [2, 20]（判据②）。
 */
data class SplineSpec(
    val splineCount: Int,
    val keyWidthMm: Float,
)

/**
 * 花键状态快照（不可变，外部只读）。
 *
 * @property spec 当前花键规格；未设键槽时键槽数恒 0、键宽 0（判据⑥ Empty 口径）。
 * @property smoothness 传动平稳度，按判据③折算并钳到 [0, 1]。
 * @property slipping 键宽 < 5mm 判为打滑（判据④）。
 */
data class SplineState(
    val spec: SplineSpec,
    val smoothness: Float,
    val slipping: Boolean,
)

/** 事件封闭集合：书架花键发动作，键槽数 / 键宽规则收口在 [ShelvesplineHost]。 */
sealed interface ShelvesplineEvent {

    /** 设键槽数；越界钳到 [2, 16]，连续同槽数同键宽幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelvesplineEvent

    /** 设键宽；越界钳到 [2, 20]，连续同键宽同槽数幂等（判据②⑤）。 */
    data class SetWidth(val w: Float) : ShelvesplineEvent

    /** 复位到未设键槽态；累计统计不清零。 */
    data object Reset : ShelvesplineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 打滑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelvesplineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 键槽数或键宽越界被钳回。 */
    CLAMPED,

    /** 键宽低于打滑阈值，判打滑。 */
    SLIPPING,

    /** 连续同槽数同键宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slipping）/ Empty（未设键槽）/ Failed。 */
enum class ShelvesplineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
