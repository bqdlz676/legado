package io.legado.app.core.host.shelfalure

/**
 * 书架廊道纯数据模型（为什么这样做：把廊宽与人流密度归一后的通行顺畅度、
 * 壅塞判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 廊道规格（不可变，外部只读）。
 *
 * @property aileWidthCm 廊宽（厘米），钳到 [60, 200]（判据①）。
 * @property trafficDensity 人流密度，钳到 [0, 1]（判据②）。
 */
data class AlureSpec(
    val aileWidthCm: Float,
    val trafficDensity: Float,
)

/**
 * 廊道状态快照（不可变，外部只读）。
 *
 * @property spec 当前廊道规格；未设廊宽时宽取下限、密度取下限（判据⑥ Empty）。
 * @property flow 通行顺畅度归一值，钳到 [0, 1]（判据③）。
 * @property congested 是否壅塞；顺畅度 < 0.3 为 true（判据④）。
 */
data class AlureState(
    val spec: AlureSpec,
    val flow: Float,
    val congested: Boolean,
)

/** 事件封闭集合：排版侧发动作，廊道规则收口在 [ShelfalureHost]。 */
sealed interface ShelfalureEvent {

    /** 设廊宽；越界钳到 [60, 200]，同宽同密度幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfalureEvent

    /** 设人流密度；越界钳到 [0, 1]，同宽同密度幂等（判据②⑤）。 */
    data class SetDensity(val d: Float) : ShelfalureEvent

    /** 复位到无廊宽态；累计统计不清零。 */
    data object Reset : ShelfalureEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 壅塞 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class AlureMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊宽或人流密度越界被钳回。 */
    CLAMPED,

    /** 顺畅度低于阈值，廊道壅塞。 */
    CONGESTED,

    /** 连续同宽同密度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / congested）/ Empty（未设廊宽）/ Failed。 */
enum class AlureStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
