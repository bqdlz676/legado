package io.legado.app.core.host.inkmassicot

/**
 * 铅黄（massicot）纯数据模型（为什么这样做：把氧化铅纯度与研磨遍数折算成暖黄遮盖与是否结块的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铅黄规格（不可变，外部只读）。
 *
 * @property oxideRatio 氧化铅纯度，钳到 [0, 1]（判据①）。
 * @property grindPasses 研磨遍数，钳到 [0, 160]（判据②）。
 */
data class MassicotSpec(
    val oxideRatio: Float,
    val grindPasses: Int,
)

/**
 * 铅黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前铅黄规格；未设氧化铅时纯度恒 0、遍数 0（判据⑥ Empty 口径）。
 * @property coverage 暖黄遮盖归一值，钳到 [0, 1]（判据③）。
 * @property clumped 研磨遍数严格小于 16 时判为结块（判据④）。
 */
data class MassicotState(
    val spec: MassicotSpec,
    val coverage: Float,
    val clumped: Boolean,
)

/** 事件封闭集合：铅黄发动作，遮盖与结块规则收口在 [InkmassicotHost]。 */
sealed interface InkmassicotEvent {

    /** 设氧化铅纯度；越界钳到 [0, 1]，连续同纯度同遍数幂等（判据①⑤）。 */
    data class SetOxide(val v: Float) : InkmassicotEvent

    /** 设研磨遍数；越界钳到 [0, 160]，连续同遍数同纯度幂等（判据②⑤）。 */
    data class SetPasses(val n: Int) : InkmassicotEvent

    /** 复位到未设氧化铅态；累计统计不清零。 */
    data object Reset : InkmassicotEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结块 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmassicotMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或遍数越界被钳回。 */
    CLAMPED,

    /** 遍数不足，铅黄判结块。 */
    CLUMPED,

    /** 连续同纯度同遍数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clumped）/ Empty（未设氧化铅）/ Failed。 */
enum class InkmassicotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
