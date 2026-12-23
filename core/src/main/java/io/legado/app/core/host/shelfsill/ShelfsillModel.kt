package io.legado.app.core.host.shelfsill

/**
 * 书架窗台板纯数据模型（为什么这样做：把窗台深与窗洞高折算成采书便利度与遮光标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 窗台板规格（不可变，外部只读）。
 *
 * @property sillDepthMm 窗台深（毫米）；钳到 [60, 400]（判据①）。
 * @property windowHeightMm 窗洞高（毫米）；钳到 [300, 1800]（判据②）。
 */
data class SillSpec(
    val sillDepthMm: Float,
    val windowHeightMm: Float,
)

/**
 * 窗台板状态快照（不可变，外部只读）。
 *
 * @property spec 当前窗台板规格；未设窗台深时深度取下限、窗高 0（判据⑥ Empty 口径）。
 * @property convenience 采书便利度，钳到 [0,1]（判据③）。
 * @property shading 窗台深 > 300 且窗洞高 < 600 时判遮光（判据④）。
 */
data class SillState(
    val spec: SillSpec,
    val convenience: Float,
    val shading: Boolean,
)

/** 事件封闭集合：窗台板侧发动作，便利折算与遮光判定收口在 [ShelfsillHost]。 */
sealed interface ShelfsillEvent {

    /** 设窗台深；越界钳到 [60,400]，连续同深同窗高幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : ShelfsillEvent

    /** 设窗洞高；越界钳到 [300,1800]，连续同深同窗高幂等（判据②⑤）。 */
    data class SetWindow(val h: Float) : ShelfsillEvent

    /** 复位到未设窗台深态；累计统计不清零。 */
    data object Reset : ShelfsillEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遮光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfsillMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 窗台深或窗洞高越界被钳回。 */
    CLAMPED,

    /** 深高组合触发遮光置位。 */
    SHADING,

    /** 连续同深同窗高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shading）/ Empty（未设窗台深）/ Failed。 */
enum class ShelfsillStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
