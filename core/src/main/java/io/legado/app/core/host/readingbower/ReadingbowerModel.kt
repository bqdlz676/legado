package io.legado.app.core.host.readingbower

/**
 * 阅读凉棚纯数据模型（为什么这样做：把棚架高与遮度归一后的荫蔽率、闷热判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凉棚规格（不可变，外部只读）。
 *
 * @property frameHeightDp 棚架高 dp，钳到 [300, 1200]（判据①）。
 * @property shadeRatio 遮度占比，钳到 [0, 1]（判据②）。
 */
data class BowerSpec(
    val frameHeightDp: Float,
    val shadeRatio: Float,
)

/**
 * 凉棚状态快照（不可变，外部只读）。
 *
 * @property spec 当前凉棚规格；未设棚高时棚高取下限、遮度取下限（判据⑥ Empty）。
 * @property shadow 荫蔽率归一值，钳到 [0, 1]（判据③）。
 * @property stuffy 是否闷热；遮度 > 0.9 且棚高 < 500 为 true（判据④）。
 */
data class BowerState(
    val spec: BowerSpec,
    val shadow: Float,
    val stuffy: Boolean,
)

/** 事件封闭集合：排版侧发动作，凉棚规则收口在 [ReadingbowerHost]。 */
sealed interface ReadingbowerEvent {

    /** 设棚架高；越界钳到 [300, 1200]，同高同遮幂等（判据①⑤）。 */
    data class SetFrame(val h: Float) : ReadingbowerEvent

    /** 设遮度；越界钳到 [0, 1]，同高同遮幂等（判据②⑤）。 */
    data class SetShade(val s: Float) : ReadingbowerEvent

    /** 复位到无棚高态；累计统计不清零。 */
    data object Reset : ReadingbowerEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 闷热 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingbowerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 棚高或遮度越界被钳回。 */
    CLAMPED,

    /** 高遮低棚，闷热。 */
    STUFFY,

    /** 连续同高同遮，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stuffy）/ Empty（未设棚高）/ Failed。 */
enum class ReadingbowerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
