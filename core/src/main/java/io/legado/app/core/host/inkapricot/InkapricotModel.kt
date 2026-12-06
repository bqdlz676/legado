package io.legado.app.core.host.inkapricot

/**
 * 墨杏纯数据模型（为什么这样做：把杏果数与墨点浓淡折算成疏密得宜度与是否堆叠的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨杏规格（不可变，外部只读）。
 *
 * @property fruitCount 杏果数，钳到 [1, 12]（判据①）。
 * @property dotDensity 墨点浓淡 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class ApricotSpec(
    val fruitCount: Int,
    val dotDensity: Float,
)

/**
 * 墨杏状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨杏规格；未设杏果时果数恒 0、墨密恒 0（判据⑥ Empty 口径）。
 * @property balance 疏密得宜度，钳到 [0, 1]（判据③）。
 * @property piled 墨点浓淡 > 0.85 判为堆叠（判据④）。
 */
data class ApricotState(
    val spec: ApricotSpec,
    val balance: Float,
    val piled: Boolean,
)

/** 事件封闭集合：墨杏发动作，果数 / 墨密规则收口在 [InkapricotHost]。 */
sealed interface InkapricotEvent {

    /** 设杏果数；越界钳到 [1, 12]，连续同果同墨幂等（判据①⑤）。 */
    data class SetFruits(val n: Int) : InkapricotEvent

    /** 设墨点浓淡；越界钳到 [0, 1]，连续同墨同果幂等（判据②⑤）。 */
    data class SetDot(val d: Float) : InkapricotEvent

    /** 复位到未设杏果态；累计统计不清零。 */
    data object Reset : InkapricotEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 堆叠 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkapricotMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 果数或墨密越界被钳回区间。 */
    CLAMPED,

    /** 墨点浓淡 > 0.85，判为堆叠。 */
    PILED,

    /** 连续同果数同墨密，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / piled）/ Empty（未设杏果）/ Failed。 */
enum class InkapricotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
