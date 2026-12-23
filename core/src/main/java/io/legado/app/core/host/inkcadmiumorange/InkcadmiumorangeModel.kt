package io.legado.app.core.host.inkcadmiumorange

/**
 * 镉橙纯数据模型（为什么这样做：把镉红与镉黄配比折算成橙艳热度与是否发浊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 镉橙规格（不可变，外部只读）。
 *
 * @property redShare 镉红占比，钳到 [0, 1]（判据①）。
 * @property yellowShare 镉黄占比，钳到 [0, 1]（判据②）。
 */
data class CadmiumorangeSpec(
    val redShare: Float,
    val yellowShare: Float,
)

/**
 * 镉橙状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设镉红时红占比恒 0、黄占比恒 0（判据⑥ Empty 口径）。
 * @property heat 橙艳热度归一值，按判据③折算并钳到 [0, 1]。
 * @property muddy 黄占比严格大于红占比两倍时判为发浊（判据④）。
 */
data class CadmiumorangeState(
    val spec: CadmiumorangeSpec,
    val heat: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：镉橙发动作，红 / 黄配比规则收口在 [InkcadmiumorangeHost]。 */
sealed interface CadmiumorangeEvent {

    /** 设镉红占比；越界钳到 [0, 1]，连续同红同黄幂等（判据①⑤）。 */
    data class SetRed(val v: Float) : CadmiumorangeEvent

    /** 设镉黄占比；越界钳到 [0, 1]，连续同黄同红幂等（判据②⑤）。 */
    data class SetYellow(val v: Float) : CadmiumorangeEvent

    /** 复位到未设镉红态；累计统计不清零。 */
    data object Reset : CadmiumorangeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发浊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class CadmiumorangeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 红占比或黄占比越界被钳回区间。 */
    CLAMPED,

    /** 黄 > 红×2，判为发浊。 */
    MUDDY,

    /** 连续同红同黄，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muddy）/ Empty（未设镉红）/ Failed。 */
enum class CadmiumorangeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
