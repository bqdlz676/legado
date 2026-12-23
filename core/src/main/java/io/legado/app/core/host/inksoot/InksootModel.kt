package io.legado.app.core.host.inksoot

/**
 * 松烟墨纯数据模型（为什么这样做：把烟料纯度与捣练次数折算成黑度沉着与是否发灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 松烟墨规格（不可变，外部只读）。
 *
 * @property lampblackRatio 烟料纯度（油烟占比），钳到 [0, 1]（判据①）。
 * @property poundCount 捣练次数，钳到 [0, 300]（判据②）。
 */
data class SootSpec(
    val lampblackRatio: Float,
    val poundCount: Int,
)

/**
 * 松烟墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前松烟墨规格；未设烟料时纯度恒 0、次数恒 0（判据⑥ Empty 口径）。
 * @property blackness 黑度沉着归一值，钳到 [0, 1]（判据③）。
 * @property ashed 捣练次数严格小于 30 时判发灰（判据④）。
 */
data class SootState(
    val spec: SootSpec,
    val blackness: Float,
    val ashed: Boolean,
)

/** 事件封闭集合：松烟墨发动作，黑度规则收口在 [InksootHost]。 */
sealed interface InksootEvent {

    /** 设烟料纯度；越界钳到 [0, 1]，连续同纯度同次数幂等（判据①⑤）。 */
    data class SetLampblack(val v: Float) : InksootEvent

    /** 设捣练次数；越界钳到 [0, 300]，连续同次数同纯度幂等（判据②⑤）。 */
    data class SetPounds(val n: Int) : InksootEvent

    /** 复位到未设烟料态；累计统计不清零。 */
    data object Reset : InksootEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksootMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或次数越界被钳回。 */
    CLAMPED,

    /** 次数落发灰闸门以内，墨色判发灰。 */
    ASHED,

    /** 连续同纯度同次数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashed）/ Empty（未设烟料）/ Failed。 */
enum class InksootStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
