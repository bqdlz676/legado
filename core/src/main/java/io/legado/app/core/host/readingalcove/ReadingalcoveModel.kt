package io.legado.app.core.host.readingalcove

/**
 * 阅读壁龛纯数据模型（为什么这样做：把墙上读书壁龛的龛宽与坐具宽折算的剩余余量、局促状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 壁龛规格（不可变，外部只读）。
 *
 * @property nicheWidthDp 龛宽（dp），钳到 [200, 800]，越界计 clamped（判据①）。
 * @property seatWidthDp 坐具宽（dp），钳到 [160, 700]，越界计 clamped（判据②）。
 */
data class AlcoveSpec(
    val nicheWidthDp: Float,
    val seatWidthDp: Float,
)

/**
 * 壁龛状态快照（不可变，外部只读）。
 *
 * @property spec 当前壁龛规格。
 * @property slack 余量 = (龛宽 - 坐具宽) / 龛宽，钳到 [0, 1]，负数钳 0（判据③）。
 * @property cramped 余量 < 0.15 时为 true，计 cramped（判据④）。
 */
data class AlcoveState(
    val spec: AlcoveSpec,
    val slack: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：排版侧发动作，龛宽 / 坐具宽钳制与局促判定规则收口在 [ReadingalcoveHost]。 */
sealed interface ReadingalcoveEvent {

    /** 设龛宽（dp）；钳到 [200, 800]，越界计 clamped（判据①⑤）。 */
    data class SetNiche(val w: Float) : ReadingalcoveEvent

    /** 设坐具宽（dp）；钳到 [160, 700]，越界计 clamped（判据②⑤）。 */
    data class SetSeat(val w: Float) : ReadingalcoveEvent

    /** 复位到未设龛宽态；累计统计不清零。 */
    data object Reset : ReadingalcoveEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 壁龛局促 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ReadingalcoveMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 龛宽或坐具宽越界被钳回区间。 */
    CLAMPED,

    /** 余量不足，壁龛局促。 */
    CRAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设龛宽）/ Failed。 */
enum class ReadingalcoveStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
