package io.legado.app.core.host.inkwalnut

/**
 * 胡桃墨皮纯数据模型（为什么这样做：把果壳量与压榨力折算成墨褐醇厚度与是否焦糊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有研钵 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 胡桃墨皮规格（不可变，外部只读）。
 *
 * @property hullWeightG 果壳量（克），钳到 [0, 200]（判据①）。
 * @property pressForceN 压榨力（牛），钳到 [0, 500]（判据②）。
 */
data class WalnutSpec(
    val hullWeightG: Float,
    val pressForceN: Float,
)

/**
 * 胡桃墨皮状态快照（不可变，外部只读）。
 *
 * @property spec 当前胡桃墨皮规格；未设果壳时果壳量恒 0、压榨力恒 0（判据⑥ Empty 口径）。
 * @property mellowness 墨褐醇厚度归一值，按判据③折算并钳到 [0, 1]。
 * @property scorched 压榨力严格大于 420N 时判为焦糊（判据④）。
 */
data class WalnutState(
    val spec: WalnutSpec,
    val mellowness: Float,
    val scorched: Boolean,
)

/** 事件封闭集合：胡桃墨皮发动作，果壳量 / 压榨力规则收口在 [InkwalnutHost]。 */
sealed interface InkwalnutEvent {

    /** 设果壳量（克）；越界钳到 [0, 200]，连续同壳同力幂等（判据①⑤）。 */
    data class SetHull(val w: Float) : InkwalnutEvent

    /** 设压榨力（牛）；越界钳到 [0, 500]，连续同力同壳幂等（判据②⑤）。 */
    data class SetForce(val f: Float) : InkwalnutEvent

    /** 复位到未设果壳态；累计统计不清零。 */
    data object Reset : InkwalnutEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 焦糊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwalnutMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 果壳量或压榨力越界被钳回区间。 */
    CLAMPED,

    /** 压榨力 > 420N，判为焦糊。 */
    SCORCHED,

    /** 连续同壳同力，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / scorched）/ Empty（未设果壳）/ Failed。 */
enum class InkwalnutStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
