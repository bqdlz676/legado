package io.legado.app.core.host.inksinopia

/**
 * 赭红墨纯数据模型（为什么这样做：把赤铁矿量与研磨圈数折算成砖红匀度与是否夹晶的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 赭墨规格（不可变，外部只读）。
 *
 * @property hematiteG 赤铁矿量（g），钳到 [0, 80]（判据①）。
 * @property grindingTurns 研磨圈数，钳到 [0, 400]（判据②）。
 */
data class SinopiaSpec(
    val hematiteG: Float,
    val grindingTurns: Int,
)

/**
 * 赭墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前赭墨规格；未设矿量时矿量恒 0、圈数 0（判据⑥ Empty 口径）。
 * @property evenness 砖红匀度归一值，钳到 [0, 1]（判据③）。
 * @property gritty 研磨圈数严格小于 60 时判夹晶（判据④）。
 */
data class SinopiaState(
    val spec: SinopiaSpec,
    val evenness: Float,
    val gritty: Boolean,
)

/** 事件封闭集合：赭红墨发动作，赭墨规则收口在 [InksinopiaHost]。 */
sealed interface InksinopiaEvent {

    /** 设赤铁矿量；越界钳到 [0, 80]，连续同矿量同圈数幂等（判据①⑤）。 */
    data class SetHematite(val g: Float) : InksinopiaEvent

    /** 设研磨圈数；越界钳到 [0, 400]，连续同圈数同矿量幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : InksinopiaEvent

    /** 复位到未设矿量态；累计统计不清零。 */
    data object Reset : InksinopiaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 夹晶 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksinopiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 矿量或圈数越界被钳回。 */
    CLAMPED,

    /** 圈数低于夹晶闸门，赭墨判夹晶。 */
    GRITTY,

    /** 连续同矿量同圈数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gritty）/ Empty（未设矿量）/ Failed。 */
enum class InksinopiaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
