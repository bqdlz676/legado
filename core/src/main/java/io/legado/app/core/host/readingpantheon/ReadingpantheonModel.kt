package io.legado.app.core.host.readingpantheon

/**
 * 阅读诸贤圆厅纯数据模型（为什么这样做：把壁龛数与顶光口径折算成穹顶庄重程度与是否失衡的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圆厅规格（不可变，外部只读）。
 *
 * @property nicheCount 壁龛数，钳到 [4, 32]（判据①）。
 * @property oculusDiameterMm 顶光口径（mm），钳到 [400, 4000]（判据②）。
 */
data class PantheonSpec(
    val nicheCount: Int,
    val oculusDiameterMm: Float,
)

/**
 * 圆厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设壁龛时数恒 0、口径 0（判据⑥ Empty 口径）。
 * @property grandeur 穹顶庄重归一值，钳到 [0, 1]（判据③）。
 * @property unbalanced 口径大于 3000mm 且壁龛少于 8 时判为失衡（判据④）。
 */
data class PantheonState(
    val spec: PantheonSpec,
    val grandeur: Float,
    val unbalanced: Boolean,
)

/** 事件封闭集合：圆厅发动作，穹顶规则收口在 [ReadingpantheonHost]。 */
sealed interface ReadingpantheonEvent {

    /** 设壁龛数；越界钳到 [4, 32]，连续同壁龛同口径幂等（判据①⑤）。 */
    data class SetNiches(val n: Int) : ReadingpantheonEvent

    /** 设顶光口径；越界钳到 [400, 4000]，连续同口径同壁龛幂等（判据②⑤）。 */
    data class SetOculus(val d: Float) : ReadingpantheonEvent

    /** 复位到未设壁龛态；累计统计不清零。 */
    data object Reset : ReadingpantheonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpantheonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 壁龛数或顶光口径越界被钳回。 */
    CLAMPED,

    /** 顶光过大而壁龛偏少，圆厅判失衡。 */
    UNBALANCED,

    /** 连续同壁龛同口径，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unbalanced）/ Empty（未设壁龛）/ Failed。 */
enum class ReadingpantheonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
