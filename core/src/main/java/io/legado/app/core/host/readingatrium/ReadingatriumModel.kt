package io.legado.app.core.host.readingatrium

/**
 * 阅读中庭纯数据模型（为什么这样做：把中庭面积与天窗比折算成采光通量指数与是否幽暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 中庭规格（不可变，外部只读）。
 *
 * @property atriumAreaDp2 中庭面积（dp²），钳到 [10000, 400000]（判据①）。
 * @property skylightRatio 天窗比（0~1），钳到 [0, 1]（判据②）。
 */
data class AtriumSpec(
    val atriumAreaDp2: Float,
    val skylightRatio: Float,
)

/**
 * 中庭状态快照（不可变，外部只读）。
 *
 * @property spec 当前中庭规格；未设面积时面积恒 0、天窗比 0（判据⑥ Empty 口径）。
 * @property flux 采光通量指数，钳到 [0, 1]（判据③）。
 * @property gloom 通量 < 0.25 判为幽暗（判据④）。
 */
data class AtriumState(
    val spec: AtriumSpec,
    val flux: Float,
    val gloom: Boolean,
)

/** 事件封闭集合：中庭发动作，面积 / 天窗比规则收口在 [ReadingatriumHost]。 */
sealed interface ReadingatriumEvent {

    /** 设面积；越界钳到 [10000, 400000]，连续同面积同天窗比幂等（判据①⑤）。 */
    data class SetArea(val a: Float) : ReadingatriumEvent

    /** 设天窗比；越界钳到 [0, 1]，连续同天窗比同面积幂等（判据②⑤）。 */
    data class SetSkylight(val r: Float) : ReadingatriumEvent

    /** 复位到未设面积态；累计统计不清零。 */
    data object Reset : ReadingatriumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 幽暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingatriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 面积或天窗比越界被钳回。 */
    CLAMPED,

    /** 通量低于阈值，中庭幽暗。 */
    GLOOM,

    /** 连续同面积同天窗比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gloom）/ Empty（未设面积）/ Failed。 */
enum class ReadingatriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
