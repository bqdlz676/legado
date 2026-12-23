package io.legado.app.core.host.shelftaenia

/**
 * 带饰（taenia）纯数据模型（为什么这样做：把束带带宽与绕行圈数折算成束带节奏与是否松脱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 带饰规格（不可变，外部只读）。
 *
 * @property bandWidthMm 束带带宽（mm），钳到 [2, 40]（判据①）。
 * @property wrapTurns 绕行圈数，钳到 [1, 8]（判据②）。
 */
data class TaeniaSpec(
    val bandWidthMm: Float,
    val wrapTurns: Int,
)

/**
 * 带饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前带饰规格；未设带宽时带宽恒 0、圈数 0（判据⑥ Empty 口径）。
 * @property rhythm 束带节奏归一值，钳到 [0, 1]（判据③）。
 * @property loosened 绕行圈数严格小于 2 时判为松脱（判据④）。
 */
data class TaeniaState(
    val spec: TaeniaSpec,
    val rhythm: Float,
    val loosened: Boolean,
)

/** 事件封闭集合：带饰发动作，束带节奏与松脱规则收口在 [ShelftaeniaHost]。 */
sealed interface ShelftaeniaEvent {

    /** 设带宽；越界钳到 [2, 40]，连续同带宽同圈数幂等（判据①⑤）。 */
    data class SetBand(val v: Float) : ShelftaeniaEvent

    /** 设圈数；越界钳到 [1, 8]，连续同圈数同带宽幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : ShelftaeniaEvent

    /** 复位到未设带宽态；累计统计不清零。 */
    data object Reset : ShelftaeniaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 松脱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelftaeniaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带宽或圈数越界被钳回。 */
    CLAMPED,

    /** 圈数不足，束带判松脱。 */
    LOOSENED,

    /** 连续同带宽同圈数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loosened）/ Empty（未设带宽）/ Failed。 */
enum class ShelftaeniaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
