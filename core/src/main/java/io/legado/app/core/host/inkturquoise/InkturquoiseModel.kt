package io.legado.app.core.host.inkturquoise

/**
 * 绿松石（turquoise）纯数据模型（为什么这样做：把石粉粒度与铜盐比例折算成天青饱和度
 * 与是否失透的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import，也不读系统时钟）。
 */

/**
 * 绿松石配方规格（不可变，外部只读）。
 *
 * @property grain 石粉粒度，钳到 [0, 1]（判据①）。
 * @property copperRatio 铜盐比例，钳到 [0, 1]（判据②）。
 */
data class TurquoiseSpec(
    val grain: Float,
    val copperRatio: Float,
)

/**
 * 绿松石状态快照（不可变，外部只读）。
 *
 * @property spec 当前配方规格；未设粒度时粒度恒 0、铜盐比例恒 0（判据⑥ Empty 口径）。
 * @property saturation 天青饱和度归一值，钳到 [0, 1]（判据③）。
 * @property dulled 铜盐比例严格小于 0.1 时判失透（判据④）。
 */
data class TurquoiseState(
    val spec: TurquoiseSpec,
    val saturation: Float,
    val dulled: Boolean,
)

/** 事件封闭集合：磨料发起动作，松石成色规则收口在 [InkturquoiseHost]。 */
sealed interface InkturquoiseEvent {

    /** 设石粉粒度；越界钳到 [0, 1]，连续同粒度同铜比幂等（判据①⑤）。 */
    data class SetGrain(val v: Float) : InkturquoiseEvent

    /** 设铜盐比例；越界钳到 [0, 1]，连续同铜比同粒度幂等（判据②⑤）。 */
    data class SetCopper(val v: Float) : InkturquoiseEvent

    /** 复位到未设粒度态；累计统计不清零。 */
    data object Reset : InkturquoiseEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失透 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkturquoiseMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粒度或铜盐比例越界被钳回。 */
    CLAMPED,

    /** 铜盐比例落失透闸门以内，松石判失透。 */
    DULLED,

    /** 连续同粒度同铜比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dulled）/ Empty（未设粒度）/ Failed。 */
enum class InkturquoiseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
