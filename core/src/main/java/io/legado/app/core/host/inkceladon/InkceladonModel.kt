package io.legado.app.core.host.inkceladon

/**
 * 青瓷墨纯数据模型（为什么这样做：把釉料量与窑温归一后的青釉温润、开片过密判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 青瓷规格（不可变，外部只读）。
 *
 * @property glazeG 釉料量（克），钳到 [0, 120]，越界计 clamped（判据①）。
 * @property kilnTempC 窑温（摄氏度），钳到 [1000, 1400]，越界计 clamped（判据②）。
 */
data class CeladonSpec(
    val glazeG: Float,
    val kilnTempC: Float,
)

/**
 * 青瓷状态快照（不可变，外部只读）。
 *
 * @property spec 当前釉料量与窑温；未设釉量时釉量取下限、窑温取下限（判据⑥ Empty）。
 * @property jadeGlow 青釉温润归一值 = min(1, 釉量/120×0.5 + (1-|窑温-1250|/400)×0.5)，钳到 [0, 1]（判据③）。
 * @property crazed 是否开片过密；窑温 > 1330 为 true（判据④）。
 */
data class CeladonState(
    val spec: CeladonSpec,
    val jadeGlow: Float,
    val crazed: Boolean,
)

/** 事件封闭集合：排版侧发动作，青瓷规则收口在 [InkceladonHost]。 */
sealed interface InkceladonEvent {

    /** 设釉料量；越界钳到 [0, 120]，同釉量同窑温幂等（判据①⑤）。 */
    data class SetGlaze(val g: Float) : InkceladonEvent

    /** 设窑温；越界钳到 [1000, 1400]，同釉量同窑温幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : InkceladonEvent

    /** 复位到未设釉量态；累计统计不清零。 */
    data object Reset : InkceladonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开片过密 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkceladonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 釉量或窑温越界被钳回。 */
    CLAMPED,

    /** 窑温越过开片闸门，釉面开片过密。 */
    CRAZED,

    /** 连续同釉量同窑温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crazed）/ Empty（未设釉量）/ Failed。 */
enum class InkceladonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
