package io.legado.app.core.host.inkwashpan

/**
 * 墨洗盆纯数据模型（为什么这样做：把水量与笔数归一后的浑浊度、是否需换水判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 洗笔水盆规格（不可变，外部只读）。
 *
 * @property waterMl 水量 ml，钳到 [50, 1500]（判据①）。
 * @property brushCount 笔数，钳到 [0, 30]（判据②）。
 */
data class WashSpec(
    val waterMl: Float,
    val brushCount: Int,
)

/**
 * 洗笔水盆状态快照（不可变，外部只读）。
 *
 * @property spec 当前水盆规格；未设水量时水量取下限、笔数 0（判据⑥ Empty）。
 * @property murkiness 浑浊度归一值，钳到 [0, 1]（判据③）。
 * @property changeWater 是否需换水；murkiness > 0.7 为 true（判据④）。
 */
data class WashState(
    val spec: WashSpec,
    val murkiness: Float,
    val changeWater: Boolean,
)

/** 事件封闭集合：洗笔侧发动作，水盆规则收口在 [InkwashpanHost]。 */
sealed interface InkwashpanEvent {

    /** 设水量；越界钳到 [50, 1500]，连续同水同笔幂等（判据①⑤）。 */
    data class SetWater(val ml: Float) : InkwashpanEvent

    /** 设笔数；越界钳到 [0, 30]，连续同水同笔幂等（判据②⑤）。 */
    data class DataReady(val n: Int) : InkwashpanEvent

    /** 复位到无水量态；累计统计不清零。 */
    data object Reset : InkwashpanEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需换水 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkwashpanMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 水量或笔数越界被钳回。 */
    CLAMPED,

    /** 浑浊度超阈值，已判需换水。 */
    CHANGE_WATER,

    /** 连续同水同笔，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / changeWater）/ Empty（未设水量）/ Failed。 */
enum class InkwashpanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
