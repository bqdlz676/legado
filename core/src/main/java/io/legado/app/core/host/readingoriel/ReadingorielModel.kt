package io.legado.app.core.host.readingoriel

/**
 * 阅读凸窗纯数据模型（为什么这样做：把凸出进深与三面采光比折算成视野度与西晒标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凸窗规格（不可变，外部只读）。
 *
 * @property projectionDp 凸出进深（dp）；钳到 [200, 900]（判据①）。
 * @property glassRatio 三面采光比（0~1），钳到 [0, 1]（判据②）。
 */
data class OrielSpec(
    val projectionDp: Float,
    val glassRatio: Float,
)

/**
 * 凸窗状态快照（不可变，外部只读）。
 *
 * @property spec 当前凸窗规格；未设凸出时进深取下限、采光比 0（判据⑥ Empty 口径）。
 * @property outlook 视野度，钳到 [0,1]（判据③）。
 * @property sunBaked 采光比 > 0.85 且进深 > 700 时判西晒（判据④）。
 */
data class OrielState(
    val spec: OrielSpec,
    val outlook: Float,
    val sunBaked: Boolean,
)

/** 事件封闭集合：凸窗侧发动作，视野折算与西晒判定收口在 [ReadingorielHost]。 */
sealed interface ReadingorielEvent {

    /** 设凸出进深；越界钳到 [200,900]，连续同进深同窗比幂等（判据①⑤）。 */
    data class SetProjection(val p: Float) : ReadingorielEvent

    /** 设三面采光比；越界钳到 [0,1]，连续同进深同窗比幂等（判据②⑤）。 */
    data class SetGlass(val g: Float) : ReadingorielEvent

    /** 复位到未设凸出态；累计统计不清零。 */
    data object Reset : ReadingorielEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 西晒 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingorielMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 进深或采光比越界被钳回。 */
    CLAMPED,

    /** 进深采光组合触发西晒置位。 */
    SUNBAKED,

    /** 连续同进深同窗比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sunBaked）/ Empty（未设凸出）/ Failed。 */
enum class ReadingorielStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
